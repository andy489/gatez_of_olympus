# Gatez of Olympus — Solution Reference

## Table of Contents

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

## Endpoints

### GET /slot/settings

Returns the full game configuration snapshot — symbols, pay table, reel sets, strategy, reactor mode, and stake limits.

```bash
curl http://localhost:8080/slot/settings
```

**Response:** `SettingsDto` — game name, grid dimensions, tile IDs/names, pay table, reel sets, min match threshold, reactor mode, allowed bet sizes.

---

### GET /slot/spin

Performs a single spin. Returns a linearized list of `SlotGameDto` nodes — one per cascade level (recursion level 0 = initial spin, level 1 = first cascade, etc.).

**Parameters:**

| Parameter | Type            | Required | Default | Description                                                   |
|-----------|-----------------|----------|---------|---------------------------------------------------------------|
| `stake`   | Double          | Yes      | —       | Bet amount. Must be in the allowed bet sizes list, max 200.00.|
| `states`  | List\<Integer\> | No       | `[0]`   | Game states vector. `0` = base game.                         |

```bash
curl "http://localhost:8080/slot/spin?stake=1.00"
```

**Response:** `List<SlotGameDto>` — one entry per cascade level. Each node contains:
- `grid` — the 6×5 symbol grid at this cascade level
- `payoutData` — list of payout events (`contacts` → winning symbol groups, `explode_fall` → animation data)
- `winAmount` — total win at this cascade level
- `accumulatedWinAmount` — running total up to and including this level
- `cumulativeWinAmount` — total win for the entire cascade chain (set on the root node)
- `spinNum`, `totalSpins` — position of this node in the full cascade sequence
- `reelStopPositions` — reel stop offsets used to generate this grid
- `recursionLevel` — depth in the cascade tree (0 = initial spin)

---

### GET /slot/stats

Runs a Monte Carlo simulation and returns RTP, hit rate, win rate, variance, and other statistics.

**Parameters:**

| Parameter | Type    | Required | Default | Description                                      |
|-----------|---------|----------|---------|--------------------------------------------------|
| `spins`   | Integer | No       | `10000` | Number of spins to simulate. Range: 1–3,000,000. |
| `stake`   | Double  | No       | `1.00`  | Bet amount per spin.                             |

```bash
curl "http://localhost:8080/slot/stats?spins=1000000&stake=1.00"
```

**Response:** `SlotStatsDto`

| Field | Description |
|-------|-------------|
| `rtp` | Return to player as a percentage string, e.g. `"96.00%"` |
| `hitRate` | Percentage of spins with any win (payout > 0), e.g. `"15.07%"` |
| `winRate` | Percentage of spins where win > stake, e.g. `"5.59%"` |
| `maxStakeMultiplier` | Largest single-spin win divided by stake |
| `median` | Median win per spin as a stake multiplier |
| `variance` | Statistical variance of the win distribution |
| `standardDeviation` | Standard deviation |
| `volatilityIndex` | Volatility rating as `"<label> (<rank> / 5)"`, e.g. `"Low (1 / 5)"` (see below) |
| `reactorMode` | Active cascade mode |
| `totalSpinsCount` | Spins simulated |
| `timeElapsed` | Wall-clock time for the simulation |

#### Volatility Index

The volatility index is a 0–5 rank describing how swingy the game's returns are. The
measurement is adopted from the **`f` / CherryBreeze** reference project
(`SlotGameParSheetOutput#getRank`): the **standard deviation** of the per-spin
stake-multiplier distribution is bucketed against fixed thresholds, and the number of
thresholds it exceeds is the rank.

| Standard deviation | Rank | Label |
|--------------------|------|-------|
| ≤ 0                | 0    | Very Low |
| 0 – 5              | 1    | Low |
| 5 – 7              | 2    | Medium |
| 7 – 9              | 3    | High |
| 9 – 17             | 4    | Very High |
| > 17               | 5    | Extreme |

A higher rank means larger, rarer wins (higher variance); a lower rank means frequent,
smaller wins. Implemented in `RunningStat#volatilityIndex()` and `#volatilityLabel()`.

---

### GET /slot/spin/sequence

Executes a spin with a **predefined RNG sequence** for deterministic QA replay. When the sequence is exhausted it falls back to random.

**Parameters:**

| Parameter  | Type   | Required | Description |
|------------|--------|----------|-------------|
| `stake`    | Double | Yes      | Same validation as `/spin`. |
| `sequence` | String | Yes      | Comma-separated integers injected into the RNG, e.g. `"3,7,2,5,1,4"`. |
| `states`   | String | No       | Comma-separated game states, e.g. `"0"`. |

```bash
curl "http://localhost:8080/slot/spin/sequence?stake=1.00&sequence=3,7,2,5,1,4"
```

**Response:** `PredefinedSequenceResponse`

| Field | Description |
|-------|-------------|
| `spinResults` | List of `SlotGameDto` — same structure as `/spin` |
| `totalRNGCallsMade` | Total RNG calls during the spin |
| `predefinedRNGConsumed` | How many values from the sequence were used |
| `predefinedRNGRemaining` | Values left unused in the sequence |
| `sequenceExhausted` | Whether the sequence ran out mid-spin |
| `randomRNGUsed` | Random fallback calls made after exhaustion |
| `error` | Non-null if parsing or execution failed |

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

Scatter (10) and Multiplier (11–14) symbols do not appear in the pay table — they do not trigger scatter-pays wins directly.

### Scatter Pays

Wins are determined by counting **all occurrences** of a symbol anywhere on the 6×5 screen. If the total count of a symbol meets or exceeds `minMatch` (currently **8**), a win is awarded based on the pay table lookup. Multiple symbols can win in the same spin; all wins are summed.

### Reactor (Cascade)

After every winning spin, winning symbols are removed and new symbols fill in. The resulting grid is evaluated again. This repeats until no new wins occur — the entire chain is called a **Reactor sequence**. Each cascade level is returned as a separate `SlotGameDto` node.

### Reactor Modes

| Mode | How new symbols are sourced |
|------|-----------------------------|
| `CASCADE` | Reel strips advance — the stop position for each exploded reel decrements by 1. Surviving tiles stay in place. |
| `REGENERATE` | New symbols are drawn individually per cell using weighted probabilities from `tileWeights`. |
| `REROLL` | Each cascade picks a fresh reel set index with new random stop positions, then overlays surviving tiles. |

The game currently runs in **REROLL** mode.

---

## Spin Response Structure

A spin with two cascade levels:

```json
[
  {
    "recursionLevel": 0,
    "grid": [[2,1,3,2,1],[1,3,2,1,3],[...],...],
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
            "payoutSymbolId": 3,
            "contactSize": 10,
            "singularPayout": 1.00,
            "multipliedPayout": 1.00,
            "contact1DimPos": [0, 6, 12, 18, 24, 1, 7, 13, 19, 25],
            "contact2DimPos": [[0,1],[0,1],[0,1],[0,1],[0,1],[0,1]]
          }
        ]
      },
      {
        "type": "explode_fall",
        "explodeReels": [0,1,2,3,4,5],
        "explodePositions": [0,0,0,0,0,0],
        "explodeSymbolIds": [3,3,3,3,3,3]
      }
    ]
  },
  {
    "recursionLevel": 1,
    "spinNum": 2,
    "totalSpins": 3,
    "winAmount": 3.00,
    "accumulatedWinAmount": 5.50,
    "cumulativeWinAmount": 7.80
  }
]
```

**Key fields:**
- `contact1DimPos` — winning positions as flat 1D index: `reelIndex * rowCount + rowIndex`
- `contact2DimPos` — same as 2D: outer = reel, inner = row indices on that reel
- `singularPayout` / `multipliedPayout` — equal now; will differ in the last cascade once multiplier symbol logic is applied
- `globalMultiplier` — sphere multiplier aggregation (always 1.0 until multiplier symbols are implemented)
- `cumulativeWinAmount` on the root node = total payout for the entire cascade chain

---

## Configuration

All game parameters live in:

```
src/main/resources/config/gatez-of-olympus-math-config.json
```

No code changes needed to adjust reel strips, pay table values, cascade mode, or stake limits.

| Field | Description |
|-------|-------------|
| `gridDim` | `[reels, rows]` — currently `[6, 5]` |
| `avalancheMode` | `CASCADE`, `REGENERATE`, or `REROLL` |
| `strategy` | `SCATTERS_PAYS` |
| `minMatch` | Minimum symbol count to trigger a win (currently `8`) |
| `multiplierAggregation` | How sphere multipliers combine — `ADDITIVE` active |
| `payTableType` | `INTERVAL_BASED` |
| `payTable` | Symbol ID → count threshold → multiplier |
| `reelSets` | Array of reel strip definitions (6 reels each, 50 symbols per reel) |
| `reelSetIndexes` | Per-state list of valid reel set indices |
| `reelSetChances` | Weights for reel set selection per state |
| `afterDecimalPrecision` | Decimal places for payout rounding (currently `2`) |

The last spin result is always written to `last_spin/original_spin.json` (full non-linearized tree).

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
│   ├── SlotContextFactory.java        Loads math config at startup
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
│       │   └── payout/
│       │       ├── BaseDto.java            Polymorphic base (@JsonSubTypes)
│       │       ├── SlotContactsDto.java    Wrapper for all contacts in one spin level
│       │       ├── SlotContactDto.java     Single winning symbol group
│       │       └── SlotExplodeFallDto.java Animation data (explode/fall/hold)
│       ├── enumerated/
│       │   ├── ReactorMode.java            CASCADE / REGENERATE / REROLL
│       │   ├── MultiplierAggregation.java  ADDITIVE (active) / MULTIPLICATIVE / CUSTOM
│       │   ├── MatchType.java
│       │   ├── PayTableType.java
│       │   └── Strategy.java
│       ├── processors/                     Chain of Responsibility — P01 → P07
│       │   ├── P01_StickyApplierProcessor.java          Overlay surviving tiles
│       │   ├── P02_PopulateScreenProcessor.java         Fill grid from reel strip or weighted RNG
│       │   ├── P04_ScatterPayoutStrategyProcessor.java  Detect wins
│       │   ├── P05_AvalancheReactorProcessor.java       Build explode/fall data; recurse cascade
│       │   ├── P06_SlotSumPayoutsProcessor.java         Sum win amounts at each level
│       │   └── P07_PropertiesAdjustmentsProcessor.java  Assign spinNum/accumulated/cumulative on tree
│       └── slot/
│           └── GatezOfOlympusSlotGame.java  Wires P01–P07; deep-copy pattern per request
├── service/statistics/
│   └── RunningStat.java               Welford online variance/mean for simulation
└── validation/
    ├── AllowedBetSize.java / AllowedBetSizeValidator.java   Allowed bet sizes list
    ├── MaxBetAmount.java / MaxBetAmountValidator.java
    └── MultipleOfMinStake.java / MultipleOfMinStakeValidator.java

frontend/
├── src/
│   ├── App.tsx        Tab shell + all tab components (Spin, Simulation, Sequence, Settings, Help)
│   ├── App.css        Sportradar red theme, Inter font, JetBrains Mono for JSON
│   ├── JsonView.tsx   Collapsible JSON tree with inline arrays and per-row reel rendering
│   ├── api.ts         Fetch wrappers for all four endpoints
│   └── types.ts       TypeScript DTOs
└── vite.config.ts     Proxy /slot → localhost:8080
```
