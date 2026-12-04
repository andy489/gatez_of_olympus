export interface SlotGameDto {
  recursionLevel: number
  spinNum: number
  totalSpins: number
  grid: number[][]
  reelStopPositions: number[]
  reelsSetIndex: number
  winAmount: number
  accumulatedWinAmount: number
  cumulativeWinAmount: number
  payoutData: PayoutEntry[]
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

export interface SlotStatsDto {
  rtp: string
  hitRate: string
  winRate: string
  maxStakeMultiplier: number
  median: number
  variance: number
  standardDeviation: number
  volatilityIndex: string
  reactorMode: string
  totalSpinsCount: string
  timeElapsed: string
  stake: number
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
