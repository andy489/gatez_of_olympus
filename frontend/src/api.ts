import type {
  ParSheetDto,
  PredefinedSequenceResponse,
  SettingsDto,
  SimulatorConfig,
  SlotGameDto,
  UiConfigDto,
} from './types'

const BASE = '/slot'

async function req<T>(url: string): Promise<T> {
  const res = await fetch(url)
  if (!res.ok) {
    const body = await res.json().catch(() => ({}))
    throw new Error(extractErrorMessage(body, res.status))
  }
  return res.json()
}

/**
 * Pull a human-readable message out of an error body.
 * Spring's standard error shape has { message } / { error }. Bean-validation
 * failures on request params (e.g. the spins cap) instead come back as a flat
 * object keyed by the param path, e.g. { "parSheet.spins": "<cap message>" }.
 * Fall back to the first string value we find so those surface as a real message
 * instead of a bare "HTTP 400".
 */
function extractErrorMessage(body: unknown, status: number): string {
  if (body && typeof body === 'object') {
    const obj = body as Record<string, unknown>
    if (typeof obj.message === 'string' && obj.message) return obj.message
    if (typeof obj.error === 'string' && obj.error) return obj.error
    const firstString = Object.values(obj).find(
      (v): v is string => typeof v === 'string' && v.length > 0
    )
    if (firstString) return firstString
  }
  return `HTTP ${status}`
}

export function fetchSettings(): Promise<SettingsDto> {
  return req(`${BASE}/settings`)
}

export function fetchSimConfig(): Promise<SimulatorConfig> {
  return req(`${BASE}/sim-config`)
}

export function fetchUiConfig(): Promise<UiConfigDto> {
  return req(`${BASE}/ui-config`)
}

export function fetchSpin(stake: number): Promise<SlotGameDto[]> {
  return req(`${BASE}/spin?stake=${stake}`)
}

export function fetchParSheet(spins: number, stake: number): Promise<ParSheetDto> {
  return req(`${BASE}/par-sheet?spins=${spins}&stake=${stake}`)
}

export function fetchSequence(
  stake: number,
  sequence: string
): Promise<PredefinedSequenceResponse> {
  const params = new URLSearchParams({ stake: String(stake), sequence })
  return req(`${BASE}/spin/sequence?${params}`)
}
