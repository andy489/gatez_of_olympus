import { useState, useEffect, useRef } from 'react'
import type { ReactNode } from 'react'
import { fetchSettings, fetchSpin, fetchSequence, fetchParSheet, fetchSimConfig, fetchUiConfig } from './api'
import { useTranslation, LANG_META, flagsSupported } from './i18n'
import type { Lang, TFunction } from './i18n'
import { JsonView } from './JsonView'
import type {
  SettingsDto,
  SimulatorConfig,
  SlotGameDto,
  ParSheetDto,
  PredefinedSequenceResponse,
  SlotContactsDto,
  SlotContactDto,
  SlotMultiplierSpawnDto,
  SlotHeldMultiplierDto,
} from './types'
import './App.css'

type Tab = 'spin' | 'stats' | 'sequence' | 'settings' | 'help'

type Theme = 'light' | 'dark'

/**
 * Light/dark theme toggle (same pattern as the portfolio project): the chosen theme is written to
 * `document.documentElement[data-theme]`, persisted in localStorage, and the button swaps a sun/moon
 * icon. Initial theme = the user's stored choice; first-time visitors with no stored choice get the
 * server-configured default (GET /slot/ui-config, app.ui.default-theme in application.yaml), falling
 * back to light if that request fails.
 */
function useTheme(): [Theme, () => void] {
  // Whether a stored preference existed at first mount — captured before any effect writes one.
  const hadStoredPref = useRef(
    localStorage.getItem('theme') === 'light' || localStorage.getItem('theme') === 'dark'
  )

  const [theme, setTheme] = useState<Theme>(() => {
    const stored = localStorage.getItem('theme')
    return stored === 'light' || stored === 'dark' ? stored : 'light'
  })

  // For first-time visitors (no stored preference), adopt the server default once it loads.
  useEffect(() => {
    if (hadStoredPref.current) return
    let cancelled = false
    fetchUiConfig()
      .then(cfg => {
        if (!cancelled && (cfg.defaultTheme === 'light' || cfg.defaultTheme === 'dark')) {
          setTheme(cfg.defaultTheme)
        }
      })
      .catch(() => { /* keep the light fallback */ })
    return () => { cancelled = true }
  }, [])

  // Apply the attribute on every change. Persist only once the user has made an explicit choice
  // (hadStoredPref), so the async server default can still win for a genuine first-time visitor.
  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme)
    if (hadStoredPref.current) {
      localStorage.setItem('theme', theme)
    }
  }, [theme])

  const toggle = () => {
    hadStoredPref.current = true            // an explicit choice; persist from now on
    setTheme(t => {
      const next = t === 'light' ? 'dark' : 'light'
      localStorage.setItem('theme', next)
      return next
    })
  }
  return [theme, toggle]
}

function ThemeToggle() {
  const { t } = useTranslation()
  const [theme, toggle] = useTheme()
  const isLight = theme === 'light'
  const label = isLight ? t('theme.toDark') : t('theme.toLight')
  return (
    <button
      className="theme-toggle-btn"
      onClick={toggle}
      aria-label={label}
      title={label}
    >
      {isLight ? (
        // Moon — shown in light mode (action: switch to dark)
        <svg className="theme-icon" width="18" height="18" viewBox="0 0 24 24" fill="none"
          stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"
          aria-hidden="true">
          <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" />
        </svg>
      ) : (
        // Sun — shown in dark mode (action: switch to light)
        <svg className="theme-icon" width="18" height="18" viewBox="0 0 24 24" fill="none"
          stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"
          aria-hidden="true">
          <circle cx="12" cy="12" r="4" />
          <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
        </svg>
      )}
    </button>
  )
}

/**
 * Flag + code language switcher (🇬🇧 EN / 🇩🇪 DE / 🇵🇱 PL). Mirrors ThemeToggle's placement in the
 * header. The active language and the available list come from useTranslation() (localStorage +
 * the server ui-config). Options are limited to the languages the backend advertises.
 */
function LanguageSwitcher() {
  const { lang, setLang, available, t } = useTranslation()
  const [open, setOpen] = useState(false)
  const [showFlags] = useState(flagsSupported)
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    function onDocClick(e: MouseEvent) {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false)
    }
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('mousedown', onDocClick)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onDocClick)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  const meta = LANG_META[lang]
  return (
    <div className="lang-switch" ref={ref}>
      <button
        className="lang-switch-btn"
        onClick={() => setOpen(o => !o)}
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-label={t('lang.switchLabel')}
        title={t('lang.switchLabel')}
      >
        {showFlags && <span className="lang-flag" aria-hidden="true">{meta.flag}</span>}
        <span className="lang-code">{meta.code}</span>
        <svg className="lang-caret" aria-hidden="true" width="10" height="10" viewBox="0 0 10 10" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <polyline points="2,3.5 5,6.5 8,3.5" />
        </svg>
      </button>
      {open && (
        <ul className="lang-menu" role="listbox">
          {available.map((l: Lang) => (
            <li key={l} role="option" aria-selected={l === lang}>
              <button
                className={`lang-option ${l === lang ? 'active' : ''}`}
                onClick={() => { setLang(l); setOpen(false) }}
              >
                {showFlags && <span className="lang-flag" aria-hidden="true">{LANG_META[l].flag}</span>}
                <span className="lang-code">{LANG_META[l].code}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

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

type OddsType = 'linked' | 'jurisdictional'

function OddsBadge({ type }: { type: OddsType }) {
  const { t } = useTranslation()
  const label = type === 'linked' ? t('par.odds.linked') : t('par.odds.jurisdictional')
  const title = type === 'linked' ? t('par.odds.linked.title') : t('par.odds.jurisdictional.title')
  return (
    <span className={`par-odds-badge par-odds-badge--${type}`} title={title}>
      {type === 'linked' ? '⬡' : '◈'} {label}
    </span>
  )
}

function ParSectionTitle({ label, odds }: { label: string; odds: OddsType }) {
  return (
    <div className="par-section-title">
      <span>{label}</span>
      <OddsBadge type={odds} />
    </div>
  )
}

/** Short explanatory sentence rendered under a section title, for tables whose counting method
 *  is not obvious from the column headers alone. */
function ParSectionNote({ text }: { text: string }) {
  return <p className="par-section-note">{text}</p>
}

const PIE_COLORS = [
  '#f5c842', '#e8743b', '#d13b3b', '#c0417a', '#8e44ad',
  '#4a6fd9', '#2ab7c4', '#3a9d5d', '#b5892a', '#6b7a99',
]
const PIE_REELS_COLOR = '#55607a'
const PIE_HOLD_COLOR = '#2a3142'

// ── Reference example sequences (Sequence tab) ──────────────────────────────────
// Captured by the SequenceGenerator test (src/test/.../SequenceGenerator.java): it scans fixed
// seeds, scores each spin against a scenario, and records the exact RNG draw stream of the best
// match — which replays the spin deterministically. Regenerate these if the math config changes.
// `key` indexes the title/description/stats strings in the i18n dictionaries (sequence.ex.<key>.*);
// `sequence` is the deterministic draw stream (data, not translated).
type SequenceExample = { key: string; sequence: string }
const SEQUENCE_EXAMPLES: SequenceExample[] = [
  {
    key: 'big',
    sequence: '10,74,70,91,16,48,55,0,0,0,0,0,0,0,6,57,107,2,177,163,54,0,0,0,0,1,1,0,0,0,0,7,155,86,22,3,98,4,0,0,0,0,1,1,0,1,0,0,11,116,23,21,167,44,62,0,1,0,3,0,0,0,0,1,0,0,0,0',
  },
  {
    key: 'fsNoRetrig',
    sequence: '14,58,79,57,79,13,176,0,0,0,0,0,0,4,0,4,0,2,0,2,0,0,2,141,66,68,60,26,57,1,0,0,1,1,0,0,3,0,0,0,0,0,7,24,34,5,24,78,160,0,0,0,0,0,0,0,6,13,79,32,12,32,46,0,0,0,0,0,0,0,6,4,7,27,66,149,64,0,2,0,0,3,0,0,0,0,0,15,26,177,177,121,78,43,0,0,0,0,0,0,0,4,20,40,99,100,47,12,0,0,2,4,0,0,1,0,1,0,0,0,0,2,57,101,60,1,47,140,0,0,0,0,0,0,0,16,80,132,97,154,126,120,0,0,0,0,0,0,0,4,30,87,94,97,98,100,0,0,0,0,0,0,0,9,135,12,147,20,89,88,0,0,1,0,0,0,0,1,113,89,18,27,43,65,0,0,0,0,0,0,0,18,62,78,49,170,109,76,0,0,0,0,0,0,1,5,0,18,103,8,116,168,175,40,0,1,3,0,1,0,0,0,0,0,7,137,45,106,92,82,103,0,0,0,0,2,1,0,0,2,0,0,0,0,9,106,109,38,34,13,15,0,0,0,0,0,0,0,20,182,152,143,111,2,162,0,0,0,0,0,0,0,8,43,90,127,11,60,103,0,2,0,0,0,0,0,0,0,0,7,70,60,123,20,133,87,0,0,0,1,1,0,0,0,0,0,2,122,147,16,68,57,12,1,1,1,0,0,0,0,0,1,3,0,0,0,14,67,85,55,48,53,43,0,0,0,0,0,0,0,18,137,44,65,33,163,73,0,0,0,0,0,0,0,19,136,53,8,86,177,155,0,0,0,0,0,0,0,6,17,61,96,100,165,48,0,0,0,0,0,0,0,5,54,14,28,127,126,64,0,0,0,0,0,0,0,18,95,28,50,122,116,110,0,2,0,0,0,0,0,1,87,79,88,30,164,22,0,0,0,0,0,0,0,16,43,43,58,41,88,46,0,0,0,0,0,0,0,10,92,24,20,159,5,72,0,0,0,0,0,0,0,7,109,33,90,8,73,121,0,0,0,0,0,0,0,5,35,28,36,21,60,67,0,0,0,0,0,0,1,4,1,10,42,69,58,66,13,92,0,0,0,0,0,0,0,11,76,43,153,141,67,10,0,0,0,0,0,0,0,17,126,49,18,42,103,116,0,1,0,0,1,0,0,2,0,0,2,0,0,2,0,0,5,86,46,111,138,88,68,1,0,0,1,0,0,0,0,0,0',
  },
  {
    key: 'fsRetrig',
    sequence: '7,85,33,50,73,114,156,0,0,0,0,0,0,0,1,91,6,9,12,53,127,0,0,0,0,0,0,1,4,1,17,117,105,22,107,18,93,0,0,0,0,0,0,5,0,0,3,3,0,2,0,1,0,1,12,9,114,112,109,30,43,0,0,0,2,1,0,0,3,0,3,1,4,0,0,0,0,0,95,74,18,94,1,99,0,0,0,0,0,0,0,7,169,60,63,87,92,132,0,0,0,0,0,0,0,10,19,18,48,62,1,66,0,0,1,0,1,0,0,11,59,50,40,174,117,47,0,0,0,1,0,1,0,4,14,56,141,50,51,72,0,0,0,0,1,0,0,0,1,1,0,0,0,9,28,179,84,115,33,69,0,0,0,0,0,0,0,13,96,70,102,102,7,188,0,0,0,0,0,0,0,4,33,145,20,30,17,19,0,0,0,0,0,0,0,3,7,8,47,101,53,51,0,0,0,0,0,0,0,7,123,11,72,16,132,172,0,0,0,0,0,0,0,3,130,27,21,101,87,22,0,0,0,0,0,0,0,7,78,77,35,31,143,76,0,0,1,3,0,1,0,0,0,1,3,4,10,6,35,158,42,60,85,0,0,0,0,0,0,0,4,34,69,136,149,87,80,0,0,0,0,0,0,0,18,134,80,24,181,171,132,1,0,0,1,0,0,0,0,0,0,14,155,30,56,103,6,116,0,0,0,0,0,0,2,5,2,3,0,19,179,103,27,55,32,28,0,0,2,0,0,1,0,0,1,0,1,0,4,2,0,0,0,0,2,0,1,0,0,9,90,152,38,129,122,7,0,0,0,0,0,0,0,8,15,56,13,64,27,6,0,0,0,0,0,0,1,4,1,4,30,47,135,13,39,94,0,0,2,0,0,3,0,0,0,0,9,12,139,23,31,52,43,0,0,0,0,1,3,0,1,0,0,0,96,90,61,163,157,43,0,0,0,0,0,0,0,4,68,162,46,130,46,86,0,0,0,0,0,0,0,6,61,125,12,75,15,46,0,0,0,0,0,0,0,2,88,154,82,61,30,64,0,0,0,0,0,0,0,10,84,131,123,103,123,91,0,0,1,0,0,3,0,0,0,0,0,95,50,13,116,104,52,0,0,0,0,0,0,0,2,42,30,101,28,38,110,0,0,0,0,0,0,0,1,52,77,33,31,109,103,0,1,4,0,1,0,0,0,0,0,8,5,146,75,111,28,9,0,0,0,0,0,0,0',
  },
  {
    key: 'scatterStack',
    sequence: '14,58,79,57,79,13,176,0,0,0,0,0,0,2,0,4,3,0,14,57,30,37,82,0,16,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0',
  },
]

function fmtPct(v: number, dp = 2): string {
  return (v * 100).toFixed(dp) + '%'
}

/** "1 in X spins" display: X rounded to a whole number. Null → em dash. */
function fmtOneInX(v: number | null | undefined): string {
  return v != null ? '1 / ' + Math.round(v).toLocaleString() : '—'
}

/**
 * Group a stake string's integer part with thousands separators for DISPLAY, preserving the decimal
 * part (and a trailing "." mid-typing) exactly as entered — e.g. "1000.5" → "1,000.5", "100." → "100.".
 * Mirrors how the spins input shows grouped digits, but keeps the fractional part intact. Empty → "".
 */
function groupStakeDisplay(raw: string): string {
  if (raw === '') return ''
  const [intPart, ...rest] = raw.split('.')
  const grouped = intPart === '' ? '' : Number(intPart).toLocaleString('en-US')
  // Re-join at most one decimal point; keep whatever digits/empty the user has typed after it.
  return rest.length > 0 ? `${grouped || '0'}.${rest.join('')}` : grouped
}

/** Strip grouping/invalid chars from a typed stake, keeping digits and a single decimal point. */
function normalizeStakeInput(input: string): string {
  const cleaned = input.replace(/[^\d.]/g, '')
  const firstDot = cleaned.indexOf('.')
  if (firstDot === -1) return cleaned
  // Keep the first dot; drop any further dots.
  return cleaned.slice(0, firstDot + 1) + cleaned.slice(firstDot + 1).replace(/\./g, '')
}

/**
 * The fixed allowed stake ladder (mirrors the backend AllowedBetSizeValidator.ALLOWED — a regulator-
 * defined list). ArrowUp/ArrowDown on the stake input step between these values rather than by a flat
 * increment, so the stake is always a valid bet size.
 */
const ALLOWED_STAKES = [
  0.20, 0.40, 0.60, 0.80, 1.00,
  2.00, 3.00, 4.00, 5.00, 6.00, 7.00, 8.00, 9.00, 10.00,
  12.00, 14.00, 16.00, 18.00, 20.00,
  30.00, 40.00, 50.00, 60.00, 70.00, 80.00, 90.00, 100.00,
  120.00, 140.00, 160.00, 180.00, 200.00,
]

/**
 * Next allowed stake in the given direction (+1 = up, -1 = down) relative to the current string value.
 * Snaps an off-ladder or empty value to the nearest sensible rung, then returns a 2dp string. Clamps at
 * the ends of the ladder.
 */
function stepStake(current: string, direction: 1 | -1): string {
  const value = parseFloat(current)
  const ladder = ALLOWED_STAKES
  if (!Number.isFinite(value)) {
    return (direction > 0 ? ladder[0] : ladder[ladder.length - 1]).toFixed(2)
  }
  if (direction > 0) {
    const next = ladder.find(s => s > value + 1e-9)
    return (next ?? ladder[ladder.length - 1]).toFixed(2)
  }
  const prev = [...ladder].reverse().find(s => s < value - 1e-9)
  return (prev ?? ladder[0]).toFixed(2)
}

/**
 * Shared stake field: shows the stake grouped with thousands separators (like the spins input) and
 * steps through the allowed-stake ladder on ArrowUp/ArrowDown. Stores a plain parseable numeric string.
 */
function StakeInput({ stake, setStake, label }: { stake: string; setStake: (s: string) => void; label: string }) {
  return (
    <label>
      {label}
      <input
        type="text"
        inputMode="decimal"
        value={groupStakeDisplay(stake)}
        onChange={e => setStake(normalizeStakeInput(e.target.value))}
        onKeyDown={e => {
          if (e.key === 'ArrowUp') { e.preventDefault(); setStake(stepStake(stake, 1)) }
          else if (e.key === 'ArrowDown') { e.preventDefault(); setStake(stepStake(stake, -1)) }
        }}
      />
    </label>
  )
}



/**
 * Origin for API curl examples. In dev the Vite server (:5173) proxies /slot to Spring on :8080, so a
 * copy-paste curl must target the Spring backend directly, not the Vite proxy. In a same-origin deploy
 * (Spring serves the built frontend) window.location.origin is already correct.
 */
function apiOrigin(): string {
  if (typeof window === 'undefined') return 'http://localhost:8080'
  const { protocol, hostname, origin } = window.location
  if (hostname === 'localhost' || hostname === '127.0.0.1') {
    return `${protocol}//${hostname}:8080`
  }
  return origin
}

/** API hint: the raw GET URL (open in browser) and the equivalent curl, each with a copy button. */
function CurlHint({ url }: { url: string }) {
  const { t } = useTranslation()
  const [copied, setCopied] = useState<'url' | 'curl' | null>(null)
  const curl = `curl "${url}"`
  async function copy(text: string, which: 'url' | 'curl') {
    try {
      await navigator.clipboard.writeText(text)
      setCopied(which)
      setTimeout(() => setCopied(null), 1500)
    } catch { /* clipboard unavailable: no-op */ }
  }
  return (
    <>
      <span className="sim-hint-item sim-hint-item-block sim-hint-curl">
        <span className="sim-hint-curl-label">{t('common.browser')}</span>
        <a className="sim-hint-link" href={url} target="_blank" rel="noopener noreferrer">{url}</a>
        <button type="button" className="sim-hint-copy" onClick={() => copy(url, 'url')}
                title={t('common.copy')} aria-label={t('common.copy')}>
          {copied === 'url' ? t('common.copied') : t('common.copy')}
        </button>
      </span>
      <span className="sim-hint-item sim-hint-item-block sim-hint-curl">
        <span className="sim-hint-curl-label">{t('common.curl')}</span>
        <code>{curl}</code>
        <button type="button" className="sim-hint-copy" onClick={() => copy(curl, 'curl')}
                title={t('common.copy')} aria-label={t('common.copy')}>
          {copied === 'curl' ? t('common.copied') : t('common.copy')}
        </button>
      </span>
    </>
  )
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

function PieChart({ title, slices, showTotal = false }: { title: string; slices: PieSlice[]; showTotal?: boolean }) {
  const total = slices.reduce((s, x) => s + x.value, 0)
  const size = 170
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
          {showTotal && (
            <div className="par-legend-row par-legend-total">
              <span className="par-legend-swatch" style={{ background: 'transparent' }} />
              <span className="par-legend-label">Total</span>
              <span className="par-legend-val">{fmtPct(total)}</span>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}

/**
 * Log-scaled bar widths (%) for a set of values, aligned 1:1 with the table rows they annotate.
 * Positive values map from the smallest to the largest onto [floorPct..100]; non-positive -> 0.
 * This lets a histogram live as an inline table column so each bar sits on its data's own row.
 */
function logBarWidths(values: number[], floorPct = 8): number[] {
  const positives = values.filter(v => v > 0)
  if (positives.length === 0) return values.map(() => 0)
  const logMax = Math.log10(Math.max(...positives))
  const logMin = Math.log10(Math.min(...positives))
  const span = logMax - logMin
  return values.map(v => {
    if (v <= 0) return 0
    if (span <= 0) return 100
    return floorPct + ((Math.log10(v) - logMin) / span) * (100 - floorPct)
  })
}

/** One inline histogram cell: a track + log-scaled fill, for embedding as a table column. */
function HistCell({ width }: { width: number }) {
  return (
    <td className="par-td-hist">
      <div className="par-hist-track">
        <div className="par-hist-fill" style={{ width: width + '%' }} />
      </div>
    </td>
  )
}

function ParSheet({ data }: { data: ParSheetDto }) {
  const { t } = useTranslation()
  function downloadPdf() {
    window.print()
  }

  // RTP pie order: Hold first, then Reels, then the bonus slices. Colors are assigned by role
  // (Hold/Reels fixed; bonuses indexed in their own order) so they stay stable under the reorder.
  // Note: s.label values ('Hold'/'Reels'/bonus names) are backend data keys used for filtering;
  // the displayed Hold/Reels labels are localized at render time.
  const rtpHold = data.rtpDistribution.filter(s => s.label === 'Hold')
  const rtpReels = data.rtpDistribution.filter(s => s.label === 'Reels')
  const rtpBonuses = data.rtpDistribution.filter(s => s.label !== 'Hold' && s.label !== 'Reels')
  const rtpSlices: PieSlice[] = [
    ...rtpHold.map(s => ({ label: t('par.hold'), value: s.value, color: PIE_HOLD_COLOR })),
    ...rtpReels.map(s => ({ label: t('par.reels'), value: s.value, color: PIE_REELS_COLOR })),
    ...rtpBonuses.map((s, i) => ({ label: s.label, value: s.value, color: PIE_COLORS[i % PIE_COLORS.length] })),
  ]

  // Stake-multiplier pie: Hold on top, then each paying bucket by RTP contribution.
  // The 0x (no-win) bucket is excluded — it contributes no money, so it has no slice.
  const smSlices: PieSlice[] = [
    { label: t('par.hold'), value: Math.max(data.hold, 0), color: PIE_HOLD_COLOR },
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
        {t('par.download')}
      </button>

      <div className="par-sheet" id="par-sheet-root">
        {/* Title */}
        <div className="par-header">
          <div className="par-game-name">{data.gameName}</div>
          <div className="par-subtitle">{t('par.subtitle')}</div>
          <div className="par-meta-row">
            <span>{t('par.meta.slotId')}: <strong>{data.slotId}</strong></span>
            <span>{t('par.meta.version')}: <strong>{data.version}</strong></span>
            <span>{t('par.meta.strategy')}: <strong>{data.strategy}</strong></span>
            <span>{t('par.meta.avalanche')}: <strong>{data.avalancheMode}</strong></span>
            <span>{t('par.meta.grid')}: <strong>{data.gridDim?.join(' × ')}</strong></span>
            <span>{t('par.meta.minMatch')}: <strong>{data.minMatch}</strong></span>
          </div>
          <div className="par-meta-row par-meta-secondary">
            <span>{t('par.meta.generated')}: <strong>{data.generatedAt}</strong></span>
            <span>{t('par.meta.spins')}: <strong>{data.iterations.toLocaleString()}</strong></span>
            <span>{t('par.meta.stake')}: <strong>{data.stake}</strong></span>
            <span>{t('par.meta.time')}: <strong>{data.timeElapsed}</strong></span>
          </div>
        </div>

        {/* Overall statistics */}
        <ParSectionTitle label={t('par.overall')} odds="jurisdictional" />
        <table className="par-table par-stats-table">
          <tbody>
            <tr><td className="par-td-label">{t('par.rtp')}</td><td className="par-td-val par-highlight">{fmtPct(data.rtp, 4)}</td>
                <td className="par-td-label">{t('par.hold')}</td><td className="par-td-val">{fmtPct(data.hold, 4)}</td></tr>
            <tr><td className="par-td-label">{t('par.rtpStdDev')}</td><td className="par-td-val">{data.stdDev}</td>
                <td className="par-td-label">{t('par.volatilityIndex')}</td><td className="par-td-val par-highlight">{t('par.volatilityOf', { label: data.volatilityLabel, index: data.volatilityIndex })}</td></tr>
            <tr><td className="par-td-label">{t('par.winMedian')}</td><td className="par-td-val" title={t('par.winMedian.title')}>{data.median}</td>
                <td className="par-td-label">{t('par.variance')}</td><td className="par-td-val">{data.variance}</td></tr>
            <tr><td className="par-td-label">{t('par.hitRate')}</td><td className="par-td-val">{fmtPct(data.hitRate, 4)}</td>
                <td className="par-td-label">{t('par.avgHitPayout')}</td><td className="par-td-val">{data.averageHitPayout}×</td></tr>
            <tr><td className="par-td-label">{t('par.winRate')}</td><td className="par-td-val">{fmtPct(data.winRate, 4)}</td>
                <td className="par-td-label">{t('par.avgWinPayout')}</td><td className="par-td-val">{data.averageWinPayout}×</td></tr>
            <tr><td className="par-td-label">{t('par.maxStakeMult')}</td><td className="par-td-val par-highlight">{data.maxStakeMultiplier}×</td>
                <td className="par-td-label"></td><td className="par-td-val"></td></tr>
          </tbody>
        </table>

        {/* Pie charts */}
        <ParSectionTitle label={t('par.distCharts')} odds="jurisdictional" />
        <div className="par-pie-grid">
          <PieChart title={t('par.rtpDistribution')} slices={rtpSlices} showTotal />
          <PieChart title={t('par.smDistribution')} slices={smSlices} />
        </div>

        {/* Payout distribution bar chart */}
        <ParSectionTitle label={t('par.payoutVsStake')} odds="jurisdictional" />
        {(() => {
          const widths = logBarWidths(data.payoutDistribution.map(b => b.hitRate))
          return (
          <table className="par-table">
            <thead>
              <tr><th className="par-th">{t('par.intervalStake')}</th><th className="par-th">{t('par.hits')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th" title={t('par.hitRateLog.title')}>{t('par.hitRateLog')}</th></tr>
            </thead>
            <tbody>
              {data.payoutDistribution.map((b, i) => (
                <tr key={i}>
                  <td className="par-td-label">{b.interval}</td>
                  <td className="par-td-payout">{b.hits.toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(b.hitRate, 5)}</td>
                  <HistCell width={widths[i]} />
                </tr>
              ))}
              <tr className="par-total-row">
                <td className="par-td-label">{t('common.total')}</td>
                <td className="par-td-payout">{data.payoutDistribution.reduce((s, b) => s + b.hits, 0).toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(data.payoutDistribution.reduce((s, b) => s + b.hitRate, 0), 5)}</td>
                <td className="par-td-hist"></td>
              </tr>
            </tbody>
          </table>
          )
        })()}

        {/* Stake multiplier interval hit rates */}
        <ParSectionTitle label={t('par.smIntervalHitRates')} odds="jurisdictional" />
        {(() => {
          // Exclude the 0x (no-win) bucket; show Hold on top instead.
          const paying = data.stakeMultiplierDistribution.filter(s => s.label !== '0x')
          return (
            <table className="par-table">
              <thead>
                <tr><th className="par-th">{t('par.interval')}</th><th className="par-th">{t('par.hits')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th">{t('par.rtpContribution')}</th></tr>
              </thead>
              <tbody>
                <tr>
                  <td className="par-td-label">{t('par.hold')}</td>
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
                  <td className="par-td-label">{t('common.total')}</td>
                  <td className="par-td-payout">{paying.reduce((s, x) => s + x.hits, 0).toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(paying.reduce((s, x) => s + x.hitRate, 0), 5)}</td>
                  <td className="par-td-payout">{fmtPct(Math.max(data.hold, 0) + paying.reduce((s, x) => s + x.rtpContribution, 0), 4)}</td>
                </tr>
              </tbody>
            </table>
          )
        })()}

        {/* Bonus statistics */}
        <ParSectionTitle label={t('par.bonusStats')} odds="linked" />
        <table className="par-table">
          <thead>
            <tr>
              <th className="par-th">{t('par.bonus')}</th><th className="par-th">{t('par.hits')}</th>
              <th className="par-th">{t('par.hitRateCol')}</th><th className="par-th">{t('par.oneInX')}</th>
              <th className="par-th">{t('par.rtpContribution')}</th>
              <th className="par-th">{t('par.avgStakeMult')}</th><th className="par-th" title={t('par.medianStakeMult.title')}>{t('par.medianStakeMult')}</th>
            </tr>
          </thead>
          <tbody>
            {data.bonusStats.map((b, i) => (
              <tr key={i} className="par-bonus-row">
                <td className="par-td-bonus">{b.bonusName} <span className="par-bonus-id">#{b.bonusId}</span></td>
                <td className="par-td-payout">{b.hits.toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(b.hitRate, 5)}</td>
                <td className="par-td-payout">{fmtOneInX(b.oneInX)}</td>
                <td className="par-td-payout">{fmtPct(b.rtpContribution, 4)}</td>
                <td className="par-td-payout">{b.averageStakeMultiplier != null ? b.averageStakeMultiplier + '×' : '—'}</td>
                <td className="par-td-payout">{b.medianStakeMultiplier != null ? b.medianStakeMultiplier + '×' : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>

        {/* Per-bonus payout distributions */}
        {data.bonusStats.filter(b => b.payoutDistribution && b.payoutDistribution.length > 0).map((b, i) => {
          const widths = logBarWidths(b.payoutDistribution!.map(p => p.hitRate))
          return (
          <div key={i} className="par-bonus-block">
            <div className="par-bonus-header">
              <span className="par-bonus-name">{b.bonusName}</span>
              <span className="par-bonus-sub">{t('par.bonusPayoutSub')}</span>
              <OddsBadge type="linked" />
            </div>
            <table className="par-table">
              <thead>
                <tr><th className="par-th">{t('par.intervalStake')}</th><th className="par-th">{t('par.hits')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th" title={t('par.hitRateLog.title')}>{t('par.hitRateLog')}</th></tr>
              </thead>
              <tbody>
                {b.payoutDistribution!.map((p, j) => (
                  <tr key={j}>
                    <td className="par-td-label">{p.interval}</td>
                    <td className="par-td-payout">{p.hits.toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(p.hitRate, 5)}</td>
                    <HistCell width={widths[j]} />
                  </tr>
                ))}
                <tr className="par-total-row">
                  <td className="par-td-label">{t('common.total')}</td>
                  <td className="par-td-payout">{b.payoutDistribution!.reduce((s, p) => s + p.hits, 0).toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(b.payoutDistribution!.reduce((s, p) => s + p.hitRate, 0), 5)}</td>
                  <td className="par-td-hist"></td>
                </tr>
              </tbody>
            </table>
          </div>
          )
        })}

        {/* Locked multiplier distribution */}
        {data.lockedMultiplierDistribution.length > 0 && (
          <>
            <ParSectionTitle label={t('par.lockedPerSpin')} odds="linked" />
            <ParSectionNote text={t('par.lockedPerSpin.note')} />
            <table className="par-table">
              <thead>
                <tr><th className="par-th">{t('par.lockedMultipliers')}</th><th className="par-th">{t('par.hits')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th">{t('par.oneInX')}</th></tr>
              </thead>
              <tbody>
                {data.lockedMultiplierDistribution.map((r, i) => (
                  <tr key={i}>
                    <td className="par-td-label">{r.label}</td>
                    <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                    <td className="par-td-payout">{fmtOneInX(r.oneInX)}</td>
                  </tr>
                ))}
                <tr className="par-total-row">
                  <td className="par-td-label">{t('common.total')}</td>
                  <td className="par-td-payout">{data.lockedMultiplierDistribution.reduce((s, r) => s + r.hits, 0).toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(data.lockedMultiplierDistribution.reduce((s, r) => s + r.hitRate, 0), 5)}</td>
                  <td className="par-td-payout"></td>
                </tr>
              </tbody>
            </table>
          </>
        )}

        {/* Zeus (scatter) count distribution */}
        {data.scatterCountDistribution && data.scatterCountDistribution.length > 0 && (
          <>
            <ParSectionTitle label={t('par.zeusHitRates')} odds="jurisdictional" />
            <table className="par-table">
              <thead>
                <tr>
                  <th className="par-th">{t('par.zeusOnScreen')}</th>
                  <th className="par-th">{t('par.exactlyHits')}</th><th className="par-th">{t('par.exactlyHitRate')}</th><th className="par-th">{t('par.exactlyOneInX')}</th>
                  <th className="par-th">{t('par.atLeastHits')}</th><th className="par-th">{t('par.atLeastHitRate')}</th><th className="par-th">{t('par.atLeastOneInX')}</th>
                </tr>
              </thead>
              <tbody>
                {data.scatterCountDistribution.map((r, i) => (
                  <tr key={i} className={r.count >= 4 ? 'par-scatter-trigger-row' : undefined}>
                    <td className="par-td-label">{r.label}{r.count >= 4 ? <span className="par-trigger-tag">FS</span> : null}</td>
                    <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(r.hitRate, 6)}</td>
                    <td className="par-td-payout">{fmtOneInX(r.oneInX)}</td>
                    <td className="par-td-payout">{r.atLeastHits.toLocaleString()}</td>
                    <td className="par-td-payout">{fmtPct(r.atLeastHitRate, 6)}</td>
                    <td className="par-td-payout">{fmtOneInX(r.atLeastOneInX)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </>
        )}

        {/* Per-symbol hit rates */}
        <ParSectionTitle label={t('par.tileCombos')} odds="jurisdictional" />
        <ParSectionNote text={t('par.tileCombos.note')} />
        {(() => {
          // Log-scaled RTP bars: contributions span orders of magnitude, so a linear bar hides the
          // small ones. Map [min..max] positive RTP onto [8%..100%] via log10 (floor keeps tiny bars
          // visible); rows with zero/negative RTP render empty.
          const positives = data.symbolHitRates.map(r => r.rtpContribution).filter(v => v > 0)
          const logMax = positives.length ? Math.log10(Math.max(...positives)) : 0
          const logMin = positives.length ? Math.log10(Math.min(...positives)) : 0
          const span = logMax - logMin
          const barPct = (v: number) => {
            if (v <= 0) return 0
            if (span <= 0) return 100
            const tv = (Math.log10(v) - logMin) / span
            return 8 + tv * 92
          }
          // Zebra-stripe per TILE (symbolId), not per fixed row count: normal tiles have 4 interval
          // rows (8/10/12/16), Zeus has 4 (4/5/6/7+), so batches must track the symbolId change.
          let batch = -1
          let prevSym: number | null = null
          return (
        <table className="par-table">
          <thead>
            <tr>
              <th className="par-th">{t('par.tile')}</th><th className="par-th">{t('par.matchInterval')}</th><th className="par-th">{t('par.payout')}</th>
              <th className="par-th">{t('par.hits')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th">{t('par.rtpContribution')}</th>
              <th className="par-th" title={t('par.rtpShareLog.title')}>{t('par.rtpShareLog')}</th>
            </tr>
          </thead>
          <tbody>
            {data.symbolHitRates.map((r, i) => {
              if (r.symbolId !== prevSym) { batch++; prevSym = r.symbolId }
              return (
              <tr key={i} className={batch % 2 === 1 ? 'par-tile-batch-alt' : undefined}>
                <td className="par-td-sym">{r.symbolName} <span className="par-sym-id">#{r.symbolId}</span></td>
                <td className="par-td-payout">{r.matchInterval}</td>
                <td className="par-td-payout">{r.payout != null ? r.payout + '×' : '—'}</td>
                <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                <td className="par-td-payout">{fmtPct(r.rtpContribution, 4)}</td>
                <td className="par-td-hist">
                  <div className="par-hist-track">
                    <div className="par-hist-fill" style={{ width: barPct(r.rtpContribution) + '%' }} />
                  </div>
                </td>
              </tr>
              )
            })}
            <tr className="par-total-row">
              <td className="par-td-sym">{t('common.total')}</td>
              <td className="par-td-payout"></td>
              <td className="par-td-payout"></td>
              <td className="par-td-payout">{data.symbolHitRates.reduce((s, r) => s + r.hits, 0).toLocaleString()}</td>
              <td className="par-td-payout">{fmtPct(data.symbolHitRates.reduce((s, r) => s + r.hitRate, 0), 5)}</td>
              <td className="par-td-payout">{fmtPct(data.symbolHitRates.reduce((s, r) => s + r.rtpContribution, 0), 4)}</td>
              <td className="par-td-hist"></td>
            </tr>
          </tbody>
        </table>
          )
        })()}

        {/* Per-multiplier hit rates */}
        <ParSectionTitle label={t('par.multHitRates')} odds="linked" />
        <ParSectionNote text={t('par.multHitRates.note')} />
        <table className="par-table">
          <thead>
            <tr><th className="par-th">{t('par.sphere')}</th><th className="par-th">{t('par.multiplier')}</th><th className="par-th">{t('par.hits')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th">{t('par.oneInX')}</th></tr>
          </thead>
          <tbody>
            {data.multiplierHitRates.length === 0 ? (
              <tr><td className="par-td-label" colSpan={5}>{t('par.noMultiplier')}</td></tr>
            ) : (() => {
              // Zebra-stripe per SPHERE (symbolId): each sphere type has several value rows, so
              // batches track the symbolId change — same convention as Tile Combination Hit Rates.
              let batch = -1
              let prevSym: number | null = null
              return data.multiplierHitRates.map((r, i) => {
                if (r.symbolId !== prevSym) { batch++; prevSym = r.symbolId }
                return (
                <tr key={i} className={batch % 2 === 1 ? 'par-tile-batch-alt' : undefined}>
                  <td className="par-td-sym">{r.symbolName} <span className="par-sym-id">#{r.symbolId}</span></td>
                  <td className="par-td-payout">×{r.value}</td>
                  <td className="par-td-payout">{r.hits.toLocaleString()}</td>
                  <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                  <td className="par-td-payout">{fmtOneInX(r.oneInX)}</td>
                </tr>
                )
              })
            })()}
          </tbody>
        </table>

        {/* Winning combination × single-sphere multiplier hit rates */}
        <ParSectionTitle label={t('par.comboMultHitRates')} odds="linked" />
        <ParSectionNote text={t('par.comboMultHitRates.note')} />
        {data.symbolMultiplierHitRates.length === 0 ? (
          <table className="par-table">
            <tbody><tr><td className="par-td-label" colSpan={5}>{t('par.noMultiplier')}</td></tr></tbody>
          </table>
        ) : (() => {
          // Two side-by-side sub-tables, interleaved: reading left→right then down follows the
          // natural row order (row 0 → left, row 1 → right, row 2 → left, …). Zebra-striping is
          // driven by each combo's GLOBAL batch index (computed over the full list, not per column)
          // so the same combination stripes identically in both columns and the rows stay aligned.
          const rows = data.symbolMultiplierHitRates
          const comboKeyOf = (r: typeof rows[number]) => `${r.symbolId}-${r.matchSize}`
          const batchOf = new Map<string, number>()
          let batch = -1
          let prevKey: string | null = null
          const stripe = rows.map(r => {
            const key = comboKeyOf(r)
            if (key !== prevKey) { batch++; prevKey = key; batchOf.set(key, batch) }
            return batchOf.get(key)! % 2 === 1
          })
          const left: Array<{ r: typeof rows[number]; i: number }> = []
          const right: Array<{ r: typeof rows[number]; i: number }> = []
          rows.forEach((r, i) => (i % 2 === 0 ? left : right).push({ r, i }))
          const renderColumn = (colRows: Array<{ r: typeof rows[number]; i: number }>) => (
            <table className="par-table par-table--half">
              <thead>
                <tr><th className="par-th">{t('par.tile')}</th><th className="par-th">{t('par.matchInterval')}</th><th className="par-th">{t('par.multShort')}</th><th className="par-th">{t('par.hitRateCol')}</th><th className="par-th">{t('par.oneInX')}</th></tr>
              </thead>
              <tbody>
                {colRows.map(({ r, i }) => (
                  <tr key={i} className={stripe[i] ? 'par-tile-batch-alt' : undefined}>
                    <td className="par-td-sym">{r.symbolName} <span className="par-sym-id">#{r.symbolId}</span></td>
                    <td className="par-td-payout">{r.matchInterval}</td>
                    <td className="par-td-payout">×{r.multiplierValue}</td>
                    <td className="par-td-payout">{fmtPct(r.hitRate, 5)}</td>
                    <td className="par-td-payout">{fmtOneInX(r.oneInX)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )
          return (
            <div className="par-table-twocol">
              {renderColumn(left)}
              {right.length > 0 && renderColumn(right)}
            </div>
          )
        })()}

        {/* Cascade level distribution */}
        <ParSectionTitle label={t('par.cascadeLevelDist')} odds="linked" />
        <table className="par-table">
          <thead>
            <tr><th className="par-th">{t('par.level')}</th><th className="par-th">{t('par.levelHits')}</th><th className="par-th">{t('par.spinsReaching')}</th><th className="par-th">{t('par.pReached')}</th></tr>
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
          <span>{data.gameName} · {t('par.subtitle')} · {data.generatedAt}</span>
          <span>{t('par.footerSim', { spins: data.iterations.toLocaleString(), stake: data.stake })}</span>
        </div>
      </div>
    </div>
  )
}


function SymbolId({ id, win, multiplierValue, held, locked }: { id: number; win?: boolean; multiplierValue?: number; held?: boolean; locked?: boolean }) {
  const { t } = useTranslation()
  const isMultiplier = id >= 11 && id <= 14
  const name = t(`symbols.${id}`)
  return (
    <span className={`sym sym-id-${id}${win ? ' sym-win' : ''}${isMultiplier ? ' sym-multiplier' : ''}${held ? ' sym-held' : ''}${locked ? ' sym-locked' : ''}`} title={name || String(id)}>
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

function Grid({ grid, winCells, multiplierCells, heldMultiplierCells, lockedCells }: { grid: number[][]; winCells?: Set<string>; multiplierCells?: Map<string, number>; heldMultiplierCells?: Map<string, number>; lockedCells?: Set<string> }) {
  const { t } = useTranslation()
  const reels = grid.length
  const rows = grid[0]?.length ?? 0
  return (
    <div className="grid-wrap">
      <div className="grid" style={{ gridTemplateColumns: `repeat(${reels}, 1fr)` }}>
        {Array.from({ length: rows }, (_, row) =>
          Array.from({ length: reels }, (_, reel) => {
            const key = `${reel}-${row}`
            const isHeld = heldMultiplierCells?.has(key)
            const isLocked = lockedCells?.has(key)
            const value = multiplierCells?.get(key) ?? heldMultiplierCells?.get(key)
            return (
              <SymbolId key={key} id={grid[reel][row]} win={winCells?.has(key)} multiplierValue={value} held={isHeld} locked={isLocked} />
            )
          })
        )}
      </div>
      <div className="grid-legend">{t('grid.dims', { reels, rows })}</div>
    </div>
  )
}

/**
 * Winning-combination panel shown beside the grid in structured view. Lists each paying contact on
 * this screen — the symbol, how many landed, and the win it paid — so wins are explicit even when the
 * pulsing cell glow is easy to miss. Reads the same `contacts` the glow is derived from. Empty when
 * the screen has no win (a non-winning cascade or settled final screen).
 */
function WinCombos({ combos }: { combos: SlotContactDto[] }) {
  const { t } = useTranslation()
  return (
    <div className="win-combos">
      <div className="win-combos-title">{t('cascade.winCombos')}</div>
      {combos.length === 0 ? (
        <div className="win-combos-empty">{t('cascade.winCombos.none')}</div>
      ) : (
        <ul className="win-combos-list">
          {combos.map((c, i) => {
            const payout = c.multipliedPayout ?? c.singularPayout ?? c.winAmount ?? 0
            return (
              <li key={i} className="win-combo">
                <SymbolId id={c.payoutSymbolId} />
                <span className="win-combo-count">× {c.contactSize}</span>
                <span className="win-combo-pay"><strong>{payout.toFixed(2)}</strong></span>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}

/**
 * Engine recursion-level bands → human badge label.
 * Base game: level 0 = "Base Spin", 1,2,… = "Cascade N" (Reactor reactions).
 * Free spins: the band starts at FREE_SPINS_RECURSION_BASE (1000) — level 1000 is the free-spin main
 * screen ("Free Spin"), and 1001,1002,… are that free spin's reactions ("Free Spin · Cascade N").
 */
const FREE_SPINS_RECURSION_BASE = 1000

function cascadeBadgeLabel(node: SlotGameDto, t: TFunction): string {
  const recursionLevel = node.recursionLevel
  if (recursionLevel >= FREE_SPINS_RECURSION_BASE) {
    const fsDepth = recursionLevel - FREE_SPINS_RECURSION_BASE
    if (fsDepth === 0) {
      // Free-spin main screen: show its ordinal within the session (e.g. "Free Spin 3/15").
      return node.freeSpinNum != null && node.freeSpinsTotal != null
        ? t('cascade.freeSpinN', { n: node.freeSpinNum, total: node.freeSpinsTotal })
        : t('cascade.freeSpin')
    }
    return t('cascade.freeSpinCascade', { n: fsDepth })
  }
  return recursionLevel === 0 ? t('cascade.baseSpin') : t('cascade.cascadeN', { n: recursionLevel })
}

function CascadeCard({ node, index, isLast, sequenceTotal }: { node: SlotGameDto; index: number; isLast?: boolean; sequenceTotal?: number }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(index === 0)
  const [rawMode, setRawMode] = useState(false)
  const [payoutOpen, setPayoutOpen] = useState(false)

  const winCells = new Set<string>()
  const winCombos: SlotContactDto[] = []
  for (const entry of node.payoutData ?? []) {
    if (entry.type !== 'contacts') continue
    for (const contact of (entry as SlotContactsDto).contacts ?? []) {
      winCombos.push(contact)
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

  // Locked (held) tiles carried from the previous cascade. In REROLL mode the engine keeps every
  // surviving (non-winning) symbol in the node's slotGameStickyData and only re-draws the exploded
  // cells — so each sticky cell is a tile that was LOCKED into place from a prior cascade, not freshly
  // drawn on this screen. We mark all of them. Spheres additionally carry their held ×N value so the
  // grid can show the "held" multiplier tag (the engine only sometimes emits an explicit
  // `held_multipliers` payout entry, so sticky data is the reliable source).
  const lockedCells = new Set<string>()
  const heldMultiplierCells = new Map<string, number>()
  const sticky = node.slotGameStickyData
  if (sticky?.stickyReels && sticky.stickyPos && sticky.stickyTileIds) {
    sticky.stickyReels.forEach((reel, i) => {
      const key = `${reel}-${sticky.stickyPos![i]}`
      if (multiplierCells.has(key)) return            // freshly spawned here → not a carried-over lock
      lockedCells.add(key)
      const tileId = sticky.stickyTileIds![i]
      if (tileId != null && tileId >= 11 && tileId <= 14) {   // a held sphere → keep its value for the tag
        heldMultiplierCells.set(key, sticky.stickyMultiplierValues?.[i] ?? 0)
      }
    })
  }
  for (const entry of node.payoutData ?? []) {
    if (entry.type !== 'held_multipliers') continue
    const held = entry as SlotHeldMultiplierDto
    held.reels?.forEach((reel, i) => {
      const key = `${reel}-${held.positions[i]}`
      if (multiplierCells.has(key)) return
      lockedCells.add(key)
      heldMultiplierCells.set(key, held.values[i])
    })
  }

  return (
    <div className={`card cascade-card ${open ? 'open' : ''}`}>
      <button className="card-header" onClick={() => setOpen(o => !o)}>
        <span className="badge">{cascadeBadgeLabel(node, t)}</span>
        <span className="spin-num">{t('cascade.spin', { n: node.spinNum, total: node.totalSpins })}</span>
        <span className="win-label">{t('cascade.win')} <strong>{node.winAmount.toFixed(2)}</strong></span>
        <span className="win-label">{t('cascade.accumulated')} <strong>{node.accumulatedWinAmount.toFixed(2)}</strong></span>
        {(() => {
          const isFs = node.recursionLevel >= FREE_SPINS_RECURSION_BASE
          // Accumulated multiplier: 0 (or absent) means "no boost", shown as the default ×1.
          const mult = node.slotGameStickyData?.accumulatedMultiplier ?? 0
          const display = mult > 0 ? mult : 1
          return <span className={`win-label mult ${isFs ? 'mult-fs' : 'mult-base'}`}>{t('cascade.accumulatedMult')} <strong>×{display}</strong></span>
        })()}
        {node.totalWinAfterMultipliers != null && (
          <span className="win-label total mult-after">{t('cascade.afterMult')} <strong>{node.totalWinAfterMultipliers.toFixed(2)}</strong></span>
        )}
        {isLast && index !== 0 && sequenceTotal != null && (
          <span className="win-label total">{t('cascade.cumulative')} <strong>{sequenceTotal.toFixed(2)}</strong></span>
        )}
        {index === 0 && (
          <span className="win-label total">{t('cascade.totalPayout')} <strong>{node.cumulativeWinAmount.toFixed(2)}</strong></span>
        )}
        <span className="chevron">{open ? '▾' : '▸'}</span>
      </button>

      {open && (
        <div className="card-body">
          <button className="btn-raw-json" onClick={() => setRawMode(m => !m)}>
            {rawMode ? t('common.structuredView') : t('common.rawJson')}
          </button>

          {rawMode ? (
            <JsonView data={node} raw />
          ) : (
            <>
              <div className="grid-and-wins">
                <Grid grid={node.grid} winCells={winCells} multiplierCells={multiplierCells} heldMultiplierCells={heldMultiplierCells} lockedCells={lockedCells} />
                <WinCombos combos={winCombos} />
              </div>

              <div className="meta-row">
                <span><strong>{t('cascade.reelSetIndex')}</strong> {node.reelsSetIndex ?? '—'}</span>
                <span><strong>{t('cascade.stopPositions')}</strong> [{node.reelStopPositions?.join(', ')}]</span>
              </div>

              <button className="toggle-btn" onClick={() => setPayoutOpen(o => !o)}>
                {payoutOpen ? '▾' : '▸'} {t('cascade.payoutData', { n: node.payoutData?.length ?? 0 })}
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
  const { t } = useTranslation()
  const root = result[0]
  return (
    <div className="summary-bar">
      <span>{t('spin.summary.depth')}: <strong>{result.length}</strong></span>
      <span>{t('spin.summary.totalPayout')}: <strong>{root?.cumulativeWinAmount?.toFixed(2) ?? '—'}</strong></span>
      <span>{t('spin.summary.stakeMult')}: <strong>{root ? (root.cumulativeWinAmount / 1).toFixed(2) : '—'}×</strong></span>
    </div>
  )
}

// ── Tabs ────────────────────────────────────────────────────────────────────

function SpinTab({ active }: { active: boolean }) {
  const { t } = useTranslation()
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
        <StakeInput stake={stake} setStake={setStake} label={t('common.stake')} />
        <button className="btn-primary" onClick={spin} disabled={loading}>
          {loading ? t('spin.buttonLoading') : t('spin.button')}
        </button>
      </div>

      <div className="sim-hint">
        <span className="sim-hint-title">{t('spin.hintTitle')}</span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('spin.hintBody')}
        </span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('spin.hintStake')}
        </span>
        <CurlHint url={`${apiOrigin()}/slot/spin?stake=${stake || '1.00'}`} />
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <>
          <SpinSummary result={result} />
          {result.map((node, i) => (
            <CascadeCard key={i} node={node} index={i} isLast={i === result.length - 1} sequenceTotal={result[0]?.cumulativeWinAmount} />
          ))}
        </>
      )}
    </div>
  )
}

function StatsTab({ active }: { active: boolean }) {
  const { t } = useTranslation()
  // Run-harness limits come from the backend (GET /slot/sim-config) so the cap lives in one place.
  // FALLBACK keeps the tab usable before the fetch resolves or if it fails.
  const FALLBACK: SimulatorConfig = {
    maxSpins: 5_000_000, minSpins: 1,
    defaultParSheetSpins: 1_000_000, defaultStake: 1.0,
    threadCount: 0, effectiveThreadCount: 0,
  }
  const [simConfig, setSimConfig] = useState<SimulatorConfig | null>(null)
  const cfg = simConfig ?? FALLBACK
  const [spins, setSpins] = useState('100000')
  const [stake, setStake] = useState('1.00')
  const [parSheet, setParSheet] = useState<ParSheetDto | null>(null)
  const [loading, setLoading] = useState(false)
  const [startedAt, setStartedAt] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    fetchSimConfig().then(setSimConfig).catch(() => { /* keep FALLBACK */ })
  }, [])

  async function run() {
    const n = parseInt(spins, 10)
    if (!Number.isFinite(n) || n < cfg.minSpins || n > cfg.maxSpins) {
      setParSheet(null)
      setError(t('stats.error.range', {
        min: cfg.minSpins.toLocaleString(),
        max: cfg.maxSpins.toLocaleString(),
      }))
      return
    }
    setLoading(true); setError(null); setParSheet(null)
    // Stamp the moment the run was launched; shown while it's in flight and cleared once the
    // par sheet comes back (or the run errors), so it only marks the current pending simulation.
    setStartedAt(new Date().toLocaleTimeString())
    try {
      const data = await fetchParSheet(n, parseFloat(stake))
      setParSheet(data)
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setLoading(false)
      setStartedAt(null)
    }
  }

  useEnterKey(run, active && !loading)

  return (
    <div>
      <div className="controls">
        <label>
          {t('stats.spins')}
          <input type="text" inputMode="numeric" value={spins ? Number(spins).toLocaleString() : ''}
            onChange={e => setSpins(e.target.value.replace(/\D/g, ''))} />
        </label>
        <StakeInput stake={stake} setStake={setStake} label={t('common.stake')} />
        <button className="btn-primary" onClick={run} disabled={loading}>
          {loading ? t('stats.buttonLoading') : t('stats.button')}
        </button>
      </div>

      <div className="sim-hint">
        <span className="sim-hint-title">{t('stats.fieldsTitle')}</span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('stats.fieldsSpins', { min: cfg.minSpins.toLocaleString(), max: cfg.maxSpins.toLocaleString() })}
        </span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('stats.fieldsStake')}
        </span>
      </div>

      <div className="sim-hint">
        <span className="sim-hint-title">{t('stats.runTimeTitle')}</span>
        <span className="sim-hint-item"><strong>100k</strong> ≈ 1s</span>
        <span className="sim-hint-item"><strong>500k</strong> ≈ 6s</span>
        <span className="sim-hint-item"><strong>1M</strong> ≈ 12s</span>
        <span className="sim-hint-item"><strong>5M</strong> ≈ 1 min</span>
        <span className="sim-hint-divider" />
        <span className="sim-hint-title sim-hint-title--parallel">{t('stats.runTimeParallelTitle', { threads: simConfig?.effectiveThreadCount ?? '?' })}</span>
        <span className="sim-hint-item"><strong>100k</strong> ≈ 0.1s</span>
        <span className="sim-hint-item"><strong>500k</strong> ≈ 0.5s</span>
        <span className="sim-hint-item"><strong>1M</strong> ≈ 1s</span>
        <span className="sim-hint-item"><strong>5M</strong> ≈ 8s</span>
        <span className="sim-hint-note">{t('stats.runTimeNote', { threads: simConfig?.effectiveThreadCount ?? '?' })}</span>
        <CurlHint url={`${apiOrigin()}/slot/par-sheet?spins=${spins || '1000000'}&stake=${stake || '1.00'}`} />
      </div>

      {loading && startedAt && (
        <div className="sim-started">{t('stats.startedAt', { time: startedAt })}</div>
      )}

      {error && <div className="error">{error}</div>}

      {parSheet && <ParSheet data={parSheet} />}
    </div>
  )
}

function SequenceTab({ active }: { active: boolean }) {
  const { t } = useTranslation()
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
        <StakeInput stake={stake} setStake={setStake} label={t('common.stake')} />
        <label>
          {t('sequence.label')} <small>{t('sequence.labelHint')}</small>
          <input type="text" value={sequence} placeholder="3,7,2,5,1,4,8,0,6,9"
            onChange={e => setSequence(e.target.value)} style={{ width: '320px' }} />
        </label>
        <button className="btn-primary" onClick={run} disabled={loading || !sequence.trim()}>
          {loading ? t('sequence.buttonLoading') : t('sequence.button')}
        </button>
      </div>

      <div className="sim-hint">
        <span className="sim-hint-title">{t('sequence.hintTitle')}</span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('sequence.hintBody')}
        </span>
        <CurlHint url={`${apiOrigin()}/slot/spin/sequence?stake=${stake || '1.00'}&sequence=${(sequence || '3,7,2,5,1,4').replace(/,/g, '_')}`} />
      </div>

      <div className="example-section">
        <div className="example-section-head">
          <span className="sim-hint-title">{t('sequence.examplesTitle')}</span>
          <span className="example-section-note">
            {t('sequence.examplesNote')}
          </span>
        </div>
        <div className="example-grid">
          {SEQUENCE_EXAMPLES.map((ex, i) => (
            <div key={i} className="example-card">
              <div className="example-title">{t(`sequence.ex.${ex.key}.title`)}</div>
              <div className="example-desc">{t(`sequence.ex.${ex.key}.description`)}</div>
              <div className="example-stats">{t(`sequence.ex.${ex.key}.stats`)}</div>
              <div className="example-seq">{ex.sequence}</div>
              <button className="btn-primary example-load" onClick={() => setSequence(ex.sequence)}>
                {t('sequence.load')}
              </button>
            </div>
          ))}
        </div>
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <>
          <div className="summary-bar">
            <span>{t('sequence.summary.rngCalls')}: <strong>{result.totalRNGCallsMade}</strong></span>
            <span>{t('sequence.summary.consumed')}: <strong>{result.predefinedRNGConsumed}</strong></span>
            <span>{t('sequence.summary.remaining')}: <strong>{result.predefinedRNGRemaining}</strong></span>
            <span>{t('sequence.summary.randomFallback')}: <strong>{result.randomRNGUsed}</strong></span>
            <span>{t('sequence.summary.exhausted')}: <strong>{result.sequenceExhausted ? t('common.yes') : t('common.no')}</strong></span>
          </div>

          {result.spinResults?.map((node, i) => (
            <CascadeCard key={i} node={node} index={i} isLast={i === (result.spinResults?.length ?? 0) - 1} sequenceTotal={result.spinResults?.[0]?.cumulativeWinAmount} />
          ))}
        </>
      )}
    </div>
  )
}

function SettingsTab({ active }: { active: boolean }) {
  const { t } = useTranslation()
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
          {loading ? t('settings.buttonLoading') : t('settings.button')}
        </button>
      </div>

      <div className="sim-hint">
        <span className="sim-hint-title">{t('settings.hintTitle')}</span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('settings.hintBody')}
        </span>
        <span className="sim-hint-item sim-hint-item-block">
          {t('settings.hintInternal')}
        </span>
        <CurlHint url={`${apiOrigin()}/slot/settings`} />
      </div>

      {error && <div className="error">{error}</div>}

      {result && (
        <>
          <button className="btn-raw-json" onClick={() => setRawMode(m => !m)}>
            {rawMode ? t('common.structuredView') : t('common.rawJson')}
          </button>
          <JsonView data={result} raw={rawMode} />
        </>
      )}
    </div>
  )
}

// ── Help ────────────────────────────────────────────────────────────────────

function HelpTab() {
  const { t } = useTranslation()
  return (
    <div className="help-tab">

      <section className="help-section">
        <h2>{t('help.tabs.title')}</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">{t('help.tabs.spin.term')}</span><span className="help-desc">{t('help.tabs.spin.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.tabs.sim.term')}</span><span className="help-desc">{t('help.tabs.sim.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.tabs.sequence.term')}</span><span className="help-desc">{t('help.tabs.sequence.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.tabs.settings.term')}</span><span className="help-desc">{t('help.tabs.settings.desc')}</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>{t('help.cascade.title')}</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">{t('help.cascade.base.term')}</span><span className="help-desc">{t('help.cascade.base.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.cascadeN.term')}</span><span className="help-desc">{t('help.cascade.cascadeN.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.win.term')}</span><span className="help-desc">{t('help.cascade.win.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.accumulated.term')}</span><span className="help-desc">{t('help.cascade.accumulated.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.cumulative.term')}</span><span className="help-desc">{t('help.cascade.cumulative.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.totalPayout.term')}</span><span className="help-desc">{t('help.cascade.totalPayout.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.stops.term')}</span><span className="help-desc">{t('help.cascade.stops.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.payoutData.term')}</span><span className="help-desc">{t('help.cascade.payoutData.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.rawJson.term')}</span><span className="help-desc">{t('help.cascade.rawJson.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.cascade.payoutToggle.term')}</span><span className="help-desc">{t('help.cascade.payoutToggle.desc')}</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>{t('help.symbols.title')}</h2>
        <div className="help-grid">
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title={t('symbols.1')}>1</span>
              <span className="sym" title={t('symbols.2')}>2</span>
              <span className="sym" title={t('symbols.3')}>3</span>
              <span className="sym" title={t('symbols.4')}>4</span>
              <span className="sym" title={t('symbols.5')}>5</span>
            </span>
            <span className="help-desc">{t('help.symbols.junior')}</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title={t('symbols.6')}>6</span>
              <span className="sym" title={t('symbols.7')}>7</span>
              <span className="sym" title={t('symbols.8')}>8</span>
              <span className="sym" title={t('symbols.9')}>9</span>
            </span>
            <span className="help-desc">{t('help.symbols.senior')}</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym" title={t('symbols.10')}>10</span>
            </span>
            <span className="help-desc">{t('help.symbols.zeus')}</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-multiplier sym-id-11" title={t('symbols.11')}>
                <span className="sym-mul-id">11</span><span className="sym-mul-val">×5</span>
              </span>
              <span className="sym sym-multiplier sym-id-12" title={t('symbols.12')}>
                <span className="sym-mul-id">12</span><span className="sym-mul-val">×8</span>
              </span>
              <span className="sym sym-multiplier sym-id-13" title={t('symbols.13')}>
                <span className="sym-mul-id">13</span><span className="sym-mul-val">×20</span>
              </span>
              <span className="sym sym-multiplier sym-id-14" title={t('symbols.14')}>
                <span className="sym-mul-id">14</span><span className="sym-mul-val">×50</span>
              </span>
            </span>
            <span className="help-desc">{t('help.symbols.spheres')}</span>
          </div>
        </div>
      </section>

      <section className="help-section">
        <h2>{t('help.decor.title')}</h2>
        <div className="help-grid">
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-id-9 sym-win" title={t('symbols.9')}>9</span>
            </span>
            <span className="help-desc">{t('help.decor.win')}</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-multiplier sym-id-14" title={t('symbols.14')}>
                <span className="sym-mul-id">14</span><span className="sym-mul-val">×50</span>
              </span>
            </span>
            <span className="help-desc">{t('help.decor.spawned')}</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-multiplier sym-id-13 sym-held sym-locked" title={t('symbols.13')}>
                <span className="sym-mul-id">13</span><span className="sym-mul-val">×20</span><span className="sym-mul-held">held</span>
              </span>
            </span>
            <span className="help-desc">{t('help.decor.held')}</span>
          </div>
          <div className="help-item">
            <span className="help-swatches">
              <span className="sym sym-id-8 sym-locked" title={t('symbols.8')}>8</span>
            </span>
            <span className="help-desc">{t('help.decor.locked')}</span>
          </div>
        </div>
      </section>

      <section className="help-section">
        <h2>{t('help.contact.title')}</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">payoutSymbolId</span><span className="help-desc">{t('help.contact.payoutSymbolId.desc')}</span></div>
          <div className="help-item"><span className="help-term">contactSize</span><span className="help-desc">{t('help.contact.contactSize.desc')}</span></div>
          <div className="help-item"><span className="help-term">contact1DimPos</span><span className="help-desc">{t('help.contact.pos1.desc')}</span></div>
          <div className="help-item"><span className="help-term">contact2DimPos</span><span className="help-desc">{t('help.contact.pos2.desc')}</span></div>
          <div className="help-item"><span className="help-term help-term-multi">contact1DimSym<br />contact2DimSym</span><span className="help-desc">{t('help.contact.sym.desc')}</span></div>
          <div className="help-item"><span className="help-term">singularPayout</span><span className="help-desc">{t('help.contact.singularPayout.desc')}</span></div>
          <div className="help-item"><span className="help-term">multipliedPayout</span><span className="help-desc">{t('help.contact.multipliedPayout.desc')}</span></div>
          <div className="help-item"><span className="help-term">globalMultiplier</span><span className="help-desc">{t('help.contact.globalMultiplier.desc')}</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>{t('help.reactor.title')}</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">{t('help.reactor.reroll.term')}</span><span className="help-desc">{t('help.reactor.reroll.desc')}</span></div>
          <div className="help-item"><span className="help-term">minMatch</span><span className="help-desc">{t('help.reactor.minMatch.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.reactor.payTable.term')}</span><span className="help-desc">{t('help.reactor.payTable.desc')}</span></div>
        </div>
      </section>

      <section className="help-section">
        <h2>{t('help.bonuses.title')}</h2>
        <div className="help-grid">
          <div className="help-item"><span className="help-term">{t('help.bonuses.mult.term')}</span><span className="help-desc">{t('help.bonuses.mult.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.bonuses.fs.term')}</span><span className="help-desc">{t('help.bonuses.fs.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.bonuses.retrig.term')}</span><span className="help-desc">{t('help.bonuses.retrig.desc')}</span></div>
          <div className="help-item"><span className="help-term">{t('help.bonuses.parsheet.term')}</span><span className="help-desc">{t('help.bonuses.parsheet.desc')}</span></div>
        </div>
      </section>

    </div>
  )
}



export default function App() {
  const { t } = useTranslation()
  const [tab, setTab] = useState<Tab>('spin')

  const tabLabel: Record<Tab, string> = {
    spin: t('nav.spin'), stats: t('nav.stats'), sequence: t('nav.sequence'),
    settings: t('nav.settings'), help: t('nav.help'),
  }

  return (
    <div className="app">
      <header className="app-header">
        <h1><img src="/favicon.png" alt="" style={{ width: 22, height: 22, marginRight: 2, verticalAlign: 'middle' }} />{t('header.title')} <span className="subtitle">{t('header.subtitle')}</span></h1>
        <nav className="tabs">
          {(['spin', 'stats', 'sequence', 'settings', 'help'] as Tab[]).map(tb => (
            <button key={tb} className={`tab ${tab === tb ? 'active' : ''}`} onClick={() => setTab(tb)}>
              {tabLabel[tb]}
            </button>
          ))}
        </nav>
        <div className="header-controls">
          <LanguageSwitcher />
          <ThemeToggle />
        </div>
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
