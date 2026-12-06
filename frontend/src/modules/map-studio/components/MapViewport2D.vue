<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  Map as MapLibreMap,
  NavigationControl,
  ScaleControl,
  type GeoJSONSource,
  type MapMouseEvent,
  type StyleSpecification,
} from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { Check, Compass, Undo2, X } from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import type { MapObjectTemplate } from '@/modules/catalog-studio/types/catalog'
import { buildTileProxyUrl, createMapLibreTransformRequest } from '../api/gisApi'
import {
  NO_BASEMAP_CODE,
  isLineSurfaceType,
  resolvePatchVisual,
  sampleElevationFromGrid,
  type BaseTileSource,
  type CursorElevationInfo,
  type GeoCoord,
  type GeoJsonFeature,
  type GeoJsonFeatureCollection,
  type GeoJsonGeometry,
  type GeoJsonObject,
  type HeightmapGrid,
  type LosResult,
  type MapEditorTool,
  type MapObject,
  type MapSurfacePatch,
  type PathResult,
  type SurfaceType,
  type TerrainBrushOperation,
  type TerrainMap,
  type ViewshedResult,
} from '../types/gis'

const props = defineProps<{
  terrainMap: TerrainMap | null
  heightmap: HeightmapGrid | null
  basemapCode: string
  basemapSource: BaseTileSource | null
  mapObjects: MapObject[]
  surfacePatches: MapSurfacePatch[]
  templatesById: Map<string, MapObjectTemplate>
  selectedObjectId: string | null
  editorTool: MapEditorTool
  brushOperation: TerrainBrushOperation
  brushRadiusM: number
  patchSurfaceType: SurfaceType
  losPoints: GeoCoord[]
  losResult: LosResult | null
  viewshedResult: ViewshedResult | null
  pathPoints: GeoCoord[]
  pathResult: PathResult | null
  draftPatchVertices: GeoCoord[]
}>()

const emit = defineEmits<{
  selectObject: [objectId: string | null]
  placeObject: [coord: GeoCoord]
  applyBrush: [payload: { lon: number; lat: number; endLon?: number | null; endLat?: number | null }]
  addPatchVertex: [coord: GeoCoord]
  finishPatch: []
  cancelPatch: []
  undoPatchVertex: []
  losClick: [coord: GeoCoord]
  viewshedClick: [coord: GeoCoord]
  pathClick: [coord: GeoCoord]
  cursorMove: [info: CursorElevationInfo | null]
  selectEmptyClick: [coord: GeoCoord]
}>()

const { locale } = useI18n()

const containerRef = ref<HTMLDivElement | null>(null)
const trenchStart = ref<GeoCoord | null>(null)
const hoverCoord = ref<GeoCoord | null>(null)

// Imperative MapLibre handles (never inside Vue reactive proxies)
let map: MapLibreMap | null = null
let mapLoaded = false
let resizeObserver: ResizeObserver | null = null
let lastFittedMapId: string | null = null

const isPatchLineMode = computed<boolean>(() => isLineSurfaceType(props.patchSurfaceType))
const minPatchVertices = computed<number>(() => (isPatchLineMode.value ? 2 : 3))
const canFinishPatch = computed<boolean>(
  () => props.draftPatchVertices.length >= minPatchVertices.value,
)

const toolBannerText = computed<string | null>(() => {
  switch (props.editorTool) {
    case 'PLACE_OBJECT':
      return locale.value === 'uk'
        ? 'Клікніть по карті для розміщення обраного обʼєкта'
        : 'Click on the map to place the selected object'
    case 'TERRAIN_BRUSH':
      if (props.brushOperation === 'TRENCH') {
        return trenchStart.value
          ? locale.value === 'uk'
            ? 'Траншея: клікніть кінцеву точку лінії'
            : 'Trench: click end point of trench line'
          : locale.value === 'uk'
            ? 'Траншея: клікніть початкову точку'
            : 'Trench: click start point'
      }
      return locale.value === 'uk'
        ? 'Пензель рельєфу: клікніть по карті для деформації висот'
        : 'Terrain brush: click map to modify terrain elevation'
    case 'DRAW_PATCH':
      return isPatchLineMode.value
        ? locale.value === 'uk'
          ? 'Клікайте вершини лінії (мін. 2), подвійний клік або «Завершити»'
          : 'Click polyline vertices (min 2), double-click or press Finish'
        : locale.value === 'uk'
          ? 'Клікайте вершини полігону (мін. 3), подвійний клік або «Завершити»'
          : 'Click polygon vertices (min 3), double-click or press Finish'
    case 'LOS':
      return props.losPoints.length === 1
        ? locale.value === 'uk'
          ? '3D LOS: клікніть точку B (ціль)'
          : '3D LOS: click point B (target)'
        : locale.value === 'uk'
          ? '3D LOS: клікніть точку A (спостерігач)'
          : '3D LOS: click point A (observer)'
    case 'VIEWSHED':
      return locale.value === 'uk'
        ? 'Viewshed: клікніть позицію КСП / спостерігача'
        : 'Viewshed: click observer / OP position'
    case 'PATH':
      return props.pathPoints.length === 1
        ? locale.value === 'uk'
          ? 'Маршрут A*: клікніть точку призначення'
          : 'A* Route: click destination point'
        : locale.value === 'uk'
          ? 'Маршрут A*: клікніть початкову точку'
          : 'A* Route: click start point'
    default:
      return null
  }
})

// ---------------------------------------------------------------------------
// GeoJSON Normalization & Feature Builders
// ---------------------------------------------------------------------------

function emptyFC(): GeoJsonFeatureCollection {
  return { type: 'FeatureCollection', features: [] }
}

function extractFeaturesFromGeoJson(
  geo: GeoJsonObject | null | undefined,
  extraProps: Record<string, unknown>,
): GeoJsonFeature[] {
  if (!geo) return []
  if (geo.type === 'FeatureCollection') {
    const out: GeoJsonFeature[] = []
    for (const f of geo.features) {
      if (f && f.geometry) {
        out.push({
          type: 'Feature',
          geometry: f.geometry,
          properties: { ...(f.properties ?? {}), ...extraProps },
        })
      }
    }
    return out
  }
  if (geo.type === 'Feature') {
    if (!geo.geometry) return []
    return [
      {
        type: 'Feature',
        geometry: geo.geometry,
        properties: { ...(geo.properties ?? {}), ...extraProps },
      },
    ]
  }
  return [
    {
      type: 'Feature',
      geometry: geo as GeoJsonGeometry,
      properties: { ...extraProps },
    },
  ]
}

function buildBboxFC(m: TerrainMap | null): GeoJsonFeatureCollection {
  if (!m) return emptyFC()
  const ring: number[][] = [
    [m.minLon, m.minLat],
    [m.maxLon, m.minLat],
    [m.maxLon, m.maxLat],
    [m.minLon, m.maxLat],
    [m.minLon, m.minLat],
  ]
  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: {},
        geometry: { type: 'Polygon', coordinates: [ring] },
      },
    ],
  }
}

function buildPatchesFC(patches: MapSurfacePatch[], solidBg: boolean): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []
  for (const patch of patches) {
    const vis = resolvePatchVisual(patch, solidBg)
    const unpacked = extractFeaturesFromGeoJson(patch.geojson, {
      patchId: patch.id,
      name: patch.name,
      surfaceType: patch.surfaceType,
      fillColor: vis.fillColor,
      strokeColor: vis.strokeColor,
      casingColor: vis.casingColor,
      fillOpacity: vis.opacity,
      lineWidth: vis.lineWidth,
      dashed: vis.dashed,
      roadTier: vis.roadTier,
      renderGroup: vis.renderGroup,
    })
    for (const f of unpacked) {
      const isGeomLine =
        f.geometry.type === 'LineString' || f.geometry.type === 'MultiLineString'
      features.push({
        ...f,
        properties: {
          ...(f.properties ?? {}),
          isLineGeom: isGeomLine,
        },
      })
    }
  }
  return { type: 'FeatureCollection', features }
}

function createOrientedRectPolygon(
  lon: number,
  lat: number,
  widthM: number,
  lengthM: number,
  rotationDeg: number,
): GeoJsonGeometry {
  const cosLat = Math.max(0.15, Math.cos((lat * Math.PI) / 180))
  const mPerDegLat = 111_320
  const mPerDegLon = 111_320 * cosLat
  const hw = Math.max(2, widthM) / 2
  const hl = Math.max(2, lengthM) / 2
  const rad = (rotationDeg * Math.PI) / 180
  const cosR = Math.cos(rad)
  const sinR = Math.sin(rad)

  const corners: [number, number][] = [
    [-hw, -hl],
    [hw, -hl],
    [hw, hl],
    [-hw, hl],
    [-hw, -hl],
  ]

  const ring = corners.map(([dx, dy]) => {
    const rx = dx * cosR - dy * sinR
    const ry = dx * sinR + dy * cosR
    return [lon + rx / mPerDegLon, lat + ry / mPerDegLat]
  })

  return {
    type: 'Polygon',
    coordinates: [ring],
  }
}

function buildBridgeAxisLine(
  lon: number,
  lat: number,
  lengthM: number,
  rotationDeg: number,
): GeoJsonGeometry {
  const cosLat = Math.max(0.15, Math.cos((lat * Math.PI) / 180))
  const halfLen = Math.max(6, lengthM) / 2
  const rad = (rotationDeg * Math.PI) / 180
  const dx = Math.sin(rad) * halfLen
  const dy = Math.cos(rad) * halfLen
  const dLon = dx / (111_320 * cosLat)
  const dLat = dy / 111_320
  return {
    type: 'LineString',
    coordinates: [
      [lon - dLon, lat - dLat],
      [lon + dLon, lat + dLat],
    ],
  }
}

function buildObjectsFootprintsFC(
  objects: MapObject[],
  templates: Map<string, MapObjectTemplate>,
  selectedId: string | null,
): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []
  for (const obj of objects) {
    const tpl = obj.templateId ? templates.get(obj.templateId) : undefined
    // Bridges have their own dedicated 2D bridge deck/parapet layers
    if (tpl?.category === 'BRIDGE') continue
    const isSelected = obj.id === selectedId
    const fillColor = tpl?.vectorStyle.fillColor ?? '#5f5b54'
    const strokeColor = isSelected ? '#8fb4db' : (tpl?.vectorStyle.strokeColor ?? '#34373e')
    const opacity = Math.max(0.75, tpl?.vectorStyle.opacity ?? 0.82)

    const baseProps: Record<string, unknown> = {
      objectId: obj.id,
      name: obj.name,
      category: tpl?.category ?? 'OTHER',
      fillColor,
      strokeColor,
      opacity,
      selected: isSelected,
    }

    if (obj.footprintGeojson) {
      const extracted = extractFeaturesFromGeoJson(obj.footprintGeojson, baseProps)
      for (const f of extracted) {
        if (f.geometry.type === 'Polygon' || f.geometry.type === 'MultiPolygon') {
          features.push(f)
        }
      }
    } else if (
      tpl?.category === 'BUILDING' ||
      tpl?.category === 'FORTIFICATION' ||
      tpl?.category === 'CHECKPOINT' ||
      tpl?.category === 'TREE_FOREST'
    ) {
      const w =
        typeof obj.overrideProps.widthM === 'number'
          ? obj.overrideProps.widthM
          : (tpl?.physics.widthM ?? 8)
      const l =
        typeof obj.overrideProps.lengthM === 'number'
          ? obj.overrideProps.lengthM
          : (tpl?.physics.lengthM ?? 10)
      const s = Math.max(0.25, obj.scale || 1)
      features.push({
        type: 'Feature',
        properties: baseProps,
        geometry: createOrientedRectPolygon(obj.lon, obj.lat, w * s, l * s, obj.rotationDeg),
      })
    }
  }
  return { type: 'FeatureCollection', features }
}

function buildObjectsBridgesFC(
  objects: MapObject[],
  templates: Map<string, MapObjectTemplate>,
  selectedId: string | null,
): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []
  for (const obj of objects) {
    const tpl = obj.templateId ? templates.get(obj.templateId) : undefined
    if (tpl?.category !== 'BRIDGE') continue
    const isSelected = obj.id === selectedId
    const bridgeType =
      typeof obj.overrideProps.bridgeType === 'string'
        ? obj.overrideProps.bridgeType
        : typeof obj.overrideProps.railway === 'string'
          ? 'RAILWAY'
          : 'ROAD'
    const widthM =
      typeof obj.overrideProps.widthM === 'number'
        ? obj.overrideProps.widthM
        : (tpl?.physics.widthM ?? 8)
    const deckWidthPx = Math.min(9, Math.max(3, widthM * 0.55))
    const deckColor =
      bridgeType === 'RAILWAY' ? '#363a42' : bridgeType === 'FOOT' ? '#8c7d65' : '#808794'
    const baseProps: Record<string, unknown> = {
      objectId: obj.id,
      name: obj.name,
      bridgeType,
      deckWidth: deckWidthPx,
      deckColor,
      selected: isSelected,
    }

    let added = false
    if (obj.footprintGeojson) {
      const extracted = extractFeaturesFromGeoJson(obj.footprintGeojson, baseProps)
      for (const f of extracted) {
        if (f.geometry.type === 'LineString' || f.geometry.type === 'MultiLineString') {
          features.push(f)
          added = true
        }
      }
    }
    if (!added) {
      const len =
        typeof obj.overrideProps.lengthM === 'number'
          ? obj.overrideProps.lengthM
          : (tpl?.physics.lengthM ?? 24)
      features.push({
        type: 'Feature',
        properties: baseProps,
        geometry: buildBridgeAxisLine(obj.lon, obj.lat, len, obj.rotationDeg),
      })
    }
  }
  return { type: 'FeatureCollection', features }
}

/**
 * Only render point markers for genuinely point-like infrastructure objects (towers, masts,
 * power poles, sensors) — NEVER dots on buildings or bridges. No APP-6D tactical symbols in Map Studio.
 */
function buildObjectsPointsFC(
  objects: MapObject[],
  templates: Map<string, MapObjectTemplate>,
  selectedId: string | null,
): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []
  for (const obj of objects) {
    const tpl = obj.templateId ? templates.get(obj.templateId) : undefined
    const cat = tpl?.category
    if (cat === 'BUILDING' || cat === 'BRIDGE' || cat === 'TREE_FOREST') continue
    if (obj.footprintGeojson) continue
    features.push({
      type: 'Feature',
      properties: {
        objectId: obj.id,
        name: obj.name,
        category: cat ?? 'OTHER',
        color:
          cat === 'OBSERVATION_TOWER'
            ? '#b5bac4'
            : cat === 'CHECKPOINT'
              ? '#c4a66a'
              : (tpl?.vectorStyle.strokeColor ?? '#9ea5b3'),
        selected: obj.id === selectedId,
      },
      geometry: {
        type: 'Point',
        coordinates: [obj.lon, obj.lat],
      },
    })
  }
  return { type: 'FeatureCollection', features }
}

function buildViewshedFC(result: ViewshedResult | null): GeoJsonFeatureCollection {
  if (!result) return emptyFC()
  const features = extractFeaturesFromGeoJson(result.visibleGeojson, { role: 'visible' })
  features.push({
    type: 'Feature',
    properties: { role: 'observer' },
    geometry: {
      type: 'Point',
      coordinates: [result.observerLon, result.observerLat],
    },
  })
  return { type: 'FeatureCollection', features }
}

function buildLosFC(
  result: LosResult | null,
  points: GeoCoord[],
): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []
  if (result && result.profile.length >= 2) {
    const first = result.profile[0]
    const last = result.profile[result.profile.length - 1]
    if (first && last) {
      features.push({
        type: 'Feature',
        properties: {
          role: 'los-line',
          visible: result.visible,
        },
        geometry: {
          type: 'LineString',
          coordinates: [
            [first.lon, first.lat],
            [last.lon, last.lat],
          ],
        },
      })
      features.push({
        type: 'Feature',
        properties: { role: 'endpoint' },
        geometry: { type: 'Point', coordinates: [first.lon, first.lat] },
      })
      features.push({
        type: 'Feature',
        properties: { role: 'endpoint' },
        geometry: { type: 'Point', coordinates: [last.lon, last.lat] },
      })
    }
    if (!result.visible && result.blockingPoint) {
      features.push({
        type: 'Feature',
        properties: { role: 'blocking' },
        geometry: {
          type: 'Point',
          coordinates: [result.blockingPoint.lon, result.blockingPoint.lat],
        },
      })
    }
  } else if (points.length > 0) {
    for (const p of points) {
      features.push({
        type: 'Feature',
        properties: { role: 'endpoint' },
        geometry: { type: 'Point', coordinates: [p.lon, p.lat] },
      })
    }
  }
  return { type: 'FeatureCollection', features }
}

function buildPathFC(
  result: PathResult | null,
  points: GeoCoord[],
): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []
  if (result) {
    if (result.geojson) {
      features.push(...extractFeaturesFromGeoJson(result.geojson, { role: 'route' }))
    } else if (result.waypoints.length >= 2) {
      features.push({
        type: 'Feature',
        properties: { role: 'route' },
        geometry: {
          type: 'LineString',
          coordinates: result.waypoints.map((w) => [w.lon, w.lat]),
        },
      })
    }
    const firstWp = result.waypoints[0]
    const lastWp = result.waypoints[result.waypoints.length - 1]
    if (firstWp) {
      features.push({
        type: 'Feature',
        properties: { role: 'start' },
        geometry: { type: 'Point', coordinates: [firstWp.lon, firstWp.lat] },
      })
    }
    if (lastWp) {
      features.push({
        type: 'Feature',
        properties: { role: 'end' },
        geometry: { type: 'Point', coordinates: [lastWp.lon, lastWp.lat] },
      })
    }
  } else if (points.length > 0) {
    for (const p of points) {
      features.push({
        type: 'Feature',
        properties: { role: 'start' },
        geometry: { type: 'Point', coordinates: [p.lon, p.lat] },
      })
    }
  }
  return { type: 'FeatureCollection', features }
}

function createCirclePolygon(center: GeoCoord, radiusM: number, segments = 28): GeoJsonGeometry {
  const cosLat = Math.max(0.15, Math.cos((center.lat * Math.PI) / 180))
  const dLat = radiusM / 111_320
  const dLon = radiusM / (111_320 * cosLat)
  const ring: number[][] = []
  for (let i = 0; i <= segments; i += 1) {
    const theta = (i / segments) * Math.PI * 2
    ring.push([center.lon + Math.cos(theta) * dLon, center.lat + Math.sin(theta) * dLat])
  }
  return { type: 'Polygon', coordinates: [ring] }
}

function buildDraftFC(): GeoJsonFeatureCollection {
  const features: GeoJsonFeature[] = []

  // Draft surface patch vertices
  if (props.editorTool === 'DRAW_PATCH' && props.draftPatchVertices.length > 0) {
    const coords = props.draftPatchVertices.map((v) => [v.lon, v.lat])
    if (hoverCoord.value) {
      coords.push([hoverCoord.value.lon, hoverCoord.value.lat])
    }
    if (coords.length >= 2) {
      features.push({
        type: 'Feature',
        properties: { role: 'draft-line' },
        geometry: { type: 'LineString', coordinates: coords },
      })
    }
    if (!isPatchLineMode.value && coords.length >= 3) {
      const first = coords[0]
      if (first) {
        features.push({
          type: 'Feature',
          properties: { role: 'draft-fill' },
          geometry: { type: 'Polygon', coordinates: [[...coords, first]] },
        })
      }
    }
    for (const v of props.draftPatchVertices) {
      features.push({
        type: 'Feature',
        properties: { role: 'draft-vertex' },
        geometry: { type: 'Point', coordinates: [v.lon, v.lat] },
      })
    }
  }

  // Terrain brush radius ring or trench line
  if (props.editorTool === 'TERRAIN_BRUSH') {
    if (hoverCoord.value) {
      features.push({
        type: 'Feature',
        properties: { role: 'brush-ring' },
        geometry: createCirclePolygon(hoverCoord.value, props.brushRadiusM),
      })
    }
    if (props.brushOperation === 'TRENCH' && trenchStart.value) {
      features.push({
        type: 'Feature',
        properties: { role: 'draft-vertex' },
        geometry: {
          type: 'Point',
          coordinates: [trenchStart.value.lon, trenchStart.value.lat],
        },
      })
      if (hoverCoord.value) {
        features.push({
          type: 'Feature',
          properties: { role: 'draft-line' },
          geometry: {
            type: 'LineString',
            coordinates: [
              [trenchStart.value.lon, trenchStart.value.lat],
              [hoverCoord.value.lon, hoverCoord.value.lat],
            ],
          },
        })
      }
    }
  }

  // Pending 2nd click line preview for LOS / PATH
  if (props.editorTool === 'LOS' && props.losPoints.length === 1 && hoverCoord.value) {
    const p0 = props.losPoints[0]
    if (p0) {
      features.push({
        type: 'Feature',
        properties: { role: 'draft-line' },
        geometry: {
          type: 'LineString',
          coordinates: [
            [p0.lon, p0.lat],
            [hoverCoord.value.lon, hoverCoord.value.lat],
          ],
        },
      })
    }
  }

  if (props.editorTool === 'PATH' && props.pathPoints.length === 1 && hoverCoord.value) {
    const p0 = props.pathPoints[0]
    if (p0) {
      features.push({
        type: 'Feature',
        properties: { role: 'draft-line' },
        geometry: {
          type: 'LineString',
          coordinates: [
            [p0.lon, p0.lat],
            [hoverCoord.value.lon, hoverCoord.value.lat],
          ],
        },
      })
    }
  }

  return { type: 'FeatureCollection', features }
}

function setGeoJsonSource(sourceId: string, data: GeoJsonFeatureCollection): void {
  if (!map || !mapLoaded) return
  const src = map.getSource(sourceId)
  if (src && src.type === 'geojson') {
    ;(src as GeoJSONSource).setData(data)
  }
}

// ---------------------------------------------------------------------------
// MapLibre Initialization & Lifecycle
// ---------------------------------------------------------------------------

function swapBasemapLayer(code: string): void {
  if (!map || !mapLoaded) return
  if (map.getLayer('basemap-layer')) {
    map.removeLayer('basemap-layer')
  }
  if (map.getSource('basemap')) {
    map.removeSource('basemap')
  }
  if (code !== NO_BASEMAP_CODE) {
    const tileUrl = buildTileProxyUrl(code)
    map.addSource('basemap', {
      type: 'raster',
      tiles: [tileUrl],
      tileSize: 256,
      minzoom: props.basemapSource?.minZoom ?? 0,
      maxzoom: props.basemapSource?.maxZoom ?? 19,
      attribution: props.basemapSource?.attribution ?? '',
    })
    const firstOverlay = map.getLayer('map-bbox-fill') ? 'map-bbox-fill' : undefined
    map.addLayer(
      {
        id: 'basemap-layer',
        type: 'raster',
        source: 'basemap',
      },
      firstOverlay,
    )
  }
  // Adjust vector surface contrast when switching between solid canvas and raster basemap
  setGeoJsonSource('patches', buildPatchesFC(props.surfacePatches, code === NO_BASEMAP_CODE))
}

function fitToTerrainMap(m: TerrainMap | null, duration = 350): void {
  if (!map || !m) return
  const minLon = Math.min(m.minLon, m.maxLon - 0.0005)
  const maxLon = Math.max(m.maxLon, m.minLon + 0.0005)
  const minLat = Math.min(m.minLat, m.maxLat - 0.0005)
  const maxLat = Math.max(m.maxLat, m.minLat + 0.0005)
  map.fitBounds(
    [
      [minLon, minLat],
      [maxLon, maxLat],
    ],
    { padding: 36, duration, maxZoom: 16 },
  )
}

function syncAllLayers(): void {
  if (!map || !mapLoaded) return
  const solidBg = props.basemapCode === NO_BASEMAP_CODE
  setGeoJsonSource('map-bbox', buildBboxFC(props.terrainMap))
  setGeoJsonSource('patches', buildPatchesFC(props.surfacePatches, solidBg))
  setGeoJsonSource('viewshed', buildViewshedFC(props.viewshedResult))
  setGeoJsonSource(
    'objects-footprints',
    buildObjectsFootprintsFC(props.mapObjects, props.templatesById, props.selectedObjectId),
  )
  setGeoJsonSource(
    'objects-bridges',
    buildObjectsBridgesFC(props.mapObjects, props.templatesById, props.selectedObjectId),
  )
  setGeoJsonSource(
    'objects-points',
    buildObjectsPointsFC(props.mapObjects, props.templatesById, props.selectedObjectId),
  )
  setGeoJsonSource('path', buildPathFC(props.pathResult, props.pathPoints))
  setGeoJsonSource('los', buildLosFC(props.losResult, props.losPoints))
  setGeoJsonSource('draft', buildDraftFC())
}

function syncCursorAndInteractions(): void {
  if (!map) return
  const canvas = map.getCanvas()
  if (props.editorTool === 'SELECT') {
    canvas.style.cursor = ''
    map.doubleClickZoom.enable()
  } else if (props.editorTool === 'DRAW_PATCH') {
    canvas.style.cursor = 'crosshair'
    map.doubleClickZoom.disable()
  } else {
    canvas.style.cursor = 'crosshair'
    map.doubleClickZoom.enable()
  }
}

function initMap(): void {
  const host = containerRef.value
  if (!host) return

  const initialCenter: [number, number] = props.terrainMap
    ? [props.terrainMap.centerLon, props.terrainMap.centerLat]
    : [30.5234, 50.4501]

  const code = props.basemapCode || 'carto-dark-gray'
  const sources: StyleSpecification['sources'] = {
    'map-bbox': { type: 'geojson', data: emptyFC() },
    patches: { type: 'geojson', data: emptyFC() },
    viewshed: { type: 'geojson', data: emptyFC() },
    'objects-footprints': { type: 'geojson', data: emptyFC() },
    'objects-bridges': { type: 'geojson', data: emptyFC() },
    'objects-points': { type: 'geojson', data: emptyFC() },
    path: { type: 'geojson', data: emptyFC() },
    los: { type: 'geojson', data: emptyFC() },
    draft: { type: 'geojson', data: emptyFC() },
  }
  const layers: StyleSpecification['layers'] = [
    {
      id: 'canvas-bg',
      type: 'background',
      paint: {
        'background-color': '#474035',
      },
    },
  ]

  if (code !== NO_BASEMAP_CODE) {
    sources.basemap = {
      type: 'raster',
      tiles: [buildTileProxyUrl(code)],
      tileSize: 256,
      minzoom: props.basemapSource?.minZoom ?? 0,
      maxzoom: props.basemapSource?.maxZoom ?? 19,
      attribution: props.basemapSource?.attribution ?? '',
    }
    layers.push({
      id: 'basemap-layer',
      type: 'raster',
      source: 'basemap',
    })
  }

  layers.push(
      // Map BBox boundary
      {
        id: 'map-bbox-fill',
        type: 'fill',
        source: 'map-bbox',
        paint: {
          'fill-color': '#52493b',
          'fill-opacity': 0.14,
        },
      },
      {
        id: 'map-bbox-line',
        type: 'line',
        source: 'map-bbox',
        paint: {
          'line-color': '#6c7482',
          'line-width': 1.5,
          'line-dasharray': [5, 3],
        },
      },
      // 1. Base landcover zones (farmland, meadows, urban/industrial, sand, rock)
      {
        id: 'patches-zones-fill',
        type: 'fill',
        source: 'patches',
        filter: ['all', ['!', ['get', 'isLineGeom']], ['==', ['get', 'renderGroup'], 'ZONE']],
        paint: {
          'fill-color': ['coalesce', ['get', 'fillColor'], '#56503c'],
          'fill-opacity': ['coalesce', ['get', 'fillOpacity'], 0.35],
        },
      },
      // 2. Vegetation, swamps, water bodies, and tactical zones (drawn above farmland/meadows)
      {
        id: 'patches-veg-water-fill',
        type: 'fill',
        source: 'patches',
        filter: ['all', ['!', ['get', 'isLineGeom']], ['!=', ['get', 'renderGroup'], 'ZONE']],
        paint: {
          'fill-color': ['coalesce', ['get', 'fillColor'], '#2f4936'],
          'fill-opacity': ['coalesce', ['get', 'fillOpacity'], 0.55],
        },
      },
      {
        id: 'patches-outline-solid',
        type: 'line',
        source: 'patches',
        filter: ['all', ['!', ['get', 'isLineGeom']], ['!', ['get', 'dashed']]],
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#55605a'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 1],
          'line-opacity': 0.65,
        },
      },
      {
        id: 'patches-outline-dashed',
        type: 'line',
        source: 'patches',
        filter: ['all', ['!', ['get', 'isLineGeom']], ['==', ['get', 'dashed'], true]],
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#b06c6c'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 1.8],
          'line-dasharray': [4, 3],
        },
      },
      // 3. Linear waterways (rivers, streams, canals)
      {
        id: 'patches-water-lines',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'WATER_LINE']],
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#4c80ab'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 2],
          'line-opacity': 0.88,
        },
      },
      // 4. Other linear surfaces (treelines, fences, trenches, KSS, state border)
      {
        id: 'patches-other-solid',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'OTHER'], ['!', ['get', 'dashed']]],
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#6a826a'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 2.5],
          'line-opacity': ['coalesce', ['get', 'fillOpacity'], 0.85],
        },
      },
      {
        id: 'patches-other-dashed',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'OTHER'], ['==', ['get', 'dashed'], true]],
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#b56e6e'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 2.8],
          'line-dasharray': [5, 3],
          'line-opacity': ['coalesce', ['get', 'fillOpacity'], 0.9],
        },
      },
      // 5. Footpaths & unpaved tracks
      {
        id: 'patches-paths',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'PATH']],
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#8a7e69'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 1.2],
          'line-dasharray': [2.5, 2.5],
          'line-opacity': 0.72,
        },
      },
      {
        id: 'patches-tracks',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'TRACK']],
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#9c8666'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 1.9],
          'line-dasharray': [6, 2.5],
          'line-opacity': 0.84,
        },
      },
      // 6. Paved & local roads (casing + inner deck by road class)
      {
        id: 'patches-roads-casing',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['in', ['get', 'roadTier'], ['literal', ['LOCAL', 'MAJOR', 'HIGHWAY']]]],
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: {
          'line-color': ['coalesce', ['get', 'casingColor'], '#24272e'],
          'line-width': ['+', ['coalesce', ['get', 'lineWidth'], 2.5], 2.0],
          'line-opacity': 0.9,
        },
      },
      {
        id: 'patches-roads-local',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'LOCAL']],
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#8d94a0'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 2.2],
          'line-opacity': 0.88,
        },
      },
      {
        id: 'patches-roads-major',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'MAJOR']],
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#b5bcc7'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 3.4],
          'line-opacity': 0.94,
        },
      },
      {
        id: 'patches-roads-highway',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'HIGHWAY']],
        layout: { 'line-cap': 'round', 'line-join': 'round' },
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#c4ab7e'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 4.6],
          'line-opacity': 0.96,
        },
      },
      // 7. Railways (dark track bed + distinct alternating sleeper dashes)
      {
        id: 'patches-rail-base',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'RAIL']],
        paint: {
          'line-color': ['coalesce', ['get', 'casingColor'], '#1b1e24'],
          'line-width': ['+', ['coalesce', ['get', 'lineWidth'], 2.8], 1.6],
          'line-opacity': ['coalesce', ['get', 'fillOpacity'], 0.95],
        },
      },
      {
        id: 'patches-rail-ties',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'RAIL']],
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#d2d7e0'],
          'line-width': ['coalesce', ['get', 'lineWidth'], 2.4],
          'line-dasharray': [2.5, 2.5],
          'line-opacity': ['coalesce', ['get', 'fillOpacity'], 0.95],
        },
      },
      // Viewshed overlay
      {
        id: 'viewshed-fill',
        type: 'fill',
        source: 'viewshed',
        filter: ['==', ['get', 'role'], 'visible'],
        paint: {
          'fill-color': '#68987b',
          'fill-opacity': 0.28,
        },
      },
      {
        id: 'viewshed-line',
        type: 'line',
        source: 'viewshed',
        filter: ['==', ['get', 'role'], 'visible'],
        paint: {
          'line-color': '#7fb594',
          'line-width': 1,
          'line-opacity': 0.7,
        },
      },
      {
        id: 'viewshed-observer',
        type: 'circle',
        source: 'viewshed',
        filter: ['==', ['get', 'role'], 'observer'],
        paint: {
          'circle-radius': 6,
          'circle-color': '#7fb594',
          'circle-stroke-color': '#1b1c1f',
          'circle-stroke-width': 2,
        },
      },
      // 8. Real 2D Bridges (parapet casing + steel edge + bridge deck, drawn above water & roads)
      {
        id: 'objects-bridges-casing',
        type: 'line',
        source: 'objects-bridges',
        layout: { 'line-cap': 'butt', 'line-join': 'miter' },
        paint: {
          'line-color': ['case', ['==', ['get', 'selected'], true], '#8fb4db', '#171a20'],
          'line-width': ['+', ['coalesce', ['get', 'deckWidth'], 5], 5.0],
        },
      },
      {
        id: 'objects-bridges-parapet',
        type: 'line',
        source: 'objects-bridges',
        layout: { 'line-cap': 'butt', 'line-join': 'miter' },
        paint: {
          'line-color': ['case', ['==', ['get', 'selected'], true], '#c7def5', '#bfc6d1'],
          'line-width': ['+', ['coalesce', ['get', 'deckWidth'], 5], 2.2],
        },
      },
      {
        id: 'objects-bridges-deck',
        type: 'line',
        source: 'objects-bridges',
        layout: { 'line-cap': 'butt', 'line-join': 'miter' },
        paint: {
          'line-color': ['coalesce', ['get', 'deckColor'], '#808794'],
          'line-width': ['coalesce', ['get', 'deckWidth'], 4.5],
        },
      },
      // 9. Building & structure footprints (clean polygons — NO center dots!)
      {
        id: 'objects-footprints-fill',
        type: 'fill',
        source: 'objects-footprints',
        paint: {
          'fill-color': ['coalesce', ['get', 'fillColor'], '#6a6258'],
          'fill-opacity': ['coalesce', ['get', 'opacity'], 0.85],
        },
      },
      {
        id: 'objects-footprints-line',
        type: 'line',
        source: 'objects-footprints',
        paint: {
          'line-color': ['coalesce', ['get', 'strokeColor'], '#353942'],
          'line-width': ['case', ['==', ['get', 'selected'], true], 2.4, 0.9],
        },
      },
      // 10. Overhead power lines
      {
        id: 'patches-power-lines',
        type: 'line',
        source: 'patches',
        filter: ['all', ['==', ['get', 'isLineGeom'], true], ['==', ['get', 'roadTier'], 'POWER']],
        paint: {
          'line-color': '#9ca4b3',
          'line-width': 1.2,
          'line-dasharray': [6, 4],
          'line-opacity': 0.72,
        },
      },
      // 11. Point-only infrastructure (towers, masts, sensors — NOT buildings or bridges)
      {
        id: 'objects-points-circle',
        type: 'circle',
        source: 'objects-points',
        paint: {
          'circle-radius': ['case', ['==', ['get', 'selected'], true], 6, 4],
          'circle-color': ['case', ['==', ['get', 'selected'], true], '#8fb4db', ['coalesce', ['get', 'color'], '#b5bac4']],
          'circle-stroke-color': '#1b1c1f',
          'circle-stroke-width': 1.4,
        },
      },
  )

  const style: StyleSpecification = {
    version: 8,
    sources,
    layers: [
      ...layers,
      // A* Path route
      {
        id: 'path-line',
        type: 'line',
        source: 'path',
        filter: ['==', ['get', 'role'], 'route'],
        paint: {
          'line-color': '#7aa2cc',
          'line-width': 3.5,
          'line-opacity': 0.92,
        },
      },
      {
        id: 'path-endpoints',
        type: 'circle',
        source: 'path',
        filter: ['in', ['get', 'role'], ['literal', ['start', 'end']]],
        paint: {
          'circle-radius': 5.5,
          'circle-color': ['case', ['==', ['get', 'role'], 'start'], '#68987b', '#7aa2cc'],
          'circle-stroke-color': '#1b1c1f',
          'circle-stroke-width': 2,
        },
      },
      // 3D LOS line & blocking point
      {
        id: 'los-line',
        type: 'line',
        source: 'los',
        filter: ['==', ['get', 'role'], 'los-line'],
        paint: {
          'line-color': ['case', ['==', ['get', 'visible'], true], '#68987b', '#b86b6b'],
          'line-width': 2.5,
          'line-dasharray': [4, 2],
        },
      },
      {
        id: 'los-endpoints',
        type: 'circle',
        source: 'los',
        filter: ['==', ['get', 'role'], 'endpoint'],
        paint: {
          'circle-radius': 5,
          'circle-color': '#e2e5ea',
          'circle-stroke-color': '#1b1c1f',
          'circle-stroke-width': 2,
        },
      },
      {
        id: 'los-blocking',
        type: 'circle',
        source: 'los',
        filter: ['==', ['get', 'role'], 'blocking'],
        paint: {
          'circle-radius': 6.5,
          'circle-color': '#b86b6b',
          'circle-stroke-color': '#1b1c1f',
          'circle-stroke-width': 2,
        },
      },
      // Draft drawing & brush preview
      {
        id: 'draft-fill',
        type: 'fill',
        source: 'draft',
        filter: ['in', ['get', 'role'], ['literal', ['draft-fill', 'brush-ring']]],
        paint: {
          'fill-color': '#8fb0d4',
          'fill-opacity': 0.14,
        },
      },
      {
        id: 'draft-line',
        type: 'line',
        source: 'draft',
        filter: ['in', ['get', 'role'], ['literal', ['draft-line', 'brush-ring']]],
        paint: {
          'line-color': '#9dbbe0',
          'line-width': 1.8,
          'line-dasharray': [3, 2],
        },
      },
      {
        id: 'draft-vertices',
        type: 'circle',
        source: 'draft',
        filter: ['==', ['get', 'role'], 'draft-vertex'],
        paint: {
          'circle-radius': 4,
          'circle-color': '#e2e5ea',
          'circle-stroke-color': '#1b1c1f',
          'circle-stroke-width': 1.5,
        },
      },
    ],
  }

  map = new MapLibreMap({
    container: host,
    style,
    center: initialCenter,
    zoom: 12,
    attributionControl: { compact: true },
    transformRequest: createMapLibreTransformRequest(),
  })

  map.addControl(new NavigationControl({ showCompass: true }), 'top-right')
  map.addControl(new ScaleControl({ maxWidth: 120, unit: 'metric' }), 'bottom-left')

  map.on('load', () => {
    mapLoaded = true
    syncAllLayers()
    syncCursorAndInteractions()
    if (props.terrainMap) {
      lastFittedMapId = props.terrainMap.id
      fitToTerrainMap(props.terrainMap, 0)
    }
  })

  map.on('mousemove', (e: MapMouseEvent) => {
    const coord: GeoCoord = { lon: e.lngLat.lng, lat: e.lngLat.lat }
    hoverCoord.value = coord
    const elev = sampleElevationFromGrid(props.heightmap, coord.lon, coord.lat)
    emit('cursorMove', {
      lon: coord.lon,
      lat: coord.lat,
      elevationM: elev,
      surfaceType: null,
    })

    if (
      props.editorTool === 'TERRAIN_BRUSH' ||
      props.editorTool === 'DRAW_PATCH' ||
      (props.editorTool === 'LOS' && props.losPoints.length === 1) ||
      (props.editorTool === 'PATH' && props.pathPoints.length === 1)
    ) {
      setGeoJsonSource('draft', buildDraftFC())
    }
  })

  map.on('mouseout', () => {
    hoverCoord.value = null
    emit('cursorMove', null)
    if (props.editorTool === 'TERRAIN_BRUSH') {
      setGeoJsonSource('draft', buildDraftFC())
    }
  })

  map.on('click', (e: MapMouseEvent) => {
    const coord: GeoCoord = { lon: e.lngLat.lng, lat: e.lngLat.lat }

    if (props.editorTool === 'SELECT') {
      if (map) {
        const hitFeatures = map.queryRenderedFeatures(e.point, {
          layers: ['objects-points-circle', 'objects-bridges-casing', 'objects-bridges-deck', 'objects-footprints-fill'],
        })
        const firstHit = hitFeatures[0]
        const hitId = firstHit?.properties?.objectId
        if (typeof hitId === 'string' && hitId.length > 0) {
          emit('selectObject', hitId)
          return
        }
      }
      emit('selectObject', null)
      emit('selectEmptyClick', coord)
      return
    }

    if (props.editorTool === 'PLACE_OBJECT') {
      emit('placeObject', coord)
      return
    }

    if (props.editorTool === 'TERRAIN_BRUSH') {
      if (props.brushOperation === 'TRENCH') {
        if (!trenchStart.value) {
          trenchStart.value = coord
          setGeoJsonSource('draft', buildDraftFC())
        } else {
          const start = trenchStart.value
          trenchStart.value = null
          setGeoJsonSource('draft', buildDraftFC())
          emit('applyBrush', {
            lon: start.lon,
            lat: start.lat,
            endLon: coord.lon,
            endLat: coord.lat,
          })
        }
      } else {
        emit('applyBrush', { lon: coord.lon, lat: coord.lat })
      }
      return
    }

    if (props.editorTool === 'DRAW_PATCH') {
      emit('addPatchVertex', coord)
      return
    }

    if (props.editorTool === 'LOS') {
      emit('losClick', coord)
      return
    }

    if (props.editorTool === 'VIEWSHED') {
      emit('viewshedClick', coord)
      return
    }

    if (props.editorTool === 'PATH') {
      emit('pathClick', coord)
    }
  })

  map.on('dblclick', (e: MapMouseEvent) => {
    if (props.editorTool === 'DRAW_PATCH' && canFinishPatch.value) {
      e.preventDefault()
      emit('finishPatch')
    }
  })

  resizeObserver = new ResizeObserver(() => {
    map?.resize()
  })
  resizeObserver.observe(host)
}

function fitActiveMap(): void {
  fitToTerrainMap(props.terrainMap, 350)
}

function focusCoord(lon: number, lat: number): void {
  if (!map) return
  map.flyTo({
    center: [lon, lat],
    zoom: Math.max(map.getZoom(), 14),
    duration: 350,
  })
}

defineExpose({
  fitActiveMap,
  focusCoord,
})

// Reactive watchers syncing store updates to MapLibre layers
watch(
  () => props.basemapCode,
  (code) => {
    if (code) swapBasemapLayer(code)
  },
)

watch(
  () => props.terrainMap,
  (nextMap) => {
    setGeoJsonSource('map-bbox', buildBboxFC(nextMap))
    if (nextMap && nextMap.id !== lastFittedMapId) {
      lastFittedMapId = nextMap.id
      fitToTerrainMap(nextMap, 350)
    }
  },
)

watch(
  () => props.surfacePatches,
  (patches) => {
    setGeoJsonSource('patches', buildPatchesFC(patches, props.basemapCode === NO_BASEMAP_CODE))
  },
  { deep: true },
)

watch(
  () => [props.mapObjects, props.selectedObjectId, props.templatesById] as const,
  () => {
    setGeoJsonSource(
      'objects-footprints',
      buildObjectsFootprintsFC(props.mapObjects, props.templatesById, props.selectedObjectId),
    )
    setGeoJsonSource(
      'objects-bridges',
      buildObjectsBridgesFC(props.mapObjects, props.templatesById, props.selectedObjectId),
    )
    setGeoJsonSource(
      'objects-points',
      buildObjectsPointsFC(props.mapObjects, props.templatesById, props.selectedObjectId),
    )
  },
  { deep: true },
)

watch(
  () => props.viewshedResult,
  (res) => {
    setGeoJsonSource('viewshed', buildViewshedFC(res))
  },
)

watch(
  () => [props.losResult, props.losPoints] as const,
  () => {
    setGeoJsonSource('los', buildLosFC(props.losResult, props.losPoints))
    setGeoJsonSource('draft', buildDraftFC())
  },
  { deep: true },
)

watch(
  () => [props.pathResult, props.pathPoints] as const,
  () => {
    setGeoJsonSource('path', buildPathFC(props.pathResult, props.pathPoints))
    setGeoJsonSource('draft', buildDraftFC())
  },
  { deep: true },
)

watch(
  () => [props.draftPatchVertices, props.brushRadiusM, props.brushOperation, props.patchSurfaceType] as const,
  () => {
    setGeoJsonSource('draft', buildDraftFC())
  },
  { deep: true },
)

watch(
  () => props.editorTool,
  () => {
    trenchStart.value = null
    syncCursorAndInteractions()
    setGeoJsonSource('draft', buildDraftFC())
  },
)

onMounted(() => {
  initMap()
})

onBeforeUnmount(() => {
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }
  if (map) {
    map.remove()
    map = null
  }
  mapLoaded = false
})
</script>

<template>
  <div class="relative h-full w-full overflow-hidden bg-[#181a1e]">
    <div ref="containerRef" class="h-full w-full" />

    <!-- Subtle 2D badge + Fit BBox button -->
    <div class="pointer-events-auto absolute left-2.5 top-2.5 z-10 flex items-center gap-1.5">
      <span
        class="rounded border border-[#363b43] bg-[#212327]/90 px-2 py-0.5 font-mono text-[10px] font-medium text-[#c4c9d1]"
      >
        2D GIS
      </span>
      <button
        v-if="terrainMap"
        type="button"
        class="inline-flex h-6 items-center gap-1 rounded border border-[#363b43] bg-[#212327]/90 px-2 text-[11px] text-[#a1a7b3] hover:bg-[#2d3138] hover:text-[#e2e5ea]"
        :title="locale === 'uk' ? 'Показати всю карту' : 'Fit map bounds'"
        @click="fitActiveMap()"
      >
        <Compass :size="11" />
        <span>{{ locale === 'uk' ? 'Межі' : 'Fit' }}</span>
      </button>
    </div>

    <!-- Contextual Interactive Tool Banner (top-center) -->
    <div
      v-if="toolBannerText"
      class="pointer-events-auto absolute left-1/2 top-2.5 z-10 flex -translate-x-1/2 items-center gap-2 rounded border border-[#414650] bg-[#212327]/95 px-3 py-1 text-[11px] text-[#d5d9e0] shadow-lg"
    >
      <span class="whitespace-nowrap">{{ toolBannerText }}</span>

      <template v-if="editorTool === 'DRAW_PATCH' && draftPatchVertices.length > 0">
        <span class="font-mono text-[10px] text-[#8c93a0]">
          ({{ draftPatchVertices.length }})
        </span>
        <button
          type="button"
          class="inline-flex h-5 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-1.5 text-[10px] text-[#c4c9d1] hover:bg-[#32363d]"
          :title="locale === 'uk' ? 'Скасувати точку' : 'Undo vertex'"
          @click="emit('undoPatchVertex')"
        >
          <Undo2 :size="10" />
        </button>
        <button
          type="button"
          :disabled="!canFinishPatch"
          class="inline-flex h-5 items-center gap-1 rounded border border-[#456150] bg-[#233329] px-2 text-[10px] font-medium text-[#8bc2a1] hover:bg-[#2b3f33] disabled:opacity-45"
          @click="emit('finishPatch')"
        >
          <Check :size="10" />
          <span>{{ locale === 'uk' ? 'Завершити' : 'Finish' }}</span>
        </button>
        <button
          type="button"
          class="inline-flex h-5 items-center gap-1 rounded border border-[#4f393b] bg-[#2a2123] px-1.5 text-[10px] text-[#c98b8b] hover:bg-[#382a2c]"
          @click="emit('cancelPatch')"
        >
          <X :size="10" />
        </button>
      </template>

      <button
        v-if="editorTool === 'TERRAIN_BRUSH' && brushOperation === 'TRENCH' && trenchStart"
        type="button"
        class="inline-flex h-5 items-center gap-1 rounded border border-[#4f393b] bg-[#2a2123] px-1.5 text-[10px] text-[#c98b8b] hover:bg-[#382a2c]"
        @click="trenchStart = null; setGeoJsonSource('draft', buildDraftFC())"
      >
        <X :size="10" />
      </button>
    </div>
  </div>
</template>

<style scoped>
:deep(.maplibregl-ctrl-group) {
  background: #212327;
  border: 1px solid #363b43;
  box-shadow: none;
}

:deep(.maplibregl-ctrl-group button) {
  background-color: #212327;
  border-color: #32363d;
}

:deep(.maplibregl-ctrl-group button:hover) {
  background-color: #2e3238;
}

:deep(.maplibregl-ctrl-group button .maplibregl-ctrl-icon) {
  filter: invert(0.82);
}

:deep(.maplibregl-ctrl-scale) {
  background: rgba(27, 28, 31, 0.85);
  border-color: #6c7482;
  color: #c4c9d1;
  font-family: var(--font-mono);
  font-size: 10px;
}

:deep(.maplibregl-ctrl-attrib) {
  background: rgba(27, 28, 31, 0.78);
  color: #8c93a0;
  font-size: 10px;
}

:deep(.maplibregl-ctrl-attrib a) {
  color: #a1a7b3;
}
</style>
