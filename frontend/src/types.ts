export interface SlotGameDto {
  recursionLevel: number
  spinNum: number
  totalSpins: number
  freeSpinNum?: number | null
  freeSpinsTotal?: number | null
  freeSpinsRemaining?: number | null
  grid: number[][]
  reelStopPositions: number[]
  reelsSetIndex: number
  winAmount: number
  accumulatedWinAmount: number
  cumulativeWinAmount: number
  /** Raw accumulated win × phase multiplier; present only on the base game's last cascade and the last
   *  cascade of the last free spin (absent elsewhere). */
  totalWinAfterMultipliers?: number
  slotGameStickyData?: SlotGameStickyData | null
  payoutData: PayoutEntry[]
}

export interface SlotGameStickyData {
  stickyReels?: number[]
  stickyPos?: number[]
  stickyTileIds?: number[]
  stickyMultiplierValues?: number[]
  /** Persistent additive multiplier that accumulates across the free-spins round (0 in base game). */
  accumulatedMultiplier?: number | null
}

export interface PayoutEntry {
  type: 'contacts' | 'explode_fall' | 'slot_game' | string
  winAmount: number
  [key: string]: unknown
}

export interface SlotContactsDto extends PayoutEntry {
  type: 'contacts'
  matchType: string
  globalMultiplier: number
  contacts: SlotContactDto[]
}

export interface SlotContactDto {
  type: 'contact'
  floatId: number
  payoutSymbolId: number
  contactSize: number
  singularPayout: number
  localMultiplier: number
  multipliedPayout: number
  winAmount: number
  contact1DimPos: number[]
  contact2DimPos: number[][]
  contact1DimSym: number[]
  contact2DimSym: number[][]
  contactStart: { reelInd: number; rowInd: number }
  matchType: string
}

export interface SlotExplodeFallDto extends PayoutEntry {
  type: 'explode_fall'
  explodeReels: number[]
  explodePositions: number[]
  explodeSymbolIds: number[]
  holdReels: number[]
  holdPositions: number[]
  holdSymbolIds: number[]
  fallReels: number[]
  fallStarts: number[]
  fallStops: number[]
  fallSymbolIds: number[]
}

export interface SlotMultiplierSpawnDto extends PayoutEntry {
  type: 'multiplier_spawn'
  reels: number[]
  positions: number[]
  symbolIds: number[]
  values: number[]
  combinedMultiplier: number
}

export interface SlotHeldMultiplierDto extends PayoutEntry {
  type: 'held_multipliers'
  reels: number[]
  positions: number[]
  symbolIds: number[]
  values: number[]
}


export interface SettingsDto {
  gameName: string
  slotId: number
  version: number
  gridDim: number[]
  tileIds: Record<string, number[]>
  tileNames: Record<number, string>
  payTable: Record<number, Record<number, number>>
  payTableType: string
  strategy: string
  avalancheMode: string
  minStake: number
  minMatch: number
  reelSets: { reelSet: number[][] }[]
  settingsReelSetIndex: number
  settingsStopPositions: number[]
  stateNum: number
  metadata?: Record<string, string>
}

/** Run-harness limits/defaults for the simulation endpoint (GET /slot/sim-config). */
export interface SimulatorConfig {
  maxSpins: number
  minSpins: number
  defaultParSheetSpins: number
  defaultStake: number
  threadCount: number
  effectiveThreadCount: number
}

export interface UiConfigDto {
  defaultTheme: string
  defaultLanguage: string
  availableLanguages: string[]
}

export interface PredefinedSequenceResponse {
  spinResults: SlotGameDto[]
  totalRNGCallsMade: number
  predefinedRNGConsumed: number
  predefinedRNGRemaining: number
  sequenceCompleted: boolean
  sequenceExhausted: boolean
  randomRNGUsed: number
  error?: string
}

export interface ParSheetRtpSlice {
  label: string
  value: number
}

export interface ParSheetStakeMultiplierSlice {
  label: string
  hits: number
  hitRate: number
  rtpContribution: number
}

export interface ParSheetPayoutBucket {
  interval: string
  hits: number
  hitRate: number
}

export interface ParSheetSymbolRow {
  symbolId: number
  symbolName: string
  matchSize: number
  matchInterval: string
  payout: number | null
  hits: number
  hitRate: number
  rtpContribution: number
}

export interface ParSheetMultiplierRow {
  symbolId: number
  symbolName: string
  value: number
  hits: number
  hitRate: number
  oneInX: number | null
}

export interface ParSheetSymbolMultiplierRow {
  symbolId: number
  symbolName: string
  matchSize: number
  matchInterval: string
  multiplierValue: number
  hits: number
  hitRate: number
  oneInX: number | null
}

export interface ParSheetCascadeLevelRow {
  level: number
  label: string
  levelHits: number
  cumulativeHits: number
  probabilityReached: number
}

export interface ParSheetBonusRow {
  bonusId: number
  bonusName: string
  hits: number
  hitRate: number
  oneInX: number | null
  rtpContribution: number
  averageStakeMultiplier: number | null
  medianStakeMultiplier: number | null
  payoutDistribution: ParSheetPayoutBucket[] | null
}

export interface ParSheetLockedMultiplierRow {
  label: string
  hits: number
  hitRate: number
  oneInX: number | null
}

export interface ParSheetScatterCountRow {
  label: string
  count: number
  hits: number
  hitRate: number
  oneInX: number | null
  atLeastHits: number
  atLeastHitRate: number
  atLeastOneInX: number | null
}

export interface ParSheetDto {
  gameName: string
  slotId: number
  version: number
  strategy: string
  avalancheMode: string
  gridDim: number[]
  minMatch: number

  generatedAt: string
  iterations: number
  stake: number
  timeElapsed: string

  rtp: number
  hold: number
  stdDev: number
  median: number
  variance: number
  skewness: number | null
  hitRate: number
  winRate: number
  averageHitPayout: number
  averageWinPayout: number
  maxStakeMultiplier: number
  volatilityIndex: number
  volatilityLabel: string

  rtpDistribution: ParSheetRtpSlice[]
  stakeMultiplierDistribution: ParSheetStakeMultiplierSlice[]
  payoutDistribution: ParSheetPayoutBucket[]
  symbolHitRates: ParSheetSymbolRow[]
  multiplierHitRates: ParSheetMultiplierRow[]
  symbolMultiplierHitRates: ParSheetSymbolMultiplierRow[]
  cascadeLevelDistribution: ParSheetCascadeLevelRow[]
  bonusStats: ParSheetBonusRow[]
  lockedMultiplierDistribution: ParSheetLockedMultiplierRow[]
  scatterCountDistribution: ParSheetScatterCountRow[]
}
