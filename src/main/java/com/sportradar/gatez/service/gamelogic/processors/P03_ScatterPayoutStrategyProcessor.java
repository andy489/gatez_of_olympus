package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.strategy.ScattersPayStrategyCalculator;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.sportradar.gatez.service.gamelogic.enumerated.Strategy;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Setter
@Accessors(chain = true)
public class P03_ScatterPayoutStrategyProcessor implements SlotSpinProcessor {

    private Map<Integer, TreeMap<Integer, Double>> payouts;
    private Strategy strategy;
    private Integer minMatch;
    private List<Integer> excludeMatchSymbols;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (recursionLevel >= 0) {

            ScattersPayStrategyCalculator calculator = new ScattersPayStrategyCalculator()
                    .setPayouts(payouts)
                    .setStrategy(strategy)
                    .setMinMatch(minMatch)
                    .setExcludeMatchSymbols(excludeMatchSymbols);

            List<List<Integer>> screen = spinData.getGrid();
            SlotContactsDto contacts = calculator.calc(screen, totalStake);

            List<BaseDto> payoutData = spinData.getPayoutData();

            if (contacts != null && contacts.getContacts() != null && !contacts.getContacts().isEmpty()) {
                payoutData.add(0, contacts);
            }
        }
    }
}
