# Gatez of Olympus

A 6×5 scatter-pays slot game engine built with Spring Boot + React/TypeScript dev frontend.

For game mechanics, endpoints, response structure, and configuration details see [SOLUTION.md](./SOLUTION.md).

---

## Requirements

- Java 17+
- Node.js 18+ (frontend only)
- Gradle wrapper included — no install needed

---

## Running the Backend

```bash
# Start server (hot reload)
./gradlew bootRun
```

Server starts on **http://localhost:8080**.

Swagger UI: **http://localhost:8080/swagger-ui/index.html**

---

## Running the Frontend

```bash
cd frontend
NPM_CONFIG_REGISTRY=https://registry.npmjs.org npm install
npm run dev
```

Dev server starts on **http://localhost:5173** and proxies API calls to `:8080`.

---

## Running Both Together

Start the backend first, then the frontend in a separate terminal:

```bash
# Terminal 1
./gradlew bootRun

# Terminal 2
cd frontend && NPM_CONFIG_REGISTRY=https://registry.npmjs.org npm install && npm run dev
```

---

## Quick Smoke Test

```bash
# Single spin
curl "http://localhost:8080/slot/spin?stake=1.00"

# Simulation — 10,000 spins
curl "http://localhost:8080/slot/stats?spins=10000&stake=1.00"

# Deterministic replay
curl "http://localhost:8080/slot/spin/sequence?stake=1.00&sequence=3,7,2,5,1,4"
```
