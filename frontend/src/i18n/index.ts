import { useSyncExternalStore } from 'react'
import { en } from './en'
import { de } from './de'
import { pl } from './pl'

export type Lang = 'en' | 'de' | 'pl'

export type TFunction = (key: string, vars?: Record<string, string | number>) => string

const DICTS: Record<Lang, Record<string, string>> = { en, de, pl }

export const LANG_META: Record<Lang, { flag: string; code: string; label: string }> = {
  en: { flag: '🇬🇧', code: 'EN', label: 'English' },
  de: { flag: '🇩🇪', code: 'DE', label: 'Deutsch' },
  pl: { flag: '🇵🇱', code: 'PL', label: 'Polski' },
}

const ALL_LANGS: Lang[] = ['en', 'de', 'pl']

/** Emoji flags render as two letter-boxes (or .notdef placeholders) on platforms without
 *  regional-indicator glyphs. A real flag merges its two code points into ONE glyph, so 🇬🇧 is about
 *  as wide as a single 🇬; when flags fail, the pair renders as two separate glyphs ~2× that width.
 *  Measuring the pair against the single indicator is reliable where comparing against Latin 'AB' is
 *  not. If unsupported, hide flags and show the language code alone. */
export const flagsSupported: boolean = detectFlagSupport()

function detectFlagSupport(): boolean {
  if (typeof document === 'undefined') return true
  const canvas = document.createElement('canvas')
  const ctx = canvas.getContext('2d')
  if (!ctx) return true
  ctx.font = '16px sans-serif'
  const pair = ctx.measureText('🇬🇧').width        // 🇬 + 🇧
  const single = ctx.measureText('🇬').width         // lone regional indicator
  // Supported: the pair collapsed to one glyph (pair ≈ single). Unsupported: two glyphs (pair ≈ 2×single).
  return single > 0 && pair < single * 1.5
}

function isLang(v: string | null): v is Lang {
  return v === 'en' || v === 'de' || v === 'pl'
}

const STORAGE_KEY = 'lang'

let currentLang: Lang = readStoredLang()
let availableLangs: Lang[] = ALL_LANGS
const listeners = new Set<() => void>()

function readStoredLang(): Lang {
  if (typeof localStorage === 'undefined') return 'en'
  const stored = localStorage.getItem(STORAGE_KEY)
  return isLang(stored) ? stored : 'en'
}

function emit(): void {
  listeners.forEach(l => l())
}

function subscribe(cb: () => void): () => void {
  listeners.add(cb)
  return () => listeners.delete(cb)
}

/** Narrow the active language and the switcher's option list to what the backend advertises. Called
 *  once from the app root after /slot/ui-config resolves; falls back silently if the server omits it. */
export function configureAvailableLanguages(langs: string[], serverDefault?: string): void {
  const allowed = langs.filter(isLang) as Lang[]
  availableLangs = allowed.length ? allowed : ALL_LANGS

  const hadStored = isLang(typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null)
  if (!hadStored && isLang(serverDefault ?? null) && availableLangs.includes(serverDefault as Lang)) {
    currentLang = serverDefault as Lang
  }
  if (!availableLangs.includes(currentLang)) {
    currentLang = availableLangs[0]
  }
  emit()
}

function setLang(lang: Lang): void {
  if (!availableLangs.includes(lang) || lang === currentLang) return
  currentLang = lang
  if (typeof localStorage !== 'undefined') localStorage.setItem(STORAGE_KEY, lang)
  emit()
}

function interpolate(template: string, vars?: Record<string, string | number>): string {
  if (!vars) return template
  return template.replace(/\{(\w+)\}/g, (match, token: string) =>
    token in vars ? String(vars[token]) : match
  )
}

export function useTranslation(): {
  t: TFunction
  lang: Lang
  setLang: (lang: Lang) => void
  available: Lang[]
} {
  const lang = useSyncExternalStore(subscribe, () => currentLang, () => currentLang)
  const avail = useSyncExternalStore(subscribe, () => availableLangs, () => availableLangs)

  const t: TFunction = (key, vars) => {
    const template = DICTS[lang][key] ?? en[key] ?? key
    return interpolate(template, vars)
  }

  return { t, lang, setLang, available: avail }
}
