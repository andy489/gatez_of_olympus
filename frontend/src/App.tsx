import { useState } from 'react'
import { fetchSettings, fetchSpin, fetchStats, fetchSequence } from './api'
import { JsonView } from './JsonView'
import type {
  SettingsDto,
  SlotGameDto,
  SlotStatsDto,
  PredefinedSequenceResponse,
  SlotContactsDto,
} from './types'
import './App.css'

type Tab = 'spin' | 'stats' | 'sequence' | 'settings' | 'help'

const SYMBOL_NAMES: Record<number, string> = {
  1: 'Blue Gem', 2: 'Green Gem', 3: 'Yellow Gem', 4: 'Purple Gem', 5: 'Red Gem',
  6: 'Goblet', 7: 'Ring', 8: 'Hourglass', 9: 'Crown',
  10: 'Zeus',
  11: 'Green Sphere Multiplier', 12: 'Blue Sphere Multiplier', 13: 'Purple Sphere Multiplier', 14: 'Red Sphere Multiplier',
}

const STAT_LABELS: Record<string, string> = {
  rtp: 'RTP',
  maxStakeMultiplier: 'Max Stake Multiplier',
  hitRate: 'Hit Rate',
  winRate: 'Win Rate',
  stake: 'Stake',
  median: 'Median',
  variance: 'Variance',
  standardDeviation: 'Standard Deviation',
  volatilityIndex: 'Volatility Index',
  reactorMode: 'Reactor Mode',
  randomVariable: 'Random Variable',
  timeElapsed: 'Time Elapsed',
  totalSpinsCount: 'Total Spins',
}

function SymbolId({ id, win }: { id: number; win?: boolean }) {
  return (
    <span className={`sym${win ? ' sym-win' : ''}`} title={SYMBOL_NAMES[id] || String(id)}>
      {id}
    </span>
  )
}

function Grid({ grid, winCells }: { grid: number[][]; winCells?: Set<string> }) {
  const reels = grid.length
  const rows = grid[0]?.length ?? 0
  return (
    <div className="grid-wrap">
      <div className="grid" style={{ gridTemplateColumns: `repeat(${reels}, 1fr)` }}>
        {Array.from({ length: rows }, (_, row) =>
          Array.from({ length: reels }, (_, reel) => (
            <SymbolId key={`${reel}-${row}`} id={grid[reel][row]} win={winCells?.has(`${reel}-${row}`)} />
          ))
        )}
      </div>
      <div className="grid-legend">{reels} reels × {rows} rows</div>
    </div>
  )
}

function CascadeCard({ node, index }: { node: SlotGameDto; index: number }) {
  const [open, setOpen] = useState(index === 0)
  const [rawMode, setRawMode] = useState(false)
  const [payoutOpen, setPayoutOpen] = useState(false)

  const winCells = new Set<string>()
  for (const entry of node.payoutData ?? []) {
    if (entry.type !== 'contacts') continue
    for (const contact of (entry as SlotContactsDto).contacts ?? []) {
      contact.contact2DimPos?.forEach((rows, reel) =>
        rows?.forEach(row => winCells.add(`${reel}-${row}`))
      )
    }
  }

  return (
    <div className={`card cascade-card ${open ? 'open' : ''}`}>
      <button className="card-header" onClick={() => setOpen(o => !o)}>
        <span className="badge">{node.recursionLevel === 0 ? 'Base Spin' : `Cascade ${node.recursionLevel}`}</span>
        <span className="spin-num">Spin {node.spinNum}/{node.totalSpins}</span>
        <span className="win-label">Win: <strong>{node.winAmount.toFixed(2)}</strong></span>
        <span className="win-label">Accumulated: <strong>{node.accumulatedWinAmount.toFixed(2)}</strong></span>
        {index === 0 && (
          <span className="win-label total">Total payout: <strong>{node.cumulativeWinAmount.toFixed(2)}</strong></span>
        )}
        <span className="chevron">{open ? '▾' : '▸'}</span>
      </button>

      {open && (
        <div className="card-body">
          <button className="btn-raw-json" onClick={() => setRawMode(m => !m)}>
            {rawMode ? '⬅ Structured View' : '{ } Raw JSON'}
          </button>

          {rawMode ? (
            <JsonView data={node} raw />
          ) : (
            <>
              <Grid grid={node.grid} winCells={winCells} />

              <div className="meta-row">
                <span><strong>Reel Set Index:</strong> {node.reelsSetIndex ?? '—'}</span>
                <span><strong>Stop Positions:</strong> [{node.reelStopPositions?.join(', ')}]</span>
              </div>

              <button className="toggle-btn" onClick={() => setPayoutOpen(o => !o)}>
                {payoutOpen ? '▾' : '▸'} payoutData ({node.payoutData?.length ?? 0} entries)
              </button>
              {payoutOpen && (
                <JsonView data={node.payoutData ?? []} />
              )}
            </>
          )}
        </div>
      )}
    </div>
  )
}

function SpinSummary({ result }: { result: SlotGameDto[] }) {
  const root = result[0]
  return (
    <div className="summary-bar">
      <span>Cascade depth: <strong>{result.length}</strong></span>
      <span>Total payout: <strong>{root?.cumulativeWinAmount?.toFixed(2) ?? '—'}</strong></span>
      <span>Stake multiplier: <strong>{root ? (root.cumulativeWinAmount / 1).toFixed(2) : '—'}×</strong></span>
    </div>
  )
}

// ── Tabs ────────────────────────────────────────────────────────────────────

function SpinTab() {
  const [stake, setStake] = useState('1.00')
  const [result, setResult] = useState<SlotGameDto[] | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function spin() {
    setLoading(true); setError(null); setResult(null)
    try {
      const data = await fetchSpin(parseFloat(stake))
      setResult(data)
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <div className="controls">
        <label>
          Stake
          <input type="number" value={stake} step="0.20" min="0.20" max="100"
            onChange={e => setStake(e.target.value)} />
        </label>
        <button className="btn-primary" onClick={spin} disabled={loading}>
          {loading ? 'Spinning…' : 'Spin'}
        </button>
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <>
          <SpinSummary result={result} />
          {result.map((node, i) => (
            <CascadeCard key={i} node={node} index={i} />
          ))}
        </>
      )}
    </div>
  )
}

function StatsTab() {
  const [spins, setSpins] = useState('100000')
  const [stake, setStake] = useState('1.00')
  const [result, setResult] = useState<SlotStatsDto | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function run() {
    setLoading(true); setError(null); setResult(null)
    try {
      const data = await fetchStats(parseInt(spins), parseFloat(stake))
      setResult(data)
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <div className="controls">
        <label>
          Spins
          <input type="number" value={spins} min="100000" max="10000000" step="100000"
            onChange={e => setSpins(e.target.value)} />
        </label>
        <label>
          Stake
          <input type="number" value={stake} step="0.20" min="0.20" max="100"
            onChange={e => setStake(e.target.value)} />
        </label>
        <button className="btn-primary" onClick={run} disabled={loading}>
          {loading ? 'Simulating…' : 'Run Simulation'}
        </button>
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <div className="stats-grid">
          {Object.entries(result).map(([k, v]) => (
            <div key={k} className="stat-cell">
              <div className="stat-label">{STAT_LABELS[k] ?? k}</div>
              <div className="stat-value">{String(v)}</div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

function SequenceTab() {
  const [stake, setStake] = useState('1.00')
  const [sequence, setSequence] = useState('')
  const [result, setResult] = useState<PredefinedSequenceResponse | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function run() {
    setLoading(true); setError(null); setResult(null)
    try {
      const data = await fetchSequence(parseFloat(stake), sequence)
      if (data.error) { setError(data.error); return }
      setResult(data)
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <div className="controls">
        <label>
          Stake
          <input type="number" value={stake} step="0.20" min="0.20" max="100"
            onChange={e => setStake(e.target.value)} />
        </label>
        <label>
          Sequence <small>(comma-separated integers)</small>
          <input type="text" value={sequence} placeholder="3,7,2,5,1,4,8,0,6,9"
            onChange={e => setSequence(e.target.value)} style={{ width: '320px' }} />
        </label>
        <button className="btn-primary" onClick={run} disabled={loading || !sequence.trim()}>
          {loading ? 'Running…' : 'Run Sequence'}
        </button>
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <>
          <div className="summary-bar">
            <span>RNG calls: <strong>{result.totalRNGCallsMade}</strong></span>
            <span>Sequence consumed: <strong>{result.predefinedRNGConsumed}</strong></span>
            <span>Remaining: <strong>{result.predefinedRNGRemaining}</strong></span>
            <span>Random fallback: <strong>{result.randomRNGUsed}</strong></span>
            <span>Exhausted: <strong>{result.sequenceExhausted ? 'yes' : 'no'}</strong></span>
          </div>

          {result.spinResults?.map((node, i) => (
            <CascadeCard key={i} node={node} index={i} />
          ))}
        </>
      )}
    </div>
  )
}

function SettingsTab() {
  const [result, setResult] = useState<SettingsDto | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [rawMode, setRawMode] = useState(false)

  async function load() {
    setLoading(true); setError(null)
    try {
      setResult(await fetchSettings())
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <div className="controls">
        <button className="btn-primary" onClick={load} disabled={loading}>
          {loading ? 'Loading…' : 'Get Settings'}
        </button>
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <>
          <button className="btn-raw-json" onClick={() => setRawMode(m => !m)}>
            {rawMode ? '⬅ Structured View' : '{ } Raw JSON'}
          </button>
          <JsonView data={result} raw={rawMode} />
        </>
      )}
    </div>
  )
}

// ── Help ────────────────────────────────────────────────────────────────────

function HelpTab() {
  return (
    <div className="help-tab">

      <section className="help-section">
        <h2>Tabs</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">Spin</span><span className="help-desc">Fire a single random spin at a chosen stake. Displays the full cascade tree — Base Spin plus any Cascade 1, 2, … levels triggered by the Reactor mechanic.</span></div>
          <div className="help-item"><span className="help-term">Simulation</span><span className="help-desc">Run N spins in bulk and collect aggregate statistics: total payout, RTP, cascade depth distribution, and more.</span></div>
          <div className="help-item"><span className="help-term">Sequence</span><span className="help-desc">Provide a comma-separated list of integers used as the RNG seed sequence. Useful for reproducing a specific spin outcome deterministically.</span></div>
          <div className="help-item"><span className="help-term">Settings</span><span className="help-desc">Load the full math config from the server: grid dimensions, tile IDs, pay table, reel strips, allowed bet sizes, and more.</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>Cascade Card</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">Base Spin</span><span className="help-desc">The initial screen draw from the reel strips. Recursion level 0.</span></div>
          <div className="help-item"><span className="help-term">Cascade N</span><span className="help-desc">Each subsequent Reactor chain reaction after winning symbols explode and new symbols fill in. Recursion level N.</span></div>
          <div className="help-item"><span className="help-term">Win</span><span className="help-desc">Win amount for this level only.</span></div>
          <div className="help-item"><span className="help-term">Accumulated</span><span className="help-desc">Running total of wins from Base Spin up to and including this level.</span></div>
          <div className="help-item"><span className="help-term">Total Payout</span><span className="help-desc">Grand total win across all cascade levels (shown on Base Spin card only).</span></div>
          <div className="help-item"><span className="help-term">Reel Stop Positions</span><span className="help-desc">The random stop index drawn for each reel. The 5 symbols shown on that reel are read from [stop … stop+4] on the reel strip (wrapping).</span></div>
          <div className="help-item"><span className="help-term">payoutData</span><span className="help-desc">List of contact objects — one per winning symbol type. Each entry describes which positions matched, the base payout, local multiplier, and final payout for that symbol.</span></div>
          <div className="help-item"><span className="help-term">{'{ } Raw JSON'}</span><span className="help-desc">Toggle between structured tree view and the raw JSON exactly as the server returns it for this cascade level.</span></div>
          <div className="help-item"><span className="help-term">▸ payoutData</span><span className="help-desc">Expand/collapse the payout contact list for this level.</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>Symbol Colors</h2>
        <div className="help-grid">
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Blue Gem">1</span>
              <span className="sym" title="Green Gem">2</span>
              <span className="sym" title="Yellow Gem">3</span>
              <span className="sym" title="Purple Gem">4</span>
              <span className="sym" title="Red Gem">5</span>
            </span>
            <span className="help-desc"><strong>Junior Tiles (1–5)</strong> — Blue, Green, Yellow, Purple, Red Gem. Low-tier normal symbols. Displayed in blue.</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Goblet">6</span>
              <span className="sym" title="Ring">7</span>
              <span className="sym" title="Hourglass">8</span>
              <span className="sym" title="Crown">9</span>
            </span>
            <span className="help-desc"><strong>Senior Tiles (6–9)</strong> — Goblet, Ring, Hourglass, Crown. Higher-tier normal symbols with bigger pay table multipliers. Displayed in gold.</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Zeus">10</span>
            </span>
            <span className="help-desc"><strong>Zeus (10)</strong> — Scatter symbol. Triggers the Free Spins bonus when enough land on screen. Displayed in red.</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Green Sphere Multiplier">11</span>
              <span className="sym" title="Blue Sphere Multiplier">12</span>
              <span className="sym" title="Purple Sphere Multiplier">13</span>
              <span className="sym" title="Red Sphere Multiplier">14</span>
            </span>
            <span className="help-desc"><strong>Sphere Multipliers (11–14)</strong> — Green, Blue, Purple, Red. Special symbols that add a multiplier to the win when present on screen. Displayed in green.</span>
          </div>
        </div>
      </section>

      <section className="help-section">
        <h2>payout Contact Fields</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">payoutSymbolId</span><span className="help-desc">The symbol ID that generated this win entry.</span></div>
          <div className="help-item"><span className="help-term">contactSize</span><span className="help-desc">Total count of matching symbols found on screen for this contact.</span></div>
          <div className="help-item"><span className="help-term">contact1DimPos</span><span className="help-desc">Flat list of all matching symbol positions encoded as reel × rows + row.</span></div>
          <div className="help-item"><span className="help-term">contact2DimPos</span><span className="help-desc">Same positions as a 2D list indexed by reel — easier to see which reels contributed.</span></div>
          <div className="help-item"><span className="help-term">contact1DimSym / contact2DimSym</span><span className="help-desc">The actual symbol IDs at the matched positions (mirrors the pos arrays).</span></div>
          <div className="help-item"><span className="help-term">singularPayout</span><span className="help-desc">Base win from the pay table for this contact size × stake, before the global multiplier.</span></div>
          <div className="help-item"><span className="help-term">multipliedPayout</span><span className="help-desc">Final win for this contact after applying the global multiplier (equals singularPayout until multiplier symbols are resolved at the last Reactor step).</span></div>
          <div className="help-item"><span className="help-term">globalMultiplier</span><span className="help-desc">Multiplier applied across the entire contacts set (currently always 1.0).</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>Reactor Mechanic</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">REROLL mode</span><span className="help-desc">After a win, winning symbol positions explode. Each empty position is independently re-drawn from a random stop on a randomly selected reel — not a continuation of the previous strip sequence.</span></div>
          <div className="help-item"><span className="help-term">minMatch</span><span className="help-desc">Minimum number of the same symbol on screen required to register a win (currently 8).</span></div>
          <div className="help-item"><span className="help-term">INTERVAL_BASED payTable</span><span className="help-desc">Win lookup uses floor-entry: contactSize is rounded down to the nearest threshold key (8, 10, 12, 16). A contact of 11 pays the same as 10.</span></div>
        </div>
      </section>

    </div>
  )
}



export default function App() {
  const [tab, setTab] = useState<Tab>('spin')

  return (
    <div className="app">
      <header className="app-header">
        <h1><img src="/favicon.png" alt="" style={{ width: 22, height: 22, marginRight: 2, verticalAlign: 'middle' }} />Gatez of Olympus <span className="subtitle">Dev Lab</span></h1>
        <nav className="tabs">
          {(['spin', 'stats', 'sequence', 'settings', 'help'] as Tab[]).map(t => (
            <button key={t} className={`tab ${tab === t ? 'active' : ''}`} onClick={() => setTab(t)}>
              {t === 'spin' ? 'Spin' : t === 'stats' ? 'Simulation' : t === 'sequence' ? 'Sequence' : t === 'settings' ? 'Settings' : 'Help'}
            </button>
          ))}
        </nav>
      </header>

      <main className="app-main">
        {tab === 'spin' && <SpinTab />}
        {tab === 'stats' && <StatsTab />}
        {tab === 'sequence' && <SequenceTab />}
        {tab === 'settings' && <SettingsTab />}
        {tab === 'help' && <HelpTab />}
      </main>
    </div>
  )
}
