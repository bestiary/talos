import type { Locale } from '@/shared/types/system'

export interface BilingualLabel {
  uk: string
  en: string
}

export type CatalogSection =
  | 'units'
  | 'mapObjects'
  | 'weapons'
  | 'ammo'
  | 'sensors'
  | 'comms'
  | 'ew'

export type ComponentSection = 'ammo' | 'weapons' | 'sensors' | 'comms' | 'ew'

export interface CatalogSummary {
  ammoCount: number
  weaponCount: number
  sensorCount: number
  commsCount: number
  ewCount: number
  unitTemplateCount: number
  mapObjectTemplateCount: number
}

// ---------------------------------------------------------------------------
// Enums / String Unions (100% matched to ua.talos.catalog.api.*)
// ---------------------------------------------------------------------------

export type AmmoType =
  | 'APFSDS'
  | 'HEAT'
  | 'HE'
  | 'SMOKE'
  | 'ILLUM'
  | 'THERMOBARIC'
  | 'CLUSTER'
  | 'NON_LETHAL'
  | 'SMALL_ARMS'

export type WeaponCategory =
  | 'SMALL_ARMS'
  | 'MACHINE_GUN'
  | 'AUTOCANNON'
  | 'TANK_GUN'
  | 'ATGM'
  | 'MANPADS_SAM'
  | 'MORTAR'
  | 'HOWITZER_MLRS'
  | 'AERIAL_DROP'
  | 'FPV_LOITERING'
  | 'NON_LETHAL'

export type GuidanceType =
  | 'OPTICAL'
  | 'LASER'
  | 'IR'
  | 'RADAR'
  | 'FPV'
  | 'BALLISTIC'
  | 'MANUAL'

export type SensorType =
  | 'OPTICAL'
  | 'NVG'
  | 'FLIR'
  | 'RADAR_GROUND'
  | 'RADAR_AIR'
  | 'RADAR_COUNTER_BATTERY'
  | 'ACOUSTIC'
  | 'SIGINT'
  | 'K9'
  | 'CAMERA_TRAP'
  | 'SEISMIC'

export type EwPattern = 'DOME' | 'SECTOR'

export type UnitCategory =
  | 'ARMOR'
  | 'INFANTRY'
  | 'MECHANIZED'
  | 'ARTILLERY'
  | 'AIR_DEFENSE'
  | 'UAV_FPV'
  | 'EW_RECON'
  | 'BORDER_GUARD'
  | 'LOGISTICS'
  | 'CIVILIAN'
  | 'SPECIAL_FORCES'

export type MobilityDomain =
  | 'INFANTRY'
  | 'WHEELED'
  | 'TRACKED'
  | 'AMPHIBIOUS'
  | 'UAV_MULTIROTOR'
  | 'UAV_FIXED_WING'
  | 'HELICOPTER'
  | 'WATERCRAFT'
  | 'STATIC'

export type MapObjectCategory =
  | 'BUILDING'
  | 'OBSERVATION_TOWER'
  | 'CHECKPOINT'
  | 'FORTIFICATION'
  | 'BRIDGE'
  | 'TREE_FOREST'
  | 'POWER_LINE'
  | 'BARRIER_MINEFIELD'
  | 'KSS_STRIP'
  | 'STATIC_SENSOR'
  | 'OTHER'

export type PassabilityType = 'PASSABLE' | 'SLOW' | 'IMPASSABLE' | 'BRIDGE_LOAD'

// ---------------------------------------------------------------------------
// Domain Entities & Payloads (100% matched to backend Java DTO records)
// ---------------------------------------------------------------------------

export interface PenetrationPoint {
  distanceM: number
  rhaMm: number
}

export interface AmmoDef {
  id: string
  code: string
  name: string
  description: string | null
  caliberMm: number
  ammoType: AmmoType
  muzzleVelocityMs: number
  weightKg: number
  penetrationCurve: PenetrationPoint[]
  blastRadiusM: number
  fragRadiusM: number
  smokeDurationSec: number
  smokeRadiusM: number
  damageHp: number
  nonLethal: boolean
  tags: string[]
  createdAt: string
  updatedAt: string
}

export type SaveAmmoPayload = Omit<AmmoDef, 'id' | 'createdAt' | 'updatedAt'>

export interface WeaponDef {
  id: string
  code: string
  name: string
  description: string | null
  category: WeaponCategory
  guidanceType: GuidanceType
  compatibleAmmoIds: string[]
  minRangeM: number
  effectiveRangeM: number
  maxRangeM: number
  rateOfFireRpm: number
  burstSize: number
  reloadTimeSec: number
  cepM: number
  stabilized: boolean
  indirectFire: boolean
  projectileFlightSpeedMs: number
  tags: string[]
  createdAt: string
  updatedAt: string
}

export type SaveWeaponPayload = Omit<WeaponDef, 'id' | 'createdAt' | 'updatedAt'>

export interface SensorDef {
  id: string
  code: string
  name: string
  description: string | null
  sensorType: SensorType
  detectionRangeM: number
  recognitionRangeM: number
  identificationRangeM: number
  fovDeg: number
  nightEffectiveness: number
  foliagePenetration: number
  smokeWeatherPenetration: number
  detectsFootprints: boolean
  passive: boolean
  requiresLos: boolean
  tags: string[]
  createdAt: string
  updatedAt: string
}

export type SaveSensorPayload = Omit<SensorDef, 'id' | 'createdAt' | 'updatedAt'>

export interface CommsDef {
  id: string
  code: string
  name: string
  description: string | null
  frequencyBand: string
  powerWatts: number
  maxRangeKm: number
  ewResistance: number
  encrypted: boolean
  canRelay: boolean
  uavRelayCapable: boolean
  tags: string[]
  createdAt: string
  updatedAt: string
}

export type SaveCommsPayload = Omit<CommsDef, 'id' | 'createdAt' | 'updatedAt'>

export interface EwDef {
  id: string
  code: string
  name: string
  description: string | null
  pattern: EwPattern
  radiusM: number
  sectorAngleDeg: number
  jammingPower: number
  suppressesUav: boolean
  suppressesFpv: boolean
  suppressesGnss: boolean
  suppressesVhfUhf: boolean
  tags: string[]
  createdAt: string
  updatedAt: string
}

export type SaveEwPayload = Omit<EwDef, 'id' | 'createdAt' | 'updatedAt'>

export interface UnitArmorSpec {
  frontKeMm: number
  sideKeMm: number
  rearKeMm: number
  topKeMm: number
  frontCeMm: number
  sideCeMm: number
  rearCeMm: number
  topCeMm: number
  hasEra: boolean
  hasAps: boolean
  crewCount: number
  maxHp: number
  criticalModules: string[]
}

export interface UnitMobilitySpec {
  domain: MobilityDomain
  maxSpeedRoadKmh: number
  maxSpeedOffroadKmh: number
  maxSlopeDeg: number
  rangeKm: number
  enduranceMin: number
  maxAltitudeM: number
  amphibious: boolean
}

export interface UnitAmmoLoadoutItem {
  ammoId: string
  count: number
}

export interface UnitWeaponSlot {
  weaponId: string
  mountLabel: string
  ammoLoadout: UnitAmmoLoadoutItem[]
}

export interface UnitSensorSlot {
  sensorId: string
  mountLabel: string
}

export interface UnitEquipmentSlots {
  weapons: UnitWeaponSlot[]
  sensors: UnitSensorSlot[]
  commsIds: string[]
  ewIds: string[]
}

export interface UnitCapabilitiesSpec {
  troopCapacity: number
  cargoAmmoKg: number
  cargoFuelL: number
  medevacSlots: number
  canLayMines: boolean
  canClearMines: boolean
  canInspectDrg: boolean
  canDetain: boolean
  canDeploySensors: boolean
  canTrackFootprints: boolean
  civilianDisguiseCapable: boolean
}

export interface UnitTemplate {
  id: string
  code: string
  name: string
  description: string | null
  category: UnitCategory
  sidc20: string
  defaultAmplifiers: Record<string, string>
  defaultAssetId: string | null
  defaultMaterialId: string | null
  armor: UnitArmorSpec
  mobility: UnitMobilitySpec
  equipment: UnitEquipmentSlots
  capabilities: UnitCapabilitiesSpec
  opticalSignature: number
  thermalSignature: number
  radarCrossSectionM2: number
  tags: string[]
  createdBy: string
  createdAt: string
  updatedAt: string
}

export type SaveUnitTemplatePayload = Omit<
  UnitTemplate,
  'id' | 'createdBy' | 'createdAt' | 'updatedAt'
>

export interface MapObjectVectorStyle {
  fillColor: string
  strokeColor: string
  opacity: number
}

export interface MapObjectPhysicsSpec {
  heightM: number
  widthM: number
  lengthM: number
  blocksLos: boolean
  losOpacity: number
  passability: PassabilityType
  coverLevel: number
  protectionRhaMm: number
  maxHp: number
  destructible: boolean
  bridgeCapacityTons: number
  garrisonCapacity: number
  osmMatchTags: string[]
}

export interface MapObjectTemplate {
  id: string
  code: string
  name: string
  description: string | null
  category: MapObjectCategory
  sidc20: string | null
  vectorStyle: MapObjectVectorStyle
  defaultAssetId: string | null
  defaultMaterialId: string | null
  physics: MapObjectPhysicsSpec
  tags: string[]
  createdBy: string
  createdAt: string
  updatedAt: string
}

export type SaveMapObjectTemplatePayload = Omit<
  MapObjectTemplate,
  'id' | 'createdBy' | 'createdAt' | 'updatedAt'
>

export interface PackImportReport {
  packName: string | null
  formatVersion: string | null
  modelsImported: number
  texturePacksImported: number
  materialPresetsImported: number
  ammoUpserted: number
  weaponsUpserted: number
  sensorsUpserted: number
  commsUpserted: number
  ewUpserted: number
  unitTemplatesUpserted: number
  mapObjectTemplatesUpserted: number
  warnings: string[]
}

export type ComponentDefUnion = AmmoDef | WeaponDef | SensorDef | CommsDef | EwDef
export type SaveComponentPayloadUnion =
  | SaveAmmoPayload
  | SaveWeaponPayload
  | SaveSensorPayload
  | SaveCommsPayload
  | SaveEwPayload

// ---------------------------------------------------------------------------
// Bilingual Dictionaries
// ---------------------------------------------------------------------------

export const UNIT_CATEGORY_LABELS: Record<UnitCategory, BilingualLabel> = {
  ARMOR: { uk: 'Бронетехніка (Танки)', en: 'Armor' },
  INFANTRY: { uk: 'Піхота', en: 'Infantry' },
  MECHANIZED: { uk: 'Механізовані / БМП / БТР', en: 'Mechanized' },
  ARTILLERY: { uk: 'Артилерія / РСЗВ / Міномети', en: 'Artillery' },
  AIR_DEFENSE: { uk: 'ППО / ЗРК', en: 'Air Defense' },
  UAV_FPV: { uk: 'БПЛА / FPV', en: 'UAV / FPV' },
  EW_RECON: { uk: 'Розвідка / РЕБ', en: 'Recon / EW' },
  BORDER_GUARD: { uk: 'Прикордонні наряди / K9', en: 'Border Guard' },
  LOGISTICS: { uk: 'Логістика / Медевак', en: 'Logistics' },
  CIVILIAN: { uk: 'Цивільні / Транспорт', en: 'Civilian' },
  SPECIAL_FORCES: { uk: 'ССО / ДРГ', en: 'Special Forces / SOF' },
}

export const MAP_OBJECT_CATEGORY_LABELS: Record<MapObjectCategory, BilingualLabel> = {
  BUILDING: { uk: 'Будівля / Споруда', en: 'Building' },
  OBSERVATION_TOWER: { uk: 'Спостережна вежа / КСП', en: 'Observation Tower' },
  CHECKPOINT: { uk: 'КПП / Блокпост', en: 'Checkpoint' },
  FORTIFICATION: { uk: 'Фортифікація / Окоп / ДОТ', en: 'Fortification' },
  BRIDGE: { uk: 'Міст / Переправа', en: 'Bridge' },
  TREE_FOREST: { uk: 'Дерево / Лісосмуга', en: 'Tree / Forest' },
  POWER_LINE: { uk: 'ЛЕП / Інфраструктура', en: 'Power Line' },
  BARRIER_MINEFIELD: { uk: 'Загородження / Мінне поле', en: 'Barrier / Minefield' },
  KSS_STRIP: { uk: 'КСС (Контрольно-слідова смуга)', en: 'KSS Trace Strip' },
  STATIC_SENSOR: { uk: 'Стаціонарний сенсор / Фотопастка', en: 'Static Sensor' },
  OTHER: { uk: 'Інший обʼєкт', en: 'Other' },
}

export const AMMO_TYPE_LABELS: Record<AmmoType, BilingualLabel> = {
  APFSDS: { uk: 'БПС (APFSDS)', en: 'APFSDS' },
  HEAT: { uk: 'Кумулятивний (HEAT)', en: 'HEAT' },
  HE: { uk: 'Осколково-фугасний (ОФ / HE)', en: 'High Explosive (HE)' },
  SMOKE: { uk: 'Димовий', en: 'Smoke' },
  ILLUM: { uk: 'Освітлювальний', en: 'Illumination' },
  THERMOBARIC: { uk: 'Термобаричний', en: 'Thermobaric' },
  CLUSTER: { uk: 'Касетний', en: 'Cluster' },
  NON_LETHAL: { uk: 'Нелетальний', en: 'Non-Lethal' },
  SMALL_ARMS: { uk: 'Стрілецький набій', en: 'Small Arms' },
}

export const WEAPON_CATEGORY_LABELS: Record<WeaponCategory, BilingualLabel> = {
  SMALL_ARMS: { uk: 'Стрілецька зброя', en: 'Small Arms' },
  MACHINE_GUN: { uk: 'Кулемет', en: 'Machine Gun' },
  AUTOCANNON: { uk: 'Автоматична гармата', en: 'Autocannon' },
  TANK_GUN: { uk: 'Танкова гармата', en: 'Tank Gun' },
  ATGM: { uk: 'ПТРК', en: 'ATGM' },
  MANPADS_SAM: { uk: 'ПЗРК / ЗРК', en: 'MANPADS / SAM' },
  MORTAR: { uk: 'Міномет', en: 'Mortar' },
  HOWITZER_MLRS: { uk: 'Гаубиця / РСЗВ', en: 'Howitzer / MLRS' },
  AERIAL_DROP: { uk: 'Авіабомба / Скид БПЛА', en: 'Aerial Drop' },
  FPV_LOITERING: { uk: 'FPV / Баражуючий БП', en: 'FPV / Loitering' },
  NON_LETHAL: { uk: 'Нелетальний засіб', en: 'Non-Lethal' },
}

export const GUIDANCE_TYPE_LABELS: Record<GuidanceType, BilingualLabel> = {
  OPTICAL: { uk: 'Оптичне', en: 'Optical' },
  LASER: { uk: 'Лазерне', en: 'Laser' },
  IR: { uk: 'ІЧ / Теплове (IIR)', en: 'IR / Thermal' },
  RADAR: { uk: 'РЛС (Радіолокаційне)', en: 'Radar' },
  FPV: { uk: 'FPV (Ручне операторське)', en: 'FPV Operator' },
  BALLISTIC: { uk: 'Балістичне / Координатне', en: 'Ballistic' },
  MANUAL: { uk: 'Ручне / Механічне', en: 'Manual' },
}

export const SENSOR_TYPE_LABELS: Record<SensorType, BilingualLabel> = {
  OPTICAL: { uk: 'Оптика (Денна)', en: 'Optical' },
  NVG: { uk: 'ПНБ (Нічне бачення)', en: 'NVG' },
  FLIR: { uk: 'ТПВ (Тепловізор FLIR)', en: 'Thermal (FLIR)' },
  RADAR_GROUND: { uk: 'РЛС наземної розвідки', en: 'Ground Radar' },
  RADAR_AIR: { uk: 'РЛС повітряної обстановки', en: 'Air Radar' },
  RADAR_COUNTER_BATTERY: { uk: 'Контрбатарейна РЛС', en: 'Counter-Battery Radar' },
  ACOUSTIC: { uk: 'Акустичний сенсор', en: 'Acoustic' },
  SIGINT: { uk: 'РТР / SIGINT', en: 'SIGINT' },
  K9: { uk: 'Кінологічний (K9)', en: 'Canine (K9)' },
  CAMERA_TRAP: { uk: 'Фотопастка', en: 'Camera Trap' },
  SEISMIC: { uk: 'Сейсмодатчик', en: 'Seismic' },
}

export const MOBILITY_DOMAIN_LABELS: Record<MobilityDomain, BilingualLabel> = {
  INFANTRY: { uk: 'Піший порядок', en: 'Infantry (Foot)' },
  WHEELED: { uk: 'Колісна техніка', en: 'Wheeled' },
  TRACKED: { uk: 'Гусенична техніка', en: 'Tracked' },
  AMPHIBIOUS: { uk: 'Амфібійна техніка', en: 'Amphibious' },
  UAV_MULTIROTOR: { uk: 'БПЛА Мультиротор', en: 'UAV Multirotor' },
  UAV_FIXED_WING: { uk: 'БПЛА Літакового типу', en: 'UAV Fixed-Wing' },
  HELICOPTER: { uk: 'Гелікоптер', en: 'Helicopter' },
  WATERCRAFT: { uk: 'Плавзасіб / Катер', en: 'Watercraft' },
  STATIC: { uk: 'Стаціонарний', en: 'Static' },
}

export const PASSABILITY_LABELS: Record<PassabilityType, BilingualLabel> = {
  PASSABLE: { uk: 'Прохідний', en: 'Passable' },
  SLOW: { uk: 'Уповільнений рух', en: 'Slow' },
  IMPASSABLE: { uk: 'Непрохідний', en: 'Impassable' },
  BRIDGE_LOAD: { uk: 'Міст (обмеження тоннажу)', en: 'Bridge Load Limit' },
}

export const EW_PATTERN_LABELS: Record<EwPattern, BilingualLabel> = {
  DOME: { uk: 'Купол (360°)', en: 'Dome (360°)' },
  SECTOR: { uk: 'Спрямований сектор', en: 'Directional Sector' },
}

export function getBilingualLabel<K extends string>(
  dict: Record<K, BilingualLabel>,
  key: K,
  locale: Locale,
): string {
  const entry = dict[key]
  return locale === 'uk' ? entry.uk : entry.en
}

// ---------------------------------------------------------------------------
// Default Draft Factories
// ---------------------------------------------------------------------------

export function createEmptyAmmoPayload(): SaveAmmoPayload {
  return {
    code: '',
    name: '',
    description: '',
    caliberMm: 30,
    ammoType: 'HE',
    muzzleVelocityMs: 960,
    weightKg: 0.39,
    penetrationCurve: [
      { distanceM: 100, rhaMm: 45 },
      { distanceM: 1000, rhaMm: 28 },
    ],
    blastRadiusM: 4,
    fragRadiusM: 15,
    smokeDurationSec: 0,
    smokeRadiusM: 0,
    damageHp: 25,
    nonLethal: false,
    tags: [],
  }
}

export function createEmptyWeaponPayload(): SaveWeaponPayload {
  return {
    code: '',
    name: '',
    description: '',
    category: 'AUTOCANNON',
    guidanceType: 'OPTICAL',
    compatibleAmmoIds: [],
    minRangeM: 20,
    effectiveRangeM: 1800,
    maxRangeM: 3000,
    rateOfFireRpm: 200,
    burstSize: 5,
    reloadTimeSec: 12,
    cepM: 1.5,
    stabilized: true,
    indirectFire: false,
    projectileFlightSpeedMs: 960,
    tags: [],
  }
}

export function createEmptySensorPayload(): SaveSensorPayload {
  return {
    code: '',
    name: '',
    description: '',
    sensorType: 'OPTICAL',
    detectionRangeM: 3500,
    recognitionRangeM: 2000,
    identificationRangeM: 1200,
    fovDeg: 45,
    nightEffectiveness: 0.25,
    foliagePenetration: 0.2,
    smokeWeatherPenetration: 0.15,
    detectsFootprints: false,
    passive: true,
    requiresLos: true,
    tags: [],
  }
}

export function createEmptyCommsPayload(): SaveCommsPayload {
  return {
    code: '',
    name: '',
    description: '',
    frequencyBand: 'VHF 30-88 MHz',
    powerWatts: 10,
    maxRangeKm: 12,
    ewResistance: 0.6,
    encrypted: true,
    canRelay: false,
    uavRelayCapable: false,
    tags: [],
  }
}

export function createEmptyEwPayload(): SaveEwPayload {
  return {
    code: '',
    name: '',
    description: '',
    pattern: 'DOME',
    radiusM: 2500,
    sectorAngleDeg: 360,
    jammingPower: 0.75,
    suppressesUav: true,
    suppressesFpv: true,
    suppressesGnss: false,
    suppressesVhfUhf: false,
    tags: [],
  }
}

export function createEmptyUnitPayload(): SaveUnitTemplatePayload {
  return {
    code: '',
    name: '',
    description: '',
    category: 'MECHANIZED',
    sidc20: '10031000001211020000',
    defaultAmplifiers: {},
    defaultAssetId: null,
    defaultMaterialId: null,
    armor: {
      frontKeMm: 60,
      sideKeMm: 25,
      rearKeMm: 15,
      topKeMm: 15,
      frontCeMm: 80,
      sideCeMm: 30,
      rearCeMm: 20,
      topCeMm: 20,
      hasEra: false,
      hasAps: false,
      crewCount: 3,
      maxHp: 100,
      criticalModules: ['engine', 'turret', 'optics', 'tracks'],
    },
    mobility: {
      domain: 'TRACKED',
      maxSpeedRoadKmh: 65,
      maxSpeedOffroadKmh: 40,
      maxSlopeDeg: 30,
      rangeKm: 500,
      enduranceMin: 0,
      maxAltitudeM: 0,
      amphibious: false,
    },
    equipment: {
      weapons: [],
      sensors: [],
      commsIds: [],
      ewIds: [],
    },
    capabilities: {
      troopCapacity: 7,
      cargoAmmoKg: 0,
      cargoFuelL: 0,
      medevacSlots: 0,
      canLayMines: false,
      canClearMines: false,
      canInspectDrg: false,
      canDetain: false,
      canDeploySensors: false,
      canTrackFootprints: false,
      civilianDisguiseCapable: false,
    },
    opticalSignature: 0.7,
    thermalSignature: 0.65,
    radarCrossSectionM2: 8.0,
    tags: [],
  }
}

export function createEmptyMapObjectPayload(): SaveMapObjectTemplatePayload {
  return {
    code: '',
    name: '',
    description: '',
    category: 'BUILDING',
    sidc20: null,
    vectorStyle: {
      fillColor: '#4c525d',
      strokeColor: '#7a8291',
      opacity: 0.75,
    },
    defaultAssetId: null,
    defaultMaterialId: null,
    physics: {
      heightM: 8,
      widthM: 12,
      lengthM: 18,
      blocksLos: true,
      losOpacity: 1,
      passability: 'IMPASSABLE',
      coverLevel: 0.75,
      protectionRhaMm: 40,
      maxHp: 250,
      destructible: true,
      bridgeCapacityTons: 0,
      garrisonCapacity: 12,
      osmMatchTags: ['building=yes'],
    },
    tags: [],
  }
}
