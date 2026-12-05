package com.sportradar.gatez.service.gamelogic;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.rng.PredefinedSequenceRNG;
import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotMultiplierSpawnDto;
import com.sportradar.gatez.service.gamelogic.slot.GatezOfOlympusSlotGame;
import org.apache.commons.rng.simple.RandomSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Generates the three reference example sequences shown in the frontend Sequence tab, by
 * capture-by-simulation: scan fixed seeds, score each spin against a scenario, record the exact
 * RNG draw stream of the best match (via {@link RecordingRNG}), then re-replay it to prove it
 * reproduces the spin deterministically ({@code sequenceCompleted && randomRNGUsed == 0}).
 *
 * <p>Re-run this when the math config changes to regenerate the sequences:
 * {@code ./gradlew test --tests "*SequenceGenerator*"} — the printed lines go into
 * {@code SEQUENCE_EXAMPLES} in {@code frontend/src/App.tsx}.
 */
class SequenceGenerator {

    private static final int SEED_SCAN = 200_000;

    private SlotContext loadConfig() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = new ClassPathResource("config/gatez-of-olympus-math-config.json").getInputStream()) {
            return mapper.readValue(in, SlotContext.class);
        }
    }

    @Test
    void generate() throws Exception {
        SlotContext base = loadConfig();

        Best bigMult = new Best();
        Best fsNoRetrig = new Best();
        Best fsRetrig = new Best();

        for (long seed = 1; seed <= SEED_SCAN; seed++) {
            RecordingRNG rng = new RecordingRNG(RandomSource.MT.create(seed), new PredefinedSequenceRNG());
            SlotGameDto spin = GatezOfOlympusSlotGame.createWithRNG(rng, base).createMainSlotSpin(1.0);
            Features f = analyze(spin);

            bigMult.offer(seed, rng.getRecorded(), f, scoreBigMultiplier(f));
            if (f.freeSpinsTriggered && !f.retriggered) {
                fsNoRetrig.offer(seed, rng.getRecorded(), f, scoreFreeSpins(f, false));
            }
            if (f.freeSpinsTriggered && f.retriggered) {
                fsRetrig.offer(seed, rng.getRecorded(), f, scoreFreeSpins(f, true));
            }
        }

        emit("BIG MULTIPLIER FINISH", bigMult, base);
        emit("FREE SPINS (NO RETRIGGER)", fsNoRetrig, base);
        emit("FREE SPINS WITH RETRIGGERS", fsRetrig, base);

        assertTrue(bigMult.seed > 0, "no big-multiplier example found");
        assertTrue(fsNoRetrig.seed > 0, "no free-spins (no retrigger) example found");
        assertTrue(fsRetrig.seed > 0, "no free-spins-with-retrigger example found");
    }

    // ── Scoring ──────────────────────────────────────────────────────────────────────────────

    /** Big-multiplier finish: want a high sphere on the LAST base cascade, spheres earlier too, a
     *  base win, and a few cascades — but a bounded (short) sequence so the card stays readable. */
    private double scoreBigMultiplier(Features f) {
        if (f.freeSpinsTriggered) return -1;            // keep this example base-game only
        if (f.baseCascades < 2 || f.baseCascades > 5) return -1;
        if (f.maxSphereFinalCascade < 15) return -1;    // a genuinely big sphere at the finish
        if (f.spheresBeforeFinal < 1) return -1;        // some build-up earlier
        if (f.totalWin <= 0) return -1;
        double score = f.maxSphereFinalCascade * 4
                + f.spheresBeforeFinal * 10
                + f.totalWin
                + f.baseCascades * 5;
        return score - f.seqLen * 0.3;                  // prefer shorter captures
    }

    /** Free spins: want the trigger built from scatters across several base cascades, an interesting
     *  session (some wins), optionally a retrigger. Shorter sequences preferred. */
    private double scoreFreeSpins(Features f, boolean wantRetrigger) {
        if (f.baseCascades < 2) return -1;              // scatters accumulated across cascades
        if (wantRetrigger != f.retriggered) return -1;
        double score = f.freeSpinsAwarded * 3
                + f.totalWin * 0.5
                + f.baseCascades * 6
                + (wantRetrigger ? 40 : 0);
        return score - f.seqLen * 0.05;
    }

    // ── Spin-tree analysis ───────────────────────────────────────────────────────────────────

    private Features analyze(SlotGameDto root) {
        Features f = new Features();
        f.totalWin = root.getCumulativeWinAmount() != null ? root.getCumulativeWinAmount() : 0.0;

        // Base-game chain: the nested SlotGameDto nodes at recursion levels 0,1,2,... (freeSpinNum null).
        List<SlotGameDto> baseChain = new ArrayList<>();
        SlotGameDto cur = root;
        while (cur != null) {
            if (cur.getFreeSpinNum() == null) {
                baseChain.add(cur);
            }
            cur = childSpinNode(cur);
        }
        f.baseCascades = baseChain.size();

        for (int i = 0; i < baseChain.size(); i++) {
            int maxSphere = maxSphereValue(baseChain.get(i));
            boolean isFinal = (i == baseChain.size() - 1);
            if (isFinal) {
                f.maxSphereFinalCascade = maxSphere;
            } else if (maxSphere > 0) {
                f.spheresBeforeFinal++;
            }
        }

        // Free-spins / retrigger awards live anywhere in the full tree.
        List<SlotGameDto> all = new ArrayList<>();
        collect(root, all);
        for (SlotGameDto node : all) {
            if (node.getPayoutData() == null) continue;
            for (BaseDto dto : node.getPayoutData()) {
                if (dto instanceof SlotFreeSpinsAwardDto award) {
                    if (award.getTriggerType() == SlotFreeSpinsAwardDto.TriggerType.TRIGGER) {
                        f.freeSpinsTriggered = true;
                        f.freeSpinsAwarded += award.getAwardedSpins() != null ? award.getAwardedSpins() : 0;
                    } else if (award.getTriggerType() == SlotFreeSpinsAwardDto.TriggerType.RETRIGGER) {
                        f.retriggered = true;
                        f.freeSpinsAwarded += award.getAwardedSpins() != null ? award.getAwardedSpins() : 0;
                    }
                }
            }
        }
        return f;
    }

    private int maxSphereValue(SlotGameDto node) {
        int max = 0;
        if (node.getPayoutData() == null) return 0;
        for (BaseDto dto : node.getPayoutData()) {
            if (dto instanceof SlotMultiplierSpawnDto spawn && spawn.getValues() != null) {
                for (int v : spawn.getValues()) {
                    max = Math.max(max, v);
                }
            }
        }
        return max;
    }

    /** The single nested spin node (reactor child / free spin), or null. */
    private SlotGameDto childSpinNode(SlotGameDto node) {
        if (node.getPayoutData() == null) return null;
        for (BaseDto dto : node.getPayoutData()) {
            if (dto instanceof SlotGameDto child) {
                return child;
            }
        }
        return null;
    }

    private void collect(SlotGameDto node, List<SlotGameDto> out) {
        if (node == null) return;
        out.add(node);
        if (node.getPayoutData() != null) {
            for (BaseDto dto : node.getPayoutData()) {
                if (dto instanceof SlotGameDto child) {
                    collect(child, out);
                }
            }
        }
    }

    // ── Emit + self-verify ───────────────────────────────────────────────────────────────────

    private void emit(String label, Best best, SlotContext base) throws Exception {
        if (best.seed <= 0) {
            System.out.println("SEQEXAMPLE " + label + " :: NONE FOUND");
            return;
        }
        String seq = join(best.recorded);

        // Replay through a plain RNG to prove faithful, randomness-free reproduction.
        RNG replay = new RNG(RandomSource.MT.create(999L), new PredefinedSequenceRNG());
        replay.enablePredefinedSequence(new ArrayList<>(best.recorded));
        SlotGameDto reSpin = GatezOfOlympusSlotGame.createWithRNG(replay, base).createMainSlotSpin(1.0);
        double replayWin = reSpin.getCumulativeWinAmount() != null ? reSpin.getCumulativeWinAmount() : 0.0;
        boolean completed = !replay.hasMoreSequenceValues() && replay.getRandomCallsMade() == 0;

        assertEquals(best.features.totalWin, replayWin, 1e-9, label + " replay win mismatch");
        assertTrue(completed, label + " did not replay cleanly (randomRNGUsed="
                + replay.getRandomCallsMade() + ")");

        Features f = best.features;
        System.out.printf(
                "SEQEXAMPLE %s :: seed=%d len=%d win=%.2f baseCascades=%d maxSphereFinal=%d "
                        + "spheresBeforeFinal=%d fsAwarded=%d retrigger=%b%n",
                label, best.seed, best.recorded.size(), f.totalWin, f.baseCascades,
                f.maxSphereFinalCascade, f.spheresBeforeFinal, f.freeSpinsAwarded, f.retriggered);
        System.out.println("SEQDATA " + label + " :: " + seq);
    }

    private String join(List<Object> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            Object v = values.get(i);
            // Everything the game logic draws is an Integer; render ints without a decimal.
            if (v instanceof Double d && d == Math.floor(d)) {
                sb.append((long) (double) d);
            } else {
                sb.append(v);
            }
        }
        return sb.toString();
    }

    private static final class Best {
        long seed = -1;
        double score = Double.NEGATIVE_INFINITY;
        List<Object> recorded = List.of();
        Features features = new Features();

        void offer(long seed, List<Object> recorded, Features f, double score) {
            if (score > this.score) {
                this.score = score;
                this.seed = seed;
                this.recorded = new ArrayList<>(recorded);
                this.features = f;
                this.features.seqLen = recorded.size();
            }
        }
    }

    private static final class Features {
        double totalWin;
        int baseCascades;
        int maxSphereFinalCascade;
        int spheresBeforeFinal;
        boolean freeSpinsTriggered;
        boolean retriggered;
        int freeSpinsAwarded;
        int seqLen;
    }
}
