<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  AlertTriangle,
  Building2,
  Check,
  ChevronDown,
  ChevronUp,
  Crosshair,
  Eye,
  Layers,
  Loader2,
  Mountain,
  MousePointer2,
  Plus,
  Radar,
  Radio,
  RefreshCw,
  Route,
  Save,
  Search,
  ShieldAlert,
  Trash2,
  Undo2,
  Upload,
  X,
} from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { assetsApi } from '@/modules/asset-studio/api/assetsApi'
import { useAssetStudioStore } from '@/modules/asset-studio/store/assetStudioStore'
import type { MaterialPreset, ModelAsset } from '@/modules/asset-studio/types/assets'
import { useCatalogStore } from '@/modules/catalog-studio/store/catalogStore'
import {
  MAP_OBJECT_CATEGORY_LABELS,
  MOBILITY_DOMAIN_LABELS,
  getBilingualLabel,
  type MapObjectTemplate,
  type MobilityDomain,
} from '@/modules/catalog-studio/types/catalog'
import { gisApi } from '../api/gisApi'
import ElevationProfileChart from '../components/ElevationProfileChart.vue'
import MapViewport2D from '../components/MapViewport2D.vue'
import MapWizardModal from '../components/MapWizardModal.vue'
import OfflineImportModal from '../components/OfflineImportModal.vue'
import TerrainPreview3D from '../components/TerrainPreview3D.vue'
import { useMapStudioStore } from '../store/mapStudioStore'
import {
  BRUSH_OPERATION_LABELS,
  EDITOR_TOOL_LABELS,
  NO_BASEMAP_CODE,
  SCALE_PRESET_LABELS,
  SURFACE_TYPE_LABELS,
  SURFACE_TYPE_ORDER,
  SURFACE_TYPE_STYLES,
  TILE_SOURCE_CATEGORY_LABELS,
  formatDistance,
  formatDuration,
  getGisLabel,
  isLineSurfaceType,
  type GeoCoord,
  type GeoJsonObject,
  type MapEditorTool,
  type MapObject,
  type MapObjectOverrideProps,
  type MapViewMode,
  type TerrainBrushOperation,
  type TerrainMap,
  type UpdateMapObjectPayload,
} from '../types/gis'

const { locale } = useI18n()
const store = useMapStudioStore()
const catalogStore = useCatalogStore()
const assetStore = useAssetStudioStore()

// Modals & UI drawers
const wizardOpen = ref(false)
const importModalOpen = ref(false)
const profileExpanded = ref(true)
const confirmDeleteMap = ref(false)
const savingObject = ref(false)
const feedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

// Search & filter states
const templateSearch = ref('')
const objectListSearch = ref('')

// Draft surface patch vertices & vegetation density/canopy parameters
const draftPatchVertices = ref<GeoCoord[]>([])
const patchDensityDraft = ref<number>(0.88)
const patchCanopyHeightDraft = ref<number>(15)

const isVegetationPatchType = computed<boolean>(() =>
  store.patchSurfaceType === 'FOREST' ||
  store.patchSurfaceType === 'TREE_ROW' ||
  store.patchSurfaceType === 'SCRUB' ||
  store.patchSurfaceType === 'ORCHARD',
)

watch(
  () => store.patchSurfaceType,
  (st) => {
    if (st === 'FOREST') {
      patchDensityDraft.value = 0.88
      patchCanopyHeightDraft.value = 16
    } else if (st === 'TREE_ROW') {
      patchDensityDraft.value = 0.92
      patchCanopyHeightDraft.value = 12
    } else if (st === 'ORCHARD') {
      patchDensityDraft.value = 0.68
      patchCanopyHeightDraft.value = 5
    } else if (st === 'SCRUB') {
      patchDensityDraft.value = 0.78
      patchCanopyHeightDraft.value = 2.8
    }
  },
)

// Component refs for camera focusing
const viewport2DRef = ref<InstanceType<typeof MapViewport2D> | null>(null)
const viewport3DRef = ref<InstanceType<typeof TerrainPreview3D> | null>(null)

// Selected MapObject per-instance override form
interface ObjectOverrideDraft {
  name: string
  rotationDeg: number
  scale: number
  overrideSidc: string | null
  overrideAssetId: string | null
  overrideMaterialId: string | null
  heightM: string
  widthM: string
  lengthM: string
  blocksLos: 'inherit' | 'true' | 'false'
  coverLevel: string
  bridgeCapacityTons: string
}

const objDraft = ref<ObjectOverrideDraft>({
  name: '',
  rotationDeg: 0,
  scale: 1,
  overrideSidc: null,
  overrideAssetId: null,
  overrideMaterialId: null,
  heightM: '',
  widthM: '',
  lengthM: '',
  blocksLos: 'inherit',
  coverLevel: '',
  bridgeCapacityTons: '',
})
const objModelPresets = ref<MaterialPreset[]>([])
const loadingObjPresets = ref(false)
let objPresetsGen = 0

const BRUSH_OPERATIONS = Object.keys(BRUSH_OPERATION_LABELS) as TerrainBrushOperation[]
const MOBILITY_DOMAINS = Object.keys(MOBILITY_DOMAIN_LABELS) as MobilityDomain[]

const VIEW_MODES: readonly { id: MapViewMode; labelUk: string; labelEn: string }[] = [
  { id: '2D', labelUk: '2D', labelEn: '2D' },
  { id: 'SPLIT', labelUk: '2D+3D', labelEn: '2D+3D' },
  { id: '3D', labelUk: '3D', labelEn: '3D' },
]

// Lookup maps for O(1) rendering in 2D and 3D viewports
const templatesById = computed<Map<string, MapObjectTemplate>>(
  () => new Map(catalogStore.mapObjectTemplates.map((t) => [t.id, t])),
)

const modelsById = computed<Map<string, ModelAsset>>(
  () => new Map(assetStore.models.map((m) => [m.id, m])),
)

const selectedObjectTemplate = computed<MapObjectTemplate | null>(() => {
  const obj = store.selectedObject
  if (!obj?.templateId) return null
  return templatesById.value.get(obj.templateId) ?? null
})

const effectiveObjAssetId = computed<string | null>(
  () => objDraft.value.overrideAssetId ?? selectedObjectTemplate.value?.defaultAssetId ?? null,
)

const filteredTemplates = computed<MapObjectTemplate[]>(() => {
  const q = templateSearch.value.trim().toLowerCase()
  return catalogStore.mapObjectTemplates.filter((tpl) => {
    if (!q) return true
    const hay = `${tpl.name} ${tpl.code} ${tpl.category} ${tpl.tags.join(' ')}`.toLowerCase()
    return hay.includes(q)
  })
})

const filteredMapObjects = computed<MapObject[]>(() => {
  const q = objectListSearch.value.trim().toLowerCase()
  if (!q) return store.mapObjects.slice(0, 80)
  return store.mapObjects
    .filter((o) => `${o.name} ${o.source} ${o.osmId ?? ''}`.toLowerCase().includes(q))
    .slice(0, 80)
})

const isPatchLineMode = computed<boolean>(() => isLineSurfaceType(store.patchSurfaceType))
const canFinishPatch = computed<boolean>(
  () => draftPatchVertices.value.length >= (isPatchLineMode.value ? 2 : 3),
)

// ---------------------------------------------------------------------------
// Feedback Toast
// ---------------------------------------------------------------------------

function notify(type: 'ok' | 'err', text: string): void {
  feedback.value = { type, text }
  window.setTimeout(() => {
    if (feedback.value?.text === text) {
      feedback.value = null
    }
  }, 4200)
}

function formatErr(err: unknown): string {
  if (err instanceof ApiClientError) return err.message
  if (err instanceof Error) return err.message
  return locale.value === 'uk' ? 'Помилка виконання запиту' : 'Request failed'
}

// ---------------------------------------------------------------------------
// Selected MapObject Override Hydration & Save
// ---------------------------------------------------------------------------

async function loadPresetsForAsset(assetId: string | null): Promise<void> {
  const gen = ++objPresetsGen
  objModelPresets.value = []
  if (!assetId) return
  loadingObjPresets.value = true
  try {
    const list = await assetsApi.listPresets(assetId)
    if (gen === objPresetsGen) {
      objModelPresets.value = list
    }
  } catch {
    if (gen === objPresetsGen) {
      objModelPresets.value = []
    }
  } finally {
    if (gen === objPresetsGen) {
      loadingObjPresets.value = false
    }
  }
}

function hydrateObjectDraft(obj: MapObject | null): void {
  if (!obj) {
    objModelPresets.value = []
    return
  }
  const p = obj.overrideProps ?? {}
  objDraft.value = {
    name: obj.name,
    rotationDeg: obj.rotationDeg,
    scale: obj.scale,
    overrideSidc: obj.overrideSidc,
    overrideAssetId: obj.overrideAssetId,
    overrideMaterialId: obj.overrideMaterialId,
    heightM: typeof p.heightM === 'number' ? String(p.heightM) : '',
    widthM: typeof p.widthM === 'number' ? String(p.widthM) : '',
    lengthM: typeof p.lengthM === 'number' ? String(p.lengthM) : '',
    blocksLos:
      typeof p.blocksLos === 'boolean' ? (p.blocksLos ? 'true' : 'false') : 'inherit',
    coverLevel: typeof p.coverLevel === 'number' ? String(p.coverLevel) : '',
    bridgeCapacityTons:
      typeof p.bridgeCapacityTons === 'number' ? String(p.bridgeCapacityTons) : '',
  }
  const tpl = obj.templateId ? templatesById.value.get(obj.templateId) : undefined
  const assetId = obj.overrideAssetId ?? tpl?.defaultAssetId ?? null
  void loadPresetsForAsset(assetId)
}

watch(
  () => store.selectedObject,
  (obj) => {
    hydrateObjectDraft(obj)
  },
  { immediate: true },
)

function onObjAssetOverrideChange(ev: Event): void {
  const val = (ev.target as HTMLSelectElement).value
  objDraft.value.overrideAssetId = val || null
  objDraft.value.overrideMaterialId = null
  const eff = objDraft.value.overrideAssetId ?? selectedObjectTemplate.value?.defaultAssetId ?? null
  void loadPresetsForAsset(eff)
}

function parseOptionalNumber(raw: string): number | undefined {
  const trimmed = raw.trim()
  if (!trimmed) return undefined
  const n = Number(trimmed)
  return Number.isFinite(n) ? n : undefined
}

async function handleSaveObjectOverrides(): Promise<void> {
  const obj = store.selectedObject
  if (!obj || !objDraft.value.name.trim()) return
  savingObject.value = true
  try {
    const nextProps: MapObjectOverrideProps = { ...(obj.overrideProps ?? {}) }
    const setOrDel = (key: keyof MapObjectOverrideProps, val: number | boolean | undefined): void => {
      if (val === undefined) {
        delete nextProps[key]
      } else {
        nextProps[key] = val
      }
    }
    setOrDel('heightM', parseOptionalNumber(objDraft.value.heightM))
    setOrDel('widthM', parseOptionalNumber(objDraft.value.widthM))
    setOrDel('lengthM', parseOptionalNumber(objDraft.value.lengthM))
    setOrDel(
      'blocksLos',
      objDraft.value.blocksLos === 'inherit'
        ? undefined
        : objDraft.value.blocksLos === 'true',
    )
    setOrDel('coverLevel', parseOptionalNumber(objDraft.value.coverLevel))
    setOrDel('bridgeCapacityTons', parseOptionalNumber(objDraft.value.bridgeCapacityTons))

    const payload: UpdateMapObjectPayload = {
      name: objDraft.value.name.trim(),
      rotationDeg: objDraft.value.rotationDeg,
      scale: Math.max(0.1, objDraft.value.scale),
      overrideSidc: objDraft.value.overrideSidc,
      clearOverrideSidc: objDraft.value.overrideSidc === null,
      overrideAssetId: objDraft.value.overrideAssetId,
      clearOverrideAssetId: objDraft.value.overrideAssetId === null,
      overrideMaterialId: objDraft.value.overrideMaterialId,
      clearOverrideMaterialId: objDraft.value.overrideMaterialId === null,
      overrideProps: nextProps,
    }
    await store.updateObject(obj.id, payload)
    notify(
      'ok',
      locale.value === 'uk' ? 'Перевизначення обʼєкта збережено' : 'Object overrides saved',
    )
  } catch (err) {
    notify('err', formatErr(err))
  } finally {
    savingObject.value = false
  }
}

async function handleDeleteSelectedObject(): Promise<void> {
  const obj = store.selectedObject
  if (!obj) return
  try {
    await store.deleteObject(obj.id)
    notify(
      'ok',
      locale.value === 'uk' ? `Обʼєкт «${obj.name}» видалено` : `Object "${obj.name}" deleted`,
    )
  } catch (err) {
    notify('err', formatErr(err))
  }
}

// ---------------------------------------------------------------------------
// Map Tool Interactions
// ---------------------------------------------------------------------------

function selectTool(tool: MapEditorTool): void {
  store.setEditorTool(tool)
  draftPatchVertices.value = []
  if (tool === 'PLACE_OBJECT' && !store.activeTemplateId && catalogStore.mapObjectTemplates[0]) {
    store.activeTemplateId = catalogStore.mapObjectTemplates[0].id
  }
}

async function handleMapSelectChange(ev: Event): Promise<void> {
  const id = (ev.target as HTMLSelectElement).value
  confirmDeleteMap.value = false
  draftPatchVertices.value = []
  await store.selectMap(id || null)
}

async function handleDeleteActiveMap(): Promise<void> {
  const current = store.selectedMap
  if (!current) return
  if (!confirmDeleteMap.value) {
    confirmDeleteMap.value = true
    window.setTimeout(() => {
      confirmDeleteMap.value = false
    }, 4500)
    return
  }
  confirmDeleteMap.value = false
  try {
    await store.deleteMap(current.id)
    notify(
      'ok',
      locale.value === 'uk' ? `Карту «${current.name}» видалено` : `Map "${current.name}" deleted`,
    )
  } catch (err) {
    notify('err', formatErr(err))
  }
}

function handleSelectObject(objectId: string | null): void {
  store.selectedObjectId = objectId
}

function focusObject(obj: MapObject): void {
  store.selectedObjectId = obj.id
  viewport2DRef.value?.focusCoord(obj.lon, obj.lat)
  viewport3DRef.value?.focusObjectIn3D(obj)
}

async function handleSelectEmptyClick(coord: GeoCoord): Promise<void> {
  if (!store.selectedMapId) return
  try {
    const pt = await gisApi.getElevation(store.selectedMapId, coord.lon, coord.lat)
    store.cursorInfo = {
      lon: pt.lon,
      lat: pt.lat,
      elevationM: pt.elevationM,
      surfaceType: pt.surfaceType,
    }
  } catch {
    // Non-fatal probe outside bounds
  }
}

async function handlePlaceObject(coord: GeoCoord): Promise<void> {
  if (!store.selectedMapId) return
  const tpl = store.activeTemplateId ? templatesById.value.get(store.activeTemplateId) : undefined
  const defaultName = tpl
    ? `${tpl.name} #${store.mapObjects.length + 1}`
    : locale.value === 'uk'
      ? `Обʼєкт #${store.mapObjects.length + 1}`
      : `Object #${store.mapObjects.length + 1}`

  try {
    const created = await store.placeObject({
      templateId: tpl?.id ?? null,
      name: defaultName,
      lon: coord.lon,
      lat: coord.lat,
      rotationDeg: 0,
      scale: 1,
    })
    notify(
      'ok',
      locale.value === 'uk'
        ? `Розміщено «${created.name}»`
        : `Placed "${created.name}"`,
    )
  } catch (err) {
    notify('err', formatErr(err))
  }
}

async function handleApplyBrush(payload: {
  lon: number
  lat: number
  endLon?: number | null
  endLat?: number | null
}): Promise<void> {
  try {
    await store.applyTerrainBrush({
      operation: store.brushOperation,
      lon: payload.lon,
      lat: payload.lat,
      radiusM: store.brushRadiusM,
      strengthM: store.brushStrengthM,
      targetElevationM:
        store.brushOperation === 'FLATTEN' ? store.brushTargetElevationM : undefined,
      endLon: payload.endLon ?? undefined,
      endLat: payload.endLat ?? undefined,
    })
    notify(
      'ok',
      locale.value === 'uk'
        ? `Рельєф оновлено (${getGisLabel(BRUSH_OPERATION_LABELS, store.brushOperation, locale.value)})`
        : `Terrain updated (${getGisLabel(BRUSH_OPERATION_LABELS, store.brushOperation, locale.value)})`,
    )
  } catch (err) {
    notify('err', formatErr(err))
  }
}

function handleAddPatchVertex(coord: GeoCoord): void {
  draftPatchVertices.value = [...draftPatchVertices.value, coord]
}

function handleUndoPatchVertex(): void {
  draftPatchVertices.value = draftPatchVertices.value.slice(0, -1)
}

function handleCancelPatch(): void {
  draftPatchVertices.value = []
}

async function handleFinishPatch(): Promise<void> {
  if (!canFinishPatch.value || !store.selectedMapId) return
  const verts = draftPatchVertices.value
  const isLine = isPatchLineMode.value
  const coords = verts.map((v) => [v.lon, v.lat])

  let geojson: GeoJsonObject
  if (isLine) {
    geojson = {
      type: 'LineString',
      coordinates: coords,
    }
  } else {
    const first = coords[0]
    if (!first) return
    geojson = {
      type: 'Polygon',
      coordinates: [[...coords, first]],
    }
  }

  const label = getGisLabel(SURFACE_TYPE_LABELS, store.patchSurfaceType, locale.value)
  const name =
    store.patchNameDraft.trim() || `${label} #${store.surfacePatches.length + 1}`

  try {
    const propsPayload: Record<string, unknown> = isVegetationPatchType.value
      ? {
          density: Number(patchDensityDraft.value.toFixed(2)),
          canopyHeightM: Number(patchCanopyHeightDraft.value.toFixed(1)),
          losOpacity: Number(Math.min(0.98, Math.max(0.25, patchDensityDraft.value * 0.94)).toFixed(2)),
        }
      : {}
    await store.createPatch({
      name,
      surfaceType: store.patchSurfaceType,
      geojson,
      props: propsPayload,
    })
    draftPatchVertices.value = []
    store.patchNameDraft = ''
    notify(
      'ok',
      locale.value === 'uk' ? `Покриття «${name}» збережено` : `Surface patch "${name}" saved`,
    )
  } catch (err) {
    notify('err', formatErr(err))
  }
}

async function handleDeletePatch(patchId: string, patchName: string): Promise<void> {
  try {
    await store.deletePatch(patchId)
    notify(
      'ok',
      locale.value === 'uk' ? `Покриття «${patchName}» видалено` : `Patch "${patchName}" deleted`,
    )
  } catch (err) {
    notify('err', formatErr(err))
  }
}

async function handleLosClick(coord: GeoCoord): Promise<void> {
  if (store.losPoints.length === 0 || store.losPoints.length >= 2) {
    store.losResult = null
    store.radioResult = null
    store.losPoints = [coord]
    return
  }
  const from = store.losPoints[0]
  if (!from) return
  try {
    await store.runLosAnalysis(from, coord)
    profileExpanded.value = true
  } catch (err) {
    notify('err', formatErr(err))
  }
}

async function handleViewshedClick(coord: GeoCoord): Promise<void> {
  try {
    await store.runViewshedAnalysis(coord)
  } catch (err) {
    notify('err', formatErr(err))
  }
}

async function handlePathClick(coord: GeoCoord): Promise<void> {
  if (store.pathPoints.length === 0 || store.pathPoints.length >= 2) {
    store.pathResult = null
    store.pathPoints = [coord]
    return
  }
  const from = store.pathPoints[0]
  if (!from) return
  try {
    await store.runPathAnalysis(from, coord)
  } catch (err) {
    notify('err', formatErr(err))
  }
}

function handleWizardCreated(created: TerrainMap): void {
  notify(
    'ok',
    locale.value === 'uk'
      ? `Карту «${created.name}» створено локально`
      : `Local map "${created.name}" ready`,
  )
}

function handleImportedMessage(msg: string): void {
  notify('ok', msg)
}

async function handleReextractOsm(): Promise<void> {
  if (!store.selectedMap) return
  try {
    const updated = await store.reextractOsm()
    if (updated) {
      // Backend keeps existing objects when Overpass is unreachable; surface that as a warning
      const kept = (updated.statusMessage ?? '').includes('наявні')
      notify(
        kept ? 'err' : 'ok',
        updated.statusMessage ||
          (locale.value === 'uk'
            ? `OSM оновлено (${updated.objectCount} обʼєктів, ${updated.patchCount} покриттів)`
            : `OSM synced (${updated.objectCount} objects, ${updated.patchCount} patches)`),
      )
    }
  } catch (err) {
    notify('err', formatErr(err))
  }
}

onMounted(async () => {
  await Promise.all([
    store.loadInitial(),
    catalogStore.ensureLoaded(),
    assetStore.models.length === 0 ? assetStore.loadAll() : Promise.resolve(),
  ])
})

onBeforeUnmount(() => {
  store.stopExtractionPolling()
})
</script>

<template>
  <div class="flex h-full min-h-0 flex-col bg-[#1b1c1f] text-[#e2e5ea]">
    <!-- Top Contextual Toolbar -->
    <div
      class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#212327] px-3 py-1.5"
    >
      <!-- Left: Map Selector + Create / Offline Import -->
      <div class="flex flex-wrap items-center gap-1.5">
        <select
          :value="store.selectedMapId ?? ''"
          class="h-7 max-w-[260px] rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
          @change="handleMapSelectChange"
        >
          <option v-if="store.maps.length === 0" value="">
            {{ locale === 'uk' ? '— Немає збережених карт —' : '— No local maps —' }}
          </option>
          <option v-for="m in store.maps" :key="m.id" :value="m.id">
            {{ m.name }} [{{ (m.widthM / 1000).toFixed(1) }}×{{ (m.heightM / 1000).toFixed(1) }} km
            {{ m.status !== 'READY' ? `· ${m.status}` : '' }}]
          </option>
        </select>

        <button
          type="button"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4a505c] bg-[#2e3238] px-2.5 text-xs font-medium text-[#e2e5ea] hover:bg-[#383d46]"
          @click="wizardOpen = true"
        >
          <Plus :size="12" />
          <span>
            {{ locale === 'uk' ? 'Створити реальну карту' : 'Create Real Map' }}
          </span>
        </button>

        <button
          type="button"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-xs text-[#c4c9d1] hover:bg-[#32363d]"
          @click="importModalOpen = true"
        >
          <Upload :size="12" />
          <span>{{ locale === 'uk' ? 'Офлайн-імпорт / Джерела' : 'Offline Import / Sources' }}</span>
        </button>

        <button
          v-if="store.selectedMap"
          type="button"
          :disabled="store.loadingMapData"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-xs text-[#c4c9d1] hover:bg-[#32363d] disabled:opacity-50"
          :title="
            locale === 'uk'
              ? 'Довантажити будівлі, дороги, ліси та воду з OSM Overpass'
              : 'Fetch buildings, roads, forests & water from OSM Overpass'
          "
          @click="handleReextractOsm()"
        >
          <RefreshCw :size="12" :class="{ 'animate-spin': store.loadingMapData }" />
          <span>{{ locale === 'uk' ? 'Довантажити OSM' : 'Sync OSM' }}</span>
        </button>
      </div>

      <!-- Right: Basemap Selector + View Mode + Refresh/Delete -->
      <div class="flex flex-wrap items-center gap-1.5">
        <select
          v-model="store.basemapCode"
          class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#c4c9d1] focus:outline-none"
          :title="locale === 'uk' ? 'Підкладка карти' : 'Map basemap'"
        >
          <option :value="NO_BASEMAP_CODE">
            {{ locale === 'uk' ? 'Без підкладки · Однотонний фон' : 'No Basemap · Solid Canvas' }}
          </option>
          <option v-for="src in store.rasterSources" :key="src.code" :value="src.code">
            {{ getGisLabel(TILE_SOURCE_CATEGORY_LABELS, src.category, locale) }} · {{ src.name }}
          </option>
        </select>

        <!-- 2D | 2D+3D | 3D Toggle -->
        <div class="inline-flex rounded border border-[#32363d] bg-[#1b1c1f] p-0.5">
          <button
            v-for="vm in VIEW_MODES"
            :key="vm.id"
            type="button"
            class="rounded px-2 py-0.5 text-[11px] font-medium transition-colors"
            :class="
              store.viewMode === vm.id
                ? 'bg-[#2e3238] text-[#e2e5ea]'
                : 'text-[#8c93a0] hover:text-[#d5d9e0]'
            "
            @click="store.viewMode = vm.id"
          >
            {{ locale === 'uk' ? vm.labelUk : vm.labelEn }}
          </button>
        </div>

        <button
          type="button"
          class="flex h-7 w-7 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
          :title="locale === 'uk' ? 'Оновити карту' : 'Refresh map'"
          @click="store.reloadActiveMap()"
        >
          <RefreshCw :size="12" :class="{ 'animate-spin': store.loading || store.loadingMapData }" />
        </button>

        <button
          v-if="store.selectedMap"
          type="button"
          class="inline-flex h-7 items-center gap-1 rounded border px-2 text-xs transition-colors"
          :class="
            confirmDeleteMap
              ? 'border-[#7a4b4b] bg-[#3d2527] text-[#e8a7a7]'
              : 'border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c]'
          "
          :title="locale === 'uk' ? 'Видалити карту' : 'Delete map'"
          @click="handleDeleteActiveMap()"
        >
          <Trash2 :size="12" />
          <span v-if="confirmDeleteMap" class="text-[11px]">
            {{ locale === 'uk' ? 'Підтвердити?' : 'Confirm?' }}
          </span>
        </button>
      </div>
    </div>

    <!-- Subtle Feedback / Error Strip -->
    <div
      v-if="feedback || store.error"
      class="flex shrink-0 items-center justify-between border-b px-3 py-1 text-[11px]"
      :class="
        feedback?.type === 'ok'
          ? 'border-[#3a4f43] bg-[#202b25] text-[#8bc2a1]'
          : 'border-[#5a3b3b] bg-[#2d2020] text-[#d48b8b]'
      "
    >
      <div class="flex items-center gap-1.5">
        <Check v-if="feedback?.type === 'ok'" :size="12" />
        <AlertTriangle v-else :size="12" />
        <span>{{ feedback?.text ?? store.error }}</span>
      </div>
      <button
        type="button"
        class="text-[#8c93a0] hover:text-[#e2e5ea]"
        @click="feedback = null; store.error = null"
      >
        <X :size="11" />
      </button>
    </div>

    <!-- Main 3-Column Body -->
    <div class="flex min-h-0 flex-1 overflow-hidden">
      <!-- Left Vertical Tool Rail -->
      <nav
        class="flex w-11 shrink-0 flex-col items-center gap-1 border-r border-[#32363d] bg-[#212327] py-2"
      >
        <button
          v-for="toolItem in [
            { id: 'SELECT' as MapEditorTool, icon: MousePointer2 },
            { id: 'PLACE_OBJECT' as MapEditorTool, icon: Building2 },
            { id: 'TERRAIN_BRUSH' as MapEditorTool, icon: Mountain },
            { id: 'DRAW_PATCH' as MapEditorTool, icon: Layers },
            { id: 'LOS' as MapEditorTool, icon: Eye },
            { id: 'VIEWSHED' as MapEditorTool, icon: Radar },
            { id: 'PATH' as MapEditorTool, icon: Route },
          ]"
          :key="toolItem.id"
          type="button"
          class="flex h-8 w-8 items-center justify-center rounded border transition-colors"
          :class="
            store.editorTool === toolItem.id
              ? 'border-[#546072] bg-[#30343c] text-[#e2e5ea]'
              : 'border-transparent text-[#8c93a0] hover:bg-[#2a2d33] hover:text-[#d5d9e0]'
          "
          :title="getGisLabel(EDITOR_TOOL_LABELS, toolItem.id, locale)"
          @click="selectTool(toolItem.id)"
        >
          <component :is="toolItem.icon" :size="15" />
        </button>

        <div class="mt-auto flex flex-col items-center gap-1.5 pb-1">
          <Loader2
            v-if="store.analyzing || store.applyingBrush || store.loadingMapData"
            :size="14"
            class="animate-spin text-[#8fb0d4]"
          />
        </div>
      </nav>

      <!-- Center Viewport (2D / SPLIT / 3D) + Elevation Profile Drawer + Status Bar -->
      <div class="flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden">
        <!-- Viewports Row -->
        <div class="flex min-h-0 flex-1 overflow-hidden">
          <div
            v-if="store.viewMode === '2D' || store.viewMode === 'SPLIT'"
            class="min-h-0 min-w-0 flex-1"
            :class="store.viewMode === 'SPLIT' ? 'border-r border-[#32363d]' : ''"
          >
            <MapViewport2D
              ref="viewport2DRef"
              :terrain-map="store.selectedMap"
              :heightmap="store.heightmap"
              :basemap-code="store.basemapCode"
              :basemap-source="store.activeBasemapSource"
              :map-objects="store.mapObjects"
              :surface-patches="store.surfacePatches"
              :templates-by-id="templatesById"
              :selected-object-id="store.selectedObjectId"
              :editor-tool="store.editorTool"
              :brush-operation="store.brushOperation"
              :brush-radius-m="store.brushRadiusM"
              :patch-surface-type="store.patchSurfaceType"
              :los-points="store.losPoints"
              :los-result="store.losResult"
              :viewshed-result="store.viewshedResult"
              :path-points="store.pathPoints"
              :path-result="store.pathResult"
              :draft-patch-vertices="draftPatchVertices"
              @select-object="handleSelectObject"
              @select-empty-click="handleSelectEmptyClick"
              @place-object="handlePlaceObject"
              @apply-brush="handleApplyBrush"
              @add-patch-vertex="handleAddPatchVertex"
              @undo-patch-vertex="handleUndoPatchVertex"
              @finish-patch="handleFinishPatch"
              @cancel-patch="handleCancelPatch"
              @los-click="handleLosClick"
              @viewshed-click="handleViewshedClick"
              @path-click="handlePathClick"
              @cursor-move="store.cursorInfo = $event"
            />
          </div>

          <div
            v-if="store.viewMode === '3D' || store.viewMode === 'SPLIT'"
            class="min-h-0 min-w-0 flex-1"
          >
            <TerrainPreview3D
              ref="viewport3DRef"
              :terrain-map="store.selectedMap"
              :heightmap="store.heightmap"
              :basemap-code="store.basemapCode"
              :map-objects="store.mapObjects"
              :surface-patches="store.surfacePatches"
              :templates-by-id="templatesById"
              :models-by-id="modelsById"
              :selected-object-id="store.selectedObjectId"
              :los-result="store.losResult"
              :path-result="store.pathResult"
            />
          </div>
        </div>

        <!-- Collapsible Elevation Profile Chart Drawer (active when LOS result exists) -->
        <template v-if="store.losResult">
          <div
            v-if="!profileExpanded"
            class="flex shrink-0 items-center justify-between border-t border-[#32363d] bg-[#212327] px-3 py-1 text-[11px]"
          >
            <span class="text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Профіль висот 3D LOS згорнуто' : '3D LOS Elevation Profile collapsed' }}
              ({{ formatDistance(store.losResult.distanceM, locale) }})
            </span>
            <button
              type="button"
              class="inline-flex items-center gap-1 rounded px-2 py-0.5 text-[#d5d9e0] hover:bg-[#32363d]"
              @click="profileExpanded = true"
            >
              <ChevronUp :size="12" />
              <span>{{ locale === 'uk' ? 'Розгорнути' : 'Expand' }}</span>
            </button>
          </div>
          <ElevationProfileChart
            v-else
            :los-result="store.losResult"
            :radio-result="store.radioResult"
            @close="profileExpanded = false"
          />
        </template>

        <!-- Compact Bottom Tactical Status Bar -->
        <div
          class="flex h-6 shrink-0 items-center justify-between gap-3 border-t border-[#32363d] bg-[#212327] px-3 font-mono text-[10px] text-[#9ea4b0]"
        >
          <div class="flex min-w-0 items-center gap-3 overflow-hidden">
            <span v-if="store.cursorInfo" class="truncate text-[#d5d9e0]">
              WGS84 {{ store.cursorInfo.lat.toFixed(5) }}°N, {{ store.cursorInfo.lon.toFixed(5) }}°E
            </span>
            <span v-else class="text-[#707784]">WGS84 —</span>

            <span v-if="store.cursorInfo?.elevationM !== null && store.cursorInfo?.elevationM !== undefined">
              H: <span class="text-[#e2e5ea]">{{ store.cursorInfo.elevationM.toFixed(1) }}m</span>
            </span>

            <span v-if="store.cursorInfo?.surfaceType" class="text-[#8fb0d4]">
              {{ store.cursorInfo.surfaceType }}
            </span>
          </div>

          <div v-if="store.selectedMap" class="flex shrink-0 items-center gap-3">
            <span>EPSG:{{ store.selectedMap.utmSrid }}</span>
            <span>
              {{ (store.selectedMap.widthM / 1000).toFixed(2) }}×{{
                (store.selectedMap.heightM / 1000).toFixed(2)
              }}km
            </span>
            <span v-if="store.heightmap">
              LOD{{ store.heightmap.lod }} {{ store.heightmap.cols }}×{{ store.heightmap.rows }}
            </span>
            <span>
              {{ Math.round(store.selectedMap.minElevationM) }}..{{
                Math.round(store.selectedMap.maxElevationM)
              }}m
            </span>
            <span class="hidden sm:inline">
              {{ store.mapObjects.length }} obj · {{ store.surfacePatches.length }} patches
            </span>
          </div>
        </div>
      </div>

      <!-- Right Context-Sensitive Inspector Panel -->
      <aside
        class="flex w-76 shrink-0 flex-col overflow-hidden border-l border-[#32363d] bg-[#212327]"
      >
        <!-- Inspector Header -->
        <div
          class="flex h-9 shrink-0 items-center justify-between border-b border-[#32363d] bg-[#24272c] px-3"
        >
          <span class="text-[11px] font-semibold uppercase tracking-wide text-[#c4c9d1]">
            {{ getGisLabel(EDITOR_TOOL_LABELS, store.editorTool, locale) }}
          </span>
          <button
            v-if="store.losResult || store.viewshedResult || store.pathResult"
            type="button"
            class="rounded border border-[#363b43] bg-[#272a2f] px-1.5 py-0.5 text-[10px] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            @click="store.clearAnalysis()"
          >
            {{ locale === 'uk' ? 'Очистити аналіз' : 'Clear Analysis' }}
          </button>
        </div>

        <!-- Inspector Scrollable Content -->
        <div class="min-h-0 flex-1 overflow-y-auto p-3">
          <!-- ==================== SELECT INSPECTOR ==================== -->
          <template v-if="store.editorTool === 'SELECT'">
            <!-- Selected Object Override Editor -->
            <div v-if="store.selectedObject" class="space-y-3">
              <div class="flex items-center justify-between">
                <div class="min-w-0">
                  <div class="truncate text-xs font-semibold text-[#e2e5ea]">
                    {{ store.selectedObject.name }}
                  </div>
                  <div class="font-mono text-[10px] text-[#7c8492]">
                    {{ store.selectedObject.source }} ·
                    {{ store.selectedObject.lat.toFixed(5) }},
                    {{ store.selectedObject.lon.toFixed(5) }}
                  </div>
                </div>
                <div class="flex shrink-0 items-center gap-1">
                  <button
                    type="button"
                    class="flex h-6 w-6 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                    :title="locale === 'uk' ? 'Фокус у 2D/3D' : 'Focus in 2D/3D'"
                    @click="focusObject(store.selectedObject)"
                  >
                    <Crosshair :size="11" />
                  </button>
                  <button
                    type="button"
                    class="flex h-6 w-6 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                    @click="store.selectedObjectId = null"
                  >
                    <X :size="11" />
                  </button>
                </div>
              </div>

              <!-- Name, Rotation, Scale -->
              <div class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Назва екземпляра' : 'Instance Name' }}
                  </label>
                  <input
                    v-model="objDraft.name"
                    type="text"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <div class="grid grid-cols-2 gap-2">
                  <div>
                    <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Поворот (°)' : 'Rotation (°)' }}
                    </label>
                    <input
                      v-model.number="objDraft.rotationDeg"
                      type="number"
                      step="5"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Масштаб' : 'Scale' }}
                    </label>
                    <input
                      v-model.number="objDraft.scale"
                      type="number"
                      step="0.1"
                      min="0.1"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                </div>
              </div>

              <!-- 3D Model (.glb) & Material Preset Override -->
              <div class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div class="text-[10px] font-semibold uppercase tracking-wide text-[#8c93a0]">
                  {{ locale === 'uk' ? '3D Модель (.glb) і Камуфляж' : '3D Model (.glb) & Camo' }}
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? '3D Асет (перевизначення)' : '3D Asset Override' }}
                  </label>
                  <select
                    :value="objDraft.overrideAssetId ?? ''"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                    @change="onObjAssetOverrideChange"
                  >
                    <option value="">
                      {{
                        locale === 'uk'
                          ? '— Успадкувати із шаблону —'
                          : '— Inherit from template —'
                      }}
                    </option>
                    <option v-for="m in assetStore.models" :key="m.id" :value="m.id">
                      {{ m.name }} [{{ m.category }}]
                    </option>
                  </select>
                </div>

                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Пресет текстур / камуфляжу' : 'Material / Camo Preset' }}
                  </label>
                  <select
                    :value="objDraft.overrideMaterialId ?? ''"
                    :disabled="!effectiveObjAssetId || loadingObjPresets"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] disabled:opacity-45 focus:outline-none"
                    @change="
                      objDraft.overrideMaterialId =
                        ($event.target as HTMLSelectElement).value || null
                    "
                  >
                    <option value="">
                      {{
                        loadingObjPresets
                          ? locale === 'uk'
                            ? 'Завантаження...'
                            : 'Loading...'
                          : locale === 'uk'
                            ? '— Базовий / Із шаблону —'
                            : '— Default / Template —'
                      }}
                    </option>
                    <option v-for="p in objModelPresets" :key="p.id" :value="p.id">
                      {{ p.name }}{{ p.isDefault ? ' ★' : '' }}
                    </option>
                  </select>
                </div>
              </div>

              <!-- Physics Overrides -->
              <div class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div class="text-[10px] font-semibold uppercase tracking-wide text-[#8c93a0]">
                  {{ locale === 'uk' ? 'Перевизначення фізики' : 'Physics Overrides' }}
                </div>
                <div class="grid grid-cols-3 gap-1.5">
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">H (m)</label>
                    <input
                      v-model="objDraft.heightM"
                      type="number"
                      step="0.5"
                      min="0"
                      :placeholder="String(selectedObjectTemplate?.physics.heightM ?? 8)"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea] placeholder:text-[#5c6370] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">W (m)</label>
                    <input
                      v-model="objDraft.widthM"
                      type="number"
                      step="0.5"
                      min="0"
                      :placeholder="String(selectedObjectTemplate?.physics.widthM ?? 10)"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea] placeholder:text-[#5c6370] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">L (m)</label>
                    <input
                      v-model="objDraft.lengthM"
                      type="number"
                      step="0.5"
                      min="0"
                      :placeholder="String(selectedObjectTemplate?.physics.lengthM ?? 12)"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea] placeholder:text-[#5c6370] focus:outline-none"
                    />
                  </div>
                </div>

                <div class="grid grid-cols-2 gap-1.5">
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">
                      {{ locale === 'uk' ? 'Блокує LOS' : 'Blocks LOS' }}
                    </label>
                    <select
                      v-model="objDraft.blocksLos"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-1.5 text-[11px] text-[#e2e5ea] focus:outline-none"
                    >
                      <option value="inherit">
                        {{ locale === 'uk' ? 'Шаблон' : 'Inherit' }}
                      </option>
                      <option value="true">{{ locale === 'uk' ? 'Так' : 'Yes' }}</option>
                      <option value="false">{{ locale === 'uk' ? 'Ні' : 'No' }}</option>
                    </select>
                  </div>
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">
                      {{ locale === 'uk' ? 'Укриття (0..1)' : 'Cover (0..1)' }}
                    </label>
                    <input
                      v-model="objDraft.coverLevel"
                      type="number"
                      step="0.05"
                      min="0"
                      max="1"
                      :placeholder="String(selectedObjectTemplate?.physics.coverLevel ?? 0.5)"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea] placeholder:text-[#5c6370] focus:outline-none"
                    />
                  </div>
                </div>

                <div>
                  <label class="mb-0.5 block text-[10px] text-[#8c93a0]">
                    {{ locale === 'uk' ? 'Вантажопідйомність мосту (т)' : 'Bridge Capacity (tons)' }}
                  </label>
                  <input
                    v-model="objDraft.bridgeCapacityTons"
                    type="number"
                    min="0"
                    :placeholder="String(selectedObjectTemplate?.physics.bridgeCapacityTons ?? 0)"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea] placeholder:text-[#5c6370] focus:outline-none"
                  />
                </div>
              </div>

              <!-- Actions -->
              <div class="flex items-center gap-2">
                <button
                  type="button"
                  :disabled="savingObject"
                  class="inline-flex h-8 flex-1 items-center justify-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                  @click="handleSaveObjectOverrides()"
                >
                  <Save :size="12" />
                  <span>{{ locale === 'uk' ? 'Зберегти' : 'Save' }}</span>
                </button>
                <button
                  type="button"
                  class="inline-flex h-8 items-center justify-center gap-1 rounded border border-[#4f393b] bg-[#2a2123] px-2.5 text-xs text-[#c98b8b] hover:bg-[#382a2c]"
                  :title="locale === 'uk' ? 'Видалити обʼєкт' : 'Delete object'"
                  @click="handleDeleteSelectedObject()"
                >
                  <Trash2 :size="12" />
                </button>
              </div>
            </div>

            <!-- No Object Selected: Map Summary & Objects Explorer -->
            <div v-else class="space-y-3">
              <div
                v-if="store.selectedMap"
                class="rounded border border-[#32363d] bg-[#1b1c1f] p-2.5 text-[11px]"
              >
                <div class="font-semibold text-[#e2e5ea]">{{ store.selectedMap.name }}</div>
                <div v-if="store.selectedMap.description" class="mt-0.5 text-[#8c93a0]">
                  {{ store.selectedMap.description }}
                </div>
                <div class="mt-2 grid grid-cols-2 gap-1.5 font-mono text-[10px] text-[#a1a7b3]">
                  <div>
                    {{ getGisLabel(SCALE_PRESET_LABELS, store.selectedMap.scalePreset, locale) }}
                  </div>
                  <div class="text-right">EPSG:{{ store.selectedMap.utmSrid }}</div>
                  <div>
                    DEM: {{ store.selectedMap.demGridCols }}×{{ store.selectedMap.demGridRows }}
                  </div>
                  <div class="text-right">
                    ~{{ Math.round(store.selectedMap.demResolutionM) }}m/px
                  </div>
                </div>
              </div>

              <div>
                <div class="mb-1.5 flex items-center justify-between text-[11px] text-[#8c93a0]">
                  <span>
                    {{ locale === 'uk' ? 'Обʼєкти на карті' : 'Objects on Map' }}
                    ({{ store.mapObjects.length }})
                  </span>
                </div>
                <div class="relative mb-2">
                  <Search
                    :size="12"
                    class="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-[#707784]"
                  />
                  <input
                    v-model="objectListSearch"
                    type="text"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-7 pr-2 text-xs text-[#e2e5ea] placeholder:text-[#656c78] focus:outline-none"
                    :placeholder="locale === 'uk' ? 'Пошук обʼєктів...' : 'Filter objects...'"
                  />
                </div>
                <div v-if="filteredMapObjects.length === 0" class="py-4 text-center text-[11px] text-[#707784]">
                  {{
                    locale === 'uk'
                      ? 'Оберіть обʼєкт на карті або додайте новий'
                      : 'Click an object on the map or place a new one'
                  }}
                </div>
                <div class="space-y-1">
                  <button
                    v-for="obj in filteredMapObjects"
                    :key="obj.id"
                    type="button"
                    class="flex w-full items-center justify-between gap-2 rounded border border-[#2f333a] bg-[#1b1c1f] px-2 py-1.5 text-left hover:border-[#414650] hover:bg-[#272a2f]"
                    @click="focusObject(obj)"
                  >
                    <div class="min-w-0 flex-1">
                      <div class="truncate text-xs text-[#e2e5ea]">{{ obj.name }}</div>
                      <div class="font-mono text-[10px] text-[#7c8492]">
                        {{ obj.elevationM.toFixed(0) }}m · {{ obj.source }}
                      </div>
                    </div>
                    <Crosshair :size="11" class="shrink-0 text-[#707784]" />
                  </button>
                </div>
              </div>
            </div>
          </template>

          <!-- ==================== PLACE OBJECT INSPECTOR ==================== -->
          <template v-else-if="store.editorTool === 'PLACE_OBJECT'">
            <div class="space-y-2.5">
              <p class="text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Оберіть шаблон із Каталогу та клікніть по 2D карті для розміщення.'
                    : 'Choose a Catalog map object template, then click the 2D map to place it.'
                }}
              </p>

              <div class="relative">
                <Search
                  :size="12"
                  class="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-[#707784]"
                />
                <input
                  v-model="templateSearch"
                  type="text"
                  class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-7 pr-2 text-xs text-[#e2e5ea] placeholder:text-[#656c78] focus:outline-none"
                  :placeholder="locale === 'uk' ? 'Пошук шаблонів...' : 'Search templates...'"
                />
              </div>

              <div class="space-y-1.5">
                <button
                  v-for="tpl in filteredTemplates"
                  :key="tpl.id"
                  type="button"
                  class="flex w-full items-center gap-2.5 rounded border p-2 text-left transition-colors"
                  :class="
                    store.activeTemplateId === tpl.id
                      ? 'border-[#546072] bg-[#2c313a]'
                      : 'border-[#32363d] bg-[#1b1c1f] hover:bg-[#272a2f]'
                  "
                  @click="store.activeTemplateId = tpl.id"
                >
                  <div
                    class="flex h-8 w-8 shrink-0 items-center justify-center overflow-hidden rounded border border-[#414650]"
                    :style="{
                      backgroundColor: tpl.vectorStyle.fillColor,
                      borderColor: tpl.vectorStyle.strokeColor,
                    }"
                  />
                  <div class="min-w-0 flex-1">
                    <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ tpl.name }}</div>
                    <div class="truncate text-[10px] text-[#8c93a0]">
                      {{ getBilingualLabel(MAP_OBJECT_CATEGORY_LABELS, tpl.category, locale) }}
                    </div>
                    <div class="font-mono text-[10px] text-[#707784]">
                      {{ tpl.physics.widthM }}×{{ tpl.physics.lengthM }}×{{ tpl.physics.heightM }}m
                    </div>
                  </div>
                </button>
              </div>
            </div>
          </template>

          <!-- ==================== TERRAIN BRUSH INSPECTOR ==================== -->
          <template v-else-if="store.editorTool === 'TERRAIN_BRUSH'">
            <div class="space-y-3">
              <div class="space-y-1.5">
                <div class="text-[11px] font-medium text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Операція деформації' : 'Sculpting Operation' }}
                </div>
                <button
                  v-for="op in BRUSH_OPERATIONS"
                  :key="op"
                  type="button"
                  class="flex w-full items-center justify-between rounded border px-2.5 py-1.5 text-left text-xs transition-colors"
                  :class="
                    store.brushOperation === op
                      ? 'border-[#546072] bg-[#2e3238] text-[#e2e5ea]'
                      : 'border-[#32363d] bg-[#1b1c1f] text-[#a1a7b3] hover:bg-[#272a2f]'
                  "
                  @click="store.brushOperation = op"
                >
                  <span>{{ getGisLabel(BRUSH_OPERATION_LABELS, op, locale) }}</span>
                  <span class="font-mono text-[10px] text-[#7c8492]">{{ op }}</span>
                </button>
              </div>

              <div class="space-y-2.5 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div>
                  <div class="mb-1 flex items-center justify-between text-[11px]">
                    <span class="text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Радіус пензля (м)' : 'Brush Radius (m)' }}
                    </span>
                    <span class="font-mono text-[#e2e5ea]">{{ store.brushRadiusM }} m</span>
                  </div>
                  <input
                    v-model.number="store.brushRadiusM"
                    type="range"
                    min="15"
                    max="1200"
                    step="5"
                    class="w-full accent-[#6384a8]"
                  />
                </div>

                <div>
                  <div class="mb-1 flex items-center justify-between text-[11px]">
                    <span class="text-[#a1a7b3]">
                      {{
                        store.brushOperation === 'TRENCH'
                          ? locale === 'uk'
                            ? 'Глибина траншеї (м)'
                            : 'Trench Depth (m)'
                          : locale === 'uk'
                            ? 'Сила / Висота (м)'
                            : 'Strength / Delta (m)'
                      }}
                    </span>
                    <span class="font-mono text-[#e2e5ea]">{{ store.brushStrengthM }} m</span>
                  </div>
                  <input
                    v-model.number="store.brushStrengthM"
                    type="range"
                    min="1"
                    max="80"
                    step="1"
                    class="w-full accent-[#6384a8]"
                  />
                </div>

                <div v-if="store.brushOperation === 'FLATTEN'">
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{
                      locale === 'uk'
                        ? 'Цільова висота (м, порожньо = висота кліку)'
                        : 'Target Elevation (m, empty = clicked height)'
                    }}
                  </label>
                  <input
                    :value="store.brushTargetElevationM ?? ''"
                    type="number"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    @input="
                      store.brushTargetElevationM =
                        ($event.target as HTMLInputElement).value.trim() === ''
                          ? null
                          : Number(($event.target as HTMLInputElement).value)
                    "
                  />
                </div>
              </div>

              <div class="rounded border border-[#2f333a] bg-[#1b1c1f] p-2.5 text-[11px] text-[#8c93a0]">
                {{
                  store.brushOperation === 'TRENCH'
                    ? locale === 'uk'
                      ? 'Траншея: клікніть початкову точку, а потім кінцеву точку. Рельєф оновиться в PostGIS та 3D-вигляді.'
                      : 'Trench: click start point then end point. Relief updates live in PostGIS and 3D.'
                    : locale === 'uk'
                      ? 'Клікніть по 2D карті для застосування пензля. У режимі 2D+3D зміни миттєво видно у 3D-рельєфі.'
                      : 'Click on the 2D map to sculpt elevation. In 2D+3D mode changes appear immediately in 3D.'
                }}
              </div>
            </div>
          </template>

          <!-- ==================== DRAW SURFACE PATCH INSPECTOR ==================== -->
          <template v-else-if="store.editorTool === 'DRAW_PATCH'">
            <div class="space-y-3">
              <div>
                <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Назва покриття / смуги' : 'Patch / Strip Name' }}
                </label>
                <input
                  v-model="store.patchNameDraft"
                  type="text"
                  class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] placeholder:text-[#656c78] focus:outline-none"
                  :placeholder="locale === 'uk' ? 'Напр. КСС ділянка №2' : 'e.g. KSS Strip #2'"
                />
              </div>

              <div>
                <div class="mb-1.5 text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Тип поверхні' : 'Surface Type' }}
                </div>
                <div class="grid grid-cols-2 gap-1">
                  <button
                    v-for="st in SURFACE_TYPE_ORDER"
                    :key="st"
                    type="button"
                    class="flex items-center gap-1.5 rounded border px-2 py-1.5 text-left text-[11px] transition-colors"
                    :class="
                      store.patchSurfaceType === st
                        ? 'border-[#546072] bg-[#2e3238] text-[#e2e5ea]'
                        : 'border-[#32363d] bg-[#1b1c1f] text-[#a1a7b3] hover:bg-[#272a2f]'
                    "
                    @click="store.patchSurfaceType = st; draftPatchVertices = []"
                  >
                    <span
                      class="h-2.5 w-2.5 shrink-0 rounded-sm border"
                      :style="{
                        backgroundColor: SURFACE_TYPE_STYLES[st].fillColor,
                        borderColor: SURFACE_TYPE_STYLES[st].strokeColor,
                      }"
                    />
                    <span class="truncate">
                      {{ getGisLabel(SURFACE_TYPE_LABELS, st, locale) }}
                    </span>
                  </button>
                </div>
              </div>

              <!-- Vegetation Density & Canopy Height -->
              <div
                v-if="isVegetationPatchType"
                class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5"
              >
                <div>
                  <div class="mb-1 flex items-center justify-between text-[11px]">
                    <span class="text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Густота рослинності' : 'Vegetation Density' }}
                    </span>
                    <span class="font-mono text-[#e2e5ea]">
                      {{ Math.round(patchDensityDraft * 100) }}%
                    </span>
                  </div>
                  <input
                    v-model.number="patchDensityDraft"
                    type="range"
                    min="0.1"
                    max="1"
                    step="0.05"
                    class="w-full accent-[#6b8f71]"
                  />
                </div>
                <div>
                  <div class="mb-1 flex items-center justify-between text-[11px]">
                    <span class="text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Висота крони (м)' : 'Canopy Height (m)' }}
                    </span>
                    <span class="font-mono text-[#e2e5ea]">{{ patchCanopyHeightDraft }}m</span>
                  </div>
                  <input
                    v-model.number="patchCanopyHeightDraft"
                    type="range"
                    min="1.5"
                    max="30"
                    step="0.5"
                    class="w-full accent-[#6b8f71]"
                  />
                </div>
              </div>

              <!-- Active Draft Controls -->
              <div class="rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div class="flex items-center justify-between text-[11px]">
                  <span class="text-[#a1a7b3]">
                    {{
                      isPatchLineMode
                        ? locale === 'uk'
                          ? 'Режим: Лінія'
                          : 'Geometry: Line'
                        : locale === 'uk'
                          ? 'Режим: Полігон'
                          : 'Geometry: Polygon'
                    }}
                  </span>
                  <span class="font-mono text-[#e2e5ea]">
                    {{ draftPatchVertices.length }}
                    {{ locale === 'uk' ? 'вершин' : 'pts' }}
                  </span>
                </div>
                <div class="mt-2 flex items-center gap-1.5">
                  <button
                    type="button"
                    :disabled="!canFinishPatch"
                    class="inline-flex h-7 flex-1 items-center justify-center gap-1 rounded border border-[#456150] bg-[#233329] px-2 text-xs font-medium text-[#8bc2a1] hover:bg-[#2b3f33] disabled:opacity-40"
                    @click="handleFinishPatch()"
                  >
                    <Check :size="12" />
                    <span>{{ locale === 'uk' ? 'Завершити' : 'Finish' }}</span>
                  </button>
                  <button
                    type="button"
                    :disabled="draftPatchVertices.length === 0"
                    class="flex h-7 w-7 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#c4c9d1] hover:bg-[#32363d] disabled:opacity-40"
                    @click="handleUndoPatchVertex()"
                  >
                    <Undo2 :size="12" />
                  </button>
                  <button
                    type="button"
                    :disabled="draftPatchVertices.length === 0"
                    class="flex h-7 w-7 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c] disabled:opacity-40"
                    @click="handleCancelPatch()"
                  >
                    <X :size="12" />
                  </button>
                </div>
              </div>

              <!-- Existing Patches List -->
              <div>
                <div class="mb-1.5 text-[11px] text-[#8c93a0]">
                  {{ locale === 'uk' ? 'Збережені покриття' : 'Saved Patches' }}
                  ({{ store.surfacePatches.length }})
                </div>
                <div class="space-y-1">
                  <div
                    v-for="patch in store.surfacePatches"
                    :key="patch.id"
                    class="flex items-center justify-between gap-2 rounded border border-[#2f333a] bg-[#1b1c1f] px-2 py-1.5"
                  >
                    <div class="flex min-w-0 items-center gap-2">
                      <span
                        class="h-2.5 w-2.5 shrink-0 rounded-sm border"
                        :style="{
                          backgroundColor:
                            SURFACE_TYPE_STYLES[patch.surfaceType]?.fillColor ?? '#666',
                          borderColor:
                            SURFACE_TYPE_STYLES[patch.surfaceType]?.strokeColor ?? '#999',
                        }"
                      />
                      <div class="min-w-0">
                        <div class="truncate text-xs text-[#e2e5ea]">{{ patch.name }}</div>
                        <div class="text-[10px] text-[#7c8492]">
                          {{ getGisLabel(SURFACE_TYPE_LABELS, patch.surfaceType, locale) }}
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      class="flex h-6 w-6 shrink-0 items-center justify-center rounded text-[#8c93a0] hover:bg-[#382a2c] hover:text-[#c98b8b]"
                      @click="handleDeletePatch(patch.id, patch.name)"
                    >
                      <Trash2 :size="11" />
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </template>

          <!-- ==================== 3D LOS + RADIO HORIZON INSPECTOR ==================== -->
          <template v-else-if="store.editorTool === 'LOS'">
            <div class="space-y-3">
              <div class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div class="grid grid-cols-2 gap-2">
                  <div>
                    <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Висота A (м)' : 'Height A (m)' }}
                    </label>
                    <input
                      v-model.number="store.losFromHeightM"
                      type="number"
                      step="0.5"
                      min="0"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Висота B (м)' : 'Height B (m)' }}
                    </label>
                    <input
                      v-model.number="store.losToHeightM"
                      type="number"
                      step="0.5"
                      min="0"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Частота радіоканалу (МГц)' : 'RF Frequency (MHz)' }}
                  </label>
                  <input
                    v-model.number="store.losFrequencyMhz"
                    type="number"
                    min="1"
                    max="60000"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#c4c9d1]">
                  <input
                    v-model="store.losEarthCurvature"
                    type="checkbox"
                    class="h-3.5 w-3.5 accent-[#6384a8]"
                  />
                  <span>
                    {{ locale === 'uk' ? 'Враховувати кривизну Землі' : 'Account Earth Curvature' }}
                  </span>
                </label>
              </div>

              <!-- Live LOS Result Summary -->
              <div
                v-if="store.losResult"
                class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5 text-xs"
              >
                <div class="flex items-center justify-between">
                  <span
                    class="font-semibold"
                    :class="store.losResult.visible ? 'text-[#88ba9d]' : 'text-[#d18a8a]'"
                  >
                    {{
                      store.losResult.visible
                        ? locale === 'uk'
                          ? 'Пряма видимість є'
                          : 'Line of Sight Clear'
                        : locale === 'uk'
                          ? 'Видимість перекрито'
                          : 'Line of Sight Blocked'
                    }}
                  </span>
                  <button
                    type="button"
                    class="inline-flex items-center gap-0.5 text-[10px] text-[#8fb0d4] hover:underline"
                    @click="profileExpanded = !profileExpanded"
                  >
                    <component :is="profileExpanded ? ChevronDown : ChevronUp" :size="12" />
                    <span>{{ locale === 'uk' ? 'Профіль' : 'Chart' }}</span>
                  </button>
                </div>

                <div class="grid grid-cols-2 gap-1.5 font-mono text-[11px]">
                  <div class="text-[#8c93a0]">{{ locale === 'uk' ? 'Дистанція:' : 'Distance:' }}</div>
                  <div class="text-right text-[#e2e5ea]">
                    {{ formatDistance(store.losResult.distanceM, locale) }}
                  </div>
                  <div class="text-[#8c93a0]">{{ locale === 'uk' ? 'Кривизна:' : 'Curvature:' }}</div>
                  <div class="text-right text-[#e2e5ea]">
                    {{ store.losResult.earthCurvatureDropMaxM.toFixed(2) }} m
                  </div>
                </div>

                <div
                  v-if="!store.losResult.visible && store.losResult.blockingReason"
                  class="rounded border border-[#4f393b] bg-[#2a2123] px-2 py-1 text-[11px] text-[#d18a8a]"
                >
                  {{ store.losResult.blockingReason }}
                  <span v-if="store.losResult.blockingObjectName">
                    — {{ store.losResult.blockingObjectName }}
                  </span>
                </div>

                <div
                  v-if="store.radioResult"
                  class="space-y-1 border-t border-[#2c3037] pt-2 text-[11px]"
                >
                  <div class="flex items-center gap-1.5 font-medium text-[#c4c9d1]">
                    <Radio :size="11" class="text-[#8fb0d4]" />
                    <span>{{ locale === 'uk' ? 'Радіогоризонт та Френель' : 'RF Horizon & Fresnel' }}</span>
                  </div>
                  <div class="grid grid-cols-2 gap-1 font-mono text-[10px]">
                    <span class="text-[#8c93a0]">RF Link:</span>
                    <span
                      class="text-right"
                      :class="store.radioResult.linkClear ? 'text-[#88ba9d]' : 'text-[#cbb07b]'"
                    >
                      {{ store.radioResult.linkClear ? 'CLEAR' : 'OBSTRUCTED' }}
                    </span>
                    <span class="text-[#8c93a0]">Horizon:</span>
                    <span class="text-right text-[#e2e5ea]">
                      {{ formatDistance(store.radioResult.radioHorizonM, locale) }}
                    </span>
                    <span class="text-[#8c93a0]">Fresnel min:</span>
                    <span class="text-right text-[#e2e5ea]">
                      {{ Math.round(store.radioResult.worstFresnelClearanceRatio * 100) }}%
                    </span>
                    <span class="text-[#8c93a0]">Clearance:</span>
                    <span class="text-right text-[#e2e5ea]">
                      {{ store.radioResult.terrainClearanceMinM.toFixed(1) }} m
                    </span>
                  </div>
                </div>
              </div>
              <p v-else class="text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Клікніть точку A (спостерігач), потім точку B (ціль) на 2D карті.'
                    : 'Click point A (observer), then point B (target) on the 2D map.'
                }}
              </p>
            </div>
          </template>

          <!-- ==================== VIEWSHED INSPECTOR ==================== -->
          <template v-else-if="store.editorTool === 'VIEWSHED'">
            <div class="space-y-3">
              <div class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div class="grid grid-cols-2 gap-2">
                  <div>
                    <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'КСП / Вежа (м)' : 'Observer H (m)' }}
                    </label>
                    <input
                      v-model.number="store.viewshedObserverHeightM"
                      type="number"
                      step="0.5"
                      min="0"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Ціль (м)' : 'Target H (m)' }}
                    </label>
                    <input
                      v-model.number="store.viewshedTargetHeightM"
                      type="number"
                      step="0.5"
                      min="0"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                </div>
                <div>
                  <div class="mb-1 flex items-center justify-between text-[10px]">
                    <span class="text-[#a1a7b3]">
                      {{ locale === 'uk' ? 'Радіус огляду' : 'Observation Radius' }}
                    </span>
                    <span class="font-mono text-[#e2e5ea]">
                      {{ formatDistance(store.viewshedRadiusM, locale) }}
                    </span>
                  </div>
                  <input
                    v-model.number="store.viewshedRadiusM"
                    type="range"
                    min="250"
                    max="15000"
                    step="250"
                    class="w-full accent-[#6384a8]"
                  />
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Деталізація сітки' : 'Grid Resolution' }}
                  </label>
                  <select
                    v-model.number="store.viewshedGridResolution"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  >
                    <option :value="32">32×32</option>
                    <option :value="48">48×48</option>
                    <option :value="64">64×64</option>
                    <option :value="96">96×96</option>
                  </select>
                </div>
              </div>

              <div
                v-if="store.viewshedResult"
                class="space-y-1.5 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5 text-xs"
              >
                <div class="font-semibold text-[#88ba9d]">
                  {{ locale === 'uk' ? 'Зона огляду побудована' : 'Viewshed Computed' }}
                </div>
                <div class="grid grid-cols-2 gap-1 font-mono text-[11px]">
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Видима площа:' : 'Visible:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ store.viewshedResult.visiblePercent.toFixed(1) }}%
                  </span>
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Клітинок:' : 'Cells:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ store.viewshedResult.visibleCellCount }} /
                    {{ store.viewshedResult.totalCellCount }}
                  </span>
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Радіус:' : 'Radius:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ formatDistance(store.viewshedResult.radiusM, locale) }}
                  </span>
                </div>
              </div>
              <p v-else class="text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Клікніть позицію КСП або спостережної вежі на 2D карті.'
                    : 'Click an OP or watchtower position on the 2D map.'
                }}
              </p>
            </div>
          </template>

          <!-- ==================== A* PATHFINDING INSPECTOR ==================== -->
          <template v-else-if="store.editorTool === 'PATH'">
            <div class="space-y-3">
              <div class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Тип рухомості (Domain)' : 'Mobility Domain' }}
                  </label>
                  <select
                    v-model="store.pathDomain"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  >
                    <option v-for="d in MOBILITY_DOMAINS" :key="d" :value="d">
                      {{ getBilingualLabel(MOBILITY_DOMAIN_LABELS, d, locale) }}
                    </option>
                  </select>
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Маса техніки (т, для мостів)' : 'Vehicle Weight (tons)' }}
                  </label>
                  <input
                    v-model.number="store.pathWeightTons"
                    type="number"
                    min="0"
                    max="150"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#c4c9d1]">
                  <input
                    v-model="store.pathAvoidMinefields"
                    type="checkbox"
                    class="h-3.5 w-3.5 accent-[#6384a8]"
                  />
                  <span>
                    {{ locale === 'uk' ? 'Обходити мінні поля' : 'Avoid Minefields' }}
                  </span>
                </label>
              </div>

              <div
                v-if="store.pathResult"
                class="space-y-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2.5 text-xs"
              >
                <div
                  class="font-semibold"
                  :class="store.pathResult.reachable ? 'text-[#8fb0d4]' : 'text-[#d18a8a]'"
                >
                  {{
                    store.pathResult.reachable
                      ? locale === 'uk'
                        ? 'Маршрут A* побудовано'
                        : 'A* Route Found'
                      : locale === 'uk'
                        ? 'Маршрут недоступний'
                        : 'No Reachable Route'
                  }}
                </div>

                <div v-if="store.pathResult.reachable" class="grid grid-cols-2 gap-1 font-mono text-[11px]">
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Довжина:' : 'Length:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ formatDistance(store.pathResult.totalDistanceM, locale) }}
                  </span>
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Час руху:' : 'Est. Time:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ formatDuration(store.pathResult.estimatedDurationSec, locale) }}
                  </span>
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Макс. ухил:' : 'Max Slope:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ store.pathResult.maxSlopeDeg.toFixed(1) }}°
                  </span>
                  <span class="text-[#8c93a0]">{{ locale === 'uk' ? 'Точок:' : 'Waypoints:' }}</span>
                  <span class="text-right text-[#e2e5ea]">
                    {{ store.pathResult.waypoints.length }}
                  </span>
                </div>

                <div
                  v-if="store.pathResult.crossesMinefield"
                  class="flex items-center gap-1.5 rounded border border-[#5a3b3b] bg-[#2e2020] px-2 py-1 text-[11px] text-[#d18a8a]"
                >
                  <ShieldAlert :size="12" />
                  <span>
                    {{
                      locale === 'uk'
                        ? 'Увага: маршрут перетинає мінне поле!'
                        : 'Warning: route crosses minefield!'
                    }}
                  </span>
                </div>

                <div v-if="store.pathResult.usedBridgeNames.length > 0" class="border-t border-[#2c3037] pt-1.5">
                  <div class="text-[10px] text-[#8c93a0]">
                    {{ locale === 'uk' ? 'Використані мости:' : 'Bridges used:' }}
                  </div>
                  <div class="mt-0.5 text-[11px] text-[#d5d9e0]">
                    {{ store.pathResult.usedBridgeNames.join(', ') }}
                  </div>
                </div>
              </div>
              <p v-else class="text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Клікніть старт і фініш на 2D карті для розрахунку тактичного маршруту A*.'
                    : 'Click start and destination on the 2D map to compute tactical A* route.'
                }}
              </p>
            </div>
          </template>
        </div>
      </aside>
    </div>

    <!-- Modals -->
    <MapWizardModal v-model="wizardOpen" @created="handleWizardCreated" />
    <OfflineImportModal
      v-model="importModalOpen"
      :active-map="store.selectedMap"
      @imported="handleImportedMessage"
    />
  </div>
</template>
