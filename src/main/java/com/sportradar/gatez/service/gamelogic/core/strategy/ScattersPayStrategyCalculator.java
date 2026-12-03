package com.sportradar.gatez.service.gamelogic.core.strategy;

import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.sportradar.gatez.service.gamelogic.enumerated.MatchType;
import com.sportradar.gatez.service.gamelogic.enumerated.Strategy;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.*;

/**
 * Symbols pay anywhere on the screen. Win value is determined by total count of same symbol type on screen.
 */
@Getter
@Setter
@Accessors(chain = true)
public class ScattersPayStrategyCalculator {

    private Map<Integer, TreeMap<Integer, Double>> payouts;
    private Strategy strategy;
    private Integer minMatch;
    private List<Integer> excludeMatchSymbols;

    public SlotContactsDto calc(List<List<Integer>> screen, double stake) {

        List<SlotContactDto> contacts = new ArrayList<>();

        int reelsCnt = screen.size();
        Set<Integer> normalSymbols = payouts.keySet();
        double totalWinAmount = 0.0d;

        for (Integer currNormalSym : normalSymbols) {

            int currContactSize = 0;
            List<List<Integer>> contact2DimPos = new ArrayList<>();

            for (int i = 0; i < reelsCnt; i++) {

                List<Integer> symPerReel = screen.get(i);
                List<Integer> posPerReel = new ArrayList<>();

                for (int j = 0; j < symPerReel.size(); j++) {
                    Integer currSym = symPerReel.get(j);

                    if (excludeMatchSymbols != null && excludeMatchSymbols.contains(currSym)) {
                        continue;
                    }

                    if (currSym.equals(currNormalSym)) {
                        posPerReel.add(j);
                        currContactSize++;
                    }
                }

                contact2DimPos.add(posPerReel);
            }

            if (currContactSize < minMatch) {
                continue;
            }

            List<Integer> contact1DimPos = extractMatch1DimPos(contact2DimPos, reelsCnt);

            int contactSize = contact1DimPos.size();

            if (payouts.get(currNormalSym).floorEntry(contactSize) == null) {
                continue;
            }

            List<List<Integer>> contact2DimSym = extractMatch2DimSym(contact2DimPos, screen);
            List<Integer> contact1DimSym = extractMatch1DimSym(contact1DimPos, screen);

            double singularPayout = payouts.get(currNormalSym).floorEntry(contactSize).getValue();
            singularPayout = roundToPrecision(singularPayout * stake);

            totalWinAmount += singularPayout;

            SlotContactDto contactDto = new SlotContactDto()
                    .setContactSize(contactSize)
                    .setPayoutSymbolId(currNormalSym)
                    .setSingularPayout(singularPayout)
                    .setMultipliedPayout(singularPayout)
                    .setContact1DimPos(contact1DimPos)
                    .setContact1DimSym(contact1DimSym)
                    .setContact2DimPos(contact2DimPos)
                    .setContact2DimSym(contact2DimSym);

            contactDto.setWinAmount(singularPayout);

            contacts.add(contactDto);
        }

        SlotContactsDto contactsDto = new SlotContactsDto()
                .setContacts(contacts)
                .setMatchType(strategy.getMatchType())
                .setGlobalMultiplier(1.0d);
        contactsDto.setWinAmount(roundToPrecision(totalWinAmount));

        return contactsDto;
    }
}
