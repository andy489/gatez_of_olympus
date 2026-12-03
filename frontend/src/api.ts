import type {
  PredefinedSequenceResponse,
  SettingsDto,
  SlotGameDto,
  SlotStatsDto,
} from './types'

const BASE = '/slot'

async function req<T>(url: string): Promise<T> {
  const res = await fetch(url)
  if (!res.ok) {
    const body = await res.json().catch(() => ({}))
    const msg = body?.message || body?.error || `HTTP ${res.status}`
    throw new Error(msg)
  }
  return res.json()
}

export function fetchSettings(): Promise<SettingsDto> {
  return req(`${BASE}/settings`)
}

export function fetchSpin(stake: number): Promise<SlotGameDto[]> {
  return req(`${BASE}/spin?stake=${stake}`)
}

export function fetchStats(spins: number, stake: number): Promise<SlotStatsDto> {
  return req(`${BASE}/stats?spins=${spins}&stake=${stake}`)
}

export function fetchSequence(
  stake: number,
  sequence: string
): Promise<PredefinedSequenceResponse> {
  const params = new URLSearchParams({ stake: String(stake), sequence })
  return req(`${BASE}/spin/sequence?${params}`)
}
