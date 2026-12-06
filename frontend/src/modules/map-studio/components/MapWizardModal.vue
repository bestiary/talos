<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  Map as MapLibreMap,
  NavigationControl,
  ScaleControl,
  type GeoJSONSource,
  type MapMouseEvent,
  type StyleSpecification,
} from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  Check,
  Crosshair,
  Globe,
  Loader2,
  Square,
  X,
} from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { buildTileProxyUrl, createMapLibreTransformRequest } from '../api/gisApi'
import { useMapStudioStore } from '../store/mapStudioStore'
import {
  OSM_LAYER_OPTIONS,
  QUICK_LOCATION_PRESETS,
  SCALE_PRESET_LABELS,
  TILE_SOURCE_CATEGORY_LABELS,
  WIZARD_SCALE_BOXES,
  bboxAroundCenter,
  computeBboxDimensionsKm,
  getGisLabel,
  type BaseTileSource,
  type BboxRect,
  type ExtractMapPayload,
  type GeoCoord,
  type GeoJsonFeatureCollection,
  type MapScalePreset,
  type QuickLocationPreset,
  type TerrainMap,
  type WizardScaleBoxPreset,
} from '../types/gis'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [open: boolean]
  created: [terrainMap: TerrainMap]
}>()

const { locale } = useI18n()
const store = useMapStudioStore()

type WizardStep = 1 | 2 | 3

const step = ref<WizardStep>(1)
const wizardBasemapCode = ref<string>('carto-dark-gray')
const activeScalePresetId = ref<string>('tactical-8')
const drawBoxMode = ref<boolean>(false)

// Default BBox: Yavoriv 8x8 km
const bbox = ref<BboxRect>(bboxAroundCenter(23.515, 50.008, 8))
const mapName = ref<string>('')
const mapDescription = ref<string>('')
const selectedBasemapCodes = ref<string[]>([])
const cacheBasemapTiles = ref<boolean>(true)
const fetchDem = ref<boolean>(true)
const targetGridSize = ref<number>(128)
const fetchOsm = ref<boolean>(true)
const selectedOsmLayers = ref<string[]>(['buildings', 'roads', 'bridges', 'forests', 'water', 'borders'])

const submitting = ref<boolean>(false)
const submitError = ref<string | null>(null)
const activeExtraction = ref<TerrainMap | null>(null)

const mapContainerRef = ref<HTMLDivElement | null>(null)

// Imperative MapLibre handles (never stored in Vue reactivity)
let map: MapLibreMap | null = null
let resizeObserver: ResizeObserver | null = null
let isDraggingBox = false
let dragStartCoord: GeoCoord | null = null
let autoCloseTimer: number | null = null

const rasterOptions = computed<BaseTileSource[]>(() => store.rasterSources)

const bboxDims = computed(() => computeBboxDimensionsKm(bbox.value))

const bboxAreaKm2 = computed<number>(() => bboxDims.value.widthKm * bboxDims.value.heightKm)

const bboxValid = computed<boolean>(
  () =>
    bbox.value.maxLon > bbox.value.minLon + 0.001 &&
    bbox.value.maxLat > bbox.value.minLat + 0.001 &&
    bboxDims.value.widthKm <= 250 &&
    bboxDims.value.heightKm <= 250,
)

const inferredScalePreset = computed<MapScalePreset>(() => {
  const maxDim = Math.max(bboxDims.value.widthKm, bboxDims.value.heightKm)
  if (maxDim <= 4.5) return 'MICRO_TACTICAL'
  if (maxDim <= 35) return 'TACTICAL'
  return 'OPERATIONAL'
})

const estimatedDemResM = computed<number>(() => {
  const maxM = Math.max(bboxDims.value.widthKm, bboxDims.value.heightKm) * 1000
  return Math.max(1, Math.round(maxM / Math.max(16, targetGridSize.value)))
})

const canLaunchExtraction = computed<boolean>(
  () => mapName.value.trim().length > 0 && bboxValid.value && !submitting.value,
)

function buildBboxGeoJson(rect: BboxRect): GeoJsonFeatureCollection {
  const ring: number[][] = [
    [rect.minLon, rect.minLat],
    [rect.maxLon, rect.minLat],
    [rect.maxLon, rect.maxLat],
    [rect.minLon, rect.maxLat],
    [rect.minLon, rect.minLat],
  ]
  const centerLon = (rect.minLon + rect.maxLon) / 2
  const centerLat = (rect.minLat + rect.maxLat) / 2
  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: { role: 'bbox' },
        geometry: {
          type: 'Polygon',
          coordinates: [ring],
        },
      },
      {
        type: 'Feature',
        properties: { role: 'center' },
        geometry: {
          type: 'Point',
          coordinates: [centerLon, centerLat],
        },
      },
    ],
  }
}

function updateBboxLayer(): void {
  if (!map) return
  const src = map.getSource('wizard-bbox')
  if (src && src.type === 'geojson') {
    ;(src as GeoJSONSource).setData(buildBboxGeoJson(bbox.value))
  }
}

function swapWizardBasemap(code: string): void {
  if (!map || !map.isStyleLoaded()) return
  const meta = rasterOptions.value.find((s) => s.code === code)
  const tileUrl = buildTileProxyUrl(code)

  if (map.getLayer('wizard-basemap-layer')) {
    map.removeLayer('wizard-basemap-layer')
  }
  if (map.getSource('wizard-basemap')) {
    map.removeSource('wizard-basemap')
  }
  map.addSource('wizard-basemap', {
    type: 'raster',
    tiles: [tileUrl],
    tileSize: 256,
    minzoom: meta?.minZoom ?? 0,
    maxzoom: meta?.maxZoom ?? 19,
    attribution: meta?.attribution ?? '',
  })
  const beforeId = map.getLayer('wizard-bbox-fill') ? 'wizard-bbox-fill' : undefined
  map.addLayer(
    {
      id: 'wizard-basemap-layer',
      type: 'raster',
      source: 'wizard-basemap',
    },
    beforeId,
  )
}

function fitMapToBbox(duration = 350): void {
  if (!map) return
  const b = bbox.value
  const minLon = Math.min(b.minLon, b.maxLon - 0.001)
  const maxLon = Math.max(b.maxLon, b.minLon + 0.001)
  const minLat = Math.min(b.minLat, b.maxLat - 0.001)
  const maxLat = Math.max(b.maxLat, b.minLat + 0.001)
  map.fitBounds(
    [
      [minLon, minLat],
      [maxLon, maxLat],
    ],
    { padding: 64, duration, maxZoom: 15 },
  )
}

function destroyMap(): void {
  isDraggingBox = false
  dragStartCoord = null
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }
  if (map) {
    map.remove()
    map = null
  }
}

function initWizardMap(): void {
  const host = mapContainerRef.value
  if (!host) return
  destroyMap()

  const code = wizardBasemapCode.value || store.basemapCode || 'carto-dark-gray'
  const meta = rasterOptions.value.find((s) => s.code === code)
  const centerLon = (bbox.value.minLon + bbox.value.maxLon) / 2
  const centerLat = (bbox.value.minLat + bbox.value.maxLat) / 2

  const initialStyle: StyleSpecification = {
    version: 8,
    sources: {
      'wizard-basemap': {
        type: 'raster',
        tiles: [buildTileProxyUrl(code)],
        tileSize: 256,
        minzoom: meta?.minZoom ?? 0,
        maxzoom: meta?.maxZoom ?? 19,
        attribution: meta?.attribution ?? '',
      },
      'wizard-bbox': {
        type: 'geojson',
        data: buildBboxGeoJson(bbox.value),
      },
    },
    layers: [
      {
        id: 'wizard-basemap-layer',
        type: 'raster',
        source: 'wizard-basemap',
      },
      {
        id: 'wizard-bbox-fill',
        type: 'fill',
        source: 'wizard-bbox',
        filter: ['==', ['get', 'role'], 'bbox'],
        paint: {
          'fill-color': '#6384a8',
          'fill-opacity': 0.18,
        },
      },
      {
        id: 'wizard-bbox-line',
        type: 'line',
        source: 'wizard-bbox',
        filter: ['==', ['get', 'role'], 'bbox'],
        paint: {
          'line-color': '#93b2d4',
          'line-width': 2,
        },
      },
      {
        id: 'wizard-bbox-center',
        type: 'circle',
        source: 'wizard-bbox',
        filter: ['==', ['get', 'role'], 'center'],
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
    style: initialStyle,
    center: [centerLon, centerLat],
    zoom: 11,
    attributionControl: { compact: true },
    transformRequest: createMapLibreTransformRequest(),
  })

  map.addControl(new NavigationControl({ showCompass: false }), 'top-right')
  map.addControl(new ScaleControl({ maxWidth: 110, unit: 'metric' }), 'bottom-left')

  map.on('load', () => {
    fitMapToBbox(0)
    syncDragMode()
  })

  // Click to recenter BBox (when not drawing rectangle)
  map.on('click', (e: MapMouseEvent) => {
    if (drawBoxMode.value || e.originalEvent.shiftKey) return
    const currentDims = computeBboxDimensionsKm(bbox.value)
    const sizeKm = Math.max(0.5, (currentDims.widthKm + currentDims.heightKm) / 2)
    bbox.value = bboxAroundCenter(e.lngLat.lng, e.lngLat.lat, sizeKm)
    updateBboxLayer()
  })

  // Draw custom BBox via drawBoxMode or Shift+Drag
  map.on('mousedown', (e: MapMouseEvent) => {
    if (!drawBoxMode.value && !e.originalEvent.shiftKey) return
    e.preventDefault()
    isDraggingBox = true
    dragStartCoord = { lon: e.lngLat.lng, lat: e.lngLat.lat }
    map?.dragPan.disable()
  })

  map.on('mousemove', (e: MapMouseEvent) => {
    if (!isDraggingBox || !dragStartCoord) return
    const a = dragStartCoord
    const b = e.lngLat
    bbox.value = {
      minLon: Number(Math.min(a.lon, b.lng).toFixed(6)),
      maxLon: Number(Math.max(a.lon, b.lng).toFixed(6)),
      minLat: Number(Math.min(a.lat, b.lat).toFixed(6)),
      maxLat: Number(Math.max(a.lat, b.lat).toFixed(6)),
    }
    updateBboxLayer()
  })

  map.on('mouseup', () => {
    if (!isDraggingBox) return
    isDraggingBox = false
    dragStartCoord = null
    activeScalePresetId.value = ''
    if (!drawBoxMode.value) {
      map?.dragPan.enable()
    }
  })

  resizeObserver = new ResizeObserver(() => {
    map?.resize()
  })
  resizeObserver.observe(host)
}

function syncDragMode(): void {
  if (!map) return
  if (drawBoxMode.value) {
    map.dragPan.disable()
    map.getCanvas().style.cursor = 'crosshair'
  } else {
    map.dragPan.enable()
    map.getCanvas().style.cursor = ''
  }
}

function jumpToPreset(preset: QuickLocationPreset): void {
  const activePreset = WIZARD_SCALE_BOXES.find((p) => p.id === activeScalePresetId.value)
  const sizeKm = activePreset?.sizeKm ?? Math.max(2, bboxDims.value.widthKm)
  bbox.value = bboxAroundCenter(preset.lon, preset.lat, sizeKm)
  if (!mapName.value.trim()) {
    const label = locale.value === 'uk' ? preset.labelUk : preset.labelEn
    mapName.value =
      locale.value === 'uk'
        ? `Район ${label} (${Math.round(sizeKm)}×${Math.round(sizeKm)} км)`
        : `${label} Sector (${Math.round(sizeKm)}×${Math.round(sizeKm)} km)`
  }
  updateBboxLayer()
  fitMapToBbox(400)
}

function applyScalePreset(preset: WizardScaleBoxPreset): void {
  activeScalePresetId.value = preset.id
  targetGridSize.value = preset.defaultGridSize
  const centerLon = (bbox.value.minLon + bbox.value.maxLon) / 2
  const centerLat = (bbox.value.minLat + bbox.value.maxLat) / 2
  bbox.value = bboxAroundCenter(centerLon, centerLat, preset.sizeKm)
  if (/\(\d+×\d+\s*(км|km)\)$/.test(mapName.value.trim())) {
    const unit = locale.value === 'uk' ? 'км' : 'km'
    mapName.value = mapName.value
      .trim()
      .replace(/\(\d+×\d+\s*(км|km)\)$/, `(${Math.round(preset.sizeKm)}×${Math.round(preset.sizeKm)} ${unit})`)
  }
  updateBboxLayer()
  fitMapToBbox(350)
}

function toggleBasemapCode(code: string): void {
  if (selectedBasemapCodes.value.includes(code)) {
    selectedBasemapCodes.value = selectedBasemapCodes.value.filter((c) => c !== code)
  } else {
    selectedBasemapCodes.value = [...selectedBasemapCodes.value, code]
  }
}

function toggleOsmLayer(code: string): void {
  if (selectedOsmLayers.value.includes(code)) {
    selectedOsmLayers.value = selectedOsmLayers.value.filter((c) => c !== code)
  } else {
    selectedOsmLayers.value = [...selectedOsmLayers.value, code]
  }
}

function goToStep2(): void {
  if (!bboxValid.value) return
  if (!mapName.value.trim()) {
    const cLat = ((bbox.value.minLat + bbox.value.maxLat) / 2).toFixed(3)
    const cLon = ((bbox.value.minLon + bbox.value.maxLon) / 2).toFixed(3)
    mapName.value =
      locale.value === 'uk'
        ? `Карта ${cLat}N ${cLon}E (${bboxDims.value.widthKm.toFixed(1)}×${bboxDims.value.heightKm.toFixed(1)} км)`
        : `Map ${cLat}N ${cLon}E (${bboxDims.value.widthKm.toFixed(1)}×${bboxDims.value.heightKm.toFixed(1)} km)`
  }
  destroyMap()
  step.value = 2
}

async function goBackToStep1(): Promise<void> {
  step.value = 1
  await nextTick()
  initWizardMap()
}

async function launchExtraction(): Promise<void> {
  if (!canLaunchExtraction.value) return
  submitting.value = true
  submitError.value = null
  activeExtraction.value = null
  step.value = 3

  const payload: ExtractMapPayload = {
    name: mapName.value.trim(),
    description: mapDescription.value.trim() || null,
    minLon: bbox.value.minLon,
    minLat: bbox.value.minLat,
    maxLon: bbox.value.maxLon,
    maxLat: bbox.value.maxLat,
    scalePreset: inferredScalePreset.value,
    basemapSourceCodes: cacheBasemapTiles.value ? selectedBasemapCodes.value : [],
    fetchDem: fetchDem.value,
    fetchOsm: fetchOsm.value,
    osmLayers: fetchOsm.value ? selectedOsmLayers.value : [],
    cacheBasemapTiles: cacheBasemapTiles.value,
    targetGridSize: targetGridSize.value,
  }

  try {
    const created = await store.extractMap(payload, (readyMap) => {
      activeExtraction.value = readyMap
      emit('created', readyMap)
      clearAutoCloseTimer()
      autoCloseTimer = window.setTimeout(() => {
        if (props.modelValue && step.value === 3 && activeExtraction.value?.status === 'READY') {
          closeModal()
        }
      }, 1100)
    })
    activeExtraction.value = created
  } catch (err) {
    submitError.value =
      err instanceof ApiClientError
        ? err.message
        : err instanceof Error
          ? err.message
          : locale.value === 'uk'
            ? 'Помилка запуску витягування карти'
            : 'Failed to start map extraction'
  } finally {
    submitting.value = false
  }
}

const liveExtractionMap = computed<TerrainMap | null>(() => {
  if (!activeExtraction.value) return null
  return (
    store.maps.find((m) => m.id === activeExtraction.value?.id) ??
    store.extractingMap ??
    activeExtraction.value
  )
})

function clearAutoCloseTimer(): void {
  if (autoCloseTimer !== null) {
    window.clearTimeout(autoCloseTimer)
    autoCloseTimer = null
  }
}

function closeModal(): void {
  clearAutoCloseTimer()
  destroyMap()
  emit('update:modelValue', false)
}

function openExtractedNow(): void {
  const ready = liveExtractionMap.value
  if (ready && ready.status === 'READY') {
    void store.selectMap(ready.id)
    emit('created', ready)
  }
  closeModal()
}

function resetWizardState(): void {
  step.value = 1
  drawBoxMode.value = false
  submitError.value = null
  activeExtraction.value = null
  submitting.value = false
  mapName.value = ''
  mapDescription.value = ''
  activeScalePresetId.value = 'tactical-8'
  bbox.value = bboxAroundCenter(23.515, 50.008, 8)
  wizardBasemapCode.value = store.basemapCode || rasterOptions.value[0]?.code || 'carto-dark-gray'
  const defaultCodes = rasterOptions.value.map((s) => s.code)
  selectedBasemapCodes.value =
    defaultCodes.length > 0
      ? defaultCodes.slice(0, 4)
      : ['esri-satellite', 'opentopomap', 'osm-standard', 'carto-dark-gray']
  cacheBasemapTiles.value = true
  fetchDem.value = true
  targetGridSize.value = 128
  fetchOsm.value = true
  selectedOsmLayers.value = ['buildings', 'roads', 'bridges', 'forests', 'water', 'borders']
}

watch(
  () => props.modelValue,
  async (open) => {
    if (open) {
      resetWizardState()
      await nextTick()
      initWizardMap()
    } else {
      clearAutoCloseTimer()
      destroyMap()
    }
  },
)

watch(wizardBasemapCode, (code) => {
  if (step.value === 1 && code) {
    swapWizardBasemap(code)
  }
})

watch(drawBoxMode, () => {
  syncDragMode()
})

watch(
  bbox,
  () => {
    updateBboxLayer()
  },
  { deep: true },
)

function handleKeydown(ev: KeyboardEvent): void {
  if (props.modelValue && ev.key === 'Escape' && !submitting.value) {
    closeModal()
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeydown)
  clearAutoCloseTimer()
  destroyMap()
})
</script>

<template>
  <Teleport to="body">
    <div
      v-if="modelValue"
      class="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4"
      @click.self="closeModal()"
    >
      <div
        class="flex h-[88vh] w-full max-w-6xl flex-col overflow-hidden rounded border border-[#414650] bg-[#1b1c1f] text-[#e2e5ea] shadow-2xl"
      >
        <!-- Header + Stepper -->
        <div
          class="flex h-11 shrink-0 items-center justify-between border-b border-[#32363d] bg-[#212327] px-3.5"
        >
          <div class="flex items-center gap-4">
            <div class="flex items-center gap-2">
              <Globe :size="14" class="text-[#8fb0d4]" />
              <h3 class="text-xs font-semibold text-[#e2e5ea]">
                {{
                  locale === 'uk'
                    ? 'Майстер створення реальної карти'
                    : 'Real-World Map Extraction Wizard'
                }}
              </h3>
            </div>

            <!-- 3-Step Indicator -->
            <div class="hidden items-center gap-1.5 text-[11px] sm:flex">
              <span
                class="rounded px-2 py-0.5 font-medium"
                :class="
                  step === 1
                    ? 'bg-[#2e3238] text-[#e2e5ea]'
                    : step > 1
                      ? 'text-[#7db392]'
                      : 'text-[#707784]'
                "
              >
                1. {{ locale === 'uk' ? 'Область (BBox)' : 'Select Area' }}
              </span>
              <span class="text-[#4a505c]">→</span>
              <span
                class="rounded px-2 py-0.5 font-medium"
                :class="
                  step === 2
                    ? 'bg-[#2e3238] text-[#e2e5ea]'
                    : step > 2
                      ? 'text-[#7db392]'
                      : 'text-[#707784]'
                "
              >
                2. {{ locale === 'uk' ? 'Шари та кеш' : 'Layers & Cache' }}
              </span>
              <span class="text-[#4a505c]">→</span>
              <span
                class="rounded px-2 py-0.5 font-medium"
                :class="step === 3 ? 'bg-[#2e3238] text-[#e2e5ea]' : 'text-[#707784]'"
              >
                3. {{ locale === 'uk' ? 'Витягування' : 'Extraction' }}
              </span>
            </div>
          </div>

          <button
            type="button"
            class="flex h-6 w-6 items-center justify-center rounded text-[#8c93a0] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            @click="closeModal()"
          >
            <X :size="14" />
          </button>
        </div>

        <!-- STEP 1: World Map + BBox Selector -->
        <div v-if="step === 1" class="flex min-h-0 flex-1 flex-col lg:flex-row">
          <!-- Left: Interactive World Map -->
          <div class="relative flex min-h-[320px] flex-1 flex-col bg-[#16181c]">
            <!-- Top Overlay Toolbar -->
            <div
              class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#1e2024] px-2.5 py-1.5"
            >
              <!-- Basemap switcher -->
              <div class="flex flex-wrap items-center gap-1">
                <button
                  v-for="src in rasterOptions"
                  :key="src.code"
                  type="button"
                  class="rounded border px-2 py-0.5 text-[11px] transition-colors"
                  :class="
                    wizardBasemapCode === src.code
                      ? 'border-[#546072] bg-[#2e3238] text-[#e2e5ea]'
                      : 'border-[#32363d] bg-[#1b1c1f] text-[#8c93a0] hover:text-[#d5d9e0]'
                  "
                  @click="wizardBasemapCode = src.code"
                >
                  {{ getGisLabel(TILE_SOURCE_CATEGORY_LABELS, src.category, locale) }}
                </button>
              </div>

              <!-- Quick location jump presets -->
              <div class="flex flex-wrap items-center gap-1">
                <button
                  v-for="loc in QUICK_LOCATION_PRESETS"
                  :key="loc.id"
                  type="button"
                  class="rounded border border-[#32363d] bg-[#212327] px-2 py-0.5 text-[11px] text-[#a1a7b3] hover:bg-[#2c3037] hover:text-[#e2e5ea]"
                  @click="jumpToPreset(loc)"
                >
                  {{ locale === 'uk' ? loc.labelUk : loc.labelEn }}
                </button>
              </div>
            </div>

            <!-- MapLibre Container -->
            <div ref="mapContainerRef" class="relative min-h-0 flex-1 w-full" />

            <!-- Mode Toggle Overlay -->
            <div
              class="pointer-events-auto absolute bottom-9 right-3 z-10 flex items-center gap-1.5 rounded border border-[#363b43] bg-[#212327]/95 p-1 shadow"
            >
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2 py-1 text-[11px]"
                :class="
                  !drawBoxMode
                    ? 'bg-[#32363d] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#e2e5ea]'
                "
                @click="drawBoxMode = false"
              >
                <Crosshair :size="11" />
                <span>{{ locale === 'uk' ? 'Клік — центр' : 'Click Center' }}</span>
              </button>
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2 py-1 text-[11px]"
                :class="
                  drawBoxMode
                    ? 'bg-[#32363d] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#e2e5ea]'
                "
                @click="drawBoxMode = true"
              >
                <Square :size="11" />
                <span>{{ locale === 'uk' ? 'Малювати BBox' : 'Draw BBox' }}</span>
              </button>
            </div>
          </div>

          <!-- Right: Scale Presets & Exact BBox Inspector -->
          <aside
            class="flex w-full shrink-0 flex-col justify-between border-t border-[#32363d] bg-[#212327] p-3.5 lg:w-72 lg:border-l lg:border-t-0"
          >
            <div class="space-y-4 overflow-y-auto">
              <div>
                <div class="mb-2 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
                  {{ locale === 'uk' ? 'Масштаб району' : 'Sector Scale Preset' }}
                </div>
                <div class="grid grid-cols-2 gap-1.5 lg:grid-cols-1">
                  <button
                    v-for="sp in WIZARD_SCALE_BOXES"
                    :key="sp.id"
                    type="button"
                    class="flex items-center justify-between rounded border px-2.5 py-2 text-left text-xs transition-colors"
                    :class="
                      activeScalePresetId === sp.id
                        ? 'border-[#546072] bg-[#2e3238] text-[#e2e5ea]'
                        : 'border-[#32363d] bg-[#1b1c1f] text-[#a1a7b3] hover:bg-[#272a2f]'
                    "
                    @click="applyScalePreset(sp)"
                  >
                    <span>{{ locale === 'uk' ? sp.labelUk : sp.labelEn }}</span>
                    <span class="font-mono text-[10px] text-[#7c8492]">{{ sp.sizeKm }}km</span>
                  </button>
                </div>
              </div>

              <!-- Live Dimensions -->
              <div class="rounded border border-[#32363d] bg-[#1b1c1f] p-2.5">
                <div class="text-[10px] uppercase tracking-wide text-[#7c8492]">
                  {{ locale === 'uk' ? 'Реальний розмір ділянки' : 'Real Sector Dimensions' }}
                </div>
                <div class="mt-1 font-mono text-sm font-semibold text-[#e2e5ea]">
                  {{ bboxDims.widthKm.toFixed(2) }} × {{ bboxDims.heightKm.toFixed(2) }}
                  {{ locale === 'uk' ? 'км' : 'km' }}
                </div>
                <div class="mt-0.5 flex items-center justify-between text-[11px] text-[#8c93a0]">
                  <span>{{ bboxAreaKm2.toFixed(1) }} km²</span>
                  <span class="rounded bg-[#272a2f] px-1.5 py-0.5 text-[10px] text-[#a1a7b3]">
                    {{ getGisLabel(SCALE_PRESET_LABELS, inferredScalePreset, locale) }}
                  </span>
                </div>
              </div>

              <!-- Numeric BBox Bounds -->
              <div class="space-y-2">
                <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
                  {{ locale === 'uk' ? 'Координати WGS84 (BBox)' : 'WGS84 Bounds (BBox)' }}
                </div>
                <div class="grid grid-cols-2 gap-2">
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">Min Lon (W)</label>
                    <input
                      v-model.number="bbox.minLon"
                      type="number"
                      step="0.001"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-[11px] text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">Max Lon (E)</label>
                    <input
                      v-model.number="bbox.maxLon"
                      type="number"
                      step="0.001"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-[11px] text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">Min Lat (S)</label>
                    <input
                      v-model.number="bbox.minLat"
                      type="number"
                      step="0.001"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-[11px] text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                  <div>
                    <label class="mb-0.5 block text-[10px] text-[#8c93a0]">Max Lat (N)</label>
                    <input
                      v-model.number="bbox.maxLat"
                      type="number"
                      step="0.001"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-[11px] text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                </div>
                <p class="text-[10px] leading-relaxed text-[#7c8492]">
                  {{
                    locale === 'uk'
                      ? 'Підказка: клікніть по карті щоб перемістити центр, або утримуйте Shift і тягніть для довільної рамки.'
                      : 'Tip: Click map to recenter the box, or Shift+Drag (or Draw BBox) to draw a custom sector.'
                  }}
                </p>
                <div
                  v-if="!bboxValid"
                  class="rounded border border-[#5a3b3b] bg-[#2e2020] px-2 py-1 text-[11px] text-[#d18a8a]"
                >
                  {{
                    locale === 'uk'
                      ? 'Оберіть коректну область (до 250×250 км).'
                      : 'Please choose a valid sector (up to 250×250 km).'
                  }}
                </div>
              </div>
            </div>
          </aside>
        </div>

        <!-- STEP 2: Extraction Settings (Name, Basemaps, DEM, OSM) -->
        <div v-else-if="step === 2" class="min-h-0 flex-1 overflow-y-auto p-5">
          <div class="mx-auto max-w-3xl space-y-4">
            <!-- Name & Description -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-4">
              <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
                {{ locale === 'uk' ? 'Паспорт карти' : 'Map Identity' }}
              </div>
              <div class="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div class="sm:col-span-2">
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Назва карти *' : 'Map Name *' }}
                  </label>
                  <input
                    v-model="mapName"
                    type="text"
                    required
                    class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
                    :placeholder="
                      locale === 'uk' ? 'Напр. Яворів — Північний рубіж' : 'e.g. Yavoriv North Sector'
                    "
                  />
                </div>
                <div class="sm:col-span-2">
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Опис (необовʼязково)' : 'Description (optional)' }}
                  </label>
                  <input
                    v-model="mapDescription"
                    type="text"
                    class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
              </div>
              <div
                class="mt-3 flex flex-wrap items-center gap-3 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-1.5 font-mono text-[11px] text-[#a1a7b3]"
              >
                <span>
                  {{ bboxDims.widthKm.toFixed(2) }} × {{ bboxDims.heightKm.toFixed(2) }} km
                </span>
                <span>·</span>
                <span>
                  [{{ bbox.minLat.toFixed(4) }}, {{ bbox.minLon.toFixed(4) }}] → [{{
                    bbox.maxLat.toFixed(4)
                  }}, {{ bbox.maxLon.toFixed(4) }}]
                </span>
              </div>
            </section>

            <!-- DEM Extraction -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-4">
              <div class="flex items-center justify-between">
                <div>
                  <div class="text-xs font-semibold text-[#e2e5ea]">
                    {{
                      locale === 'uk'
                        ? 'Цифрова модель рельєфу (AWS Terrarium RGB-DEM)'
                        : 'Digital Elevation Model (AWS Terrarium RGB-DEM)'
                    }}
                  </div>
                  <p class="mt-0.5 text-[11px] text-[#8c93a0]">
                    {{
                      locale === 'uk'
                        ? 'Витягує реальні висоти місцевості для 3D-рельєфу, 3D LOS, Viewshed та маршрутизації A*.'
                        : 'Extracts real terrain elevations for 3D relief, 3D LOS, Viewshed, and A* routing.'
                    }}
                  </p>
                </div>
                <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#e2e5ea]">
                  <input
                    v-model="fetchDem"
                    type="checkbox"
                    class="h-4 w-4 accent-[#6384a8]"
                  />
                  <span>{{ locale === 'uk' ? 'Витягувати DEM' : 'Extract DEM' }}</span>
                </label>
              </div>

              <div v-if="fetchDem" class="mt-3 flex flex-wrap items-center gap-2 border-t border-[#2c3037] pt-3">
                <span class="text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Щільність сітки висот:' : 'DEM Grid Density:' }}
                </span>
                <button
                  v-for="sz in [96, 128, 192]"
                  :key="sz"
                  type="button"
                  class="rounded border px-2.5 py-1 font-mono text-xs transition-colors"
                  :class="
                    targetGridSize === sz
                      ? 'border-[#546072] bg-[#2e3238] text-[#e2e5ea]'
                      : 'border-[#32363d] bg-[#1b1c1f] text-[#8c93a0] hover:text-[#e2e5ea]'
                  "
                  @click="targetGridSize = sz"
                >
                  {{ sz }}×{{ sz }}
                </button>
                <span class="ml-auto font-mono text-[11px] text-[#8c93a0]">
                  ~{{ estimatedDemResM }} m / cell
                </span>
              </div>
            </section>

            <!-- OSM Vector Layers -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-4">
              <div class="flex items-center justify-between">
                <div>
                  <div class="text-xs font-semibold text-[#e2e5ea]">
                    {{
                      locale === 'uk'
                        ? 'Векторні шари місцевості (OSM Overpass → PostGIS)'
                        : 'Vector Terrain Layers (OSM Overpass → PostGIS)'
                    }}
                  </div>
                  <p class="mt-0.5 text-[11px] text-[#8c93a0]">
                    {{
                      locale === 'uk'
                        ? 'Автоматично зіставляє будівлі, мости, дороги, ліси та водойми з шаблонами Каталогу.'
                        : 'Auto-maps buildings, bridges, roads, forests, and water to Catalog map object templates.'
                    }}
                  </p>
                </div>
                <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#e2e5ea]">
                  <input
                    v-model="fetchOsm"
                    type="checkbox"
                    class="h-4 w-4 accent-[#6384a8]"
                  />
                  <span>{{ locale === 'uk' ? 'Витягувати OSM' : 'Extract OSM' }}</span>
                </label>
              </div>

              <div
                v-if="fetchOsm"
                class="mt-3 grid grid-cols-2 gap-2 border-t border-[#2c3037] pt-3 sm:grid-cols-3"
              >
                <label
                  v-for="layer in OSM_LAYER_OPTIONS"
                  :key="layer.code"
                  class="flex cursor-pointer items-center gap-2 rounded border border-[#32363d] bg-[#1b1c1f] px-2.5 py-1.5 text-xs text-[#d5d9e0] hover:bg-[#272a2f]"
                >
                  <input
                    type="checkbox"
                    :checked="selectedOsmLayers.includes(layer.code)"
                    class="h-3.5 w-3.5 accent-[#6384a8]"
                    @change="toggleOsmLayer(layer.code)"
                  />
                  <span>{{ locale === 'uk' ? layer.labelUk : layer.labelEn }}</span>
                </label>
              </div>
            </section>

            <!-- Local Basemap Caching -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-4">
              <div class="flex items-center justify-between">
                <div>
                  <div class="text-xs font-semibold text-[#e2e5ea]">
                    {{
                      locale === 'uk'
                        ? 'Локальне кешування підкладок (для автономної роботи LAN)'
                        : 'Local Basemap Tile Caching (for Offline LAN Execution)'
                    }}
                  </div>
                  <p class="mt-0.5 text-[11px] text-[#8c93a0]">
                    {{
                      locale === 'uk'
                        ? 'Попередньо кешує тайли вибраних підкладок на локальний сервер TALOS.'
                        : 'Pre-caches selected raster tiles to the local TALOS server storage.'
                    }}
                  </p>
                </div>
                <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#e2e5ea]">
                  <input
                    v-model="cacheBasemapTiles"
                    type="checkbox"
                    class="h-4 w-4 accent-[#6384a8]"
                  />
                  <span>{{ locale === 'uk' ? 'Кешувати тайли' : 'Cache Tiles' }}</span>
                </label>
              </div>

              <div
                v-if="cacheBasemapTiles"
                class="mt-3 grid grid-cols-1 gap-2 border-t border-[#2c3037] pt-3 sm:grid-cols-2"
              >
                <label
                  v-for="src in rasterOptions"
                  :key="src.code"
                  class="flex cursor-pointer items-center justify-between gap-2 rounded border border-[#32363d] bg-[#1b1c1f] px-2.5 py-1.5 text-xs text-[#d5d9e0] hover:bg-[#272a2f]"
                >
                  <span class="inline-flex items-center gap-2">
                    <input
                      type="checkbox"
                      :checked="selectedBasemapCodes.includes(src.code)"
                      class="h-3.5 w-3.5 accent-[#6384a8]"
                      @change="toggleBasemapCode(src.code)"
                    />
                    <span>{{ src.name }}</span>
                  </span>
                  <span class="font-mono text-[10px] text-[#7c8492]">{{ src.code }}</span>
                </label>
              </div>
            </section>
          </div>
        </div>

        <!-- STEP 3: Live Extraction Progress -->
        <div v-else class="flex min-h-0 flex-1 items-center justify-center p-6">
          <div class="w-full max-w-lg rounded border border-[#32363d] bg-[#212327] p-5">
            <div class="flex items-center gap-2.5">
              <Loader2
                v-if="submitting || liveExtractionMap?.status === 'EXTRACTING'"
                :size="18"
                class="animate-spin text-[#8fb0d4]"
              />
              <Check
                v-else-if="liveExtractionMap?.status === 'READY'"
                :size="18"
                class="text-[#7db392]"
              />
              <AlertTriangle v-else :size="18" class="text-[#d18a8a]" />
              <div>
                <div class="text-sm font-semibold text-[#e2e5ea]">
                  {{ liveExtractionMap?.name ?? mapName }}
                </div>
                <div class="text-[11px] text-[#8c93a0]">
                  {{
                    liveExtractionMap?.status === 'READY'
                      ? locale === 'uk'
                        ? 'Карту успішно збережено локально в PostGIS'
                        : 'Map successfully extracted and saved to local PostGIS'
                      : liveExtractionMap?.status === 'FAILED' || submitError
                        ? locale === 'uk'
                          ? 'Помилка під час витягування'
                          : 'Extraction failed'
                        : locale === 'uk'
                          ? 'Виконується витягування DEM, OSM та кешування тайлів...'
                          : 'Extracting DEM relief, OSM vectors, and caching basemap tiles...'
                  }}
                </div>
              </div>
            </div>

            <!-- Progress Bar -->
            <div class="mt-4">
              <div class="mb-1 flex items-center justify-between text-[11px]">
                <span class="truncate text-[#a1a7b3]">
                  {{
                    submitError ??
                    liveExtractionMap?.statusMessage ??
                    (locale === 'uk' ? 'Підготовка...' : 'Initializing...')
                  }}
                </span>
                <span class="font-mono text-[#e2e5ea]">
                  {{ liveExtractionMap?.progressPct ?? 0 }}%
                </span>
              </div>
              <div class="h-2 w-full overflow-hidden rounded bg-[#1b1c1f]">
                <div
                  class="h-full transition-all duration-300"
                  :class="
                    liveExtractionMap?.status === 'FAILED' || submitError
                      ? 'bg-[#a86565]'
                      : liveExtractionMap?.status === 'READY'
                        ? 'bg-[#68987b]'
                        : 'bg-[#6384a8]'
                  "
                  :style="{ width: `${Math.max(4, liveExtractionMap?.progressPct ?? 0)}%` }"
                />
              </div>
            </div>

            <!-- Summary once ready -->
            <div
              v-if="liveExtractionMap?.status === 'READY'"
              class="mt-4 grid grid-cols-2 gap-2 rounded border border-[#32363d] bg-[#1b1c1f] p-3 text-xs"
            >
              <div>
                <div class="text-[10px] text-[#7c8492]">DEM Grid</div>
                <div class="font-mono text-[#e2e5ea]">
                  {{ liveExtractionMap.demGridCols }}×{{ liveExtractionMap.demGridRows }} (~{{
                    Math.round(liveExtractionMap.demResolutionM)
                  }}m)
                </div>
              </div>
              <div>
                <div class="text-[10px] text-[#7c8492]">
                  {{ locale === 'uk' ? 'Висоти' : 'Elevation' }}
                </div>
                <div class="font-mono text-[#e2e5ea]">
                  {{ Math.round(liveExtractionMap.minElevationM) }}..{{
                    Math.round(liveExtractionMap.maxElevationM)
                  }}
                  m
                </div>
              </div>
              <div>
                <div class="text-[10px] text-[#7c8492]">
                  {{ locale === 'uk' ? 'Обʼєкти карти' : 'Map Objects' }}
                </div>
                <div class="font-mono text-[#e2e5ea]">{{ liveExtractionMap.objectCount }}</div>
              </div>
              <div>
                <div class="text-[10px] text-[#7c8492]">
                  {{ locale === 'uk' ? 'Покриття поверхні' : 'Surface Patches' }}
                </div>
                <div class="font-mono text-[#e2e5ea]">{{ liveExtractionMap.patchCount }}</div>
              </div>
            </div>

            <div
              v-if="submitError"
              class="mt-3 rounded border border-[#5a3b3b] bg-[#2e2020] px-3 py-2 text-xs text-[#d18a8a]"
            >
              {{ submitError }}
            </div>
          </div>
        </div>

        <!-- Footer Navigation -->
        <div
          class="flex shrink-0 items-center justify-between border-t border-[#32363d] bg-[#212327] px-3.5 py-2"
        >
          <div class="text-[11px] text-[#7c8492]">
            <template v-if="step === 1">
              {{
                locale === 'uk'
                  ? 'Тайли проксуються та кешуються через локальний сервер TALOS'
                  : 'Tiles are proxied and cached locally by the TALOS LAN server'
              }}
            </template>
            <template v-else-if="step === 2">
              {{
                locale === 'uk'
                  ? 'Усі витягнуті дані зберігаються локально для офлайн-роботи класу'
                  : 'All extracted data is stored locally for offline classroom execution'
              }}
            </template>
          </div>

          <div class="flex items-center gap-2">
            <button
              v-if="step === 2"
              type="button"
              class="inline-flex h-8 items-center gap-1.5 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#c4c9d1] hover:bg-[#32363d]"
              @click="goBackToStep1()"
            >
              <ArrowLeft :size="12" />
              <span>{{ locale === 'uk' ? 'Назад' : 'Back' }}</span>
            </button>

            <button
              v-if="step < 3"
              type="button"
              class="h-8 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#a1a7b3] hover:bg-[#32363d]"
              @click="closeModal()"
            >
              {{ locale === 'uk' ? 'Скасувати' : 'Cancel' }}
            </button>

            <button
              v-if="step === 1"
              type="button"
              :disabled="!bboxValid"
              class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3.5 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
              @click="goToStep2()"
            >
              <span>{{ locale === 'uk' ? 'Далі: шари та кеш' : 'Next: Layers & Cache' }}</span>
              <ArrowRight :size="12" />
            </button>

            <button
              v-else-if="step === 2"
              type="button"
              :disabled="!canLaunchExtraction"
              class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3.5 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
              @click="launchExtraction()"
            >
              <Check :size="12" />
              <span>{{ locale === 'uk' ? 'Створити локальну карту' : 'Extract Local Map' }}</span>
            </button>

            <template v-else>
              <button
                v-if="liveExtractionMap?.status === 'FAILED' || submitError"
                type="button"
                class="h-8 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#c4c9d1] hover:bg-[#32363d]"
                @click="step = 2"
              >
                {{ locale === 'uk' ? 'Повторити' : 'Retry' }}
              </button>
              <button
                v-if="liveExtractionMap?.status === 'READY'"
                type="button"
                class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3.5 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b]"
                @click="openExtractedNow()"
              >
                <Check :size="12" />
                <span>{{ locale === 'uk' ? 'Відкрити в редакторі' : 'Open in Editor' }}</span>
              </button>
              <button
                v-else
                type="button"
                class="h-8 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#a1a7b3] hover:bg-[#32363d]"
                @click="closeModal()"
              >
                {{ locale === 'uk' ? 'Згорнути у фон' : 'Continue in Background' }}
              </button>
            </template>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>
