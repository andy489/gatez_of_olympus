package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import com.sportradar.gatez.service.gamelogic.processors.P10_FreeSpinsProcessor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static com.sportradar.gatez.service.gamelogic.FreeSpinsTestSupport.SCATTER_ID;

/**
 * Test double: a {@link SlotContext} whose {@code createSlotSpin} returns pre-queued free-spin results
 * (each with a chosen final-screen scatter count), so the free-spins session logic can be driven
 * deterministically without the full RNG/processor chain. Reel-set selection is stubbed too.
 */
public class StubFreeSpinsContext extends SlotContext {

    private final Deque<Integer> freeSpinScatterCounts = new ArrayDeque<>();
    private int freeSpinsGenerated = 0;

    public StubFreeSpinsContext() {
        super();
        setGridDim(List.of(FreeSpinsTestSupport.REELS, FreeSpinsTestSupport.ROWS));
    }

    /** Queue the scatter count each successive generated free spin will show on its final screen. */
    public StubFreeSpinsContext queueFreeSpinScatters(int... counts) {
        for (int c : counts) {
            freeSpinScatterCounts.addLast(c);
        }
        return this;
    }

    public int getFreeSpinsGenerated() {
        return freeSpinsGenerated;
    }

    @Override
    public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> reelsStopPositions,
                                      double stake, SlotGameStickyData slotGameStickyData, int recursionLevel) {
        freeSpinsGenerated++;
        int scatters = freeSpinScatterCounts.isEmpty() ? 0 : freeSpinScatterCounts.removeFirst();
        SlotGameDto spin = FreeSpinsTestSupport.spinWithScatters(scatters);
        // Carry the accumulated multiplier the orchestrator seeded, so persistence can be asserted.
        if (slotGameStickyData != null) {
            spin.getSlotGameStickyData().setAccumulatedMultiplier(slotGameStickyData.getAccumulatedMultiplier());
        }
        spin.setRecursionLevel(recursionLevel);
        return spin;
    }

    @Override
    public int generateMainReelSetIndex() {
        return 0;
    }

    @Override
    public List<Integer> generateReelsStopPositions(int reelsSetIndex) {
        return new ArrayList<>();
    }

    // ── convenience for assembling and running the orchestrator on a base spin ──────────────────

    public static List<SlotFreeSpinsAwardDto> awards(SlotGameDto baseSpin) {
        List<SlotFreeSpinsAwardDto> out = new ArrayList<>();
        for (BaseDto dto : baseSpin.getPayoutData()) {
            if (dto instanceof SlotFreeSpinsAwardDto) {
                out.add((SlotFreeSpinsAwardDto) dto);
            }
        }
        return out;
    }

    public static List<SlotGameDto> freeSpins(SlotGameDto baseSpin) {
        List<SlotGameDto> out = new ArrayList<>();
        for (BaseDto dto : baseSpin.getPayoutData()) {
            if (dto instanceof SlotGameDto) {
                out.add((SlotGameDto) dto);
            }
        }
        return out;
    }

    public static P10_FreeSpinsProcessor processor(SlotContext ctx, boolean retriggersEnabled) {
        return new P10_FreeSpinsProcessor()
                .setConfig(ctx.getFreeSpins())
                .setScatterSymbolId(SCATTER_ID)
                .setRetriggersEnabled(retriggersEnabled);
    }
}
