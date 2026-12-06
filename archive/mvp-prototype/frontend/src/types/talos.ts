export type WeaponCategory =
  | 'DIRECT_FIRE'
  | 'AUTOCANNON'
  | 'TANK_CANNON'
  | 'ATGM'
  | 'INDIRECT_MORTAR'
  | 'INDIRECT_ARTILLERY'
  | 'DRONE_DROP'
  | 'FPV_KAMIKAZE'
  | 'NON_LETHAL';

export interface WeaponDef {
  id: string;
  name: string;
  category: WeaponCategory;
  caliberMm: number;
  minRangeM: number;
  effectiveRangeM: number;
  maxRangeM: number;
  penetrationMm: number;
  heDamage: number;
  splashRadiusM: number;
  suppressionPower: number;
  rateOfFireRpm: number;
  projectileSpeedMs: number;
  accuracyCepM: number;
  defaultAmmo: number;
  guided: boolean;
  antiAir: boolean;
  description: string;
}

export type SensorType =
  | 'OPTICAL'
  | 'NVG'
  | 'THERMAL'
  | 'GROUND_RADAR'
  | 'UAV_EO_IR'
  | 'ACOUSTIC'
  | 'SEISMIC_TRAP'
  | 'K9_TRACKER'
  | 'SIGINT';

export interface SensorDef {
  id: string;
  name: string;
  type: SensorType;
  maxRangeM: number;
  fovDeg: number;
  detectionPower: number;
  nightEfficiency: number;
  foliagePenetration: number;
  detectsThermal: boolean;
  detectsFootprints: boolean;
  description: string;
}

export interface EwDef {
  id: string;
  name: string;
  radiusM: number;
  jamUavControl: boolean;
  jamGnss: boolean;
  jamRadioComms: boolean;
  power: number;
  description: string;
}

export interface ArmorProfile {
  frontMm: number;
  sideMm: number;
  rearMm: number;
  topMm: number;
}

export type MobilityDomain = 'FOOT' | 'WHEELED' | 'TRACKED' | 'AIR_ROTARY' | 'AIR_FIXED' | 'STATIONARY';

export interface MobilityProfile {
  domain: MobilityDomain;
  maxSpeedKmh: number;
  offroadFactor: number;
  forestFactor: number;
  slopeLimitDeg: number;
  amphibious: boolean;
  cruiseAltitudeM: number;
  batteryMinutes: number;
}

export type UnitCategory =
  | 'INFANTRY'
  | 'BORDER_PATROL'
  | 'VEHICLE_LIGHT'
  | 'MRAP'
  | 'IFV_APC'
  | 'TANK'
  | 'ARTILLERY'
  | 'UAV_RECON'
  | 'UAV_FPV'
  | 'EW_STATION'
  | 'COMMAND_POST'
  | 'CHECKPOINT'
  | 'CIVILIAN';

export interface UnitTemplate {
  id: string;
  name: string;
  shortName: string;
  category: UnitCategory;
  defaultFaction: string;
  sidc: string;
  archetype3d: string;
  personnelCount: number;
  maxHealth: number;
  thermalSignature: number;
  visualSignature: number;
  radarCrossSection: number;
  radioRangeM: number;
  armor: ArmorProfile;
  mobility: MobilityProfile;
  weaponIds: string[];
  sensorIds: string[];
  ewIds: string[];
  canInspect: boolean;
  canDetain: boolean;
  canDeployTraps: boolean;
  description: string;
}

export interface CatalogBundle {
  weapons: WeaponDef[];
  sensors: SensorDef[];
  ewSystems: EwDef[];
  templates: UnitTemplate[];
}

export interface BuildingFeature {
  id: string;
  name: string;
  x: number;
  y: number;
  widthM: number;
  lengthM: number;
  heightM: number;
  rotationDeg: number;
  kind: string;
  coverFactor: number;
  intact: boolean;
}

export interface SensorTrapFeature {
  id: string;
  name: string;
  faction: string;
  x: number;
  y: number;
  radiusM: number;
  sensorType: string;
  active: boolean;
}

export interface TerrainMap {
  id: string;
  name: string;
  description: string;
  regionType: string;
  gridWidth: number;
  gridHeight: number;
  cellSizeM: number;
  originLat: number;
  originLon: number;
  widthM: number;
  heightM: number;
  elevations: number[];
  surfaces: number[];
  buildings: BuildingFeature[];
  sensorTraps: SensorTrapFeature[];
  overlayImageDataUrl?: string | null;
  overlayOpacity: number;
}

export interface TerrainMapSummary {
  id: string;
  name: string;
  description: string;
  regionType: string;
  gridWidth: number;
  gridHeight: number;
  cellSizeM: number;
  widthM: number;
  heightM: number;
  buildingCount: number;
  trapCount: number;
}

export interface LosResult {
  visible: boolean;
  distanceM: number;
  foliageAccumulatedM: number;
  blockedX: number;
  blockedY: number;
  blockedReason: string;
}

export interface ViewshedResult {
  originX: number;
  originY: number;
  observerHeightM: number;
  maxRangeM: number;
  sampleGridW: number;
  sampleGridH: number;
  minX: number;
  minY: number;
  stepM: number;
  visibility: number[];
}

export type Faction = 'BLUE' | 'RED' | 'CIVILIAN' | 'NEUTRAL';
export type WeatherType = 'CLEAR' | 'OVERCAST' | 'FOG' | 'RAIN';

export interface UnitPlacement {
  id: string;
  callsign: string;
  templateId: string;
  faction: Faction;
  parentId?: string | null;
  seatRole?: string;
  x: number;
  y: number;
  headingDeg: number;
  disguisedAsCivilian: boolean;
  isViolator: boolean;
  initialOrderType?: string;
  targetX?: number | null;
  targetY?: number | null;
}

export interface TacticalGraphic {
  id: string;
  faction: Faction;
  type: string;
  label: string;
  color: string;
  points: [number, number][];
}

export interface ScenarioDef {
  id: string;
  name: string;
  description: string;
  mode: string;
  mapId: string;
  timeOfDayHours: number;
  weather: WeatherType;
  placements: UnitPlacement[];
  graphics: TacticalGraphic[];
}

export interface SimOrder {
  type: string;
  targetX?: number | null;
  targetY?: number | null;
  targetEntityId?: string | null;
  formation?: string;
  waypoints?: [number, number][];
  patrolLoop?: boolean;
  weaponId?: string | null;
}

export interface SimEntity {
  id: string;
  callsign: string;
  templateId: string;
  faction: Faction;
  parentId?: string | null;
  seatRole: string;
  x: number;
  y: number;
  z: number;
  headingDeg: number;
  speedMs: number;
  health: number;
  maxHealth: number;
  suppression: number;
  morale: number;
  fuelPct: number;
  batteryPct: number;
  alive: boolean;
  detained: boolean;
  disguisedAsCivilian: boolean;
  violator: boolean;
  revealedHostile: boolean;
  inCover: boolean;
  underEwJamming: boolean;
  commsConnected: boolean;
  ammo: Record<string, number>;
  currentOrder: SimOrder;
  currentPath: [number, number][];
  pathIndex: number;
  uavGimbalYawDeg: number;
  uavGimbalPitchDeg: number;
  statusText: string;
}

export interface DetectionContact {
  entityId: string;
  observerFaction: string;
  x: number;
  y: number;
  z: number;
  headingDeg: number;
  lastSeenSimTime: number;
  confidence: number;
  identified: boolean;
  perceivedFaction: string;
  perceivedTemplateId: string;
  perceivedCallsign: string;
  perceivedArchetype3d: string;
  detained: boolean;
  detectedBySensor: string;
}

export interface FootprintTrack {
  id: string;
  x: number;
  y: number;
  headingDeg: number;
  createdSimTime: number;
  sourceEntityId: string;
  sourceFaction: string;
  onKss: boolean;
  detectedByBlue: boolean;
  detectedByRed: boolean;
}

export interface Projectile {
  id: string;
  shooterId: string;
  shooterFaction: Faction;
  weaponId: string;
  category: WeaponCategory;
  startX: number;
  startY: number;
  startZ: number;
  x: number;
  y: number;
  z: number;
  targetX: number;
  targetY: number;
  targetZ: number;
  flightTimeSec: number;
  elapsedSec: number;
  arcHeightM: number;
}

export interface SimEffect {
  id: string;
  type: string;
  x: number;
  y: number;
  z: number;
  radiusM: number;
  createdSimTime: number;
  durationSec: number;
}

export interface EwZoneView {
  entityId: string;
  faction: string;
  name: string;
  x: number;
  y: number;
  radiusM: number;
  jamUavControl: boolean;
  jamGnss: boolean;
  jamRadioComms: boolean;
}

export interface SimLogEntry {
  simTime: number;
  category: string;
  faction: string;
  message: string;
  x?: number | null;
  y?: number | null;
}

export interface SimStats {
  blueTotal: number;
  blueAlive: number;
  redTotal: number;
  redAlive: number;
  civilianTotal: number;
  detainedCount: number;
  shotsFired: number;
  hitsLanded: number;
}

export interface SimStateView {
  simTime: number;
  running: boolean;
  timeScale: number;
  timeOfDayHours: number;
  weather: WeatherType;
  scenarioId: string;
  scenarioName: string;
  mapId: string;
  viewerRole: 'EXCON' | 'BLUE' | 'RED';
  entities: SimEntity[];
  contacts: DetectionContact[];
  tracks: FootprintTrack[];
  projectiles: Projectile[];
  effects: SimEffect[];
  ewZones: EwZoneView[];
  graphics: TacticalGraphic[];
  logs: SimLogEntry[];
  stats: SimStats;
  connectedSeats: number;
}

export interface AarEntityState {
  id: string;
  callsign: string;
  faction: string;
  templateId: string;
  x: number;
  y: number;
  z: number;
  headingDeg: number;
  health: number;
  maxHealth: number;
  alive: boolean;
  detained: boolean;
}

export interface AarSnapshot {
  simTime: number;
  blueAlive: number;
  redAlive: number;
  blueCasualties: number;
  redCasualties: number;
  detainedCount: number;
  shotsFired: number;
  entities: AarEntityState[];
}

export interface AarResponse {
  scenarioId: string;
  mapId: string;
  snapshots: AarSnapshot[];
  logs: SimLogEntry[];
}

export const SURFACE_DEFS = [
  { code: 0, key: 'OPEN', label: 'Рівнина / поле', color: '#394832', mapColor: '#485a3d' },
  { code: 1, key: 'ROAD', label: 'Дорога', color: '#78716c', mapColor: '#9a928a' },
  { code: 2, key: 'FOREST', label: 'Ліс / лісосмуга', color: '#1f3b26', mapColor: '#234a2c' },
  { code: 3, key: 'WATER', label: 'Річка / вода', color: '#1d4f7a', mapColor: '#24689c' },
  { code: 4, key: 'URBAN', label: 'Забудова / асфальт', color: '#52525b', mapColor: '#676873' },
  { code: 5, key: 'SWAMP', label: 'Болото / низина', color: '#2b4744', mapColor: '#365b55' },
  { code: 6, key: 'KSS', label: 'КСС (прикордонна смуга)', color: '#9a6b32', mapColor: '#c28b42' },
  { code: 7, key: 'MINEFIELD', label: 'Мінне поле', color: '#7f1d1d', mapColor: '#992b2b' },
  { code: 8, key: 'TRENCH', label: 'Окоп / ВОП', color: '#6b4f35', mapColor: '#7d5c3b' },
  { code: 9, key: 'BRIDGE', label: 'Міст', color: '#a8a29e', mapColor: '#cbd5e1' },
] as const;
