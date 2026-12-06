export type SymbologyStandard = 'APP6' | 'MS2525D'

export type AmplifierKey =
  | 'uniqueDesignation'
  | 'higherFormation'
  | 'combatEffectiveness'
  | 'reinforcedReduced'
  | 'staffComments'
  | 'additionalInformation'
  | 'type'
  | 'quantity'
  | 'speed'
  | 'altitudeDepth'
  | 'direction'
  | 'location'
  | 'dtg'
  | 'evaluationRating'
  | 'hostile'
  | 'iffSif'
  | 'signatureEquipment'
  | 'specialHeadquarters'
  | 'platformType'
  | 'equipmentTeardownTime'
  | 'commonIdentifier'
  | 'headquartersElement'

export type AmplifierMap = Partial<Record<AmplifierKey, string>>

export interface AmplifierSpec {
  key: AmplifierKey
  fieldCode: string
  labelUk: string
  labelEn: string
  placeholderUk: string
  placeholderEn: string
  symbolSets: readonly string[]
}

export interface SidcParts {
  version: string
  context: string
  standardIdentity: string
  symbolSet: string
  status: string
  hqtfd: string
  amplifier: string
  entity: string
  entityType: string
  entitySubType: string
  modifierOne: string
  modifierTwo: string
}

export interface SidcValidationResult extends SidcParts {
  code: string
}

export interface SavedSymbol {
  id: string
  name: string
  standard: SymbologyStandard
  sidc20: string
  amplifiers: Record<string, string>
  tags: string[]
  category: string | null
  notes: string | null
  ownerId: string | null
  ownerUsername: string
  systemPreset: boolean
  createdAt: string
  updatedAt: string
}

export interface CreateSavedSymbolPayload {
  name: string
  standard: SymbologyStandard
  sidc20: string
  amplifiers: Record<string, string>
  tags: string[]
  category?: string | null
  notes?: string | null
  systemPreset?: boolean
}

export interface UpdateSavedSymbolPayload {
  name?: string
  standard?: SymbologyStandard
  sidc20?: string
  amplifiers?: Record<string, string>
  tags?: string[]
  category?: string | null
  notes?: string | null
}

export interface SidcTranslation {
  id: number
  scope: string
  symbolSet: string
  code: string
  nameUk: string
  nameEn: string
  keywordsUk: string
}

export interface UpsertTranslationPayload {
  scope: string
  symbolSet: string
  code: string
  nameUk: string
  nameEn: string
  keywordsUk?: string
}

export interface SymbolSelectionResult {
  sidc20: string
  standard: SymbologyStandard
  amplifiers: Record<string, string>
  label: string
}

export interface CodeOption {
  code: string
  labelUk: string
  labelEn: string
}

export interface EntitySearchHit {
  symbolSet: string
  symbolSetLabel: string
  code: string
  label: string
  secondaryLabel: string
  previewSidc: string
}
