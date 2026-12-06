import type { Locale } from '@/shared/types/system'
import type { BilingualLabel, MobilityDomain } from '@/modules/catalog-studio/types/catalog'

// ---------------------------------------------------------------------------
// Strictly Typed GeoJSON Primitives (structurally compatible with @types/geojson)
// ---------------------------------------------------------------------------

export type GeoJsonPosition = number[]

export interface GeoJsonPoint {
  type: 'Point'
  coordinates: GeoJsonPosition
}

export interface GeoJsonMultiPoint {
  type: 'MultiPoint'
  coordinates: GeoJsonPosition[]
}

export interface GeoJsonLineString {
  type: 'LineString'
  coordinates: GeoJsonPosition[]
}

export interface GeoJsonMultiLineString {
  type: 'MultiLineString'
  coordinates: GeoJsonPosition[][]
}

export interface GeoJsonPolygon {
  type: 'Polygon'
  coordinates: GeoJsonPosition[][]
}

export interface GeoJsonMultiPolygon {
  type: 'MultiPolygon'
  coordinates: GeoJsonPosition[][][]
}

export type GeoJsonGeometry =
  | GeoJsonPoint
  | GeoJsonMultiPoint
  | GeoJsonLineString
  | GeoJsonMultiLineString
  | GeoJsonPolygon
  | GeoJsonMultiPolygon

export interface GeoJsonFeature<
  G extends GeoJsonGeometry = GeoJsonGeometry,
  P extends Record<string, unknown> = Record<string, unknown>,
> {
  type: 'Feature'
  id?: string | number
  geometry: G
  properties: P | null
}

export interface GeoJsonFeatureCollection<
  G extends GeoJsonGeometry = GeoJsonGeometry,
  P extends Record<string, unknown> = Record<string, unknown>,
> {
  type: 'FeatureCollection'
  features: GeoJsonFeature<G, P>[]
}

export type GeoJsonObject = GeoJsonGeometry | GeoJsonFeature | GeoJsonFeatureCollection

export interface GeoCoord {
  lon: number
  lat: number
}

// ---------------------------------------------------------------------------
// Backend API Contract Types (/api/v1/gis/**)
// ---------------------------------------------------------------------------

export type TileSourceKind = 'RASTER_XYZ' | 'DEM_TERRARIUM' | 'OVERPASS_API'

export type TileSourceCategory =
  | 'SATELLITE'
  | 'TOPO'
  | 'OSM'
  | 'TACTICAL_GRAY'
  | 'DEM'
  | 'OSM_OVERPASS'

export interface BaseTileSource {
  id: string
  code: string
  name: string
  kind: TileSourceKind
  category: TileSourceCategory
  urlTemplate: string
  attribution: string | null
  minZoom: number
  maxZoom: number
  enabled: boolean
  defaultSource: boolean
}

export type SaveTileSourcePayload = Omit<BaseTileSource, 'id'>

export interface TileArchiveImportResult {
  sourceCode: string
  tilesImported: number
}

export type MapScalePreset = 'MICRO_TACTICAL' | 'TACTICAL' | 'OPERATIONAL'

export type MapExtractionStatus = 'EXTRACTING' | 'READY' | 'FAILED'

export interface TerrainMap {
  id: string
  name: string
  description: string | null
  scalePreset: MapScalePreset
  minLon: number
  minLat: number
  maxLon: number
  maxLat: number
  centerLon: number
  centerLat: number
  utmSrid: number
  widthM: number
  heightM: number
  demGridCols: number
  demGridRows: number
  demResolutionM: number
  minElevationM: number
  maxElevationM: number
  lodManifest: Record<string, unknown> | null
  status: MapExtractionStatus
  progressPct: number
  statusMessage: string | null
  objectCount: number
  patchCount: number
  createdBy: string
  createdAt: string
  updatedAt: string
}

export interface ExtractMapPayload {
  name: string
  description?: string | null
  minLon: number
  minLat: number
  maxLon: number
  maxLat: number
  scalePreset?: MapScalePreset
  basemapSourceCodes: string[]
  fetchDem: boolean
  fetchOsm: boolean
  osmLayers: string[]
  cacheBasemapTiles: boolean
  targetGridSize?: number
}

export interface UpdateMapPayload {
  name?: string
  description?: string | null
}

export interface HeightmapGrid {
  mapId: string
  lod: number
  cols: number
  rows: number
  minLon: number
  minLat: number
  maxLon: number
  maxLat: number
  widthM: number
  heightM: number
  minElevationM: number
  maxElevationM: number
  elevations: number[]
}

export type TerrainBrushOperation = 'RAISE' | 'LOWER' | 'SMOOTH' | 'FLATTEN' | 'TRENCH'

export interface TerrainBrushPayload {
  operation: TerrainBrushOperation
  lon: number
  lat: number
  radiusM: number
  strengthM: number
  targetElevationM?: number | null
  endLon?: number | null
  endLat?: number | null
}

export interface GeoJsonImportResult {
  objectsImported: number
  patchesImported: number
}

export interface MapObjectOverrideProps {
  heightM?: number
  widthM?: number
  lengthM?: number
  blocksLos?: boolean
  losOpacity?: number
  coverLevel?: number
  protectionRhaMm?: number
  maxHp?: number
  bridgeCapacityTons?: number
  garrisonCapacity?: number
  [key: string]: unknown
}

export interface MapObject {
  id: string
  mapId: string
  templateId: string | null
  name: string
  source: string
  osmId: string | null
  lon: number
  lat: number
  elevationM: number
  rotationDeg: number
  scale: number
  overrideAssetId: string | null
  overrideMaterialId: string | null
  overrideSidc: string | null
  overrideProps: MapObjectOverrideProps
  footprintGeojson: GeoJsonObject | null
  createdAt: string
  updatedAt: string
}

export interface CreateMapObjectPayload {
  templateId?: string | null
  name: string
  lon: number
  lat: number
  elevationM?: number | null
  rotationDeg?: number
  scale?: number
  overrideAssetId?: string | null
  overrideMaterialId?: string | null
  overrideSidc?: string | null
  overrideProps?: MapObjectOverrideProps
  footprintGeojson?: GeoJsonObject | null
}

export interface UpdateMapObjectPayload {
  templateId?: string | null
  name?: string
  lon?: number
  lat?: number
  elevationM?: number | null
  rotationDeg?: number
  scale?: number
  overrideAssetId?: string | null
  clearOverrideAssetId?: boolean
  overrideMaterialId?: string | null
  clearOverrideMaterialId?: boolean
  overrideSidc?: string | null
  clearOverrideSidc?: boolean
  overrideProps?: MapObjectOverrideProps
  footprintGeojson?: GeoJsonObject | null
}

export const NO_BASEMAP_CODE = 'none'

export type SurfaceType =
  | 'SOIL'
  | 'ASPHALT'
  | 'ROAD'
  | 'RAILWAY'
  | 'FOREST'
  | 'TREE_ROW'
  | 'SCRUB'
  | 'ORCHARD'
  | 'MEADOW'
  | 'FARMLAND'
  | 'SWAMP'
  | 'WATER'
  | 'BEACH_SAND'
  | 'ROCK_CLIFF'
  | 'URBAN_ZONE'
  | 'POWER_LINE'
  | 'BARRIER'
  | 'KSS'
  | 'TRENCH'
  | 'MINEFIELD'
  | 'CONTAMINATION'
  | 'FIRE'
  | 'BORDER_LINE'

export interface MapSurfacePatch {
  id: string
  mapId: string
  name: string
  surfaceType: SurfaceType
  geojson: GeoJsonObject
  props: Record<string, unknown>
  createdAt: string
  updatedAt: string
}

export interface CreateSurfacePatchPayload {
  name: string
  surfaceType: SurfaceType
  geojson: GeoJsonObject
  props?: Record<string, unknown>
}

export interface ElevationPoint {
  lon: number
  lat: number
  elevationM: number
  surfaceType: SurfaceType | string
}

export interface LosPoint {
  lon: number
  lat: number
  elevationM: number
}

export interface LosProfileSample {
  distanceM: number
  lon: number
  lat: number
  terrainM: number
  obstacleTopM: number
  rayHeightM: number
  curvatureDropM: number
  surfaceType: string
}

export interface LosRequest {
  fromLon: number
  fromLat: number
  fromHeightM: number
  toLon: number
  toLat: number
  toHeightM: number
  accountEarthCurvature?: boolean
  samples?: number
}

export interface LosResult {
  visible: boolean
  distanceM: number
  earthCurvatureDropMaxM: number
  blockingReason: string | null
  blockingPoint: LosPoint | null
  blockingObjectId: string | null
  blockingObjectName: string | null
  profile: LosProfileSample[]
}

export interface ViewshedRequest {
  observerLon: number
  observerLat: number
  observerHeightM: number
  targetHeightM?: number
  radiusM: number
  gridResolution?: number
}

export interface ViewshedResult {
  observerLon: number
  observerLat: number
  observerHeightM: number
  radiusM: number
  visibleCellCount: number
  totalCellCount: number
  visiblePercent: number
  visibleGeojson: GeoJsonObject
}

export interface RadioHorizonRequest {
  txLon: number
  txLat: number
  txHeightM: number
  rxLon: number
  rxLat: number
  rxHeightM: number
  frequencyMhz: number
}

export interface RadioHorizonResult {
  linkClear: boolean
  distanceM: number
  radioHorizonM: number
  worstFresnelClearanceRatio: number
  terrainClearanceMinM: number
  losVisible: boolean
}

export interface PathRequest {
  fromLon: number
  fromLat: number
  toLon: number
  toLat: number
  domain: MobilityDomain
  weightTons?: number
  avoidMinefields?: boolean
}

export interface PathWaypoint {
  lon: number
  lat: number
  elevationM: number
}

export interface PathResult {
  reachable: boolean
  totalDistanceM: number
  estimatedDurationSec: number
  maxSlopeDeg: number
  crossesMinefield: boolean
  usedBridgeNames: string[]
  waypoints: PathWaypoint[]
  geojson: GeoJsonObject | null
}

// ---------------------------------------------------------------------------
// UI State Types
// ---------------------------------------------------------------------------

export type MapViewMode = '2D' | 'SPLIT' | '3D'

export type MapEditorTool =
  | 'SELECT'
  | 'PLACE_OBJECT'
  | 'TERRAIN_BRUSH'
  | 'DRAW_PATCH'
  | 'LOS'
  | 'VIEWSHED'
  | 'PATH'

export interface CursorElevationInfo {
  lon: number
  lat: number
  elevationM: number | null
  surfaceType: string | null
}

export interface SurfaceStyleSpec {
  fillColor: string
  strokeColor: string
  opacity: number
  isLine: boolean
  lineWidth: number
  dashed: boolean
}

// ---------------------------------------------------------------------------
// Bilingual Dictionaries & Tactical Muted Styles
// ---------------------------------------------------------------------------

export const SCALE_PRESET_LABELS: Record<MapScalePreset, BilingualLabel> = {
  MICRO_TACTICAL: { uk: 'Мікротактика', en: 'Micro-Tactical' },
  TACTICAL: { uk: 'Тактична', en: 'Tactical' },
  OPERATIONAL: { uk: 'Оперативна', en: 'Operational' },
}

export const SURFACE_TYPE_LABELS: Record<SurfaceType, BilingualLabel> = {
  WATER: { uk: 'Водойма / Річка', en: 'Water / River' },
  SWAMP: { uk: 'Болото / Плавні', en: 'Swamp / Wetland' },
  BEACH_SAND: { uk: 'Пляж / Пісок', en: 'Beach / Sand' },
  FOREST: { uk: 'Ліс / Лісовий масив', en: 'Forest / Woodland' },
  TREE_ROW: { uk: 'Лісосмуга / Посадка', en: 'Treeline / Windbreak' },
  SCRUB: { uk: 'Чагарник / Кущі', en: 'Scrub / Bushes' },
  ORCHARD: { uk: 'Сад / Виноградник', en: 'Orchard / Vineyard' },
  MEADOW: { uk: 'Лука / Трава / Парк', en: 'Meadow / Grassland / Park' },
  FARMLAND: { uk: 'Поле / Рілля / Городи', en: 'Farmland / Fields' },
  ROCK_CLIFF: { uk: 'Скелі / Урвище / Карʼєр', en: 'Cliff / Rock / Quarry' },
  URBAN_ZONE: { uk: 'Забудована / Промзона', en: 'Urban / Industrial Zone' },
  ASPHALT: { uk: 'Траса / Асфальт', en: 'Paved Highway / Asphalt' },
  ROAD: { uk: 'Ґрунтова дорога / Стежка', en: 'Unpaved Road / Track / Path' },
  RAILWAY: { uk: 'Залізниця', en: 'Railway' },
  POWER_LINE: { uk: 'ЛЕП (Електромережа)', en: 'Power Line' },
  BARRIER: { uk: 'Огородження / Паркан', en: 'Fence / Wall / Barrier' },
  KSS: { uk: 'КСС (Слідова смуга)', en: 'KSS Trace Strip' },
  TRENCH: { uk: 'Траншея / Окоп', en: 'Trench / Entrenchment' },
  MINEFIELD: { uk: 'Мінне поле', en: 'Minefield' },
  CONTAMINATION: { uk: 'Зона зараження (РХБ)', en: 'CBRN Contamination' },
  FIRE: { uk: 'Осередок пожежі', en: 'Fire Zone' },
  BORDER_LINE: { uk: 'Лінія держкордону', en: 'State Border Line' },
  SOIL: { uk: 'Ґрунт / Відкрита земля', en: 'Soil / Open Ground' },
}

export const SURFACE_TYPE_STYLES: Record<SurfaceType, SurfaceStyleSpec> = {
  SOIL: {
    fillColor: '#5c5548',
    strokeColor: '#786f5f',
    opacity: 0.3,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  URBAN_ZONE: {
    fillColor: '#3a3e46',
    strokeColor: '#4c515c',
    opacity: 0.42,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  FARMLAND: {
    fillColor: '#56503c',
    strokeColor: '#6d654d',
    opacity: 0.34,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  MEADOW: {
    fillColor: '#475942',
    strokeColor: '#5d7357',
    opacity: 0.36,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  BEACH_SAND: {
    fillColor: '#867858',
    strokeColor: '#a3936e',
    opacity: 0.56,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  ROCK_CLIFF: {
    fillColor: '#5c5956',
    strokeColor: '#8c867f',
    opacity: 0.62,
    isLine: false,
    lineWidth: 2,
    dashed: false,
  },
  ORCHARD: {
    fillColor: '#3f573d',
    strokeColor: '#567554',
    opacity: 0.48,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  SCRUB: {
    fillColor: '#43543d',
    strokeColor: '#5c7054',
    opacity: 0.46,
    isLine: false,
    lineWidth: 1,
    dashed: false,
  },
  FOREST: {
    fillColor: '#2f4936',
    strokeColor: '#44684e',
    opacity: 0.58,
    isLine: false,
    lineWidth: 1.2,
    dashed: false,
  },
  TREE_ROW: {
    fillColor: '#324d39',
    strokeColor: '#4a7054',
    opacity: 0.88,
    isLine: true,
    lineWidth: 3.5,
    dashed: false,
  },
  SWAMP: {
    fillColor: '#3f5650',
    strokeColor: '#5c7a72',
    opacity: 0.55,
    isLine: false,
    lineWidth: 1.5,
    dashed: true,
  },
  WATER: {
    fillColor: '#2d5373',
    strokeColor: '#4c7ba1',
    opacity: 0.72,
    isLine: false,
    lineWidth: 1.6,
    dashed: false,
  },
  ASPHALT: {
    fillColor: '#6d727c',
    strokeColor: '#a8afb9',
    opacity: 0.92,
    isLine: true,
    lineWidth: 3.2,
    dashed: false,
  },
  ROAD: {
    fillColor: '#6c6252',
    strokeColor: '#99886e',
    opacity: 0.84,
    isLine: true,
    lineWidth: 2.0,
    dashed: false,
  },
  RAILWAY: {
    fillColor: '#25282e',
    strokeColor: '#d0d5de',
    opacity: 0.95,
    isLine: true,
    lineWidth: 2.8,
    dashed: true,
  },
  POWER_LINE: {
    fillColor: '#7a7f8a',
    strokeColor: '#989faa',
    opacity: 0.75,
    isLine: true,
    lineWidth: 1.2,
    dashed: true,
  },
  BARRIER: {
    fillColor: '#635c55',
    strokeColor: '#8c8379',
    opacity: 0.8,
    isLine: true,
    lineWidth: 1.4,
    dashed: false,
  },
  KSS: {
    fillColor: '#9c8050',
    strokeColor: '#b89a64',
    opacity: 0.76,
    isLine: true,
    lineWidth: 4.5,
    dashed: false,
  },
  TRENCH: {
    fillColor: '#47423c',
    strokeColor: '#827a70',
    opacity: 0.85,
    isLine: true,
    lineWidth: 3.5,
    dashed: false,
  },
  MINEFIELD: {
    fillColor: '#8a4f4f',
    strokeColor: '#b06c6c',
    opacity: 0.36,
    isLine: false,
    lineWidth: 2,
    dashed: true,
  },
  CONTAMINATION: {
    fillColor: '#7d7749',
    strokeColor: '#a39b60',
    opacity: 0.36,
    isLine: false,
    lineWidth: 2,
    dashed: true,
  },
  FIRE: {
    fillColor: '#965d45',
    strokeColor: '#ba765a',
    opacity: 0.44,
    isLine: false,
    lineWidth: 2,
    dashed: false,
  },
  BORDER_LINE: {
    fillColor: '#875757',
    strokeColor: '#b56e6e',
    opacity: 0.9,
    isLine: true,
    lineWidth: 3,
    dashed: true,
  },
}

export interface ResolvedPatchVisual {
  fillColor: string
  strokeColor: string
  casingColor: string
  opacity: number
  lineWidth: number
  dashed: boolean
  roadTier: 'NONE' | 'HIGHWAY' | 'MAJOR' | 'LOCAL' | 'TRACK' | 'PATH' | 'RAIL' | 'WATER_LINE' | 'POWER' | 'OTHER'
  renderGroup: 'ZONE' | 'VEG_WATER' | 'LINE'
}

export function resolvePatchVisual(
  patch: MapSurfacePatch,
  solidBackground: boolean,
): ResolvedPatchVisual {
  const base = SURFACE_TYPE_STYLES[patch.surfaceType] ?? SURFACE_TYPE_STYLES.SOIL
  const props = patch.props ?? {}
  const hw = typeof props.highway === 'string' ? props.highway.toLowerCase() : ''
  const rw = typeof props.railway === 'string' ? props.railway.toLowerCase() : ''
  const ww = typeof props.waterway === 'string' ? props.waterway.toLowerCase() : ''
  const lu = typeof props.landuse === 'string' ? props.landuse.toLowerCase() : ''
  const leaf = typeof props.leafType === 'string' ? props.leafType.toLowerCase() : ''

  const opacityBoost = solidBackground ? 0.28 : 0
  const clampOp = (v: number): number => Math.min(0.95, Math.max(0.15, v))

  if (patch.surfaceType === 'RAILWAY') {
    const disused = rw === 'disused' || rw === 'abandoned'
    return {
      fillColor: '#22252b',
      strokeColor: disused ? '#7e838c' : '#d2d7e0',
      casingColor: disused ? '#32363e' : '#1b1e24',
      opacity: disused ? 0.65 : 0.95,
      lineWidth: disused ? 2.0 : 2.8,
      dashed: true,
      roadTier: 'RAIL',
      renderGroup: 'LINE',
    }
  }

  if (patch.surfaceType === 'ASPHALT' || patch.surfaceType === 'ROAD') {
    if (hw === 'motorway' || hw === 'trunk' || hw === 'motorway_link' || hw === 'trunk_link') {
      return {
        fillColor: '#c4ab7e',
        strokeColor: '#c8b288',
        casingColor: '#2b2822',
        opacity: 0.96,
        lineWidth: 5.2,
        dashed: false,
        roadTier: 'HIGHWAY',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'primary' || hw === 'primary_link') {
      return {
        fillColor: '#bfa982',
        strokeColor: '#c2ad87',
        casingColor: '#2d2a24',
        opacity: 0.95,
        lineWidth: 4.4,
        dashed: false,
        roadTier: 'HIGHWAY',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'secondary' || hw === 'secondary_link') {
      return {
        fillColor: '#b3b9c4',
        strokeColor: '#b5bcc7',
        casingColor: '#2b2e35',
        opacity: 0.93,
        lineWidth: 3.6,
        dashed: false,
        roadTier: 'MAJOR',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'tertiary' || hw === 'tertiary_link') {
      return {
        fillColor: '#9ea5b0',
        strokeColor: '#a2a9b5',
        casingColor: '#292c33',
        opacity: 0.9,
        lineWidth: 3.0,
        dashed: false,
        roadTier: 'MAJOR',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'unclassified' || hw === 'residential' || hw === 'living_street') {
      return {
        fillColor: '#858c97',
        strokeColor: '#8d94a0',
        casingColor: '#262930',
        opacity: 0.86,
        lineWidth: 2.3,
        dashed: false,
        roadTier: 'LOCAL',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'service') {
      return {
        fillColor: '#737982',
        strokeColor: '#7c828c',
        casingColor: '#262930',
        opacity: 0.78,
        lineWidth: 1.7,
        dashed: false,
        roadTier: 'LOCAL',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'track') {
      return {
        fillColor: '#8f7b5e',
        strokeColor: '#9c8666',
        casingColor: '#312b22',
        opacity: 0.82,
        lineWidth: 1.9,
        dashed: true,
        roadTier: 'TRACK',
        renderGroup: 'LINE',
      }
    }
    if (hw === 'path' || hw === 'footway' || hw === 'bridleway' || hw === 'steps') {
      return {
        fillColor: '#7a6f5c',
        strokeColor: '#8a7e69',
        casingColor: '#2c2822',
        opacity: 0.72,
        lineWidth: 1.2,
        dashed: true,
        roadTier: 'PATH',
        renderGroup: 'LINE',
      }
    }
    return {
      fillColor: base.fillColor,
      strokeColor: base.strokeColor,
      casingColor: '#272a30',
      opacity: base.opacity,
      lineWidth: base.lineWidth,
      dashed: base.dashed,
      roadTier: patch.surfaceType === 'ASPHALT' ? 'MAJOR' : 'LOCAL',
      renderGroup: 'LINE',
    }
  }

  if (patch.surfaceType === 'WATER') {
    const width =
      ww === 'river' || ww === 'canal'
        ? 3.8
        : ww === 'stream'
          ? 1.6
          : ww === 'drain' || ww === 'ditch'
            ? 1.1
            : 1.5
    return {
      fillColor: '#2b5476',
      strokeColor: '#4c80ab',
      casingColor: '#1f3b52',
      opacity: clampOp(base.opacity + opacityBoost * 0.6),
      lineWidth: width,
      dashed: false,
      roadTier: ww ? 'WATER_LINE' : 'NONE',
      renderGroup: 'VEG_WATER',
    }
  }

  if (patch.surfaceType === 'FOREST') {
    const fill =
      leaf === 'needleleaved' ? '#273f31' : leaf === 'broadleaved' ? '#34523b' : '#2e4936'
    return {
      fillColor: fill,
      strokeColor: '#43694d',
      casingColor: '#223527',
      opacity: clampOp(base.opacity + opacityBoost),
      lineWidth: 1.1,
      dashed: false,
      roadTier: 'NONE',
      renderGroup: 'VEG_WATER',
    }
  }

  if (patch.surfaceType === 'FARMLAND') {
    const fill =
      lu === 'allotments' ? '#4d4d3e' : lu === 'farmyard' ? '#524a40' : '#59533e'
    return {
      fillColor: fill,
      strokeColor: '#6f684f',
      casingColor: '#3c382c',
      opacity: clampOp(base.opacity + opacityBoost),
      lineWidth: 0.9,
      dashed: false,
      roadTier: 'NONE',
      renderGroup: 'ZONE',
    }
  }

  if (patch.surfaceType === 'URBAN_ZONE') {
    const fill =
      lu === 'industrial' || lu === 'substation'
        ? '#423b42'
        : lu === 'cemetery'
          ? '#3b443e'
          : lu === 'commercial' || lu === 'retail'
            ? '#42404a'
            : '#383c44'
    return {
      fillColor: fill,
      strokeColor: '#4f5460',
      casingColor: '#2b2e35',
      opacity: clampOp(base.opacity + opacityBoost),
      lineWidth: 1,
      dashed: false,
      roadTier: 'NONE',
      renderGroup: 'ZONE',
    }
  }

  if (patch.surfaceType === 'POWER_LINE') {
    return {
      fillColor: base.fillColor,
      strokeColor: base.strokeColor,
      casingColor: '#24272d',
      opacity: 0.78,
      lineWidth: 1.2,
      dashed: true,
      roadTier: 'POWER',
      renderGroup: 'LINE',
    }
  }

  const isZone =
    patch.surfaceType === 'MEADOW' ||
    patch.surfaceType === 'BEACH_SAND' ||
    patch.surfaceType === 'ROCK_CLIFF' ||
    patch.surfaceType === 'SOIL'

  return {
    fillColor: base.fillColor,
    strokeColor: base.strokeColor,
    casingColor: '#262930',
    opacity: clampOp(base.opacity + (base.isLine ? 0 : opacityBoost)),
    lineWidth: base.lineWidth,
    dashed: base.dashed,
    roadTier: base.isLine ? 'OTHER' : 'NONE',
    renderGroup: base.isLine ? 'LINE' : isZone ? 'ZONE' : 'VEG_WATER',
  }
}

export const SURFACE_TYPE_ORDER: readonly SurfaceType[] = [
  'KSS',
  'FOREST',
  'TREE_ROW',
  'SCRUB',
  'ORCHARD',
  'MEADOW',
  'FARMLAND',
  'WATER',
  'SWAMP',
  'BEACH_SAND',
  'ROCK_CLIFF',
  'URBAN_ZONE',
  'ASPHALT',
  'ROAD',
  'RAILWAY',
  'POWER_LINE',
  'BARRIER',
  'MINEFIELD',
  'TRENCH',
  'BORDER_LINE',
  'SOIL',
  'CONTAMINATION',
  'FIRE',
]

export const BRUSH_OPERATION_LABELS: Record<TerrainBrushOperation, BilingualLabel> = {
  RAISE: { uk: 'Підняти рельєф', en: 'Raise Terrain' },
  LOWER: { uk: 'Опустити рельєф', en: 'Lower Terrain' },
  SMOOTH: { uk: 'Згладити рельєф', en: 'Smooth Terrain' },
  FLATTEN: { uk: 'Вирівняти висоту', en: 'Flatten Elevation' },
  TRENCH: { uk: 'Прорити траншею (2 тчк)', en: 'Dig Trench (2 pts)' },
}

export const EDITOR_TOOL_LABELS: Record<MapEditorTool, BilingualLabel> = {
  SELECT: { uk: 'Вибір', en: 'Select' },
  PLACE_OBJECT: { uk: 'Обʼєкт карти', en: 'Place Object' },
  TERRAIN_BRUSH: { uk: 'Пензель рельєфу', en: 'Terrain Brush' },
  DRAW_PATCH: { uk: 'Покриття / КСС', en: 'Surface / KSS' },
  LOS: { uk: '3D LOS', en: '3D LOS' },
  VIEWSHED: { uk: 'Viewshed', en: 'Viewshed' },
  PATH: { uk: 'Маршрут A*', en: 'A* Route' },
}

export const TILE_SOURCE_KIND_LABELS: Record<TileSourceKind, BilingualLabel> = {
  RASTER_XYZ: { uk: 'Растрова підкладка XYZ', en: 'Raster XYZ Basemap' },
  DEM_TERRARIUM: { uk: 'Висоти DEM (Terrarium RGB)', en: 'DEM Elevation (Terrarium)' },
  OVERPASS_API: { uk: 'Векторні дані OSM Overpass', en: 'OSM Overpass API' },
}

export const TILE_SOURCE_CATEGORY_LABELS: Record<TileSourceCategory, BilingualLabel> = {
  SATELLITE: { uk: 'Супутник', en: 'Satellite' },
  TOPO: { uk: 'Топокарта', en: 'Topographic' },
  OSM: { uk: 'Схема OSM', en: 'OSM Street' },
  TACTICAL_GRAY: { uk: 'Тактична сіра', en: 'Tactical Gray' },
  DEM: { uk: 'Модель висот DEM', en: 'DEM Relief' },
  OSM_OVERPASS: { uk: 'OSM Вектор', en: 'OSM Vector' },
}

export interface OsmLayerOption {
  code: string
  labelUk: string
  labelEn: string
}

export const OSM_LAYER_OPTIONS: readonly OsmLayerOption[] = [
  { code: 'buildings', labelUk: 'Будівлі та споруди', labelEn: 'Buildings & Structures' },
  { code: 'roads', labelUk: 'Дороги та шляхи', labelEn: 'Roads & Tracks' },
  { code: 'bridges', labelUk: 'Мости та переправи', labelEn: 'Bridges & Crossings' },
  { code: 'forests', labelUk: 'Ліси та лісосмуги', labelEn: 'Forests & Woods' },
  { code: 'water', labelUk: 'Водойми та річки', labelEn: 'Water & Rivers' },
  { code: 'borders', labelUk: 'Державний кордон / КПП', labelEn: 'Borders & Checkpoints' },
]

export interface QuickLocationPreset {
  id: string
  labelUk: string
  labelEn: string
  lon: number
  lat: number
  zoom: number
}

export const QUICK_LOCATION_PRESETS: readonly QuickLocationPreset[] = [
  { id: 'kyiv', labelUk: 'Київ', labelEn: 'Kyiv', lon: 30.5234, lat: 50.4501, zoom: 11 },
  { id: 'yavoriv', labelUk: 'Яворів', labelEn: 'Yavoriv', lon: 23.515, lat: 50.008, zoom: 11 },
  { id: 'carpathians', labelUk: 'Карпати', labelEn: 'Carpathians', lon: 24.565, lat: 48.29, zoom: 11 },
  { id: 'kharkiv', labelUk: 'Харків', labelEn: 'Kharkiv', lon: 36.2304, lat: 49.9935, zoom: 11 },
  { id: 'odesa', labelUk: 'Одеса', labelEn: 'Odesa', lon: 30.7233, lat: 46.4825, zoom: 11 },
  { id: 'warsaw', labelUk: 'Варшава', labelEn: 'Warsaw', lon: 21.0122, lat: 52.2297, zoom: 11 },
]

export interface WizardScaleBoxPreset {
  id: string
  labelUk: string
  labelEn: string
  sizeKm: number
  scalePreset: MapScalePreset
  defaultGridSize: number
  zoom: number
}

export const WIZARD_SCALE_BOXES: readonly WizardScaleBoxPreset[] = [
  {
    id: 'micro-2',
    labelUk: 'Мікротактика 2×2 км',
    labelEn: 'Micro-Tactical 2×2 km',
    sizeKm: 2,
    scalePreset: 'MICRO_TACTICAL',
    defaultGridSize: 128,
    zoom: 13.5,
  },
  {
    id: 'tactical-8',
    labelUk: 'Тактика 8×8 км',
    labelEn: 'Tactical 8×8 km',
    sizeKm: 8,
    scalePreset: 'TACTICAL',
    defaultGridSize: 128,
    zoom: 11.5,
  },
  {
    id: 'brigade-25',
    labelUk: 'Бригада 25×25 км',
    labelEn: 'Brigade 25×25 km',
    sizeKm: 25,
    scalePreset: 'TACTICAL',
    defaultGridSize: 128,
    zoom: 9.8,
  },
  {
    id: 'operational-100',
    labelUk: 'Оперативна 100×100 км',
    labelEn: 'Operational 100×100 km',
    sizeKm: 100,
    scalePreset: 'OPERATIONAL',
    defaultGridSize: 128,
    zoom: 7.8,
  },
]

// ---------------------------------------------------------------------------
// Geo Helpers
// ---------------------------------------------------------------------------

export function isLineSurfaceType(surfaceType: SurfaceType): boolean {
  return SURFACE_TYPE_STYLES[surfaceType].isLine
}

export function getGisLabel<K extends string>(
  dict: Record<K, BilingualLabel>,
  key: K,
  locale: Locale,
): string {
  const entry = dict[key]
  return locale === 'uk' ? entry.uk : entry.en
}

export function haversineDistanceM(a: GeoCoord, b: GeoCoord): number {
  const r = 6_371_000
  const dLat = ((b.lat - a.lat) * Math.PI) / 180
  const dLon = ((b.lon - a.lon) * Math.PI) / 180
  const lat1 = (a.lat * Math.PI) / 180
  const lat2 = (b.lat * Math.PI) / 180
  const sinLat = Math.sin(dLat / 2)
  const sinLon = Math.sin(dLon / 2)
  const h = sinLat * sinLat + Math.cos(lat1) * Math.cos(lat2) * sinLon * sinLon
  return 2 * r * Math.atan2(Math.sqrt(h), Math.sqrt(Math.max(0, 1 - h)))
}

export interface BboxRect {
  minLon: number
  minLat: number
  maxLon: number
  maxLat: number
}

export function bboxAroundCenter(centerLon: number, centerLat: number, sizeKm: number): BboxRect {
  const halfLatDeg = (sizeKm / 2) / 111.32
  const cosLat = Math.max(0.15, Math.cos((centerLat * Math.PI) / 180))
  const halfLonDeg = (sizeKm / 2) / (111.32 * cosLat)
  return {
    minLon: Number(Math.max(-180, centerLon - halfLonDeg).toFixed(6)),
    maxLon: Number(Math.min(180, centerLon + halfLonDeg).toFixed(6)),
    minLat: Number(Math.max(-85, centerLat - halfLatDeg).toFixed(6)),
    maxLat: Number(Math.min(85, centerLat + halfLatDeg).toFixed(6)),
  }
}

export function computeBboxDimensionsKm(bbox: BboxRect): { widthKm: number; heightKm: number } {
  const midLat = (bbox.minLat + bbox.maxLat) / 2
  const midLon = (bbox.minLon + bbox.maxLon) / 2
  const widthM = haversineDistanceM(
    { lon: bbox.minLon, lat: midLat },
    { lon: bbox.maxLon, lat: midLat },
  )
  const heightM = haversineDistanceM(
    { lon: midLon, lat: bbox.minLat },
    { lon: midLon, lat: bbox.maxLat },
  )
  return {
    widthKm: widthM / 1000,
    heightKm: heightM / 1000,
  }
}

export function sampleElevationFromGrid(
  grid: HeightmapGrid | null,
  lon: number,
  lat: number,
): number | null {
  if (!grid || grid.cols < 2 || grid.rows < 2 || grid.elevations.length < grid.cols * grid.rows) {
    return null
  }
  const lonSpan = grid.maxLon - grid.minLon
  const latSpan = grid.maxLat - grid.minLat
  if (lonSpan <= 0 || latSpan <= 0) return null

  const u = (lon - grid.minLon) / lonSpan
  const vNorth = (grid.maxLat - lat) / latSpan
  if (u < 0 || u > 1 || vNorth < 0 || vNorth > 1) return null

  const fx = u * (grid.cols - 1)
  const fy = vNorth * (grid.rows - 1)
  const x0 = Math.min(grid.cols - 2, Math.max(0, Math.floor(fx)))
  const y0 = Math.min(grid.rows - 2, Math.max(0, Math.floor(fy)))
  const tx = fx - x0
  const ty = fy - y0

  const idx00 = y0 * grid.cols + x0
  const idx10 = y0 * grid.cols + (x0 + 1)
  const idx01 = (y0 + 1) * grid.cols + x0
  const idx11 = (y0 + 1) * grid.cols + (x0 + 1)

  const e00 = grid.elevations[idx00] ?? grid.minElevationM
  const e10 = grid.elevations[idx10] ?? grid.minElevationM
  const e01 = grid.elevations[idx01] ?? grid.minElevationM
  const e11 = grid.elevations[idx11] ?? grid.minElevationM

  const top = e00 * (1 - tx) + e10 * tx
  const bottom = e01 * (1 - tx) + e11 * tx
  return top * (1 - ty) + bottom * ty
}

export function formatDistance(meters: number, locale: Locale): string {
  if (meters >= 1000) {
    return `${(meters / 1000).toFixed(2)} ${locale === 'uk' ? 'км' : 'km'}`
  }
  return `${Math.round(meters)} ${locale === 'uk' ? 'м' : 'm'}`
}

export function formatDuration(seconds: number, locale: Locale): string {
  const s = Math.max(0, Math.round(seconds))
  const hours = Math.floor(s / 3600)
  const mins = Math.floor((s % 3600) / 60)
  const secs = s % 60
  if (hours > 0) {
    return locale === 'uk' ? `${hours} год ${mins} хв` : `${hours}h ${mins}m`
  }
  if (mins > 0) {
    return locale === 'uk' ? `${mins} хв ${secs} с` : `${mins}m ${secs}s`
  }
  return locale === 'uk' ? `${secs} с` : `${secs}s`
}
