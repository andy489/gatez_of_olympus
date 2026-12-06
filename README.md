# Gatez of Olympus

A 6×5 scatter-pays slot game engine — Spring Boot backend with a React/TypeScript frontend.

---

## Requirements

- Java 17+
- Node.js 18+ (frontend only)
- Gradle wrapper included — no install needed

---

## Running

**Backend** (API on `http://localhost:8080`):
```bash
./gradlew bootRun
```

**Frontend** (UI on `http://localhost:5173`, proxies to `:8080`):
```bash
cd frontend
npm install
npm run dev
```

---

## REST API

The backend is a fully usable RESTful API — open endpoints directly in the browser or call them with curl.

| Endpoint | Method | Description |
|---|---|---|
| `/slot/spin?stake=1.0` | `POST` | Random spin — full cascade tree |
| `/slot/spin/sequence?stake=1.0&sequence=3,7,2,...` | `POST` | Deterministic replay from a fixed RNG sequence |
| `/slot/settings` | `GET` | Public math config — grid, symbols, pay table, reel samples |
| `/slot/par-sheet?spins=1000000&stake=1.0` | `GET` | Full par sheet simulation |

**Swagger UI:** `http://localhost:8080/swagger-ui/index.html`

**Quick curl examples:**
```bash
# Single spin
curl -X POST "http://localhost:8080/slot/spin?stake=1.00"

# Par sheet — 10 000 spins
curl "http://localhost:8080/slot/par-sheet?spins=10000&stake=1.00"

# Deterministic replay
curl -X POST "http://localhost:8080/slot/spin/sequence?stake=1.00&sequence=3,7,2,5,1,4"
```

---

## Key Documents

| File | Purpose |
|---|---|
| [`SPECIFICATION.md`](./SPECIFICATION.md) | Game design spec — rules, mechanics, bonus definitions, pay table. Source of truth for intended behaviour. |
| [`SOLUTION.md`](./SOLUTION.md) | Architectural reference — full project structure (folder/package tree), processor chain, RNG, statistics algorithms, design patterns, concurrency model, key decisions. |
| [`lab/gatez-of-olympus-reel-sets-architecture-and-design.json`](./lab/gatez-of-olympus-reel-sets-architecture-and-design.json) | Reel strip design lab — symbol frequency targets, strip composition rationale, design notes per reel set. |
| **[`src/main/resources/config/gatez-of-olympus-math-config.json`](./src/main/resources/config/gatez-of-olympus-math-config.json)** | **Math certificate — the single source of truth for all game math: pay table, all 21 reel sets, multiplier spawn probability tables, free-spins parameters, bonus registry. Any change here directly affects RTP.** |
| [`src/main/resources/config/simulator-config.json`](./src/main/resources/config/simulator-config.json) | Simulation harness config — spin limits, thread count (`-1` = all cores), payout bucket edges, volatility tiers. |
| **[`lab/gatez-of-olympus-par-sheet-100m-spins-stake=1,00-rtp=9614.pdf`](./lab/gatez-of-olympus-par-sheet-100m-spins-stake%3D1%2C00-rtp%3D9614.pdf)** | **Reference par sheet — a 100,000,000-spin Monte-Carlo simulation at a stake of 1.00, measuring a return-to-player (RTP) of ≈ 96.14% (hold ≈ 3.86%). This is the authoritative statistical baseline: overall RTP and hold, RTP standard deviation / volatility tier, the Free Spins / Retriggers / Multipliers bonus hit rates (e.g. Free Spins ≈ 1 in 280), the payout-vs-stake and stake-multiplier distributions, and per-symbol / per-multiplier hit rates. Sibling PDFs in `lab/` capture the same 100M run at other stakes (0.20 → RTP ≈ 95.89%, 140.00 → RTP ≈ 96.28%) to show RTP stability across the bet ladder.** |
