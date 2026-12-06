# Gatez of Olympus — Solution & Architecture Reference

How the engine is built and *why* — the architectural decisions behind the code. For *what* the game
must do see [`SPECIFICATION.md`](./SPECIFICATION.md); for the file-by-file map see
[Project Structure](#project-structure) at the end.

---

## Slot engine: a config-driven processor chain

The engine is a **Chain of Responsibility**. Each step of a spin is a small `SlotSpinProcessor`
(`P01`…`P99`), and `GatezOfOlympusSlotGame` assembles an ordered list of them per request, then runs
them in turn over a mutable `SlotGameDto`. The order encodes the game flow:

| Step | Responsibility |
|------|----------------|
| `P01_StickyApplier` | Overlay surviving / sticky tiles from the previous cascade |
| `P02_PopulateScreen` | Fill the 6×5 grid from a reel strip (or weighted RNG) |
| `P03_MultiplierSpawn` | Inject multiplier spheres from weighted per-level tables |
| `P08_ScatterSpawn` | Inject Zeus scatters from weighted per-level tables |
| `P04_ScatterPayoutStrategy` | Detect scatter-pays wins (always on) |
| `P05_AvalancheReactor` | Build explode/fall data and **recurse** the next cascade |
| `P09_ScatterPayout` | Scatter-specific payout |
| `P06_SlotSumPayouts` | Sum win amounts at each level |
| `P07_PropertiesAdjustments` | Apply the combined multiplier boost; stamp win fields on the tree |
| `P10_FreeSpins` | Trigger and run the whole free-spins session |
| `P99_ParSheetTracking` | Emit par-sheet events (no-op on normal `/spin`) |

**Why a chain:** each rule is isolated, independently testable, and toggled in or out by the `bonuses`
registry — e.g. `P03`/`P08`/`P09`/`P10` are only added when their bonus is enabled, so disabling a
feature removes its step rather than branching inside a monolith. The whole design is **config-driven**:
`SlotContextFactory` deserializes `gatez-of-olympus-math-config.json` into a `SlotContext` (the math
certificate), and nothing about pay table, reel sets, spawn tables, or free-spins parameters is
hardcoded. Each request works on a **deep copy** of the context so concurrent spins never share state.

This follows the two reference engines (`../reactor` for the chain + recursion, `../f`/CherryBreeze for
the `SlotGame` / `SlotSpinProcessor` pipeline and par-sheet simulation).

## Recursion level: one integer says where we are

A single `recursionLevel` int threaded through every processor tells the engine both **what phase**
it is in and **which config rows** to read:

- **Base game** runs at levels `0, 1, 2, …` — `0` is the initial spin, each cascade increments.
- **Free spins** run at levels `1000, 1001, 1002, …` — `1000` is a free-spin's main screen, `1001`+ its
  cascades (`UtilConstants.FREE_SPINS_RECURSION_BASE = 1000`).

Helpers make the intent explicit: `isSpinRoot(level)` (`0` or `1000`) distinguishes a fresh spin from a
cascade, and `isFreeSpinsLevel(level)` (`≥ 1000`) selects free-spins behaviour and config. The level-
keyed config tables (`reelSetChances`, `multiplierSpawn`, `scatterSpawn.spawnCountChances*`) are
`TreeMap`s read with `floorEntry(level)`, so a row is a **threshold**: level 3 uses the `2` row if no
`3` exists, and a `5`/`1005` row is the "cascade 5+" ceiling for everything deeper. This is how the same
code produces different odds on the main screen vs. each successive cascade without special-casing.

## Random numbers: Mersenne Twister, request-scoped, replayable

Randomness is behind an `RNG` abstraction backed by a **Mersenne Twister** (Apache commons-rng
`UniformRandomProvider`). commons-rng providers are **not thread-safe**, so both the provider bean and
the `RNG` are **prototype-scoped**: every top-level engine operation (a spin, a simulation partition, a
sequence replay) gets its own generator, never shared across concurrent HTTP requests. Seeding is
`SecureRandom`-backed (no `System.currentTimeMillis()` seed).

For deterministic QA, `PredefinedSequenceRNG` replays a fixed list of values and falls back to the
Mersenne Twister when exhausted; the response's `randomRNGUsed` count reports how much of the tail was
random, so a sequence long enough to leave `randomRNGUsed = 0` replays byte-for-byte.

## Simulator: parallel partitions, streaming statistics

The par-sheet simulation splits `spins` across a `ForkJoinPool` sized by `threadCount`
(`-1` = all cores). Spins are distributed as evenly as possible (the first `spins % nThreads`
partitions take one extra), each partition runs the same engine on its own `RNG`, and the partition
results are merged. Statistics are accumulated **online** (Welford mean/variance via `RunningStat`, plus
bucketers for payout-vs-stake and stake-multiplier histograms) so memory stays flat regardless of run
size. The run-harness config is deliberately separate from the math certificate: `simulator-config.json`
holds the spins floor/cap (the **sole** cap — no hardcoded ceiling), thread count, bucket edges and
volatility tiers, and never rides on the regulator-signed `SlotContext`.

## Core DTO & response structure

One recursive type, `SlotGameDto`, models a spin node: its `grid`, `reelStopPositions`,
`recursionLevel`, the four win fields below, and a `payoutData` list. The engine builds a **tree**
(each cascade nested under its parent; free spins nested under the base root), then `linearize()`
flattens it depth-first into the flat `List<SlotGameDto>` the frontend renders.

**The four win fields** (deliberately distinct):
- `winAmount` — raw win at this one node
- `accumulatedWinAmount` — running raw total **within the current phase** (base game, or the FS round)
- `cumulativeWinAmount` — the **boosted** total; on the base root this is the grand total that drives RTP
- `totalWinAfterMultipliers` — raw accumulated win × accumulated multiplier, stamped only on the node
  that ends each phase (last base cascade, last cascade of the last free spin)

**`payoutData` is polymorphic.** `BaseDto` uses Jackson `@JsonTypeInfo`/`@JsonSubTypes` with a `type`
discriminator, so one list carries heterogeneous events the UI dispatches on by `type`:

| `type` | Meaning |
|--------|---------|
| `contacts` / `contact` | A spin level's winning groups; each `contact` is one winning symbol group (`singularPayout` vs `multipliedPayout` = before/after sphere multipliers) |
| `explode_fall` | Reactor animation data (which cells explode and fall) |
| `multiplier_spawn` / `held_multipliers` / `sphere_multiplier_bonus` | Multiplier-sphere placement, held values, and the per-spin sphere bonus |
| `scatter_spawn` | Zeus scatter placement |
| `free_spins_award` | A free-spins trigger/retrigger award (carries the par-sheet-only main/retrigger split) |

The persistent free-spins multiplier is carried across free spins on `SlotGameStickyData`
(`accumulatedMultiplier`); the full non-linearized tree of the most recent spin is written to
`last_spin/original_spin.json` for inspection.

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
│   └── gatez-of-olympus-par-sheet-100m-spins-stake-1.pdf          # Reference par sheet (100M spins, stake 1.0)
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


---

## Related Documents

| File | Purpose |
|---|---|
| [`SPECIFICATION.md`](./SPECIFICATION.md) | Game design — rules, mechanics, bonuses, pay table. |
| [`README.md`](./README.md) | Quick start, REST API examples, key-document index. |
| [`src/main/resources/config/gatez-of-olympus-math-config.json`](./src/main/resources/config/gatez-of-olympus-math-config.json) | Math certificate — single source of truth for all game math. |
| [`lab/gatez-of-olympus-par-sheet-100m-spins-stake=1,00-rtp=9614.pdf`](./lab/gatez-of-olympus-par-sheet-100m-spins-stake%3D1%2C00-rtp%3D9614.pdf) | Reference par sheet — 100M spins @ stake 1.00 (RTP ≈ 96.14%). |
