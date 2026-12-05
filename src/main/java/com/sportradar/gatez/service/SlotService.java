package com.sportradar.gatez.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.config.SlotContextFactory;
import com.sportradar.gatez.dto.PredefinedSequenceResponse;
import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.dto.ParSheetDto;
import com.sportradar.gatez.service.gamelogic.dto.SettingsDto;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.slot.GatezOfOlympusSlotGame;
import com.sportradar.gatez.validation.AllowedBetSizeValidator;
import com.sportradar.gatez.service.simulation.SimulatorConfig;
import com.sportradar.gatez.service.statistics.ParSheetEventSink;
import com.sportradar.gatez.service.statistics.ParSheetStats;
import com.sportradar.gatez.service.statistics.PayoutBucketer;
import com.sportradar.gatez.service.statistics.RunningStat;
import com.sportradar.gatez.service.statistics.StakeMultiplierBucketer;
import com.sportradar.gatez.service.statistics.VolatilityClassifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;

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

        logger.logOriginalSpin(slotSpin);
        List<SlotGameDto> linearizedResponse = slotSpin.linearize();

        return Optional.of(linearizedResponse);
    }

    public Optional<ParSheetDto> runParSheet(Integer spins, Double stake) {

        RNG rng = rngProvider.getObject();
        RunningStat runningStat = new RunningStat(true);
        // One shared payout bucketer feeds both the overall and per-bonus distributions, so they
        // bucket identically. Both schemes are config-driven (simulator-config.json).
        PayoutBucketer payoutBucketer = new PayoutBucketer(simulatorConfig.getPayoutBucketEdges());
        StakeMultiplierBucketer stakeMultBucketer =
                new StakeMultiplierBucketer(simulatorConfig.getStakeMultiplierStops());
        VolatilityClassifier volatilityClassifier =
                new VolatilityClassifier(simulatorConfig.getVolatilityTiers());
        ParSheetEventSink sink = new ParSheetEventSink(payoutBucketer);
        ParSheetStats parSheetStats =
                new ParSheetStats(slotContext, stake, sink, payoutBucketer, stakeMultBucketer,
                        volatilityClassifier);

        GatezOfOlympusSlotGame.PAR_SHEET_SINK.set(sink);
        try {
            long startTime = System.currentTimeMillis();
            for (int i = 0; i < spins; i++) {
                sink.newSpin();
                GatezOfOlympusSlotGame game = GatezOfOlympusSlotGame.createWithRNG(rng, slotContext);
                SlotGameDto mainSlotSpin = game.createMainSlotSpin(stake);

                double stakeMultiplier = roundToPrecision(mainSlotSpin.getCumulativeWinAmount() / stake);
                runningStat.push(stakeMultiplier);
                parSheetStats.observeTotal(stakeMultiplier);
            }
            long totalTime = System.currentTimeMillis() - startTime;

            return Optional.of(parSheetStats.toDto(runningStat, formatDuration(totalTime)));
        } finally {
            GatezOfOlympusSlotGame.PAR_SHEET_SINK.remove();
        }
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
