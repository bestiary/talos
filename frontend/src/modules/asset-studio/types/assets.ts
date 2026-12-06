export type AssetCategory =
  | 'VEHICLE'
  | 'INFANTRY'
  | 'UAV'
  | 'AIRCRAFT'
  | 'BUILDING'
  | 'FORTIFICATION'
  | 'NATURE'
  | 'PROP'
  | 'OTHER'

export type DamageState = 'INTACT' | 'DAMAGED' | 'DESTROYED'

export type TextureCategory = 'CAMO' | 'SURFACE' | 'BUILDING' | 'THERMAL' | 'OTHER'

export type TextureMapSlot = 'albedo' | 'normal' | 'roughness_metalness' | 'thermal'

export type ViewportRenderMode = 'EO' | 'FLIR_WHOT' | 'FLIR_BHOT'

export interface NodeMapping {
  turretNode: string | null
  barrelNode: string | null
  rotorNodes: string[]
  muzzlePoint: string | null
  opticsPoint: string | null
}

export interface HitboxSpec {
  width: number
  length: number
  height: number
  centerY: number
}

export interface SlotMaterialOverride {
  texturePackId: string | null
  colorHex: string | null
  roughness: number | null
  metalness: number | null
  thermalHeat: number | null
}

export interface ModelAsset {
  id: string
  name: string
  category: AssetCategory
  damageState: DamageState
  originalFilename: string
  fileSizeBytes: number
  sha256: string
  fileUrl: string
  thumbnailUrl: string | null
  polygonCount: number
  meshCount: number
  materialSlots: string[]
  nodeNames: string[]
  scale: number
  rotationOffsetDeg: number
  pivotY: number
  nodeMapping: NodeMapping
  hitbox: HitboxSpec
  intactAssetId: string | null
  damagedAssetId: string | null
  destroyedAssetId: string | null
  tags: string[]
  createdBy: string
  createdAt: string
  updatedAt: string
}

export interface TexturePack {
  id: string
  name: string
  description: string | null
  category: TextureCategory
  albedoUrl: string | null
  normalUrl: string | null
  roughnessMetalnessUrl: string | null
  thermalUrl: string | null
  baseColorHex: string
  roughnessFactor: number
  metalnessFactor: number
  thermalHeatLevel: number
  createdBy: string
  createdAt: string
  updatedAt: string
}

export interface MaterialPreset {
  id: string
  modelId: string
  name: string
  slotOverrides: Record<string, SlotMaterialOverride>
  isDefault: boolean
  createdAt: string
  updatedAt: string
}

export interface ModelInspectionMetadata {
  polygonCount: number
  meshCount: number
  nodeNames: string[]
  materialSlots: string[]
}

export const ASSET_CATEGORIES: readonly { code: AssetCategory; labelUk: string; labelEn: string }[] = [
  { code: 'VEHICLE', labelUk: 'Бронетехніка / Авто', labelEn: 'Vehicle' },
  { code: 'INFANTRY', labelUk: 'Особовий склад', labelEn: 'Infantry' },
  { code: 'UAV', labelUk: 'БПЛА / FPV', labelEn: 'UAV / Drone' },
  { code: 'AIRCRAFT', labelUk: 'Авіація', labelEn: 'Aircraft' },
  { code: 'BUILDING', labelUk: 'Будівлі', labelEn: 'Building' },
  { code: 'FORTIFICATION', labelUk: 'Фортифікація', labelEn: 'Fortification' },
  { code: 'NATURE', labelUk: 'Природа / Рослинність', labelEn: 'Nature' },
  { code: 'PROP', labelUk: 'Обʼєкти / Інвентар', labelEn: 'Prop' },
  { code: 'OTHER', labelUk: 'Інше', labelEn: 'Other' },
]

export const DAMAGE_STATES: readonly { code: DamageState; labelUk: string; labelEn: string }[] = [
  { code: 'INTACT', labelUk: 'Цілий (INTACT)', labelEn: 'Intact' },
  { code: 'DAMAGED', labelUk: 'Пошкоджений (DAMAGED)', labelEn: 'Damaged' },
  { code: 'DESTROYED', labelUk: 'Знищений (DESTROYED)', labelEn: 'Destroyed' },
]

export const TEXTURE_CATEGORIES: readonly { code: TextureCategory; labelUk: string; labelEn: string }[] = [
  { code: 'CAMO', labelUk: 'Камуфляж', labelEn: 'Camouflage' },
  { code: 'SURFACE', labelUk: 'Поверхня / Покриття', labelEn: 'Surface' },
  { code: 'BUILDING', labelUk: 'Фасади / Споруди', labelEn: 'Building' },
  { code: 'THERMAL', labelUk: 'Тепловізійні маски', labelEn: 'Thermal' },
  { code: 'OTHER', labelUk: 'Інше', labelEn: 'Other' },
]
