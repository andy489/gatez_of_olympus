import { useState, useEffect } from 'react'
import type { ReactNode } from 'react'
import { fetchSettings, fetchSpin, fetchSequence, fetchParSheet, fetchSimConfig } from './api'
import { JsonView } from './JsonView'
import type {
  SettingsDto,
  SimulatorConfig,
  SlotGameDto,
  ParSheetDto,
  PredefinedSequenceResponse,
  SlotContactsDto,
  SlotMultiplierSpawnDto,
  SlotHeldMultiplierDto,
} from './types'
import './App.css'

type Tab = 'spin' | 'stats' | 'sequence' | 'settings' | 'help'

/**
 * Trigger a tab's primary action when Enter/Return is pressed anywhere on that tab.
 * Pass `enabled=false` to mirror a disabled button (loading, invalid input) so Enter is a no-op.
 * Ignores Enter with a modifier key and auto-repeat.
 */
function useEnterKey(action: () => void, enabled: boolean) {
  useEffect(() => {
    if (!enabled) return
    function onKeyDown(e: KeyboardEvent) {
      if (e.key !== 'Enter' || e.repeat || e.ctrlKey || e.metaKey || e.altKey || e.shiftKey) return
      e.preventDefault()
      action()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [action, enabled])
}

// ── Par Sheet ────────────────────────────────────────────────────────────────

const PIE_COLORS = [
  '#f5c842', '#e8743b', '#d13b3b', '#c0417a', '#8e44ad',
  '#4a6fd9', '#2ab7c4', '#3a9d5d', '#b5892a', '#6b7a99',
]
const PIE_REELS_COLOR = '#55607a'
const PIE_HOLD_COLOR = '#2a3142'

function fmtPct(v: number, dp = 2): string {
  return (v * 100).toFixed(dp) + '%'
}

function polarToCartesian(cx: number, cy: number, r: number, angleDeg: number) {
  const a = ((angleDeg - 90) * Math.PI) / 180
  return { x: cx + r * Math.cos(a), y: cy + r * Math.sin(a) }
}

function arcPath(cx: number, cy: number, r: number, startAngle: number, endAngle: number): string {
  // full-circle guard
  if (endAngle - startAngle >= 359.999) {
    const mid = polarToCartesian(cx, cy, r, startAngle + 180)
    const start = polarToCartesian(cx, cy, r, startAngle)
    return `M ${cx} ${cy} L ${start.x} ${start.y} A ${r} ${r} 0 1 1 ${mid.x} ${mid.y} A ${r} ${r} 0 1 1 ${start.x} ${start.y} Z`
  }
  const start = polarToCartesian(cx, cy, r, startAngle)
  const end = polarToCartesian(cx, cy, r, endAngle)
  const largeArc = endAngle - startAngle > 180 ? 1 : 0
  return `M ${cx} ${cy} L ${start.x} ${start.y} A ${r} ${r} 0 ${largeArc} 1 ${end.x} ${end.y} Z`
}

type PieSlice = { label: string; value: number; color: string }

function PieChart({ title, slices }: { title: string; slices: PieSlice[] }) {
  const total = slices.reduce((s, x) => s + x.value, 0)
  const size = 220
  const cx = size / 2
  const cy = size / 2
  const r = size / 2 - 4
  let angle = 0

  return (
    <div className="par-pie">
      <div className="par-pie-title">{title}</div>
      <div className="par-pie-body">
        <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="par-pie-svg">
          {total <= 0 ? (
            <circle cx={cx} cy={cy} r={r} fill="var(--surface2)" />
          ) : (
            slices.map((slice, i) => {
              const sweep = (slice.value / total) * 360
              const path = arcPath(cx, cy, r, angle, angle + sweep)
              angle += sweep
              return <path key={i} d={path} fill={slice.color} stroke="var(--surface)" strokeWidth={1} />
            })
          )}
        </svg>
        <div className="par-pie-legend">
          {slices.map((slice, i) => (
            <div key={i} className="par-legend-row">
              <span className="par-legend-swatch" style={{ background: slice.color }} />
              <span className="par-legend-label">{slice.label}</span>
              <span className="par-legend-val">{total > 0 ? fmtPct(slice.value / total) : '—'}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}

function BarChart({ title, data, scale = 'linear' }: {
  title: string
  data: { label: string; value: number }[]
  scale?: 'linear' | 'sqrt' | 'cbrt' | 'log'
}) {
  const max = Math.max(...data.map(d => d.value), 0.0001)

  // Non-linear scales compress a wide range (common buckets ~10% next to rare
  // high-payout buckets ~0.001%) so the rare bars stay visible. sqrt < cbrt < log
  // in compression strength. Normalized against the transformed max so the tallest
  // bar fills the track.
  const sqrtMax = Math.sqrt(max)
  const cbrtMax = Math.cbrt(max)

  // Log scale maps each value onto [0,1] by its order of magnitude relative to the
  // smallest non-zero value, so rare high-payout buckets stay visible.
  const nonZero = data.map(d => d.value).filter(v => v > 0)
  const logMin = Math.log10(nonZero.length ? Math.min(...nonZero) : max)
  const logSpan = Math.max(Math.log10(max) - logMin, 0.0001)

  function barWidth(v: number): number {
    if (v <= 0) return 0
    if (scale === 'sqrt') {
      return Math.max((Math.sqrt(v) / sqrtMax) * 100, 1)
    }
    if (scale === 'cbrt') {
      return Math.max((Math.cbrt(v) / cbrtMax) * 100, 1)
    }
    if (scale === 'log') {
      return Math.max(((Math.log10(v) - logMin) / logSpan) * 100, 1.5)
    }
    return (v / max) * 100
  }

  const scaleSuffix = scale === 'sqrt' ? ' (square root scale)'
    : scale === 'cbrt' ? ' (cube root scale)'
    : scale === 'log' ? ' (log scale)' : ''

  return (
    <div className="par-bar-chart">
      <div className="par-pie-title">{title}{scaleSuffix}</div>
      <div className="par-bars">
        {data.map((d, i) => (
          <div key={i} className="par-bar-row">
            <span className="par-bar-label">{d.label}</span>
            <div className="par-bar-track">
              <div className="par-bar-fill" style={{ width: `${barWidth(d.value)}%` }} />
            </div>
            <span className="par-bar-val">{fmtPct(d.value, 4)}</span>
          </div>
        ))}
      </div>
    </div>
  )
}

function ParSheet({ data }: { data: ParSheetDto }) {
  function downloadPdf() {
    window.print()
  }

  const rtpSlices: PieSlice[] = data.rtpDistribution.map((s, i) => ({
    label: s.label,
    value: s.value,
    color: s.label === 'Reels' ? PIE_REELS_COLOR : s.label === 'Hold' ? PIE_HOLD_COLOR : PIE_COLORS[i % PIE_COLORS.length],
  }))

  // Stake-multiplier pie: Hold on top, then each paying bucket by RTP contribution.
  // The 0x (no-win) bucket is excluded — it contributes no money, so it has no slice.
  const smSlices: PieSlice[] = [
    { label: 'Hold', value: Math.max(data.hold, 0), color: PIE_HOLD_COLOR },
    ...data.stakeMultiplierDistribution
      .filter(s => s.label !== '0x')
      .map((s, i) => ({
        label: s.label,
        value: s.rtpContribution,
        color: PIE_COLORS[i % PIE_COLORS.length],
      })),
  ]

  return (
    <div>
      <button className="btn-primary par-download-btn" onClick={downloadPdf} style={{ marginBottom: 16 }}>
        ↓ Download as PDF
      </button>

      <div className="par-sheet" id="par-sheet-root">
        {/* Title */}
        <div className="par-header">
          <div className="par-game-name">{data.gameName}</div>
          <div className="par-subtitle">Mathematical Par Sheet</div>
          <div className="par-meta-row">
            <span>Slot ID: <strong>{data.slotId}</strong></span>
            <span>Version: <strong>{data.version}</strong></span>
            <span>Strategy: <strong>{data.strategy}</strong></span>
            <span>Avalanche: <strong>{data.avalancheMode}</strong></span>
            <span>Grid: <strong>{data.gridDim?.join(' × ')}</strong></span>
            <span>Min Match: <strong>{data.minMatch}</strong></span>
          </div>
          <div className="par-meta-row par-meta-secondary">
            <span>Generated: <strong>{data.generatedAt}</strong></span>
            <span>Spins: <strong>{data.iterations.toLocaleString()}</strong></span>
            <span>Stake: <strong>{data.stake}</strong></span>
            <span>Time: <strong>{data.timeElapsed}</strong></span>
          </div>
        </div>

        {/* Overall statistics */}
        <div className="par-section-title">Overall Statistics</div>
        <table className="par-table par-stats-table">
          <tbody>
            <tr><td className="par-td-label">RTP</td><td className="par-td-val par-highlight">{fmtPct(data.rtp, 4)}</td>
                <td className="par-td-label">Hold</td><td className="par-td-val">{fmtPct(data.hold, 4)}</td></tr>
            <tr><td className="par-td-label">RTP Std Dev</td><td className="par-td-val">{data.stdDev}</td>
                <td className="par-td-label">Volatility Index</td><td className="par-td-val par-highlight">{data.volatilityLabel} ({data.volatilityIndex} / 5)</td></tr>
            <tr><td className="par-td-label">Win Median</td><td className="par-td-val" title="Median stake-multiple over paying spins (cumulative win > 0)">{data.median}</td>
                <td className="par-td-label">Variance</td><td className="par-td-val">{data.variance}</td></tr>
            <tr><td className="par-td-label">Hit Rate</td><td className="par-td-val">{fmtPct(data.hitRate, 4)}</td>
                <td className="par-td-label">Avg Hit Payout</td><td className="par-td-val">{data.averageHitPayout}×</td></tr>
            <tr><td className="par-td-label">Win Rate</td><td className="par-td-val">{fmtPct(data.winRate, 4)}</td>
                <td className="par-td-label">Avg Win Payout</td><td className="par-td-val">{data.averageWinPayout}×</td></tr>
            <tr><td className="par-td-label">Max Stake Multiplier</td><td className="par-td-val par-highlight">{data.maxStakeMultiplier}×</td>
                <td className="par-td-label"></td><td className="par-td-val"></td></tr>
          </tbody>
        </table>

        {/* Pie charts */}
        <div className="par-section-title">Distribution Charts</div>
        <div className="par-pie-grid">
          <PieChart title="RTP Distribution" slices={rtpSlices} />
          <PieChart title="Stake Multiplier Distribution" slices={smSlices} />
        </div>

        {/* Payout distribution bar chart */}
        <div className="par-section-title">Payout vs Total Stake Distribution</div>
        <div className="par-dist-row">
          <table className="par-table">
            <thead>
              <tr><th className="par-th">Interval (× stake)</th><th className="par-th">Hits</th><th className="par-th">Hit Rate</th></tr>
            </thead>
            <tbody>
              {data.payoutDistribution.map((b, i) => (
                <tr key={i}>
                  <td className="par-td-label">{b.interval}</td>
                  <td className="par-td-payout">{b.hits.toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(b.hitRate, 5)}</td>
                </tr>
              ))}
              <tr className="par-total-row">
                <td className="par-td-label">Total</td>
                <td className="par-td-payout">{data.payoutDistribution.reduce((s, b) => s + b.hits, 0).toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(data.payoutDistribution.reduce((s, b) => s + b.hitRate, 0), 5)}</td>
              </tr>
            </tbody>
          </table>
          <BarChart
            title="Hit Rate per Payout Interval"
            data={data.payoutDistribution.map(b => ({ label: b.interval, value: b.hitRate }))}
            scale="log"
          />
        </div>

        {/* Stake multiplier interval hit rates */}
        <div className="par-section-title">Stake Multiplier Interval Hit Rates</div>
        {(() => {
          // Exclude the 0x (no-win) bucket; show Hold on top instead.
          const paying = data.stakeMultiplierDistribution.filter(s => s.label !== '0x')
          return (
            <table className="par-table">
              <thead>
                <tr><th className="par-th">Interval</th><th className="par-th">Hits</th><th className="par-th">Hit Rate</th><th className="par-th">RTP Contribution</th></tr>
              </thead>
              <tbody>
                <tr>
                  <td className="par-td-label">Hold</td>
                  <td className="par-td-payout">—</td>
                  <td className="par-td-payout">—</td>
                  <td className="par-td-payout">{fmtPct(Math.max(data.hold, 0), 4)}</td>
                </tr>
                {paying.map((s, i) => (
                  <tr key={i}>
                    <td className="par-td-label">{s.label}</td>
                    <td className="par-td-payout">{s.hits.toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(s.hitRate, 5)}</td>
                    <td className="par-td-payout">{fmtPct(s.rtpContribution, 4)}</td>
                  </tr>
                ))}
                <tr className="par-total-row">
                  <td className="par-td-label">Total</td>
                  <td className="par-td-payout">{paying.reduce((s, x) => s + x.hits, 0).toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(paying.reduce((s, x) => s + x.hitRate, 0), 5)}</td>
                  <td className="par-td-payout">{fmtPct(Math.max(data.hold, 0) + paying.reduce((s, x) => s + x.rtpContribution, 0), 4)}</td>
                </tr>
              </tbody>
            </table>
          )
        })()}

        {/* Bonus statistics */}
        <div className="par-section-title">Bonus Statistics</div>
        <table className="par-table">
          <thead>
            <tr>
              <th className="par-th">Bonus</th><th className="par-th">Hits</th>
              <th className="par-th">Hit Rate</th><th className="par-th">1 in X spins</th>
              <th className="par-th">RTP Contribution</th>
              <th className="par-th">Avg Stake Mult</th><th className="par-th" title="Median stake-multiple over bonus awards with a positive payout (> 0)">Median Stake Mult</th>
            </tr>
          </thead>
          <tbody>
            {data.bonusStats.map((b, i) => (
              <tr key={i}>
                <td className="par-td-sym">{b.bonusName} <span className="par-sym-id">#{b.bonusId}</span></td>
                <td className="par-td-payout">{b.hits.toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(b.hitRate, 5)}</td>
                <td className="par-td-payout">{b.oneInX != null ? '1 / ' + b.oneInX.toLocaleString() : '—'}</td>
                <td className="par-td-payout">{fmtPct(b.rtpContribution, 4)}</td>
                <td className="par-td-payout">{b.averageStakeMultiplier != null ? b.averageStakeMultiplier + '×' : '—'}</td>
                <td className="par-td-payout">{b.medianStakeMultiplier != null ? b.medianStakeMultiplier + '×' : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>

        {/* Per-bonus payout distributions */}
        {data.bonusStats.filter(b => b.payoutDistribution && b.payoutDistribution.length > 0).map((b, i) => (
          <div key={i} className="par-bonus-block">
            <div className="par-bonus-header">
              <span className="par-bonus-badge">Bonus {b.bonusId}</span>
              <span className="par-bonus-name">{b.bonusName}</span>
              <span className="par-bonus-sub">— Payout vs Total Stake Distribution</span>
            </div>
            <div className="par-dist-row">
              <table className="par-table">
                <thead>
                  <tr><th className="par-th">Interval (× stake)</th><th className="par-th">Hits</th><th className="par-th">Hit Rate</th></tr>
                </thead>
                <tbody>
                  {b.payoutDistribution!.map((p, j) => (
                    <tr key={j}>
                      <td className="par-td-label">{p.interval}</td>
                      <td className="par-td-payout">{p.hits.toLocaleString()}</td>
                      <td className="par-td-payout">{fmtPct(p.hitRate, 5)}</td>
                    </tr>
                  ))}
                  <tr className="par-total-row">
                    <td className="par-td-label">Total</td>
                    <td className="par-td-payout">{b.payoutDistribution!.reduce((s, p) => s + p.hits, 0).toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(b.payoutDistribution!.reduce((s, p) => s + p.hitRate, 0), 5)}</td>
                  </tr>
                </tbody>
              </table>
              <BarChart
                title="Hit Rate per Payout Interval"
                data={b.payoutDistribution!.map(p => ({ label: p.interval, value: p.hitRate }))}
                scale="log"
              />
            </div>
          </div>
        ))}

        {/* Locked multiplier distribution */}
        {data.lockedMultiplierDistribution.length > 0 && (
          <>
            <div className="par-section-title">Locked Multipliers per Spin</div>
            <table className="par-table">
              <thead>
                <tr><th className="par-th">Locked Multipliers</th><th className="par-th">Hits</th><th className="par-th">Hit Rate</th><th className="par-th">1 in X spins</th></tr>
              </thead>
              <tbody>
                {data.lockedMultiplierDistribution.map((r, i) => (
                  <tr key={i}>
                    <td className="par-td-label">{r.label}</td>
                    <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                    <td className="par-td-payout">{r.oneInX != null ? '1 / ' + r.oneInX.toLocaleString() : '—'}</td>
                  </tr>
                ))}
                <tr className="par-total-row">
                  <td className="par-td-label">Total</td>
                  <td className="par-td-payout">{data.lockedMultiplierDistribution.reduce((s, r) => s + r.hits, 0).toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(data.lockedMultiplierDistribution.reduce((s, r) => s + r.hitRate, 0), 5)}</td>
                  <td className="par-td-payout"></td>
                </tr>
              </tbody>
            </table>
          </>
        )}

        {/* Per-symbol hit rates */}
        <div className="par-section-title">Symbol Combination Hit Rates</div>
        <table className="par-table">
          <thead>
            <tr>
              <th className="par-th">Symbol</th><th className="par-th">Match Interval</th><th className="par-th">Payout</th>
              <th className="par-th">Hits</th><th className="par-th">Hit Rate</th><th className="par-th">RTP Contribution</th>
            </tr>
          </thead>
          <tbody>
            {data.symbolHitRates.map((r, i) => (
              <tr key={i}>
                <td className="par-td-sym">{r.symbolName} <span className="par-sym-id">#{r.symbolId}</span></td>
                <td className="par-td-payout">{r.matchInterval}</td>
                <td className="par-td-payout">{r.payout != null ? r.payout + '×' : '—'}</td>
                <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                <td className="par-td-payout">{fmtPct(r.rtpContribution, 4)}</td>
              </tr>
            ))}
            <tr className="par-total-row">
              <td className="par-td-sym">Total</td>
              <td className="par-td-payout"></td>
              <td className="par-td-payout"></td>
              <td className="par-td-payout">{data.symbolHitRates.reduce((s, r) => s + r.hits, 0).toLocaleString()}</td>
              <td className="par-td-payout">{fmtPct(data.symbolHitRates.reduce((s, r) => s + r.hitRate, 0), 5)}</td>
              <td className="par-td-payout">{fmtPct(data.symbolHitRates.reduce((s, r) => s + r.rtpContribution, 0), 4)}</td>
            </tr>
          </tbody>
        </table>

        {/* Per-multiplier hit rates */}
        <div className="par-section-title">Sphere Multiplier Hit Rates</div>
        <table className="par-table">
          <thead>
            <tr><th className="par-th">Sphere</th><th className="par-th">Multiplier</th><th className="par-th">Hits</th><th className="par-th">Hit Rate</th><th className="par-th">1 in X spins</th></tr>
          </thead>
          <tbody>
            {data.multiplierHitRates.length === 0 ? (
              <tr><td className="par-td-label" colSpan={5}>No multiplier spawns recorded.</td></tr>
            ) : data.multiplierHitRates.map((r, i) => (
              <tr key={i}>
                <td className="par-td-sym">{r.symbolName} <span className="par-sym-id">#{r.symbolId}</span></td>
                <td className="par-td-payout">×{r.value}</td>
                <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                <td className="par-td-payout">{r.oneInX != null ? '1 / ' + r.oneInX.toLocaleString() : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>

        {/* Cascade level distribution */}
        <div className="par-section-title">Cascade Level Distribution</div>
        <table className="par-table">
          <thead>
            <tr><th className="par-th">Level</th><th className="par-th">Level Hits</th><th className="par-th">Spins Reaching</th><th className="par-th">P(Reached)</th></tr>
          </thead>
          <tbody>
            {data.cascadeLevelDistribution.map((r, i) => (
              <tr key={i}>
                <td className="par-td-label">{r.label}</td>
                <td className="par-td-payout">{r.levelHits.toLocaleString()}</td>
                <td className="par-td-payout">{r.cumulativeHits.toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(r.probabilityReached, 4)}</td>
              </tr>
            ))}
          </tbody>
        </table>

        {/* Footer */}
        <div className="par-footer">
          <span>{data.gameName} · Mathematical Par Sheet · {data.generatedAt}</span>
          <span>Simulation: {data.iterations.toLocaleString()} spins @ {data.stake}</span>
        </div>
      </div>
    </div>
  )
}


const SYMBOL_NAMES: Record<number, string> = {
  1: 'Blue Gem', 2: 'Green Gem', 3: 'Yellow Gem', 4: 'Purple Gem', 5: 'Red Gem',
  6: 'Goblet', 7: 'Ring', 8: 'Hourglass', 9: 'Crown',
  10: 'Zeus',
  11: 'Green Sphere Multiplier', 12: 'Blue Sphere Multiplier', 13: 'Purple Sphere Multiplier', 14: 'Red Sphere Multiplier',
}

function SymbolId({ id, win, multiplierValue, held }: { id: number; win?: boolean; multiplierValue?: number; held?: boolean }) {
  const isMultiplier = id >= 11 && id <= 14
  return (
    <span className={`sym sym-id-${id}${win ? ' sym-win' : ''}${isMultiplier ? ' sym-multiplier' : ''}${held ? ' sym-held' : ''}`} title={SYMBOL_NAMES[id] || String(id)}>
      {isMultiplier ? (
        <>
          <span className="sym-mul-id">{id}</span>
          {multiplierValue != null
            ? <span className="sym-mul-val">×{multiplierValue}</span>
            : <span className="sym-mul-held">?</span>}
          {held && <span className="sym-mul-held">held</span>}
        </>
      ) : String(id)}
    </span>
  )
}

function Grid({ grid, winCells, multiplierCells, heldMultiplierCells }: { grid: number[][]; winCells?: Set<string>; multiplierCells?: Map<string, number>; heldMultiplierCells?: Map<string, number> }) {
  const reels = grid.length
  const rows = grid[0]?.length ?? 0
  return (
    <div className="grid-wrap">
      <div className="grid" style={{ gridTemplateColumns: `repeat(${reels}, 1fr)` }}>
        {Array.from({ length: rows }, (_, row) =>
          Array.from({ length: reels }, (_, reel) => {
            const key = `${reel}-${row}`
            const isHeld = heldMultiplierCells?.has(key)
            const value = multiplierCells?.get(key) ?? heldMultiplierCells?.get(key)
            return (
              <SymbolId key={key} id={grid[reel][row]} win={winCells?.has(key)} multiplierValue={value} held={isHeld} />
            )
          })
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

  const multiplierCells = new Map<string, number>()
  for (const entry of node.payoutData ?? []) {
    if (entry.type !== 'multiplier_spawn') continue
    const spawn = entry as SlotMultiplierSpawnDto
    spawn.reels?.forEach((reel, i) => multiplierCells.set(`${reel}-${spawn.positions[i]}`, spawn.values[i]))
  }

  const heldMultiplierCells = new Map<string, number>()
  for (const entry of node.payoutData ?? []) {
    if (entry.type !== 'held_multipliers') continue
    const held = entry as SlotHeldMultiplierDto
    held.reels?.forEach((reel, i) => heldMultiplierCells.set(`${reel}-${held.positions[i]}`, held.values[i]))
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
              <Grid grid={node.grid} winCells={winCells} multiplierCells={multiplierCells} heldMultiplierCells={heldMultiplierCells} />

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

function SpinTab({ active }: { active: boolean }) {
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

  useEnterKey(spin, active && !loading)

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

function StatsTab({ active }: { active: boolean }) {
  // Run-harness limits come from the backend (GET /slot/sim-config) so the cap lives in one place.
  // FALLBACK keeps the tab usable before the fetch resolves or if it fails.
  const FALLBACK: SimulatorConfig = {
    maxSpins: 5_000_000, minSpins: 1,
    defaultParSheetSpins: 1_000_000, defaultStake: 1.0,
  }
  const [simConfig, setSimConfig] = useState<SimulatorConfig | null>(null)
  const cfg = simConfig ?? FALLBACK
  const [spins, setSpins] = useState('100000')
  const [stake, setStake] = useState('1.00')
  const [parSheet, setParSheet] = useState<ParSheetDto | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    fetchSimConfig().then(setSimConfig).catch(() => { /* keep FALLBACK */ })
  }, [])

  async function run() {
    const n = parseInt(spins, 10)
    if (!Number.isFinite(n) || n < cfg.minSpins || n > cfg.maxSpins) {
      setParSheet(null)
      setError(
        `Spins must be between ${cfg.minSpins.toLocaleString()} and ${cfg.maxSpins.toLocaleString()}. ` +
        `A simulation at the maximum takes on the order of a minute, so larger runs are rejected ` +
        `before they start so the server isn't tied up.`
      )
      return
    }
    setLoading(true); setError(null); setParSheet(null)
    try {
      const data = await fetchParSheet(n, parseFloat(stake))
      setParSheet(data)
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setLoading(false)
    }
  }

  useEnterKey(run, active && !loading)

  return (
    <div>
      <div className="controls">
        <label>
          Spins
          <input type="number" value={spins} min={cfg.minSpins} max={cfg.maxSpins} step="100000"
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

      {parSheet && <ParSheet data={parSheet} />}
    </div>
  )
}

function SequenceTab({ active }: { active: boolean }) {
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

  useEnterKey(run, active && !loading && !!sequence.trim())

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

function SettingsTab({ active }: { active: boolean }) {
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

  useEnterKey(load, active && !loading)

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
          <div className="help-item"><span className="help-term">Simulation</span><span className="help-desc">Run N spins in bulk and render the full par sheet: RTP, hold, volatility, median/variance, hit and win rates, payout and stake-multiplier distributions, per-symbol and per-bonus hit rates, and cascade-depth distribution. Press Enter in an input to run.</span></div>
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
        <h2>Symbols</h2>
        <div className="help-grid">
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Blue Gem">1</span>
              <span className="sym" title="Green Gem">2</span>
              <span className="sym" title="Yellow Gem">3</span>
              <span className="sym" title="Purple Gem">4</span>
              <span className="sym" title="Red Gem">5</span>
            </span>
            <span className="help-desc"><strong>Junior Tiles (1–5)</strong> — Blue, Green, Yellow, Purple, Red Gem. Lowest-paying standard symbols (blue border).</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Goblet">6</span>
              <span className="sym" title="Ring">7</span>
              <span className="sym" title="Hourglass">8</span>
              <span className="sym" title="Crown">9</span>
            </span>
            <span className="help-desc"><strong>Senior Tiles (6–9)</strong> — Goblet, Ring, Hourglass, Crown. Higher-paying standard symbols (gold border).</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title="Zeus">10</span>
            </span>
            <span className="help-desc"><strong>Zeus (10)</strong> — Scatter (red border). Pays anywhere on the screen and triggers the Free Spins bonus when enough land.</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-multiplier sym-id-11" title="Green Sphere Multiplier">
                <span className="sym-mul-id">11</span><span className="sym-mul-val">×5</span>
              </span>
              <span className="sym sym-multiplier sym-id-12" title="Blue Sphere Multiplier">
                <span className="sym-mul-id">12</span><span className="sym-mul-val">×8</span>
              </span>
              <span className="sym sym-multiplier sym-id-13" title="Purple Sphere Multiplier">
                <span className="sym-mul-id">13</span><span className="sym-mul-val">×20</span>
              </span>
              <span className="sym sym-multiplier sym-id-14" title="Red Sphere Multiplier">
                <span className="sym-mul-id">14</span><span className="sym-mul-val">×50</span>
              </span>
            </span>
            <span className="help-desc"><strong>Sphere Multipliers (11–14)</strong> — Green, Blue, Purple, Red. They do not form winning combinations; each carries a multiplier value shown as <code>×N</code> beneath its ID. All sphere values visible when the Reactor sequence ends are summed and applied to that sequence's total win.</span>
          </div>
        </div>
      </section>

      <section className="help-section">
        <h2>Grid Decorations</h2>
        <div className="help-grid">
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-id-9 sym-win" title="Winning symbol">9</span>
            </span>
            <span className="help-desc"><strong>Winning combination</strong> — cells that form a paying contact at this cascade level are outlined with a bright pulsing ring. Positions are taken from the level's <code>payoutData</code> contacts.</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-multiplier sym-id-14" title="Spawned multiplier">
                <span className="sym-mul-id">14</span><span className="sym-mul-val">×50</span>
              </span>
            </span>
            <span className="help-desc"><strong>Spawned multiplier</strong> — a sphere that landed on this spin/cascade, showing its rolled value <code>×N</code>. A <code>?</code> instead of a value means the value has not been resolved yet for that step.</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-multiplier sym-id-13 sym-held" title="Held multiplier">
                <span className="sym-mul-id">13</span><span className="sym-mul-val">×20</span><span className="sym-mul-held">held</span>
              </span>
            </span>
            <span className="help-desc"><strong>Held multiplier (carried over)</strong> — a sphere retained from a previous cascade. Rendered dimmed, with a dashed border and a <code>held</code> tag, to distinguish it from a sphere newly spawned on the current step.</span>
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
          <div className="help-item"><span className="help-term">singularPayout</span><span className="help-desc">Base win from the pay table for this contact size × stake, before the combined sphere multiplier is applied.</span></div>
          <div className="help-item"><span className="help-term">multipliedPayout</span><span className="help-desc">Final win for this contact after the combined sphere multiplier is applied. Equal to singularPayout until the multiplier is resolved at the last Reactor step of the sequence.</span></div>
          <div className="help-item"><span className="help-term">globalMultiplier</span><span className="help-desc">Combined multiplier applied across the whole contacts set — the sum of all sphere values on screen at the end of the sequence (1.0 when no spheres are present).</span></div>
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

      <section className="help-section">
        <h2>Bonuses</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">1 · Sphere Multiplier</span><span className="help-desc">Sphere symbols (11–14) spawn during spins and cascades; their combined value multiplies the sequence win. Each bonus is individually toggleable in the math config.</span></div>
          <div className="help-item"><span className="help-term">2 · Free Spins</span><span className="help-desc">Awarded when enough Zeus scatters land. A dedicated free-spins round with its own reels and a running multiplier.</span></div>
          <div className="help-item"><span className="help-term">3 · Retriggers</span><span className="help-desc">Additional free spins awarded by further scatters landing during the Free Spins round.</span></div>
          <div className="help-item"><span className="help-term">Par sheet</span><span className="help-desc">The Simulation tab reports per-bonus hit rate, RTP contribution and payout distribution for each enabled bonus (by its ID above). A disabled bonus is omitted.</span></div>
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
        {/* All tabs stay mounted; inactive ones are hidden so their state and any in-flight
            request (e.g. a running simulation) survive tab switches. */}
        <TabPanel active={tab === 'spin'}><SpinTab active={tab === 'spin'} /></TabPanel>
        <TabPanel active={tab === 'stats'}><StatsTab active={tab === 'stats'} /></TabPanel>
        <TabPanel active={tab === 'sequence'}><SequenceTab active={tab === 'sequence'} /></TabPanel>
        <TabPanel active={tab === 'settings'}><SettingsTab active={tab === 'settings'} /></TabPanel>
        <TabPanel active={tab === 'help'}><HelpTab /></TabPanel>
      </main>
    </div>
  )
}

function TabPanel({ active, children }: { active: boolean; children: ReactNode }) {
  return <div style={active ? undefined : { display: 'none' }}>{children}</div>
}
