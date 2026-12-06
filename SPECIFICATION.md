# Gatez of Olympus — Game Specification

> Inspired by [Gates of Olympus](https://slotcatalog.com/en/slots/Gates-of-Olympus). This is our own version with our own paytable, reel strips, and math configuration.

## Overview

**Gatez of Olympus** is a 6×5 scatter-pays slot game with a Reactor mechanic, multiplier symbols, and a Free Spins bonus round.

---

## Bet Sizes

0.20, 0.40, 0.60, 0.80, 1.00, 2.00, 3.00, 4.00, 5.00, 6.00, 7.00, 8.00, 9.00, 10.00, 12.00, 14.00, 16.00, 18.00, 20.00, 30.00, 40.00, 50.00, 60.00, 70.00, 80.00, 90.00, 100.00, 120.00, 140.00, 160.00, 180.00, 200.00

---

## Screen Layout

- **Reels:** 6
- **Rows:** 5
- **Total positions:** 30

---

## Pay Mechanics

Symbols pay **anywhere on the screen**. The total count of the same symbol visible at the end of a spin (after all reactions) determines the win.

---

## Symbol Pay Table

All pays are multiples of stake. Column headers for pay symbols show the symbol count range; for Scatter they show the exact count.

### Junior Symbols

| ID | Symbol                          | 8–9   | 10–11 | 12–15 | 16–30  |
|----|---------------------------------|-------|-------|-------|--------|
|  1 | Blue Gem *(Junior 1 — lowest)*  | 0.20× | 0.40× | 0.80× |  1.60× |
|  2 | Green Gem *(Junior 2)*          | 0.30× | 0.60× | 1.20× |  3.00× |
|  3 | Yellow Gem *(Junior 3)*         | 0.50× | 1.00× | 2.50× |  5.00× |
|  4 | Purple Gem *(Junior 4)*         | 0.80× | 1.20× | 3.00× |  6.00× |
|  5 | Red Gem *(Junior 5)*            | 1.00× | 1.50× | 4.00× |  8.00× |

### Senior Symbols

| ID | Symbol                          | 8–9    | 10–11  | 12–15  | 16–30  |
|----|---------------------------------|--------|--------|--------|--------|
|  6 | Goblet *(Senior 1)*             |  1.50× |  2.00× |  5.00× | 12.00× |
|  7 | Ring *(Senior 2)*               |  2.00× |  4.00× | 10.00× | 15.00× |
|  8 | Hourglass *(Senior 3)*          |  2.50× |  5.00× | 15.00× | 20.00× |
|  9 | Crown *(Senior 4 — highest)*    | 10.00× | 15.00× | 30.00× | 50.00× |

### Scatter (Zeus)

Scatter pays on **any position** on all reels.

| ID | Symbol         |   4   |   5   |   6+   |
|----|----------------|-------|-------|--------|
| 10 | Zeus (Scatter) | 2.50× | 5.00× | 50.00× |

**How scatters land.** Scatters are **not part of the reel strips**. They are injected by a descriptor-based spawn step using a weighted count table (separate tables for Base Game and Free Spins), and placed on randomly chosen free cells. Like multiplier symbols, scatters **persist** through the whole Reactor sequence — they are never part of a winning combination and are never removed by a reaction — so they accumulate on screen until the sequence ends, where they are counted for the trigger.

**Per-reel placement rule.** On the **main spin** (the first screen of a Base Game spin or of a Free Spin), at most **one scatter per reel** may land. On a **Reactor reaction (cascade)** that limit is lifted: a reel may receive an additional scatter even if it already holds one from the main spin or an earlier reaction, so scatters can **stack on the same reel across reactions**. Within any single step, at most one *new* scatter is added per reel. The trigger counts the **total** scatters on the final settled screen, regardless of how they are distributed across reels.

### Multiplier Symbols

Multiplier symbols do not form winning combinations; they only contribute their multiplier value. They appear on **all reels** and can land randomly during spins and reactions in both Base Game and Free Spins. When a multiplier symbol lands, it is assigned a random value from its tier.

| ID | Symbol        | Possible Values           |
|----|---------------|---------------------------|
| 11 | Green Sphere  | 2×, 3×, 4×, 5×, 6×        |
| 12 | Blue Sphere   | 7×, 8×, 9×, 10×          |
| 13 | Purple Sphere | 15×, 20×, 25×, 30×        |
| 14 | Red Sphere    | 50×, 75×, 100×, 250×      |

**Base Game behaviour:** Multiplier values are aggregated **additively** — all multiplier symbols visible at the end of the Reactor sequence have their values summed into a single combined multiplier, which is then applied to the total win of that sequence (e.g. a 5× and a 10× on screen = 15× total).

**Base-game multipliers are confined to the base game.** The combined multiplier applies **only to the win of the spin sequence it appears on**, and only within the Base Game. It does **not** carry across spins, and — critically — it is **never transferred into Free Spins**. A 100× that lands in the base game just before Free Spins trigger multiplies that base-game win only; when the bonus starts, the Free Spins multiplier begins fresh from 0× (see below). This matches the reference *Gates of Olympus* behaviour.

---

## Reactor Feature

The Reactor is a chain-reaction mechanic: after each winning spin, the winning symbols are removed and the emptied cells are re-drawn, producing a fresh screen that may win again. Each new win triggers another removal and re-draw. The cycle continues until no new winning combination forms. All wins accumulated across the full chain are summed and paid out together at the end.

- The re-draw uses **REROLL** mode: each emptied cell is refilled from a freshly drawn reel-set stop, independently of the previous screen (it is not a continuation of the same strip sequence). Surviving (non-winning) symbols are kept and the refill fills the vacated cells.
- **Scatter and multiplier symbols never explode.** They are not part of any winning combination, so they survive every reaction and persist to the end of the sequence, where multipliers contribute their combined value and scatters are counted for the Free Spins trigger.
- There is **no limit** on the number of consecutive reactions.
- The Reactor is active in both the **Base Game** and **Free Spins**.

---

## Free Spins Feature

### Trigger

Awarded when **4 or more Scatter (Zeus) symbols** land anywhere on the screen during the Base Game.

### Round Details

- Starts with **15 free spins**.
- **Special reels** are in play during Free Spins.

### Persistent Multiplier

- Free Spins start with a **fresh multiplier of 0×**, independent of the base game. Any multiplier accumulated in the Base Game is **not** carried in — the base-game total and the Free Spins total are separate counters.
- In Free Spins, the multiplier **accumulates additively** across the entire round rather than resetting each spin.
- Whenever a multiplier symbol lands **and the spin results in a win**, its value is **added to the running total multiplier** (e.g. starting at 0×, landing a 5× then a 20× gives 25×).
- At the **end of the round** the **final** accumulated multiplier is applied **once to the whole round's raw accumulated win** — i.e. `roundPayout = rawAccumulatedRoundWin × finalMultiplier`. The final value multiplies *all* of the round's raw wins, including wins from earlier spins that landed while the running multiplier was still lower. (This is a round-level boost, and a deliberate divergence from the reference *Gates of Olympus*, which boosts each winning tumble by the multiplier in force at that tumble.)
- The accumulated multiplier is **preserved across retriggers** — a retrigger adds spins but never resets the running total, and all spins (initial + retriggered) share the single end-of-round boost.

### Retrigger

- If **3 or more Scatter symbols** land during Free Spins, **5 additional free spins** are awarded.
- There is no stated cap on retriggering.

---

## RTP / Volatility

*To be defined.*

---

## Par Sheet / Statistics

A Monte-Carlo simulation produces a par sheet of aggregate statistics (RTP, hold, volatility, hit/win rates, payout and stake-multiplier distributions, per-bonus statistics, and cascade-depth distribution). Each statistic carries an **odds type**:

- **Jurisdictional** — counted at most once per spin (an event that occurs 1+ times on a spin is a single hit); reported as a flat probability per spin.
- **Linked** — every occurrence counts; reported as a conditional frequency tied to game events.

The following hit-rate tables are reported:

- **Tile Combination Hit Rates** — how often each paying combination (symbol × contact-size interval key: 8, 10, 12, 16) occurs, counted on every screen across base spins, cascades and free spins.
- **Multipliers Hit Rates** — how often a sphere of each value spawns, counted on **every** spawn (base, cascade, free spin) **whether or not it multiplies a win**. A held sphere is counted once, on the reaction it first landed. This is pure spawn frequency.
- **Winning Combination × Multiplier Hit Rates** — how often each winning combination shares a **Reactor sequence** with a single sphere of each value — i.e. a sphere that actually multiplies that win (spheres apply to the whole sequence at the final reaction, so a combination on an early reaction is multiplied by a sphere landing on a later one). Counted **once per sequence**; the Base Game spin and each Free Spin are separate sequences, and a sphere with no win in its sequence is not counted. The multiplier axis is the distinct **single-sphere** values (never summed/combined multipliers).
- **Locked Multipliers per Spin** — distribution of how many sphere multipliers were locked on a spin: a **count of spheres**, not their values (a spin with a 3× and a 50× counts as 2).
- **Zeus (Scatter) Hit Rates per Spin**, **Bonus Statistics** (per-bonus hit rate, RTP contribution, payout distribution), and **Cascade Level Distribution**.

---

## Notes & Open Questions

- Minimum winning count for all pay symbols is **8**. Counts of 1–7 of a non-scatter symbol yield no win.
- Multiplier symbols themselves do not form winning combinations; they only contribute their multiplier value.
- Multiplier symbols are **not removed** during Reactor steps — they remain on screen until the full sequence ends, then contribute their combined value to the win.
- Scatters are **not removed** during Reactor steps either; they persist and accumulate, and may stack more than one per reel when added across reactions (at most one per reel on the main spin).
- **Multiplier separation (implementation).** The base game's combined multiplier is resolved by `P07_PropertiesAdjustmentsProcessor` over the base spin's **own** reaction chain, which runs *before* `P10_FreeSpinsProcessor` attaches the free-spins session — so the base boost can never see or include free-spin spheres, and vice versa. Each free spin runs its own `P07` at recursion level 1000. The Free Spins running total is seeded at **0** (`SlotGameStickyData.accumulatedMultiplier`, a brand-new sticky per session) and carried spin-to-spin via `runningMultiplier`; it is never seeded from the base-game sticky, so the base-game multiplier does not transfer.
- **Win-gated accumulation (implementation).** In Free Spins the persistent multiplier only advances when a spin actually wins. `P10_FreeSpinsProcessor` carries `runningMultiplier` forward (`resolveAccumulatedMultiplier`) **only when the free spin's raw sequence win > 0**; a spin that spawns a sphere but pays nothing discards it (its nodes' displayed `accumulatedMultiplier` are reset to the pre-spin running value). This matches the "and the spin results in a win" rule above.
- **Accumulated-win display (implementation).** `SlotGameDto.applyBandedAccumulatedWin()` (run after the session is assembled) recomputes each node's `accumulatedWinAmount` as a running total of raw per-node `winAmount` in session order, kept as two independent tallies by phase: the Base Game (levels `< 1000`) and the Free Spins round (levels `>= 1000`, continuous across free spins). The sphere-boosted paid totals remain in `cumulativeWinAmount`.
- **Free-spins round payout (implementation).** `P10_FreeSpinsProcessor` computes the round payout as `rawRoundWin × finalMultiplier`, where `rawRoundWin` is the sum of every free spin's raw sequence win and `finalMultiplier` is the running total at the end of the session. This single round total is folded into the base root's `cumulativeWinAmount` (base boosted + round payout), which is what drives RTP. Each free spin's own `cumulativeWinAmount` keeps its per-spin boost for display, but those per-spin figures no longer sum to the round payout. The `totalWinAfterMultipliers` field (the "After mult" display) is stamped by `P10` on the last free spin's deepest node equal to this round payout, so display and payout cannot diverge; `SlotGameDto.applyTotalWinAfterMultipliers()` only fills the **base-game** value and never overwrites the free-spins one.
- **Par-sheet main/retrigger split (implementation).** Because the round pays one indivisible total, the per-bonus RTP slices (Free Spins main vs Retriggers) use a synthetic split that `P10` carries on the TRIGGER `SlotFreeSpinsAwardDto` (`parSheetMainWin` / `parSheetRetriggerWin`): the round total apportioned by each phase's share of the raw accumulated win (spins `1..initialSpins` vs `> initialSpins`), × the final multiplier. These fields exist only for `P99_ParSheetTrackingProcessor`; they are absent from the live payout path and always sum to the round payout.
