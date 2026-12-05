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

| ID | Symbol         |   4   |   5   |    6   |
|----|----------------|-------|-------|--------|
| 10 | Zeus (Scatter) | 2.50× | 5.00× | 50.00× |

### Multiplier Symbols

Multiplier symbols do not form winning combinations; they only contribute their multiplier value. They appear on **all reels** and can land randomly during spins and reactions in both Base Game and Free Spins. When a multiplier symbol lands, it is assigned a random value from its tier.

| ID | Symbol        | Possible Values           |
|----|---------------|---------------------------|
| 11 | Green Sphere  | 2×, 3×, 4×, 5×, 6×        |
| 12 | Blue Sphere   | 7×, 8×, 9×, 10×          |
| 13 | Purple Sphere | 15×, 20×, 25×, 30×        |
| 14 | Red Sphere    | 50×, 75×, 100×, 250×      |

**Base Game behaviour:** Multiplier values are aggregated **additively** — all multiplier symbols visible at the end of the Reactor sequence have their values summed into a single combined multiplier, which is then applied to the total win of that sequence (e.g. a 5× and a 10× on screen = 15× total).

---

## Reactor Feature

The Reactor is a chain-reaction mechanic: after each spin, winning symbols are removed and the remaining symbols drop down to fill the gaps, with new symbols falling in from above. This can trigger further wins, which cause another round of removals and drops. The cycle continues until no new winning combinations form. All wins accumulated across the full chain are summed and paid out together at the end.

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

- In Free Spins, the multiplier **accumulates additively** across the entire round rather than resetting each spin.
- Whenever a multiplier symbol lands **and the spin results in a win**, its value is **added to the running total multiplier** (e.g. starting at 1×, landing a 5× raises it to 6×).
- The running total multiplier is applied to **all wins** for the remainder of the round.

### Retrigger

- If **3 or more Scatter symbols** land during Free Spins, **5 additional free spins** are awarded.
- There is no stated cap on retriggering.

---

## RTP / Volatility

*To be defined.*

---

## Notes & Open Questions

- Minimum winning count for all pay symbols is **8**. Counts of 1–7 of a non-scatter symbol yield no win.
- Multiplier symbols themselves do not form winning combinations; they only contribute their multiplier value.
- Multiplier symbols are **not removed** during Reactor steps — they remain on screen until the full sequence ends, then contribute their combined value to the win.
