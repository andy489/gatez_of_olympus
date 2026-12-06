# Gatez of Olympus — Solution & Architecture Reference

Architectural companion to [`SPECIFICATION.md`](./SPECIFICATION.md) (the game design) and
[`CLAUDE.md`](./CLAUDE.md) (contributor guidance). This document describes *how* the engine is built;
the spec describes *what* it must do.

---

## Table of Contents

- [Endpoints](#endpoints)
  - [GET /slot/spin](#get-slotspin)
  - [GET /slot/par-sheet](#get-slotpar-sheet)
  - [GET /slot/spin/sequence](#get-slotspinsequence)
  - [GET /slot/settings · /sim-config · /ui-config](#get-slotsettings--sim-config--ui-config)
- [Game Mechanics](#game-mechanics)
  - [Screen](#screen)
  - [Symbols](#symbols)
  - [Pay Table](#pay-table)
  - [Scatter Pays](#scatter-pays)
  - [Reactor (Cascade)](#reactor-cascade)
  - [Reactor Modes](#reactor-modes)
  - [Multiplier Spheres](#multiplier-spheres)
  - [Free Spins & Retriggers](#free-spins--retriggers)
- [Spin Response Structure](#spin-response-structure)
- [Configuration](#configuration)
- [Project Structure](#project-structure)

---

## Endpoints

### GET /slot/spin

Performs a single spin. Returns a linearized list of `SlotGameDto` nodes — one per cascade level
(recursion level 0 = initial spin, level 1 = first cascade, …; free spins run at levels 1000+).

| Parameter | Type   | Required | Description                                                      |
|-----------|--------|----------|------------------------------------------------------------------|
| `stake`   | Double | Yes      | Bet amount. Must be one of the allowed bet sizes (0.20 … 200.00).|

```bash
curl "http://localhost:8080/slot/spin?stake=1.00"
```

**Response:** `List<SlotGameDto>` — one entry per cascade level. Each node contains:
- `grid` — the 6×5 symbol grid at this cascade level
- `payoutData` — payout events (`contacts` → winning symbol groups, `explode_fall` → animation data,
  `multiplier_spawn` / `scatter_spawn` → special-symbol placement, `free_spins_award` → FS awards)
- `winAmount` — raw win at this cascade level
- `accumulatedWinAmount` — running raw total within this phase
- `cumulativeWinAmount` — boosted total; on the base root this is the grand total that drives RTP
- `totalWinAfterMultipliers` — stamped on the last cascade of the base game and of the free-spins round
- `spinNum`, `totalSpins`, `reelStopPositions`, `recursionLevel`

---

### GET /slot/par-sheet

Runs a large Monte-Carlo simulation and returns the full regulator par-sheet dataset: RTP/hold,
stake-multiplier and payout distributions, per-symbol and per-multiplier hit rates, bonus hit rates
(Free Spins / Retriggers / Multipliers), and the cascade-level distribution.

| Parameter | Type    | Required | Default   | Description                                                                 |
|-----------|---------|----------|-----------|-----------------------------------------------------------------------------|
| `spins`   | Integer | No       | `1000000` | Spins to simulate. Floor and cap are config-driven (`GET /slot/sim-config`).|
| `stake`   | Double  | No       | `1.00`    | Bet amount per spin. Must be an allowed bet size.                           |

```bash
curl "http://localhost:8080/slot/par-sheet?spins=1000000&stake=1.00"
```

**Response:** `ParSheetDto` — `rtp`, `hold`, `stdDev`, volatility tier, `bonusStats` (per-bonus
`hits` / `hitRate` / `oneInX` / `rtpContribution`), payout-vs-stake buckets, stake-multiplier
distribution, scatter-count distribution, and tile/multiplier hit-rate tables. The spins floor/cap
live solely in `simulator-config.json` (no hardcoded ceiling); an out-of-range request returns a
`400` naming the configured bound.

---

### GET /slot/spin/sequence

Executes a spin with a **predefined RNG sequence** for deterministic QA replay. Values are separated
by commas or underscores. When the sequence is exhausted it falls back to random
(`randomRNGUsed > 0` in the response marks that the tail was random).

```bash
curl "http://localhost:8080/slot/spin/sequence?stake=1.00&sequence=3_7_2_5_1_4"
```

---

### GET /slot/settings · /sim-config · /ui-config

- **`/slot/settings`** → `SettingsDto`: game name, grid dimensions, tile IDs/names, pay table, reel
  sets, min-match threshold, reactor mode, and the allowed bet sizes.
- **`/slot/sim-config`** → `SimulatorConfig`: run-harness limits (spins floor/cap, default spins/stake),
  thread count, payout-bucket edges, stake-multiplier stops, volatility tiers.
- **`/slot/ui-config`** → default theme, default language, and the available languages for the frontend.

---

## Game Mechanics

### Screen

A **6 reels × 5 rows** grid — 30 symbol positions.

### Symbols

| ID | Name | Category |
|----|------|----------|
| 1  | BlueGem | Junior |
| 2  | GreenGem | Junior |
| 3  | YellowGem | Junior |
| 4  | PurpleGem | Junior |
| 5  | RedGem | Junior |
| 6  | Goblet | Senior |
| 7  | Ring | Senior |
| 8  | Hourglass | Senior |
| 9  | Crown | Senior |
| 10 | Zeus | Scatter |
| 11 | GreenSphere | Multiplier |
| 12 | BlueSphere | Multiplier |
| 13 | PurpleSphere | Multiplier |
| 14 | RedSphere | Multiplier |

### Pay Table

Payout multipliers are applied to the total stake. Lookup is `INTERVAL_BASED` — the largest threshold
≤ symbol count wins.

**Junior symbols** (IDs 1–5):

| Count | 1 (BlueGem) | 2 (GreenGem) | 3 (YellowGem) | 4 (PurpleGem) | 5 (RedGem) |
|-------|-------------|--------------|----------------|----------------|------------|
| 8–9   | 0.20×       | 0.40×        | 0.50×          | 0.80×          | 1.00×      |
| 10–11 | 0.40×       | 0.80×        | 1.00×          | 1.20×          | 1.50×      |
| 12–15 | 0.80×       | 1.60×        | 2.50×          | 3.00×          | 4.00×      |
| 16–30 | 2.00×       | 4.00×        | 5.00×          | 6.00×          | 10.00×     |

**Senior symbols** (IDs 6–9):

| Count | 6 (Goblet) | 7 (Ring) | 8 (Hourglass) | 9 (Crown) |
|-------|------------|----------|----------------|-----------|
| 8–9   | 1.50×      | 2.00×    | 2.50×          | 10.00×    |
| 10–11 | 2.00×      | 4.00×    | 5.00×          | 20.00×    |
| 12–15 | 5.00×      | 10.00×   | 15.00×         | 30.00×    |
| 16–30 | 12.00×     | 15.00×   | 20.00×         | 50.00×    |

Scatter (10) and Multiplier (11–14) symbols are absent from the pay table — they never trigger a
scatter-pays win directly.

### Scatter Pays

Wins count **all occurrences** of a symbol anywhere on the 6×5 screen. If a symbol's total count meets
or exceeds `minMatch` (currently **8**), a win is awarded by pay-table lookup. Multiple symbols can win
in the same spin; all wins are summed.

### Reactor (Cascade)

After every winning spin, winning symbols are removed and new symbols fill in; the grid is re-evaluated.
This repeats until no new win occurs — the whole chain is a **Reactor sequence**, each level returned as
a separate `SlotGameDto` node.

### Reactor Modes

| Mode | How new symbols are sourced |
|------|-----------------------------|
| `CASCADE` | Reel strips advance — the stop position for each exploded reel decrements by 1; survivors stay. |
| `REGENERATE` | New symbols are drawn per cell using weighted probabilities. |
| `REROLL` | Each cascade picks a fresh reel set index with new random stop positions, then overlays survivors. |

### Multiplier Spheres

Multiplier symbols (Zeus spheres, IDs 11–14) are injected by `P03_MultiplierSpawnProcessor` from
weighted per-level tables. Their values combine via `multiplierAggregation` (**ADDITIVE** active) into a
single accumulated multiplier that boosts the spin's raw win (`P07`). In free spins the accumulated
multiplier is **persistent** — carried across spins via `SlotGameStickyData.accumulatedMultiplier`.

### Free Spins & Retriggers

Scatters (Zeus, ID 10) are injected by `P08_ScatterSpawnProcessor` from weighted count tables (separate
base vs free tables, keyed by cascade level). They are absent from reel strips and the pay table, so the
Reactor never explodes them — they persist to be counted. `P10_FreeSpinsProcessor` counts scatters on
the final base screen: `>= minScatterCount` (4) triggers `initialSpins` (15). The whole session runs in
one pass at recursion levels 1000+. A retrigger (`>= retriggerScatterCount` (3) during FS) adds
`retriggerSpins` (5) — never resets, never ends the session early. The round pays
`rawAccumulatedRoundWin × finalAccumulatedMultiplier`.

---

## Spin Response Structure

A spin with two cascade levels (abridged):

```json
[
  {
    "recursionLevel": 0,
    "grid": [[2,1,3,2,1],[1,3,2,1,3], "..."],
    "reelStopPositions": [4, 11, 7, 2, 15, 9],
    "spinNum": 1,
    "totalSpins": 3,
    "winAmount": 2.50,
    "accumulatedWinAmount": 2.50,
    "cumulativeWinAmount": 7.80,
    "payoutData": [
      {
        "type": "contacts",
        "matchType": "SCATTERS",
        "globalMultiplier": 2.0,
        "winAmount": 2.50,
        "contacts": [
          {
            "type": "contact",
            "payoutSymbolId": 3,
            "contactSize": 10,
            "singularPayout": 1.00,
            "multipliedPayout": 2.00,
            "contact1DimPos": [0, 6, 12, 18, 24, 1, 7, 13, 19, 25]
          }
        ]
      },
      { "type": "explode_fall", "explodeReels": [0,1,2,3,4,5] }
    ]
  },
  {
    "recursionLevel": 1,
    "spinNum": 2,
    "totalSpins": 3,
    "winAmount": 3.00,
    "accumulatedWinAmount": 5.50,
    "cumulativeWinAmount": 7.80,
    "totalWinAfterMultipliers": 7.80
  }
]
```

**Key fields:**
- `contact1DimPos` — winning positions as a flat index: `reelIndex * rowCount + rowIndex`
- `singularPayout` / `multipliedPayout` — base payout vs. payout after sphere multipliers
- `globalMultiplier` — the aggregated sphere multiplier in force at this level
- `cumulativeWinAmount` on the base root = boosted grand total for the whole spin (drives RTP)
- `totalWinAfterMultipliers` — raw accumulated win × accumulated multiplier, stamped on the last cascade
  of the base game and of the free-spins round

`SlotGameDto.linearize()` flattens the (possibly nested) tree into this linear list; the full
non-linearized tree of the most recent spin is also written to `last_spin/original_spin.json`.

---

## Configuration

Game math lives in `src/main/resources/config/gatez-of-olympus-math-config.json`; run-harness knobs in
`src/main/resources/config/simulator-config.json`. No code changes are needed to adjust reel strips, the
pay table, cascade mode, stake limits, scatter/multiplier spawn tables, or free-spins parameters.

| Field | Description |
|-------|-------------|
| `gridDim` | `[reels, rows]` — `[6, 5]` |
| `avalancheMode` | `CASCADE`, `REGENERATE`, or `REROLL` |
| `strategy` | `SCATTERS_PAYS` |
| `minMatch` | Minimum symbol count to trigger a win (`8`) |
| `multiplierAggregation` | How sphere multipliers combine — `ADDITIVE` active |
| `payTableType` | `INTERVAL_BASED` |
| `payTable` | Symbol ID → count threshold → multiplier |
| `reelSets` / `reelSetIndexes` / `reelSetChances` | Reel strip definitions and per-level selection weights |
| `multiplierSpawn` | Weighted sphere spawn tables per level |
| `scatterSpawn` | `scatterSymbolId`, `scatterMinMatch`, and per-level `spawnCountChancesBase` / `spawnCountChancesFree` |
| `freeSpins` | `minScatterCount`, `maxScatterCount`, `initialSpins`, `retriggerScatterCount`, `retriggerSpins` |
| `bonuses` | Bonus registry (enables/disables Free Spins, Retriggers, Multipliers) |
| `afterDecimalPrecision` | Decimal places for payout rounding (`2`) |

Run-harness (`simulator-config.json`): `minSpins` / `maxSpins` (the sole spins cap — no hardcoded
ceiling), `defaultParSheetSpins`, `defaultStake`, `threadCount` (`-1` = all cores), `payoutBucketEdges`,
`stakeMultiplierStops`, `volatilityTiers`.

---

## Project Structure

Folder-by-folder, package-by-package map of the repository. The backend is a config-driven
`SlotSpinProcessor` chain (`P01..P99`); the frontend is a Vite + React/TypeScript dev console that
drives the REST API.

```
gatez_of_olympus/
├── build.gradle                    # Gradle build: Spring Boot, Lombok, SpringDoc, test deps
├── settings.gradle                 # Gradle project name
├── gradlew, gradlew.bat            # Gradle wrapper launchers
├── gradle/                         # Gradle wrapper jar + properties
├── README.md                       # Quick start: run, REST API, key-document index
├── SPECIFICATION.md                # Game design spec — rules, mechanics, bonuses, pay table (source of truth)
├── SOLUTION.md                     # This file — architecture & repository structure reference
├── CLAUDE.md                       # Contributor/agent guidance (not tracked by git)
│
├── lab/                            # Design artifacts (not runtime inputs)
│   ├── gatez-of-olympus-reel-sets-architecture-and-design.json   # Reel-strip design rationale
│   └── gatez-of-olympus-par-sheet-50m-spins-stake-1.pdf          # Reference par sheet (50M spins, stake 1.0)
│
├── last_spin/                      # Captured spin JSON used as a reference/replay fixture
│
├── src/
│   ├── main/
│   │   ├── resources/
│   │   │   ├── application.yaml                          # Spring config: server, UI defaults (app.ui.*)
│   │   │   └── config/
│   │   │       ├── gatez-of-olympus-math-config.json     # Math certificate: pay table, 21 reel sets,
│   │   │       │                                         #   multiplier/scatter spawn tables, free-spins,
│   │   │       │                                         #   bonus registry. Drives RTP.
│   │   │       └── simulator-config.json                 # Run-harness knobs: spins cap/floor, thread
│   │   │                                                 #   count, payout buckets, volatility tiers
│   │   │
│   │   └── java/com/radar/gatez/
│   │       ├── GatezOfOlympusServer.java                 # Spring Boot entry point
│   │       │
│   │       ├── config/                                   # Spring wiring & cross-cutting config
│   │       │   ├── AppUiProperties.java                  # Binds app.ui.* (default theme/lang, languages)
│   │       │   ├── GlobalExceptionHandler.java           # @RestControllerAdvice → uniform 400/404/500 bodies
│   │       │   ├── JacksonConfig.java                    # ObjectMapper customization
│   │       │   ├── RNGConfig.java                        # RNG bean wiring (request-scoped)
│   │       │   ├── SimulatorConfigFactory.java           # Loads & validates simulator-config.json → bean
│   │       │   ├── SlotContextFactory.java               # Loads math-config.json → SlotContext bean
│   │       │   └── SwaggerConfig.java                    # OpenAPI/Swagger metadata
│   │       │
│   │       ├── controller/
│   │       │   └── SlotController.java                   # REST endpoints: /spin, /par-sheet, /spin/sequence,
│   │       │                                             #   /settings, /sim-config, /ui-config
│   │       │
│   │       ├── dto/                                      # Transport DTOs for controller-level requests
│   │       │   ├── PredefinedSequenceRequest.java        # Deterministic-replay request
│   │       │   └── PredefinedSequenceResponse.java       # Deterministic-replay response (+ error)
│   │       │
│   │       ├── rng/                                      # Randomness abstraction
│   │       │   ├── RNG.java                              # RNG interface (weighted draw, etc.)
│   │       │   └── PredefinedSequenceRNG.java            # Scripted RNG for deterministic QA replay
│   │       │
│   │       ├── validation/                               # Bean Validation constraints
│   │       │   ├── AllowedBetSize.java                   # @AllowedBetSize annotation (stake must be on ladder)
│   │       │   └── AllowedBetSizeValidator.java          # Validator + the 32-value allowed-stake ladder
│   │       │
│   │       └── service/
│   │           ├── SlotService.java                     # Orchestrates spin / par-sheet / sequence; RTP wiring
│   │           ├── ParameterParsingService.java         # Parses the predefined RNG sequence string
│   │           ├── SpinResultLogger.java                # Diagnostic spin logging
│   │           │
│   │           ├── simulation/                          # Run-harness config & param validation
│   │           │   ├── SimulatorConfig.java             # simulator-config.json model + /sim-config DTO
│   │           │   └── SimulationParamValidator.java    # Config-driven spins floor/cap check
│   │           │
│   │           ├── statistics/                          # Par-sheet statistics & bucketing
│   │           │   ├── Bucketer.java                    # Bucketing contract
│   │           │   ├── PayoutBucketer.java              # Payout-vs-stake histogram
│   │           │   ├── StakeMultiplierBucketer.java     # Stake-multiplier distribution histogram
│   │           │   ├── RunningStat.java                 # Streaming mean/variance (Welford)
│   │           │   ├── VolatilityClassifier.java        # std-dev → volatility tier label
│   │           │   ├── ParSheetStats.java               # Aggregated par-sheet accumulator
│   │           │   ├── ParSheetEventSink.java           # Event collector during simulation
│   │           │   └── ParSheetEventIds.java            # Stable event-id constants
│   │           │
│   │           └── gamelogic/                           # The game engine proper
│   │               ├── slot/
│   │               │   └── GatezOfOlympusSlotGame.java  # Assembles the ordered processor chain per request
│   │               │
│   │               ├── core/                            # Engine primitives shared across processors
│   │               │   ├── SlotSpinProcessor.java       # Processor interface (one P0x step)
│   │               │   ├── data/                        # Config-derived immutable game data
│   │               │   │   ├── SlotContext.java         # Deserialized math config; per-request deep copy
│   │               │   │   ├── ReelSet.java             # One reel-strip set
│   │               │   │   ├── BonusConfig.java         # Bonus registry entry
│   │               │   │   ├── FreeSpinsConfig.java     # Free-spins parameters (+ nested scatter spawn)
│   │               │   │   ├── MultiplierSpawnConfig.java  # Multiplier spawn weight tables
│   │               │   │   ├── ParSheetEventsConfig.java   # Par-sheet event toggles
│   │               │   │   ├── GridPosition.java        # (reel,row) grid coordinate record
│   │               │   │   └── SlotGameStickyData.java  # Cross-spin sticky state (accumulatedMultiplier)
│   │               │   ├── strategy/
│   │               │   │   └── ScattersPayStrategyCalculator.java  # Scatter-pays win calculator
│   │               │   └── util/
│   │               │       ├── HelperGameLogicMethods.java  # Shared engine helpers
│   │               │       └── UtilConstants.java           # Recursion-band constants (FREE_SPINS_RECURSION_BASE, …)
│   │               │
│   │               ├── enumerated/                      # Engine enums
│   │               │   ├── MatchType.java
│   │               │   ├── MultiplierAggregation.java
│   │               │   ├── PayTableType.java
│   │               │   ├── ReactorMode.java
│   │               │   └── Strategy.java
│   │               │
│   │               ├── processors/                      # The ordered P01..P99 chain (runs per recursion level)
│   │               │   ├── P01_StickyApplierProcessor.java        # Apply sticky/carried state
│   │               │   ├── P02_PopulateScreenProcessor.java       # Draw the 6×5 screen from reel strips
│   │               │   ├── P03_MultiplierSpawnProcessor.java      # Inject multiplier symbols (weighted)
│   │               │   ├── P04_ScatterPayoutStrategyProcessor.java# Select scatter-pays strategy
│   │               │   ├── P05_AvalancheReactorProcessor.java     # Reactor: explode wins, cascade, recurse
│   │               │   ├── P06_SlotSumPayoutsProcessor.java       # Sum per-symbol payouts
│   │               │   ├── P07_PropertiesAdjustmentsProcessor.java# Apply combined multiplier boost per spin
│   │               │   ├── P08_ScatterSpawnProcessor.java         # Inject Zeus scatter symbols (weighted)
│   │               │   ├── P09_ScatterPayoutProcessor.java        # Scatter-specific payout
│   │               │   ├── P10_FreeSpinsProcessor.java            # Trigger/run the free-spins session + retriggers
│   │               │   └── P99_ParSheetTrackingProcessor.java     # Emit par-sheet events / RTP attribution
│   │               │
│   │               └── dto/                             # Game-logic DTOs (the /spin response tree)
│   │                   ├── SlotGameDto.java             # Spin node; linearize() flattens the cascade tree
│   │                   ├── SettingsDto.java             # /settings payload (pay table, allowed bet sizes)
│   │                   ├── ParSheetDto.java             # /par-sheet payload (full statistical dataset)
│   │                   └── payout/                      # Per-step payout sub-DTOs
│   │                       ├── BaseDto.java             # Common payout-DTO base
│   │                       ├── SlotContactDto.java / SlotContactsDto.java  # Winning symbol contacts
│   │                       ├── SlotExplodeFallDto.java  # Reactor explode/fall step
│   │                       ├── SlotMultiplierSpawnDto.java      # Multiplier-symbol placement
│   │                       ├── SlotScatterSpawnDto.java         # Scatter placement
│   │                       ├── SlotHeldMultiplierDto.java       # Held/accumulated multiplier
│   │                       ├── SlotSphereMultiplierBonusDto.java# Per-spin sphere multiplier bonus
│   │                       └── SlotFreeSpinsAwardDto.java       # Free-spins award (trigger/retrigger + par-sheet split)
│   │
│   └── test/java/com/radar/gatez/
│       ├── rng/
│       │   └── RNGWeightedIndexTest.java                # Weighted-draw correctness
│       ├── service/
│       │   ├── gamelogic/
│       │   │   ├── FreeSpinsConfigTest.java / FreeSpinsConfigLoadTest.java  # FS config parsing
│       │   │   ├── FreeSpinsTriggerTest.java            # Scatter count → trigger
│       │   │   ├── FreeSpinsRetriggerTest.java          # Retrigger adds spins, never resets
│       │   │   ├── FreeSpinsLifecycleTest.java          # Whole-session payout model
│       │   │   ├── FreeSpinsEngineSmokeTest.java        # End-to-end FS smoke
│       │   │   ├── ParSheetFreeSpinsAttributionTest.java# FS RTP attribution
│       │   │   ├── ScatterSpawnProcessorTest.java / ScatterPayoutProcessorTest.java  # P08/P09
│       │   │   ├── FreeSpinsTestSupport.java / StubFreeSpinsContext.java  # Test fixtures
│       │   │   ├── RecordingRNG.java / ScriptedRNG.java / SequenceGenerator.java  # RNG test doubles
│       │   │   └── dto/
│       │   │       ├── BandedAccumulatedWinTest.java           # Per-phase accumulated win
│       │   │       ├── TotalWinAfterMultipliersTest.java       # totalWinAfterMultipliers field
│       │   │       └── payout/BaseDtoRoundTripTest.java        # Payout-DTO serialization
│       │   └── statistics/
│       │       └── ParSheetEventIdsTest.java            # Event-id stability
│       └── ...
│
└── frontend/                       # Vite + React + TypeScript dev console
    ├── package.json                # Scripts & deps
    ├── vite.config.ts              # Vite config; proxies /slot → http://localhost:8080
    ├── tsconfig*.json              # TypeScript configs
    ├── index.html                  # App HTML shell
    ├── public/                     # Static assets served as-is
    ├── README.md                   # Frontend-specific notes
    └── src/
        ├── main.tsx                # React entry
        ├── App.tsx                 # All tabs: Spin, Par Sheet (Stats), Sequence, Settings
        ├── App.css / index.css     # Styles (light/dark themes)
        ├── api.ts                  # Typed fetch wrappers + error-message extraction
        ├── types.ts                # TS mirrors of the backend DTOs
        ├── JsonView.tsx            # Collapsible raw-JSON viewer
        ├── i18n/                   # Localization (en / de / pl) + index
        └── assets/                 # Images (hero, logos)
```

### How a spin flows through the structure

1. `SlotController.spin()` validates the stake (`@AllowedBetSize`) and calls `SlotService`.
2. `SlotService` asks `GatezOfOlympusSlotGame` to assemble the `P01..P99` chain from the `SlotContext`
   (deserialized from `gatez-of-olympus-math-config.json`).
3. The chain runs, recursing per Reactor reaction; base game at recursion levels `0,1,2,…`, free spins
   at `1000,1001,…` (`UtilConstants.FREE_SPINS_RECURSION_BASE`).
4. `P10_FreeSpinsProcessor` orchestrates the whole free-spins session in one pass and folds the round
   total into the base root.
5. `SlotGameDto.linearize()` flattens the cascade tree into the linear list the frontend renders.

---

## Related Documents

| File | Purpose |
|---|---|
| [`SPECIFICATION.md`](./SPECIFICATION.md) | Game design — rules, mechanics, bonuses, pay table. |
| [`README.md`](./README.md) | Quick start, REST API examples, key-document index. |
| [`src/main/resources/config/gatez-of-olympus-math-config.json`](./src/main/resources/config/gatez-of-olympus-math-config.json) | Math certificate — single source of truth for all game math. |
| [`lab/gatez-of-olympus-par-sheet-50m-spins-stake=1,00-rtp=9614.pdf`](./lab/gatez-of-olympus-par-sheet-50m-spins-stake%3D1%2C00-rtp%3D9614.pdf) | Reference par sheet — 50M spins @ stake 1.00 (RTP ≈ 96.14%). |
