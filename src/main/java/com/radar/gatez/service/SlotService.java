package com.radar.gatez.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.radar.gatez.config.SlotContextFactory;
import com.radar.gatez.dto.PredefinedSequenceResponse;
import com.radar.gatez.rng.RNG;
import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import com.radar.gatez.service.gamelogic.dto.ParSheetDto;
import com.radar.gatez.service.gamelogic.dto.SettingsDto;
import com.radar.gatez.service.gamelogic.dto.SlotGameDto;
import com.radar.gatez.service.gamelogic.slot.GatezOfOlympusSlotGame;
import com.radar.gatez.validation.AllowedBetSizeValidator;
import com.radar.gatez.service.simulation.SimulatorConfig;
import com.radar.gatez.service.statistics.ParSheetEventSink;
import com.radar.gatez.service.statistics.ParSheetStats;
import com.radar.gatez.service.statistics.PayoutBucketer;
import com.radar.gatez.service.statistics.RunningStat;
import com.radar.gatez.service.statistics.StakeMultiplierBucketer;
import com.radar.gatez.service.statistics.VolatilityClassifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;

import static com.radar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;

@Service
public class SlotService {

    private final ObjectMapper mapper;
    private final SlotContext slotContext;
    private final SpinResultLogger logger;
    private final ObjectProvider<RNG> rngProvider;
    private final SimulatorConfig simulatorConfig;

    public SlotService(ObjectMapper mapper,
                       SlotContext slotContext,
                       SpinResultLogger logger,
                       ObjectProvider<RNG> rngProvider,
                       SlotContextFactory slotContextFactory,
                       SimulatorConfig simulatorConfig) {
        this.mapper = mapper;
        this.slotContext = slotContext;
        this.logger = logger;
        this.rngProvider = rngProvider;
        this.simulatorConfig = simulatorConfig;
    }

    public Optional<SettingsDto> settings() {
        RNG rng = rngProvider.getObject();
        SettingsDto settingsDto = mapper.convertValue(slotContext, SettingsDto.class);
        settingsDto.setAllowedBetSizes(AllowedBetSizeValidator.ALLOWED_SORTED);

        // Reel-stop sampling needs an RNG. The shared template carries none (randomness is
        // per-request), so bind the fresh RNG onto a request-scoped copy rather than the singleton.
        SlotContext requestContext = new SlotContext(slotContext).setRng(rng);

        List<Integer> settingsPool = requestContext.getSettingsReelSetIndexes();
        int settingsReelSetIndex = settingsPool.get(rng.getUniformIndex(settingsPool));
        List<Integer> settingsStopPositions = requestContext.generateReelsStopPositions(settingsReelSetIndex);
        settingsDto.setSettingsReelSetIndex(settingsReelSetIndex);
        settingsDto.setSettingsStopPositions(settingsStopPositions);

        return Optional.of(settingsDto);
    }

    public Optional<List<SlotGameDto>> spin(double stake) {
        return spin(stake, rngProvider.getObject());
    }

    /** Spin driven by a specific RNG instance — lets the predefined-sequence path reuse one RNG. */
    private Optional<List<SlotGameDto>> spin(double stake, RNG rng) {
        GatezOfOlympusSlotGame game = GatezOfOlympusSlotGame.createWithRNG(rng, slotContext);

        SlotGameDto slotSpin = game.createMainSlotSpin(stake);

        // Recompute accumulatedWinAmount as a per-phase running total (base game vs free spins) over the
        // whole assembled tree — P07 only accumulates within a single spin's own chain, which resets at
        // every spin root. Must run after the free spins are attached and before linearize() strips them.
        slotSpin.applyBandedAccumulatedWin();

        // Pin each phase's total-after-multipliers onto its last cascade: the base game's last reaction
        // and the last cascade of the last free spin. Recomputed from the assembled tree, so it must run
        // after the free spins are attached and before linearize() strips them.
        slotSpin.applyTotalWinAfterMultipliers();

        logger.logOriginalSpin(slotSpin);
        List<SlotGameDto> linearizedResponse = slotSpin.linearize();

        return Optional.of(linearizedResponse);
    }

    public Optional<ParSheetDto> runParSheet(Integer spins, Double stake) {
        int nThreads = simulatorConfig.getThreadCount() > 0
                ? simulatorConfig.getThreadCount()
                : Runtime.getRuntime().availableProcessors();

        PayoutBucketer payoutBucketer = new PayoutBucketer(simulatorConfig.getPayoutBucketEdges());
        StakeMultiplierBucketer stakeMultBucketer =
                new StakeMultiplierBucketer(simulatorConfig.getStakeMultiplierStops());
        VolatilityClassifier volatilityClassifier =
                new VolatilityClassifier(simulatorConfig.getVolatilityTiers());

        // Distribute spins as evenly as possible; first (spins % nThreads) threads get one extra.
        int base = spins / nThreads;
        int remainder = spins % nThreads;

        long startTime = System.currentTimeMillis();

        ForkJoinPool pool = new ForkJoinPool(nThreads);
        List<ForkJoinTask<PartitionResult>> tasks = new ArrayList<>(nThreads);
        try {
            for (int t = 0; t < nThreads; t++) {
                int partitionSpins = base + (t < remainder ? 1 : 0);
                if (partitionSpins == 0) continue;
                RNG partitionRng = rngProvider.getObject();
                PayoutBucketer pb = new PayoutBucketer(simulatorConfig.getPayoutBucketEdges());
                tasks.add(pool.submit(() -> runPartition(partitionSpins, stake, partitionRng, pb, stakeMultBucketer)));
            }

            // Collect and merge all partition results into one sink + stat
            RunningStat mergedStat = new RunningStat(true);
            ParSheetEventSink mergedSink = new ParSheetEventSink(payoutBucketer);
            long[] mergedSmHits = new long[stakeMultBucketer.bucketCount()];
            double[] mergedSmRtp = new double[stakeMultBucketer.bucketCount()];
            long[] mergedPayHits = new long[payoutBucketer.bucketCount()];

            for (ForkJoinTask<PartitionResult> task : tasks) {
                PartitionResult r = task.join();
                mergedStat.merge(r.runningStat());
                mergedSink.merge(r.sink());
                for (int i = 0; i < mergedSmHits.length; i++) mergedSmHits[i] += r.stakeMultHits()[i];
                for (int i = 0; i < mergedSmRtp.length;  i++) mergedSmRtp[i]  += r.stakeMultRtp()[i];
                for (int i = 0; i < mergedPayHits.length; i++) mergedPayHits[i] += r.payoutHits()[i];
            }

            long totalTime = System.currentTimeMillis() - startTime;
            ParSheetStats parSheetStats = new ParSheetStats(slotContext, stake, mergedSink,
                    payoutBucketer, stakeMultBucketer, volatilityClassifier);
            parSheetStats.initFromMergedPartitions(mergedStat, mergedSmHits, mergedSmRtp, mergedPayHits);

            return Optional.of(parSheetStats.toDto(mergedStat, formatDuration(totalTime)));
        } finally {
            pool.shutdown();
        }
    }

    private record PartitionResult(RunningStat runningStat, ParSheetEventSink sink,
                                   long[] stakeMultHits, double[] stakeMultRtp, long[] payoutHits) {}

    private PartitionResult runPartition(int spins, double stake, RNG rng,
                                         PayoutBucketer payoutBucketer,
                                         StakeMultiplierBucketer stakeMultBucketer) {
        RunningStat runningStat = new RunningStat(true);
        ParSheetEventSink sink = new ParSheetEventSink(payoutBucketer);
        long[] smHits = new long[stakeMultBucketer.bucketCount()];
        double[] smRtp = new double[stakeMultBucketer.bucketCount()];
        long[] payHits = new long[payoutBucketer.bucketCount()];
        GatezOfOlympusSlotGame.PAR_SHEET_SINK.set(sink);
        try {
            for (int i = 0; i < spins; i++) {
                sink.newSpin();
                GatezOfOlympusSlotGame game = GatezOfOlympusSlotGame.createWithRNG(rng, slotContext);
                SlotGameDto mainSlotSpin = game.createMainSlotSpin(stake);
                double sm = roundToPrecision(mainSlotSpin.getCumulativeWinAmount() / stake);
                runningStat.push(sm);
                payHits[payoutBucketer.bucketOf(sm)]++;
                int smIdx = stakeMultBucketer.bucketOf(sm);
                smHits[smIdx]++;
                smRtp[smIdx] += sm;
            }
        } finally {
            GatezOfOlympusSlotGame.PAR_SHEET_SINK.remove();
        }
        return new PartitionResult(runningStat, sink, smHits, smRtp, payHits);
    }

    public PredefinedSequenceResponse spinWithPredefinedSequence(double stake, List<Object> sequence) {
        RNG rng = rngProvider.getObject();
        rng.enablePredefinedSequence(sequence);

        try {
            int sequenceLength = sequence.size();

            Optional<List<SlotGameDto>> spinResult = spin(stake, rng);

            int sequenceCallsMade = rng.getSequenceResultsConsumed();
            int totalCallsMade = rng.getTotalCallsMade();
            int randomCallsMade = rng.getRandomCallsMade();

            int resultsRemaining = Math.max(0, sequenceLength - sequenceCallsMade);

            boolean sequenceExhausted = !rng.hasMoreSequenceValues();

            boolean sequenceCompleted = sequenceCallsMade == sequenceLength && randomCallsMade == 0;

            PredefinedSequenceResponse response = new PredefinedSequenceResponse()
                    .setTotalRNGCallsMade(totalCallsMade)
                    .setPredefinedRNGConsumed(sequenceCallsMade)
                    .setPredefinedRNGRemaining(resultsRemaining)
                    .setSequenceCompleted(sequenceCompleted)
                    .setSequenceExhausted(sequenceExhausted)
                    .setRandomRNGUsed(randomCallsMade);

            spinResult.ifPresent(response::setSpinResults);

            return response;

        } catch (Exception e) {
            PredefinedSequenceResponse response = new PredefinedSequenceResponse();
            response.setError("Error at sequence position #" + rng.getSequenceResultsConsumed() + ": " + e.getMessage());
            return response;

        } finally {
            rng.disablePredefinedSequence();
        }
    }

    public static String formatDuration(long totalTimeMillis) {
        Duration duration = Duration.ofMillis(totalTimeMillis);

        long hours = duration.toHours();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();
        long millis = duration.toMillisPart();

        if (hours > 0) {
            return String.format("%d h %d min %d sec", hours, minutes, seconds);
        } else if (minutes > 0) {
            return String.format("%d min %d sec", minutes, seconds);
        } else if (seconds > 0) {
            return String.format("%d.%03d seconds", seconds, millis);
        } else {
            return String.format("%d ms", millis);
        }
    }
}
