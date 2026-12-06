package com.radar.gatez.service.gamelogic.dto;

import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.payout.BaseDto;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link SlotGameDto#applyTotalWinAfterMultipliers()} sets {@code totalWinAfterMultipliers} on the base
 * game's last cascade only — the base raw accumulated win times its combined multiplier. The free-spins
 * round value is the round-level payout ({@code rawRoundWin × finalMultiplier}) stamped by
 * {@code P10_FreeSpinsProcessor} during assembly, so this pass must NOT compute or overwrite any
 * free-spins node (see {@code FreeSpinsLifecycleTest} for the round-level behaviour).
 */
class TotalWinAfterMultipliersTest {

    private SlotGameDto node(int level, double win, SlotGameDto... children) {
        return node(level, win, 0, children);
    }

    private SlotGameDto node(int level, double win, int accumulatedMultiplier, SlotGameDto... children) {
        SlotGameDto n = new SlotGameDto();
        n.setRecursionLevel(level);
        n.setWinAmount(win);
        SlotGameStickyData sticky = new SlotGameStickyData();
        sticky.setAccumulatedMultiplier(accumulatedMultiplier);
        n.setSlotGameStickyData(sticky);
        List<BaseDto> pd = new ArrayList<>();
        for (SlotGameDto c : children) {
            pd.add(c);
        }
        n.setPayoutData(pd);
        return n;
    }

    @Test
    void baseOnlyWithCascadeAndMultiplier() {
        // Base root (2.0) -> base cascade (1.0), combined multiplier 5 held on the deepest node.
        SlotGameDto baseCascade = node(1, 1.0, 5);
        SlotGameDto base = node(0, 2.0, baseCascade);

        base.applyTotalWinAfterMultipliers();

        // Lands on the last cascade only: (2.0 + 1.0) * 5 = 15.0.
        assertEquals(15.0, baseCascade.getTotalWinAfterMultipliers(), 1e-9);
        assertNull(base.getTotalWinAfterMultipliers());
    }

    @Test
    void setsBasePhaseOnlyAndNeverTouchesFreeSpins() {
        // Base: root 2.0 -> cascade 2.0, combined mult 3  => (4.0) * 3 = 12.0 on base cascade.
        SlotGameDto baseCascade = node(1, 2.0, 3);
        // Free spins present in the tree, but this pass must leave every FS node untouched (their round
        // total is P10's responsibility, not this method's).
        SlotGameDto fs1Cascade = node(FREE_SPINS_RECURSION_BASE + 1, 1.0, 2);
        SlotGameDto fs1 = node(FREE_SPINS_RECURSION_BASE, 1.0, 2, fs1Cascade);
        SlotGameDto fs2 = node(FREE_SPINS_RECURSION_BASE, 3.0, 4);
        SlotGameDto base = node(0, 2.0, baseCascade, fs1, fs2);

        base.applyTotalWinAfterMultipliers();

        // Base phase: on the base game's last cascade.
        assertEquals(12.0, baseCascade.getTotalWinAfterMultipliers(), 1e-9);
        // No free-spins node is set by this pass (P10 owns the round-level FS value).
        assertNull(base.getTotalWinAfterMultipliers());
        assertNull(fs1.getTotalWinAfterMultipliers());
        assertNull(fs1Cascade.getTotalWinAfterMultipliers());
        assertNull(fs2.getTotalWinAfterMultipliers());
    }

    @Test
    void doesNotOverwriteAFreeSpinsValueAlreadyStampedByP10() {
        // Simulate P10 having already stamped the round-level FS total on the last free spin.
        SlotGameDto fs2 = node(FREE_SPINS_RECURSION_BASE, 3.0, 4);
        fs2.setTotalWinAfterMultipliers(486.0);
        SlotGameDto fs1 = node(FREE_SPINS_RECURSION_BASE, 1.0, 2);
        SlotGameDto baseCascade = node(1, 2.0, 3);
        SlotGameDto base = node(0, 2.0, baseCascade, fs1, fs2);

        base.applyTotalWinAfterMultipliers();

        // The pre-stamped FS value survives untouched.
        assertEquals(486.0, fs2.getTotalWinAfterMultipliers(), 1e-9);
        // Base still gets its own figure.
        assertEquals(12.0, baseCascade.getTotalWinAfterMultipliers(), 1e-9);
    }

    @Test
    void baseWithNoCascadeFallsBackOntoRoot() {
        // Base spin wins nothing / has no cascade but still triggers free spins — the base value must
        // fall back onto the root (the only node in the base own-sequence chain).
        SlotGameDto fs1 = node(FREE_SPINS_RECURSION_BASE, 2.0, 5);
        SlotGameDto base = node(0, 0.0, fs1);

        base.applyTotalWinAfterMultipliers();

        assertEquals(0.0, base.getTotalWinAfterMultipliers(), 1e-9);  // raw 0 * factor, on the root
    }

    @Test
    void baseOnlyNoFreeSpins() {
        SlotGameDto baseCascade = node(1, 1.5, 2);
        SlotGameDto base = node(0, 1.0, baseCascade);

        base.applyTotalWinAfterMultipliers();

        // (1.0 + 1.5) * 2 = 5.0 on the base last cascade.
        assertEquals(5.0, baseCascade.getTotalWinAfterMultipliers(), 1e-9);
        assertNull(base.getTotalWinAfterMultipliers());
    }

    @Test
    void noMultiplierFactorsAsOne() {
        // combined multiplier 0 (absent spheres) => factor 1.0, boosted == raw.
        SlotGameDto baseCascade = node(1, 2.5);
        SlotGameDto base = node(0, 2.5, baseCascade);

        base.applyTotalWinAfterMultipliers();

        assertEquals(5.0, baseCascade.getTotalWinAfterMultipliers(), 1e-9);
    }
}
