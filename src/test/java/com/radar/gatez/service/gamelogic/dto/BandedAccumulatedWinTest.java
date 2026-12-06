package com.radar.gatez.service.gamelogic.dto;

import com.radar.gatez.service.gamelogic.dto.payout.BaseDto;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SlotGameDto#applyBandedAccumulatedWin()} must recompute {@code accumulatedWinAmount} as a raw
 * running total over the assembled tree in DFS/session order, kept as TWO independent tallies: the base
 * game (levels &lt; 1000) and the free-spins round (levels &ge; 1000, continuous across free spins).
 */
class BandedAccumulatedWinTest {

    private SlotGameDto node(int level, double win, SlotGameDto... children) {
        SlotGameDto n = new SlotGameDto();
        n.setRecursionLevel(level);
        n.setWinAmount(win);
        List<BaseDto> pd = new ArrayList<>();
        for (SlotGameDto c : children) {
            pd.add(c);
        }
        n.setPayoutData(pd);
        return n;
    }

    @Test
    void accumulatesRawWinsSeparatelyPerPhase() {
        // Tree: base root (2.5) -> base cascade (2.5); free spin #1 main (0.4) -> its cascade (0.6);
        //       free spin #2 main (1.0). Free spins are nested under the base root.
        SlotGameDto baseCascade = node(1, 2.5);
        SlotGameDto fs1Cascade = node(FREE_SPINS_RECURSION_BASE + 1, 0.6);
        SlotGameDto fs1 = node(FREE_SPINS_RECURSION_BASE, 0.4, fs1Cascade);
        SlotGameDto fs2 = node(FREE_SPINS_RECURSION_BASE, 1.0);
        SlotGameDto base = node(0, 2.5, baseCascade, fs1, fs2);

        base.applyBandedAccumulatedWin();

        // Base band: 2.5 -> 5.0 (continuous, independent of free spins).
        assertEquals(2.5, base.getAccumulatedWinAmount(), 1e-9);
        assertEquals(5.0, baseCascade.getAccumulatedWinAmount(), 1e-9);

        // Free-spins band: starts fresh at the first free-spin node and runs continuously across both
        // free spins (does NOT reset per free spin): 0.4 -> 1.0 -> 2.0.
        assertEquals(0.4, fs1.getAccumulatedWinAmount(), 1e-9);
        assertEquals(1.0, fs1Cascade.getAccumulatedWinAmount(), 1e-9);
        assertEquals(2.0, fs2.getAccumulatedWinAmount(), 1e-9);
    }
}
