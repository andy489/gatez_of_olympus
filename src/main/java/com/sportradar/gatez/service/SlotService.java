package com.sportradar.gatez.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.config.SlotContextFactory;
import com.sportradar.gatez.dto.PredefinedSequenceResponse;
import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.dto.SettingsDto;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.SlotStatsDto;
import com.sportradar.gatez.service.gamelogic.slot.GatezOfOlympusSlotGame;
import com.sportradar.gatez.validation.AllowedBetSizeValidator;
import com.sportradar.gatez.service.statistics.RunningStat;
import org.springframework.stereotype.Service;

import java.text.DecimalFormat;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;

@Service
public class SlotService {

    private static final DecimalFormat df = new DecimalFormat("#,###.##");
    private static final DecimalFormat RATE_FORMAT = new DecimalFormat("0.00'%'");

    private final ObjectMapper mapper;
    private final SlotContext slotContext;
    private final SpinResultLogger logger;
    private final RNG rng;

    public SlotService(ObjectMapper mapper,
                       SlotContext slotContext,
                       SpinResultLogger logger,
                       RNG rng,
                       SlotContextFactory slotContextFactory) {
        this.mapper = mapper;
        this.slotContext = slotContext;
        this.logger = logger;
        this.rng = rng;
    }

    public Optional<SettingsDto> settings() {
        SettingsDto settingsDto = mapper.convertValue(slotContext, SettingsDto.class);
        settingsDto.setAllowedBetSizes(AllowedBetSizeValidator.ALLOWED_SORTED);

        List<Integer> settingsPool = slotContext.getSettingsReelSetIndexes();
        int settingsReelSetIndex = settingsPool.get(rng.getUniformIndex(settingsPool));
        List<Integer> settingsStopPositions = slotContext.generateReelsStopPositions(settingsReelSetIndex);
        settingsDto.setSettingsReelSetIndex(settingsReelSetIndex);
        settingsDto.setSettingsStopPositions(settingsStopPositions);

        return Optional.of(settingsDto);
    }

    public Optional<List<SlotGameDto>> spin(double stake) {
        GatezOfOlympusSlotGame game = new GatezOfOlympusSlotGame();

        org.springframework.beans.BeanUtils.copyProperties(slotContext, game,
                "spinProcessors");

        game.setRng(rng);

        if (game.isProcessorsNeedInitialization()) {
            game.initializeProcessorsIfNeeded();
            game.setProcessorsNeedInitialization(false);
        }

        SlotGameDto slotSpin = game.createMainSlotSpin(stake);

        logger.logOriginalSpin(slotSpin);
        List<SlotGameDto> linearizedResponse = slotSpin.linearize();

        return Optional.of(linearizedResponse);
    }

    public Optional<SlotStatsDto> runSimulation(Integer spins, Double stake) {

        RunningStat runningStat = new RunningStat(true);

        long startTime = System.currentTimeMillis();
        for (int i = 0; i < spins; i++) {
            GatezOfOlympusSlotGame game = GatezOfOlympusSlotGame.createWithRNG(rng, slotContext);
            SlotGameDto mainSlotSpin = game.createMainSlotSpin(stake);
            Double cumulativeWinAmount = mainSlotSpin.getCumulativeWinAmount();

            runningStat.push(roundToPrecision(cumulativeWinAmount / stake));
        }
        long endTime = System.currentTimeMillis();
        long totalTime = endTime - startTime;

        SlotStatsDto slotStatsDto = new SlotStatsDto()
                .setRtp(formatAsRate(runningStat.mean()))
                .setMaxStakeMultiplier(runningStat.getMaxStakeMultiplier())
                .setHitRate(formatAsRate(runningStat.hitRate()))
                .setWinRate(formatAsRate(runningStat.winRate()))
                .setStake(stake)
                .setTotalSpinsCount(df.format(spins))
                .setMedian(roundToPrecision(runningStat.median(), 4))
                .setStandardDeviation(roundToPrecision(runningStat.standardDeviation(), 4))
                .setVariance(roundToPrecision(runningStat.variance(), 4))
                .setVolatilityIndex(runningStat.volatilityLabel() + " (" + runningStat.volatilityIndex() + " / 5)")
                .setTimeElapsed(formatDuration(totalTime))
                .setReactorMode(slotContext.getAvalancheMode());

        return Optional.of(slotStatsDto);
    }

    public PredefinedSequenceResponse spinWithPredefinedSequence(double stake, List<Object> sequence) {
        rng.enablePredefinedSequence(sequence);

        try {
            int sequenceLength = sequence.size();

            Optional<List<SlotGameDto>> spinResult = spin(stake);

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

    private String formatAsRate(double value) {
        return RATE_FORMAT.format(value * 100.0);
    }
}
