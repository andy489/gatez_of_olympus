# Gatez of Olympus

A 6×5 scatter-pays slot game engine built with Spring Boot. Features a Reactor (chain-reaction/cascade) mechanic, multiplier symbols, and a Free Spins bonus round.

---

## Table of Contents

- [Requirements](#requirements)
- [Running the Server](#running-the-server)
- [Swagger UI](#swagger-ui)
- [Endpoints](#endpoints)
  - [GET /slot/settings](#get-slotsettings)
  - [GET /slot/spin](#get-slotspin)
  - [GET /slot/stats](#get-slotstats)
  - [GET /slot/spin/sequence](#get-slotspinsequence)
- [Game Mechanics](#game-mechanics)
  - [Screen](#screen)
  - [Symbols](#symbols)
  - [Pay Table](#pay-table)
  - [Scatter Pays](#scatter-pays)
  - [Reactor (Cascade)](#reactor-cascade)
  - [Reactor Modes](#reactor-modes)
- [Spin Response Structure](#spin-response-structure)
- [Configuration](#configuration)
- [Project Structure](#project-structure)

---

## Requirements

- Java 17+
- Gradle (wrapper included — no install needed)

---

## Running the Server

```bash
# Development (with hot reload)
./gradlew bootRun

# Build a JAR and run it
./gradlew build
java -jar build/libs/gatez-of-olympus-0.0.1-SNAPSHOT.jar
```

Server starts on **http://localhost:8080**.

---

## Swagger UI

Full interactive API documentation is available at:

```
http://localhost:8080/swagger-ui/index.html
```

All endpoints, parameters, and response schemas are documented there. The easiest way to try the game.

---

## Endpoints

### GET /slot/settings

Returns the full game configuration snapshot — symbols, pay table, reel sets, strategy, reactor mode, and stake limits.

```bash
curl http://localhost:8080/slot/settings
```

**Response:** `SettingsDto` — game name, grid dimensions, tile IDs/names, pay table, reel sets, min stake, min match threshold, reactor mode.

---

### GET /slot/spin

Performs a single spin. Returns a linearized list of `SlotGameDto` nodes — one per cascade level (recursion level 0 = initial spin, level 1 = first cascade, etc.).

**Parameters:**

| Parameter | Type   | Required | Default | Description |
|-----------|--------|----------|---------|-------------|
| `stake`   | Double | Yes      | —       | Bet amount. Must be a positive multiple of `0.20`, max `100.00`. |
| `states`  | List\<Integer\> | No | `[0]` | Game states vector. `0` = base game. Used for deterministic testing. |

```bash
# Minimum stake
curl "http://localhost:8080/slot/spin?stake=0.20"

# Standard stake
curl "http://localhost:8080/slot/spin?stake=1.00"

# With explicit state
curl "http://localhost:8080/slot/spin?stake=1.00&states=0"
```

**Response:** `List<SlotGameDto>` — one entry per cascade level, ordered from the initial spin outward. Each node contains:
- `grid` — the 6×5 symbol grid at this cascade level
- `payoutData` — list of payout events (`contacts` → winning symbol groups, `explode_fall` → animation data)
- `winAmount` — total win at this cascade level
- `accumulatedWinAmount` — running total up to and including this level
- `cumulativeWinAmount` — total win for the entire cascade chain (set on the root node)
- `spinNum`, `totalSpins` — position of this node in the full cascade sequence
- `reelStopPositions` — reel stop offsets used to generate this grid
- `recursionLevel` — depth in the cascade tree (0 = initial spin)

**Stake validation:**
- Must be `> 0`
- Must be a multiple of `0.20`
- Cannot exceed `100.00`

Violation returns HTTP 400 with a structured error message.

---

### GET /slot/stats

Runs a Monte Carlo simulation and returns RTP, hit rate, win rate, variance, and other statistics.

**Parameters:**

| Parameter | Type    | Required | Default | Description |
|-----------|---------|----------|---------|-------------|
| `spins`   | Integer | No       | `10000` | Number of spins to simulate. Range: 1–3,000,000. |
| `stake`   | Double  | No       | `1.00`  | Bet amount per spin. Same validation rules as `/spin`. |

```bash
# Quick simulation — 10,000 spins
curl "http://localhost:8080/slot/stats?spins=10000&stake=1.00"

# Longer run for more accurate RTP
curl "http://localhost:8080/slot/stats?spins=1000000&stake=1.00"
```

**Response:** `SlotStatsDto`

| Field | Description |
|-------|-------------|
| `rtp` | Return to player as a percentage string, e.g. `"96.00%"` |
| `hitRate` | Fraction of spins with any win |
| `winRate` | Fraction of spins where win > stake |
| `maxStakeMultiplier` | Largest single-spin win divided by stake |
| `median` | Median win per spin as a stake multiplier |
| `variance` | Statistical variance of the win distribution |
| `standardDeviation` | Standard deviation |
| `reactorMode` | Active cascade mode (`CASCADE`, `REGENERATE`, or `REROLL`) |
| `totalSpinsCount` | Spins simulated |
| `timeElapsed` | Wall-clock time for the simulation |

---

### GET /slot/spin/sequence

Executes a spin with a **predefined RNG sequence** for deterministic QA replay. The sequence feeds the RNG instead of the Mersenne Twister. When the sequence is exhausted it falls back to random.

**Parameters:**

| Parameter  | Type   | Required | Description |
|------------|--------|----------|-------------|
| `stake`    | Double | Yes      | Same validation as `/spin`. |
| `sequence` | String | Yes      | Comma-separated integers or floats injected into the RNG, e.g. `"3,7,2,5,1,4"`. |
| `states`   | String | No       | Comma-separated game states, e.g. `"0"`. |

```bash
curl "http://localhost:8080/slot/spin/sequence?stake=1.00&sequence=3,7,2,5,1,4"

# With states
curl "http://localhost:8080/slot/spin/sequence?stake=1.00&sequence=3,7,2,5,1,4&states=0"
```

**Response:** `PredefinedSequenceResponse`

| Field | Description |
|-------|-------------|
| `spinResults` | List of `SlotGameDto` — same structure as `/spin` |
| `totalRNGCallsMade` | Total RNG calls during the spin |
| `predefinedRNGConsumed` | How many values from the sequence were used |
| `predefinedRNGRemaining` | Values left unused in the sequence |
| `sequenceCompleted` | Whether the spin consumed the entire sequence |
| `sequenceExhausted` | Whether the sequence ran out mid-spin |
| `randomRNGUsed` | Random fallback calls made after exhaustion |
| `error` | Non-null if parsing or execution failed |

The spin result is also saved to `last_spin/original_spin.json` for inspection.

---

## Game Mechanics

### Screen

The game uses a **6 reels × 5 rows** grid — 30 symbol positions total.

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

Payout multipliers are applied to the total stake. The game uses `INTERVAL_BASED` lookup — the largest threshold ≤ symbol count wins.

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

Scatter (10) and Multiplier (11–14) symbols do not appear in the pay table — they do not trigger scatter-pays wins directly in phase 1.

### Scatter Pays

Wins are determined by counting **all occurrences** of a symbol anywhere on the 6×5 screen (scatter-pays mechanic — position is irrelevant). If the total count of a symbol meets or exceeds `minMatch` (currently 8), a win is awarded based on the pay table lookup.

Multiple symbols can win in the same spin. All wins are summed.

### Reactor (Cascade)

After every winning spin, winning symbols are removed from the grid and new symbols fall in from above (CASCADE mode: the reel strip advances). The resulting grid is evaluated again. This repeats until no new wins occur — the entire chain is called a **Reactor sequence**.

Each cascade level is returned as a separate `SlotGameDto` node in the response array. The root node (index 0) has `recursionLevel = 0`.

### Reactor Modes

Three modes are supported (configured via `avalancheMode` in `gatez-config.json`):

| Mode | How new symbols are sourced |
|------|-----------------------------|
| `CASCADE` | Reel strips advance — the stop position for each exploded reel decrements by 1, bringing in the next symbols from the strip. Surviving tiles stay in place. |
| `REGENERATE` | No reel strips — new symbols are drawn individually per cell using weighted probabilities from `tileWeights`. Deeper cascades can use different weight tables. |
| `REROLL` | Each cascade picks a fresh reel set index with new random stop positions, then overlays surviving tiles. Fully independent re-spin per cascade level. |

The game currently runs in **CASCADE** mode.

---

## Spin Response Structure

A spin with two cascade levels looks like:

```json
[
  {
    "recursionLevel": 0,
    "grid": [[1,3,5,2,4],[2,4,6,1,3],[...],...],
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
        "globalMultiplier": 1.0,
        "winAmount": 2.50,
        "contacts": [
          {
            "type": "contact",
            "floatId": 0,
            "payoutSymbolId": 5,
            "contactSize": 10,
            "singularPayout": 1.50,
            "localMultiplier": 1.0,
            "multipliedPayout": 1.50,
            "contact1DimPos": [4, 10, 16, 22, 28, ...],
            "contact2DimPos": [[4],[4],[4],[4],[4],[4]]
          }
        ]
      },
      {
        "type": "explode_fall",
        "explodeReels": [0,1,2,3,4,5],
        "explodePositions": [4,4,4,4,4,4],
        "explodeSymbolIds": [5,5,5,5,5,5],
        "holdReels": [...],
        "fallReels": [...]
      }
    ]
  },
  {
    "recursionLevel": 1,
    "spinNum": 2,
    "totalSpins": 3,
    "winAmount": 3.00,
    "accumulatedWinAmount": 5.50,
    "cumulativeWinAmount": 7.80,
    ...
  },
  {
    "recursionLevel": 2,
    "spinNum": 3,
    "totalSpins": 3,
    "winAmount": 2.30,
    "accumulatedWinAmount": 7.80,
    "cumulativeWinAmount": 7.80,
    ...
  }
]
```

**Key fields explained:**

- `contact1DimPos` — winning symbol positions as a flat 1D index: `reelIndex + reelCount * rowIndex`
- `contact2DimPos` — same positions as a 2D array: outer index = reel, inner = row indices on that reel
- `explodeReels`/`explodePositions` — which cells were removed
- `holdReels`/`holdPositions` — cells that survived without moving
- `fallReels`/`fallStarts`/`fallStops` — cells that survived and shifted downward after the explosion
- `cumulativeWinAmount` on the root node = total payout for the entire cascade chain

---

## Configuration

All game parameters live in one file:

```
src/main/resources/config/gatez-config.json
```

No code changes are needed to adjust reel strips, pay table values, symbol weights, cascade mode, or stake limits — only edit this JSON.

**Key fields:**

| Field | Description |
|-------|-------------|
| `gridDim` | `[reels, rows]` — currently `[6, 5]` |
| `avalancheMode` | `CASCADE`, `REGENERATE`, or `REROLL` |
| `strategy` | `SCATTERS_PAYS` |
| `minMatch` | Minimum symbol count to trigger a win (currently `8`) |
| `minStake` | Minimum and increment for stake validation (currently `0.20`) |
| `payTable` | Symbol ID → count threshold → multiplier |
| `reelSets` | Array of reel strip definitions (6 reels each) |
| `reelSetIndexes` | Per-state list of valid reel set indices |
| `reelSetChances` | Weights for reel set selection per state |
| `tileWeights` | Per-recursion-level symbol weights (used only in `REGENERATE` mode) |
| `afterDecimalPrecision` | Decimal places for payout rounding (currently `2`) |

The last spin result is always written to `last_spin/original_spin.json` (the full non-linearized tree, useful for debugging).

---

## Project Structure

```
src/main/java/com/sportradar/gatez/
├── GatezOfOlympusServer.java          Entry point
├── config/                            Spring config & Jackson setup
│   ├── BaseDtoDeserializer.java       Polymorphic DTO deserialization
│   ├── GlobalExceptionHandler.java    Validation error responses
│   ├── JacksonConfig.java
│   ├── RNGConfig.java                 Mersenne Twister bean
│   ├── SlotContextFactory.java        Loads gatez-config.json at startup
│   └── SwaggerConfig.java
├── controller/
│   └── SlotController.java            /slot/settings, /spin, /stats, /spin/sequence
├── rng/
│   ├── RNG.java                       Weighted/uniform random + predefined sequence
│   └── PredefinedSequenceRNG.java     Iterator-based deterministic replay
├── service/
│   ├── SlotService.java               Orchestrates spin, simulation, sequence replay
│   ├── SpinResultLogger.java          Persists spin tree to last_spin/original_spin.json
│   ├── ParameterParsingService.java   Parses sequence/states query params
│   └── gamelogic/
│       ├── core/
│       │   ├── SlotSpinProcessor.java      Processor interface
│       │   ├── SpinHandlers.java           Processor lists holder
│       │   ├── data/
│       │   │   ├── SlotContext.java        Config singleton + spin execution
│       │   │   ├── SlotGameStickyData.java Surviving tiles handoff between cascades
│       │   │   ├── GridPosition.java
│       │   │   ├── Pair.java
│       │   │   └── ReelSet.java
│       │   ├── strategy/
│       │   │   └── ScattersPayStrategyCalculator.java  Scatter-pays win detection
│       │   └── util/
│       │       ├── HelperGameLogicMethods.java
│       │       └── UtilConstants.java
│       ├── dto/
│       │   ├── SlotGameDto.java            Spin result tree node
│       │   ├── SettingsDto.java
│       │   ├── SlotStatsDto.java
│       │   ├── PredefinedSequenceRequest.java
│       │   ├── PredefinedSequenceResponse.java
│       │   └── payout/
│       │       ├── BaseDto.java            Polymorphic base (@JsonSubTypes)
│       │       ├── SlotContactsDto.java    Wrapper for all contacts in one spin level
│       │       ├── SlotContactDto.java     Single winning symbol group
│       │       └── SlotExplodeFallDto.java Animation data (explode/fall/hold)
│       ├── enumerated/
│       │   ├── ReactorMode.java            CASCADE / REGENERATE / REROLL
│       │   ├── MatchType.java
│       │   ├── PayTableType.java
│       │   ├── Strategy.java
│       │   └── WildMultipliersAggregationType.java
│       ├── processors/                     Chain of Responsibility — P01 → P07
│       │   ├── P01_StickyApplierProcessor.java   Overlay surviving tiles (REGENERATE)
│       │   ├── P02_PopulateScreenProcessor.java  Fill grid from reel strip or weighted RNG
│       │   ├── P03_StickyApplierProcessor.java   Overlay surviving tiles (CASCADE/REROLL)
│       │   ├── P04_ScatterPayoutStrategyProcessor.java  Detect wins via ScattersPayStrategyCalculator
│       │   ├── P05_AvalancheReactorProcessor.java       Build explode/fall data; recurse cascade
│       │   ├── P06_SlotSumPayoutsProcessor.java         Sum win amounts at each level
│       │   └── P07_PropertiesAdjustmentsProcessor.java  Assign spinNum/accumulated/cumulative on tree
│       └── slot/
│           └── GatezOfOlympusSlotGame.java  Wires P01–P07; deep-copy pattern per request
└── validation/
    ├── MaxBetAmount.java / MaxBetAmountValidator.java
    └── MultipleOfMinStake.java / MultipleOfMinStakeValidator.java
```
