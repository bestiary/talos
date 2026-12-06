import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { MobilityDomain } from '@/modules/catalog-studio/types/catalog'
import { gisApi } from '../api/gisApi'
import {
  NO_BASEMAP_CODE,
  type BaseTileSource,
  CreateMapObjectPayload,
  CreateSurfacePatchPayload,
  CursorElevationInfo,
  ExtractMapPayload,
  GeoCoord,
  GeoJsonImportResult,
  HeightmapGrid,
  LosResult,
  MapEditorTool,
  MapObject,
  MapSurfacePatch,
  MapViewMode,
  PathResult,
  RadioHorizonResult,
  SaveTileSourcePayload,
  SurfaceType,
  TerrainBrushOperation,
  TerrainBrushPayload,
  TerrainMap,
  TileArchiveImportResult,
  UpdateMapObjectPayload,
  UpdateMapPayload,
  ViewshedResult,
} from '../types/gis'

function upsertInList<T extends { id: string }>(list: T[], item: T): T[] {
  const idx = list.findIndex((x) => x.id === item.id)
  if (idx === -1) {
    return [item, ...list]
  }
  const next = list.slice()
  next[idx] = item
  return next
}

export const useMapStudioStore = defineStore('map-studio', () => {
  const sources = ref<BaseTileSource[]>([])
  const maps = ref<TerrainMap[]>([])
  const selectedMapId = ref<string | null>(null)
  const heightmap = ref<HeightmapGrid | null>(null)
  const mapObjects = ref<MapObject[]>([])
  const surfacePatches = ref<MapSurfacePatch[]>([])
  const selectedObjectId = ref<string | null>(null)

  const basemapCode = ref<string>('carto-dark-gray')
  const viewMode = ref<MapViewMode>('SPLIT')
  const editorTool = ref<MapEditorTool>('SELECT')
  const activeTemplateId = ref<string | null>(null)

  // Tool configs
  const brushOperation = ref<TerrainBrushOperation>('RAISE')
  const brushRadiusM = ref<number>(120)
  const brushStrengthM = ref<number>(10)
  const brushTargetElevationM = ref<number | null>(null)

  const patchSurfaceType = ref<SurfaceType>('KSS')
  const patchNameDraft = ref<string>('')

  const losFromHeightM = ref<number>(2.0)
  const losToHeightM = ref<number>(2.0)
  const losEarthCurvature = ref<boolean>(true)
  const losFrequencyMhz = ref<number>(150)

  const viewshedObserverHeightM = ref<number>(3.0)
  const viewshedTargetHeightM = ref<number>(2.0)
  const viewshedRadiusM = ref<number>(2500)
  const viewshedGridResolution = ref<number>(64)

  const pathDomain = ref<MobilityDomain>('WHEELED')
  const pathWeightTons = ref<number>(18)
  const pathAvoidMinefields = ref<boolean>(true)

  // Analysis state
  const losPoints = ref<GeoCoord[]>([])
  const losResult = ref<LosResult | null>(null)
  const radioResult = ref<RadioHorizonResult | null>(null)
  const viewshedResult = ref<ViewshedResult | null>(null)
  const pathPoints = ref<GeoCoord[]>([])
  const pathResult = ref<PathResult | null>(null)
  const cursorInfo = ref<CursorElevationInfo | null>(null)

  // Loading & extraction polling state
  const loading = ref(false)
  const loadingMapData = ref(false)
  const analyzing = ref(false)
  const applyingBrush = ref(false)
  const error = ref<string | null>(null)

  const extractingMap = ref<TerrainMap | null>(null)
  let pollTimer: number | null = null
  let mapLoadGen = 0

  const rasterSources = computed<BaseTileSource[]>(() =>
    sources.value.filter((s) => s.kind === 'RASTER_XYZ' && s.enabled),
  )

  const activeBasemapSource = computed<BaseTileSource | null>(() => {
    if (basemapCode.value === NO_BASEMAP_CODE) return null
    return (
      rasterSources.value.find((s) => s.code === basemapCode.value) ??
      rasterSources.value[0] ??
      null
    )
  })

  const selectedMap = computed<TerrainMap | null>(
    () => maps.value.find((m) => m.id === selectedMapId.value) ?? null,
  )

  const selectedObject = computed<MapObject | null>(
    () => mapObjects.value.find((o) => o.id === selectedObjectId.value) ?? null,
  )

  function clearAnalysis(): void {
    losPoints.value = []
    losResult.value = null
    radioResult.value = null
    viewshedResult.value = null
    pathPoints.value = []
    pathResult.value = null
  }

  function setEditorTool(tool: MapEditorTool): void {
    editorTool.value = tool
    if (tool !== 'LOS') {
      losPoints.value = []
    }
    if (tool !== 'PATH') {
      pathPoints.value = []
    }
  }

  function stopExtractionPolling(): void {
    if (pollTimer !== null) {
      window.clearInterval(pollTimer)
      pollTimer = null
    }
  }

  function startExtractionPolling(
    mapId: string,
    onCompleted?: (readyMap: TerrainMap) => void,
  ): void {
    stopExtractionPolling()
    pollTimer = window.setInterval(async () => {
      try {
        const latest = await gisApi.getMap(mapId)
        maps.value = upsertInList(maps.value, latest)
        extractingMap.value = latest
        if (latest.status === 'READY' || latest.status === 'FAILED') {
          stopExtractionPolling()
          if (latest.status === 'READY') {
            await selectMap(latest.id)
            onCompleted?.(latest)
          }
        }
      } catch (err) {
        error.value = err instanceof Error ? err.message : 'Extraction status poll failed'
        stopExtractionPolling()
      }
    }, 800)
  }

  async function loadInitial(): Promise<void> {
    loading.value = true
    error.value = null
    try {
      const [sourceList, mapList] = await Promise.all([
        gisApi.listSources(),
        gisApi.listMaps(),
      ])
      sources.value = sourceList
      maps.value = mapList

      const enabledRasters = sourceList.filter((s) => s.kind === 'RASTER_XYZ' && s.enabled)
      const currentValid = enabledRasters.some((s) => s.code === basemapCode.value)
      if (!currentValid && enabledRasters.length > 0) {
        const defaultSrc = enabledRasters.find((s) => s.defaultSource) ?? enabledRasters[0]
        if (defaultSrc) {
          basemapCode.value = defaultSrc.code
        }
      }

      if (selectedMapId.value && mapList.some((m) => m.id === selectedMapId.value)) {
        await selectMap(selectedMapId.value)
      } else {
        const preferred = mapList.find((m) => m.status === 'READY') ?? mapList[0] ?? null
        if (preferred) {
          await selectMap(preferred.id)
        } else {
          selectedMapId.value = null
          heightmap.value = null
          mapObjects.value = []
          surfacePatches.value = []
        }
      }
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Failed to load GIS maps'
    } finally {
      loading.value = false
    }
  }

  async function selectMap(mapId: string | null): Promise<void> {
    selectedMapId.value = mapId
    selectedObjectId.value = null
    clearAnalysis()
    cursorInfo.value = null

    if (!mapId) {
      heightmap.value = null
      mapObjects.value = []
      surfacePatches.value = []
      return
    }

    const gen = ++mapLoadGen
    loadingMapData.value = true
    error.value = null
    try {
      const [freshMap, objects, patches] = await Promise.all([
        gisApi.getMap(mapId),
        gisApi.listObjects(mapId),
        gisApi.listPatches(mapId),
      ])
      if (gen !== mapLoadGen) return
      maps.value = upsertInList(maps.value, freshMap)
      mapObjects.value = objects
      surfacePatches.value = patches

      if (freshMap.status === 'READY') {
        try {
          const grid = await gisApi.getHeightmap(mapId, 0)
          if (gen === mapLoadGen) {
            heightmap.value = grid
          }
        } catch {
          if (gen === mapLoadGen) {
            heightmap.value = null
          }
        }
      } else {
        heightmap.value = null
      }
    } catch (err) {
      if (gen === mapLoadGen) {
        error.value = err instanceof Error ? err.message : 'Failed to load terrain map'
      }
    } finally {
      if (gen === mapLoadGen) {
        loadingMapData.value = false
      }
    }
  }

  async function reloadActiveMap(): Promise<void> {
    if (selectedMapId.value) {
      await selectMap(selectedMapId.value)
    } else {
      await loadInitial()
    }
  }

  async function reextractOsm(): Promise<TerrainMap | null> {
    const mapId = selectedMapId.value
    if (!mapId) return null
    loadingMapData.value = true
    error.value = null
    try {
      const updated = await gisApi.reextractOsm(mapId)
      maps.value = upsertInList(maps.value, updated)
      const [objects, patches] = await Promise.all([
        gisApi.listObjects(mapId),
        gisApi.listPatches(mapId),
      ])
      if (selectedMapId.value === mapId) {
        mapObjects.value = objects
        surfacePatches.value = patches
      }
      return updated
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'OSM re-extraction failed'
      throw err
    } finally {
      loadingMapData.value = false
    }
  }

  async function extractMap(
    payload: ExtractMapPayload,
    onCompleted?: (readyMap: TerrainMap) => void,
  ): Promise<TerrainMap> {
    const created = await gisApi.extractMap(payload)
    maps.value = upsertInList(maps.value, created)
    extractingMap.value = created
    if (created.status === 'EXTRACTING') {
      startExtractionPolling(created.id, onCompleted)
    } else if (created.status === 'READY') {
      await selectMap(created.id)
      onCompleted?.(created)
    }
    return created
  }

  async function updateMapMeta(id: string, payload: UpdateMapPayload): Promise<TerrainMap> {
    const updated = await gisApi.updateMap(id, payload)
    maps.value = upsertInList(maps.value, updated)
    return updated
  }

  async function deleteMap(id: string): Promise<void> {
    await gisApi.deleteMap(id)
    maps.value = maps.value.filter((m) => m.id !== id)
    if (selectedMapId.value === id) {
      const next = maps.value.find((m) => m.status === 'READY') ?? maps.value[0] ?? null
      await selectMap(next ? next.id : null)
    }
  }

  async function applyTerrainBrush(payload: TerrainBrushPayload): Promise<void> {
    const mapId = selectedMapId.value
    if (!mapId) return
    applyingBrush.value = true
    error.value = null
    try {
      const updatedMap = await gisApi.applyTerrainBrush(mapId, payload)
      maps.value = upsertInList(maps.value, updatedMap)
      const grid = await gisApi.getHeightmap(mapId, 0)
      if (selectedMapId.value === mapId) {
        heightmap.value = grid
      }
    } finally {
      applyingBrush.value = false
    }
  }

  async function placeObject(payload: CreateMapObjectPayload): Promise<MapObject> {
    const mapId = selectedMapId.value
    if (!mapId) throw new Error('No active map selected')
    const created = await gisApi.createObject(mapId, payload)
    mapObjects.value = [created, ...mapObjects.value]
    selectedObjectId.value = created.id
    bumpMapCounts(mapId, 1, 0)
    return created
  }

  async function updateObject(
    objectId: string,
    payload: UpdateMapObjectPayload,
  ): Promise<MapObject> {
    const mapId = selectedMapId.value
    if (!mapId) throw new Error('No active map selected')
    const updated = await gisApi.updateObject(mapId, objectId, payload)
    mapObjects.value = upsertInList(mapObjects.value, updated)
    return updated
  }

  async function deleteObject(objectId: string): Promise<void> {
    const mapId = selectedMapId.value
    if (!mapId) return
    await gisApi.deleteObject(mapId, objectId)
    mapObjects.value = mapObjects.value.filter((o) => o.id !== objectId)
    if (selectedObjectId.value === objectId) {
      selectedObjectId.value = null
    }
    bumpMapCounts(mapId, -1, 0)
  }

  async function createPatch(payload: CreateSurfacePatchPayload): Promise<MapSurfacePatch> {
    const mapId = selectedMapId.value
    if (!mapId) throw new Error('No active map selected')
    const created = await gisApi.createPatch(mapId, payload)
    surfacePatches.value = [created, ...surfacePatches.value]
    bumpMapCounts(mapId, 0, 1)
    return created
  }

  async function deletePatch(patchId: string): Promise<void> {
    const mapId = selectedMapId.value
    if (!mapId) return
    await gisApi.deletePatch(mapId, patchId)
    surfacePatches.value = surfacePatches.value.filter((p) => p.id !== patchId)
    bumpMapCounts(mapId, 0, -1)
  }

  function bumpMapCounts(mapId: string, deltaObj: number, deltaPatch: number): void {
    const idx = maps.value.findIndex((m) => m.id === mapId)
    if (idx === -1) return
    const existing = maps.value[idx]
    if (!existing) return
    const next = maps.value.slice()
    next[idx] = {
      ...existing,
      objectCount: Math.max(0, existing.objectCount + deltaObj),
      patchCount: Math.max(0, existing.patchCount + deltaPatch),
    }
    maps.value = next
  }

  async function runLosAnalysis(from: GeoCoord, to: GeoCoord): Promise<void> {
    const mapId = selectedMapId.value
    if (!mapId) return
    analyzing.value = true
    error.value = null
    losPoints.value = [from, to]
    try {
      const [los, radio] = await Promise.all([
        gisApi.analyzeLos(mapId, {
          fromLon: from.lon,
          fromLat: from.lat,
          fromHeightM: losFromHeightM.value,
          toLon: to.lon,
          toLat: to.lat,
          toHeightM: losToHeightM.value,
          accountEarthCurvature: losEarthCurvature.value,
          samples: 96,
        }),
        gisApi.analyzeRadioHorizon(mapId, {
          txLon: from.lon,
          txLat: from.lat,
          txHeightM: losFromHeightM.value,
          rxLon: to.lon,
          rxLat: to.lat,
          rxHeightM: losToHeightM.value,
          frequencyMhz: losFrequencyMhz.value,
        }),
      ])
      losResult.value = los
      radioResult.value = radio
    } finally {
      analyzing.value = false
    }
  }

  async function runViewshedAnalysis(observer: GeoCoord): Promise<void> {
    const mapId = selectedMapId.value
    if (!mapId) return
    analyzing.value = true
    error.value = null
    try {
      viewshedResult.value = await gisApi.analyzeViewshed(mapId, {
        observerLon: observer.lon,
        observerLat: observer.lat,
        observerHeightM: viewshedObserverHeightM.value,
        targetHeightM: viewshedTargetHeightM.value,
        radiusM: viewshedRadiusM.value,
        gridResolution: viewshedGridResolution.value,
      })
    } finally {
      analyzing.value = false
    }
  }

  async function runPathAnalysis(from: GeoCoord, to: GeoCoord): Promise<void> {
    const mapId = selectedMapId.value
    if (!mapId) return
    analyzing.value = true
    error.value = null
    pathPoints.value = [from, to]
    try {
      pathResult.value = await gisApi.analyzePath(mapId, {
        fromLon: from.lon,
        fromLat: from.lat,
        toLon: to.lon,
        toLat: to.lat,
        domain: pathDomain.value,
        weightTons: pathWeightTons.value,
        avoidMinefields: pathAvoidMinefields.value,
      })
    } finally {
      analyzing.value = false
    }
  }

  // ---- Sources & Offline Imports ----
  async function createSource(payload: SaveTileSourcePayload): Promise<BaseTileSource> {
    const created = await gisApi.createSource(payload)
    sources.value = upsertInList(sources.value, created)
    return created
  }

  async function updateSource(
    id: string,
    payload: SaveTileSourcePayload,
  ): Promise<BaseTileSource> {
    const updated = await gisApi.updateSource(id, payload)
    sources.value = upsertInList(sources.value, updated)
    return updated
  }

  async function deleteSource(id: string): Promise<void> {
    await gisApi.deleteSource(id)
    sources.value = sources.value.filter((s) => s.id !== id)
  }

  async function importTileArchive(
    file: File,
    sourceCode: string,
  ): Promise<TileArchiveImportResult> {
    return gisApi.importTileArchive(file, sourceCode)
  }

  async function importDem(file: File): Promise<TerrainMap> {
    const mapId = selectedMapId.value
    if (!mapId) throw new Error('No active map selected')
    const updated = await gisApi.importDem(mapId, file)
    maps.value = upsertInList(maps.value, updated)
    const grid = await gisApi.getHeightmap(mapId, 0)
    if (selectedMapId.value === mapId) {
      heightmap.value = grid
    }
    return updated
  }

  async function importGeojson(file: File): Promise<GeoJsonImportResult> {
    const mapId = selectedMapId.value
    if (!mapId) throw new Error('No active map selected')
    const report = await gisApi.importGeojson(mapId, file)
    await selectMap(mapId)
    return report
  }

  return {
    sources,
    rasterSources,
    activeBasemapSource,
    maps,
    selectedMapId,
    selectedMap,
    heightmap,
    mapObjects,
    surfacePatches,
    selectedObjectId,
    selectedObject,
    basemapCode,
    viewMode,
    editorTool,
    activeTemplateId,
    brushOperation,
    brushRadiusM,
    brushStrengthM,
    brushTargetElevationM,
    patchSurfaceType,
    patchNameDraft,
    losFromHeightM,
    losToHeightM,
    losEarthCurvature,
    losFrequencyMhz,
    viewshedObserverHeightM,
    viewshedTargetHeightM,
    viewshedRadiusM,
    viewshedGridResolution,
    pathDomain,
    pathWeightTons,
    pathAvoidMinefields,
    losPoints,
    losResult,
    radioResult,
    viewshedResult,
    pathPoints,
    pathResult,
    cursorInfo,
    loading,
    loadingMapData,
    analyzing,
    applyingBrush,
    error,
    extractingMap,
    clearAnalysis,
    setEditorTool,
    stopExtractionPolling,
    loadInitial,
    selectMap,
    reloadActiveMap,
    reextractOsm,
    extractMap,
    updateMapMeta,
    deleteMap,
    applyTerrainBrush,
    placeObject,
    updateObject,
    deleteObject,
    createPatch,
    deletePatch,
    runLosAnalysis,
    runViewshedAnalysis,
    runPathAnalysis,
    createSource,
    updateSource,
    deleteSource,
    importTileArchive,
    importDem,
    importGeojson,
  }
})
