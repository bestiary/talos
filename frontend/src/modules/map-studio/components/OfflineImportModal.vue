<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Check, Globe, Plus, Save, Trash2, Upload, X } from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { useMapStudioStore } from '../store/mapStudioStore'
import {
  TILE_SOURCE_CATEGORY_LABELS,
  TILE_SOURCE_KIND_LABELS,
  getGisLabel,
  type BaseTileSource,
  type SaveTileSourcePayload,
  type TerrainMap,
  type TileSourceCategory,
  type TileSourceKind,
} from '../types/gis'

const props = defineProps<{
  modelValue: boolean
  activeMap: TerrainMap | null
}>()

const emit = defineEmits<{
  'update:modelValue': [open: boolean]
  imported: [message: string]
}>()

const { locale } = useI18n()
const store = useMapStudioStore()

const activeTab = ref<'import' | 'sources'>('import')
const busy = ref(false)
const statusFeedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

// Offline import inputs
const demFile = ref<File | null>(null)
const geojsonFile = ref<File | null>(null)
const tileArchiveFile = ref<File | null>(null)
const tileArchiveSourceCode = ref<string>('carto-dark-gray')

// Source editor form
const editingSourceId = ref<string | null>(null)
const showSourceForm = ref(false)
const sourceForm = ref<SaveTileSourcePayload>({
  code: '',
  name: '',
  kind: 'RASTER_XYZ',
  category: 'TACTICAL_GRAY',
  urlTemplate: '',
  attribution: '',
  minZoom: 0,
  maxZoom: 18,
  enabled: true,
  defaultSource: false,
})

const SOURCE_KINDS = Object.keys(TILE_SOURCE_KIND_LABELS) as TileSourceKind[]
const SOURCE_CATEGORIES = Object.keys(TILE_SOURCE_CATEGORY_LABELS) as TileSourceCategory[]

const availableRasterCodes = computed<BaseTileSource[]>(() =>
  store.sources.filter((s) => s.kind === 'RASTER_XYZ'),
)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      statusFeedback.value = null
      demFile.value = null
      geojsonFile.value = null
      tileArchiveFile.value = null
      if (store.basemapCode) {
        tileArchiveSourceCode.value = store.basemapCode
      }
      showSourceForm.value = false
      editingSourceId.value = null
    }
  },
)

function closeModal(): void {
  emit('update:modelValue', false)
}

function handleKeydown(ev: KeyboardEvent): void {
  if (props.modelValue && ev.key === 'Escape') {
    closeModal()
  }
}

function extractError(err: unknown): string {
  if (err instanceof ApiClientError) return err.message
  if (err instanceof Error) return err.message
  return locale.value === 'uk' ? 'Помилка виконання операції' : 'Operation failed'
}

function onDemFileChange(ev: Event): void {
  const input = ev.target as HTMLInputElement
  demFile.value = input.files?.[0] ?? null
}

function onGeojsonFileChange(ev: Event): void {
  const input = ev.target as HTMLInputElement
  geojsonFile.value = input.files?.[0] ?? null
}

function onTileArchiveChange(ev: Event): void {
  const input = ev.target as HTMLInputElement
  tileArchiveFile.value = input.files?.[0] ?? null
}

async function handleImportDem(): Promise<void> {
  if (!demFile.value || !props.activeMap) return
  busy.value = true
  statusFeedback.value = null
  try {
    const updated = await store.importDem(demFile.value)
    const msg =
      locale.value === 'uk'
        ? `DEM оновлено: сітка ${updated.demGridCols}×${updated.demGridRows} (${Math.round(updated.minElevationM)}..${Math.round(updated.maxElevationM)} м)`
        : `DEM imported: ${updated.demGridCols}×${updated.demGridRows} grid (${Math.round(updated.minElevationM)}..${Math.round(updated.maxElevationM)} m)`
    statusFeedback.value = { type: 'ok', text: msg }
    demFile.value = null
    emit('imported', msg)
  } catch (err) {
    statusFeedback.value = { type: 'err', text: extractError(err) }
  } finally {
    busy.value = false
  }
}

async function handleImportGeojson(): Promise<void> {
  if (!geojsonFile.value || !props.activeMap) return
  busy.value = true
  statusFeedback.value = null
  try {
    const report = await store.importGeojson(geojsonFile.value)
    const msg =
      locale.value === 'uk'
        ? `GeoJSON імпортовано: обʼєктів ${report.objectsImported}, покриттів ${report.patchesImported}`
        : `GeoJSON imported: ${report.objectsImported} objects, ${report.patchesImported} surface patches`
    statusFeedback.value = { type: 'ok', text: msg }
    geojsonFile.value = null
    emit('imported', msg)
  } catch (err) {
    statusFeedback.value = { type: 'err', text: extractError(err) }
  } finally {
    busy.value = false
  }
}

async function handleImportTileArchive(): Promise<void> {
  if (!tileArchiveFile.value || !tileArchiveSourceCode.value.trim()) return
  busy.value = true
  statusFeedback.value = null
  try {
    const report = await store.importTileArchive(
      tileArchiveFile.value,
      tileArchiveSourceCode.value.trim(),
    )
    const msg =
      locale.value === 'uk'
        ? `Імпортовано ${report.tilesImported} тайлів у кеш «${report.sourceCode}»`
        : `Imported ${report.tilesImported} tiles into local cache "${report.sourceCode}"`
    statusFeedback.value = { type: 'ok', text: msg }
    tileArchiveFile.value = null
    emit('imported', msg)
  } catch (err) {
    statusFeedback.value = { type: 'err', text: extractError(err) }
  } finally {
    busy.value = false
  }
}

function startNewSource(): void {
  editingSourceId.value = null
  sourceForm.value = {
    code: '',
    name: '',
    kind: 'RASTER_XYZ',
    category: 'TACTICAL_GRAY',
    urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
    attribution: '',
    minZoom: 0,
    maxZoom: 18,
    enabled: true,
    defaultSource: false,
  }
  showSourceForm.value = true
}

function startEditSource(src: BaseTileSource): void {
  editingSourceId.value = src.id
  sourceForm.value = {
    code: src.code,
    name: src.name,
    kind: src.kind,
    category: src.category,
    urlTemplate: src.urlTemplate,
    attribution: src.attribution ?? '',
    minZoom: src.minZoom,
    maxZoom: src.maxZoom,
    enabled: src.enabled,
    defaultSource: src.defaultSource,
  }
  showSourceForm.value = true
}

async function handleSaveSource(): Promise<void> {
  if (!sourceForm.value.code.trim() || !sourceForm.value.name.trim()) return
  busy.value = true
  statusFeedback.value = null
  try {
    const payload: SaveTileSourcePayload = {
      ...sourceForm.value,
      code: sourceForm.value.code.trim(),
      name: sourceForm.value.name.trim(),
      urlTemplate: sourceForm.value.urlTemplate.trim(),
      attribution: sourceForm.value.attribution?.trim() || null,
    }
    if (editingSourceId.value) {
      await store.updateSource(editingSourceId.value, payload)
    } else {
      await store.createSource(payload)
    }
    showSourceForm.value = false
    editingSourceId.value = null
    statusFeedback.value = {
      type: 'ok',
      text: locale.value === 'uk' ? 'Джерело збережено' : 'Data source saved',
    }
  } catch (err) {
    statusFeedback.value = { type: 'err', text: extractError(err) }
  } finally {
    busy.value = false
  }
}

async function handleDeleteSource(src: BaseTileSource): Promise<void> {
  busy.value = true
  statusFeedback.value = null
  try {
    await store.deleteSource(src.id)
    statusFeedback.value = {
      type: 'ok',
      text:
        locale.value === 'uk'
          ? `Джерело «${src.name}» видалено`
          : `Source "${src.name}" deleted`,
    }
  } catch (err) {
    statusFeedback.value = { type: 'err', text: extractError(err) }
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeydown)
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
        class="flex max-h-[86vh] w-full max-w-3xl flex-col overflow-hidden rounded border border-[#414650] bg-[#1b1c1f] text-[#e2e5ea] shadow-2xl"
      >
        <!-- Header -->
        <div
          class="flex h-10 shrink-0 items-center justify-between border-b border-[#32363d] bg-[#212327] px-3"
        >
          <div class="flex items-center gap-3">
            <h3 class="text-xs font-semibold text-[#e2e5ea]">
              {{
                locale === 'uk'
                  ? 'Офлайн-імпорт та джерела ГІС'
                  : 'Offline Import & GIS Data Sources'
              }}
            </h3>
            <div class="inline-flex rounded border border-[#32363d] bg-[#1b1c1f] p-0.5">
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2.5 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  activeTab === 'import'
                    ? 'bg-[#2e3238] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="activeTab = 'import'"
              >
                <Upload :size="11" />
                <span>{{ locale === 'uk' ? 'Офлайн-імпорт' : 'Offline Import' }}</span>
              </button>
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2.5 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  activeTab === 'sources'
                    ? 'bg-[#2e3238] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="activeTab = 'sources'"
              >
                <Globe :size="11" />
                <span>
                  {{ locale === 'uk' ? 'Джерела тайлів / DEM / OSM' : 'Tile / DEM / OSM Sources' }}
                  ({{ store.sources.length }})
                </span>
              </button>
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

        <!-- Feedback Banner -->
        <div
          v-if="statusFeedback"
          class="flex shrink-0 items-center gap-2 border-b px-3.5 py-2 text-xs"
          :class="
            statusFeedback.type === 'ok'
              ? 'border-[#3a4f43] bg-[#202b25] text-[#8bc2a1]'
              : 'border-[#5a3b3b] bg-[#2d2020] text-[#d48b8b]'
          "
        >
          <Check v-if="statusFeedback.type === 'ok'" :size="13" />
          <span>{{ statusFeedback.text }}</span>
        </div>

        <!-- Body -->
        <div class="min-h-0 flex-1 overflow-y-auto p-4">
          <!-- TAB 1: Offline Imports -->
          <div v-if="activeTab === 'import'" class="space-y-3.5">
            <div
              class="rounded border border-[#32363d] bg-[#212327] px-3 py-2 text-[11px] text-[#a1a7b3]"
            >
              <span class="font-medium text-[#d5d9e0]">
                {{ locale === 'uk' ? 'Активна карта:' : 'Target map:' }}
              </span>
              <span v-if="activeMap" class="ml-1.5 font-mono text-[#e2e5ea]">
                {{ activeMap.name }} ({{ (activeMap.widthM / 1000).toFixed(1) }}×{{
                  (activeMap.heightM / 1000).toFixed(1)
                }}
                km)
              </span>
              <span v-else class="ml-1.5 text-[#b09362]">
                {{
                  locale === 'uk'
                    ? 'Оберіть або створіть карту для імпорту DEM / GeoJSON'
                    : 'Select or create a map first to import DEM / GeoJSON'
                }}
              </span>
            </div>

            <!-- 1. GeoTIFF / ASC DEM -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
              <div class="text-xs font-semibold text-[#e2e5ea]">
                {{
                  locale === 'uk'
                    ? '1. Імпорт рельєфу (GeoTIFF / Esri ASCII Grid .asc)'
                    : '1. Import Elevation Model (GeoTIFF / Esri ASCII .asc)'
                }}
              </div>
              <p class="mt-0.5 text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Замінює або уточнює матрицю висот активної карти з локального файлу без доступу до інтернету.'
                    : 'Replaces or refines the active map heightmap grid directly from a local offline file.'
                }}
              </p>
              <div class="mt-2.5 flex flex-wrap items-center gap-2">
                <input
                  type="file"
                  accept=".tif,.tiff,.asc,.dem,.txt"
                  class="min-w-0 flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-2 py-1 text-xs text-[#c4c9d1] file:mr-2 file:rounded file:border-0 file:bg-[#2e3238] file:px-2 file:py-0.5 file:text-[11px] file:text-[#e2e5ea]"
                  @change="onDemFileChange"
                />
                <button
                  type="button"
                  :disabled="!demFile || !activeMap || busy"
                  class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                  @click="handleImportDem()"
                >
                  <Upload :size="12" />
                  <span>{{ locale === 'uk' ? 'Завантажити DEM' : 'Upload DEM' }}</span>
                </button>
              </div>
            </section>

            <!-- 2. GeoJSON Features -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
              <div class="text-xs font-semibold text-[#e2e5ea]">
                {{
                  locale === 'uk'
                    ? '2. Імпорт векторних обʼєктів і покриттів (GeoJSON)'
                    : '2. Import Vector Objects & Surface Patches (GeoJSON)'
                }}
              </div>
              <p class="mt-0.5 text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Завантажує будівлі, мости, ліси, водойми, дороги, КСС або рубежі з файлу .geojson у PostGIS.'
                    : 'Imports buildings, bridges, forests, water, roads, KSS strips, or zones from .geojson into PostGIS.'
                }}
              </p>
              <div class="mt-2.5 flex flex-wrap items-center gap-2">
                <input
                  type="file"
                  accept=".geojson,.json"
                  class="min-w-0 flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-2 py-1 text-xs text-[#c4c9d1] file:mr-2 file:rounded file:border-0 file:bg-[#2e3238] file:px-2 file:py-0.5 file:text-[11px] file:text-[#e2e5ea]"
                  @change="onGeojsonFileChange"
                />
                <button
                  type="button"
                  :disabled="!geojsonFile || !activeMap || busy"
                  class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                  @click="handleImportGeojson()"
                >
                  <Upload :size="12" />
                  <span>{{ locale === 'uk' ? 'Імпортувати GeoJSON' : 'Import GeoJSON' }}</span>
                </button>
              </div>
            </section>

            <!-- 3. Local Tile Cache ZIP Archive -->
            <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
              <div class="text-xs font-semibold text-[#e2e5ea]">
                {{
                  locale === 'uk'
                    ? '3. Імпорт офлайн-архіву тайлів (ZIP {z}/{x}/{y}.png)'
                    : '3. Import Offline Tile Archive (ZIP {z}/{x}/{y}.png)'
                }}
              </div>
              <p class="mt-0.5 text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Розпаковує растрові тайли в локальний файловий кеш сервера LAN для автономної роботи класу.'
                    : 'Extracts raster tiles into the local LAN server cache for 100% offline classroom exercises.'
                }}
              </p>
              <div class="mt-2.5 grid grid-cols-1 gap-2 sm:grid-cols-3">
                <select
                  v-model="tileArchiveSourceCode"
                  class="h-8 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                >
                  <option
                    v-for="src in availableRasterCodes"
                    :key="src.id"
                    :value="src.code"
                  >
                    {{ src.name }} ({{ src.code }})
                  </option>
                </select>
                <input
                  type="file"
                  accept=".zip"
                  class="sm:col-span-2 rounded border border-[#363b43] bg-[#1b1c1f] px-2 py-1 text-xs text-[#c4c9d1] file:mr-2 file:rounded file:border-0 file:bg-[#2e3238] file:px-2 file:py-0.5 file:text-[11px] file:text-[#e2e5ea]"
                  @change="onTileArchiveChange"
                />
              </div>
              <div class="mt-2 flex justify-end">
                <button
                  type="button"
                  :disabled="!tileArchiveFile || !tileArchiveSourceCode.trim() || busy"
                  class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                  @click="handleImportTileArchive()"
                >
                  <Upload :size="12" />
                  <span>{{ locale === 'uk' ? 'Завантажити ZIP тайлів' : 'Import Tile ZIP' }}</span>
                </button>
              </div>
            </section>
          </div>

          <!-- TAB 2: Configurable Sources -->
          <div v-else class="space-y-3">
            <div class="flex items-center justify-between">
              <p class="text-[11px] text-[#8c93a0]">
                {{
                  locale === 'uk'
                    ? 'Керування підкладками (XYZ/WMTS), джерелами DEM та серверами OSM Overpass.'
                    : 'Manage raster XYZ basemaps, DEM elevation tiles, and OSM Overpass endpoints.'
                }}
              </p>
              <button
                type="button"
                class="inline-flex h-7 items-center gap-1 rounded border border-[#4a505c] bg-[#2e3238] px-2.5 text-xs text-[#e2e5ea] hover:bg-[#383d46]"
                @click="startNewSource()"
              >
                <Plus :size="12" />
                <span>{{ locale === 'uk' ? 'Додати джерело' : 'Add Source' }}</span>
              </button>
            </div>

            <!-- Add/Edit Source Form -->
            <form
              v-if="showSourceForm"
              class="space-y-2.5 rounded border border-[#414650] bg-[#212327] p-3"
              @submit.prevent="handleSaveSource()"
            >
              <div class="flex items-center justify-between">
                <span class="text-xs font-semibold text-[#e2e5ea]">
                  {{
                    editingSourceId
                      ? locale === 'uk'
                        ? 'Редагувати джерело'
                        : 'Edit Source'
                      : locale === 'uk'
                        ? 'Нове джерело даних'
                        : 'New Data Source'
                  }}
                </span>
                <button
                  type="button"
                  class="text-xs text-[#8c93a0] hover:text-[#e2e5ea]"
                  @click="showSourceForm = false"
                >
                  {{ locale === 'uk' ? 'Скасувати' : 'Cancel' }}
                </button>
              </div>

              <div class="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Код *' : 'Code *' }}
                  </label>
                  <input
                    v-model="sourceForm.code"
                    type="text"
                    required
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    placeholder="custom-topo"
                  />
                </div>
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Назва *' : 'Name *' }}
                  </label>
                  <input
                    v-model="sourceForm.name"
                    type="text"
                    required
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                    placeholder="Локальна топокарта"
                  />
                </div>
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Тип джерела' : 'Kind' }}
                  </label>
                  <select
                    v-model="sourceForm.kind"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  >
                    <option v-for="k in SOURCE_KINDS" :key="k" :value="k">
                      {{ getGisLabel(TILE_SOURCE_KIND_LABELS, k, locale) }}
                    </option>
                  </select>
                </div>
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Категорія' : 'Category' }}
                  </label>
                  <select
                    v-model="sourceForm.category"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  >
                    <option v-for="c in SOURCE_CATEGORIES" :key="c" :value="c">
                      {{ getGisLabel(TILE_SOURCE_CATEGORY_LABELS, c, locale) }}
                    </option>
                  </select>
                </div>
              </div>

              <div>
                <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'URL шаблон *' : 'URL Template *' }}
                </label>
                <input
                  v-model="sourceForm.urlTemplate"
                  type="text"
                  required
                  class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  placeholder="https://example.org/tiles/{z}/{x}/{y}.png"
                />
              </div>

              <div class="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">Min Zoom</label>
                  <input
                    v-model.number="sourceForm.minZoom"
                    type="number"
                    min="0"
                    max="22"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">Max Zoom</label>
                  <input
                    v-model.number="sourceForm.maxZoom"
                    type="number"
                    min="0"
                    max="22"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <div class="col-span-2">
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">Attribution</label>
                  <input
                    v-model="sourceForm.attribution"
                    type="text"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
              </div>

              <div class="flex flex-wrap items-center justify-between gap-2 pt-1">
                <div class="flex items-center gap-4">
                  <label class="inline-flex cursor-pointer items-center gap-1.5 text-xs text-[#c4c9d1]">
                    <input
                      v-model="sourceForm.enabled"
                      type="checkbox"
                      class="h-3.5 w-3.5 accent-[#6384a8]"
                    />
                    <span>{{ locale === 'uk' ? 'Активне' : 'Enabled' }}</span>
                  </label>
                  <label class="inline-flex cursor-pointer items-center gap-1.5 text-xs text-[#c4c9d1]">
                    <input
                      v-model="sourceForm.defaultSource"
                      type="checkbox"
                      class="h-3.5 w-3.5 accent-[#6384a8]"
                    />
                    <span>{{ locale === 'uk' ? 'За замовчуванням' : 'Default' }}</span>
                  </label>
                </div>

                <button
                  type="submit"
                  :disabled="busy"
                  class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                >
                  <Save :size="12" />
                  <span>{{ locale === 'uk' ? 'Зберегти' : 'Save' }}</span>
                </button>
              </div>
            </form>

            <!-- Sources Table -->
            <div class="space-y-1.5">
              <div
                v-for="src in store.sources"
                :key="src.id"
                class="flex items-start justify-between gap-3 rounded border border-[#32363d] bg-[#212327] px-3 py-2"
              >
                <div class="min-w-0 flex-1">
                  <div class="flex flex-wrap items-center gap-2">
                    <span class="text-xs font-medium text-[#e2e5ea]">{{ src.name }}</span>
                    <span class="rounded bg-[#1b1c1f] px-1.5 py-0.5 font-mono text-[10px] text-[#9ea4b0]">
                      {{ src.code }}
                    </span>
                    <span class="rounded bg-[#2b2f36] px-1.5 py-0.5 text-[10px] text-[#a1a7b3]">
                      {{ getGisLabel(TILE_SOURCE_CATEGORY_LABELS, src.category, locale) }}
                    </span>
                    <span
                      v-if="src.defaultSource"
                      class="rounded border border-[#455466] bg-[#222a33] px-1.5 py-0.5 text-[10px] text-[#90b0d4]"
                    >
                      {{ locale === 'uk' ? 'Базове' : 'Default' }}
                    </span>
                    <span
                      v-if="!src.enabled"
                      class="rounded bg-[#2e2424] px-1.5 py-0.5 text-[10px] text-[#b87b7b]"
                    >
                      {{ locale === 'uk' ? 'Вимкнено' : 'Disabled' }}
                    </span>
                  </div>
                  <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8492]">
                    {{ src.urlTemplate }} · z{{ src.minZoom }}–{{ src.maxZoom }}
                  </div>
                </div>
                <div class="flex shrink-0 items-center gap-1">
                  <button
                    type="button"
                    class="rounded border border-[#363b43] bg-[#272a2f] px-2 py-1 text-[11px] text-[#c4c9d1] hover:bg-[#32363d]"
                    @click="startEditSource(src)"
                  >
                    {{ locale === 'uk' ? 'Редагувати' : 'Edit' }}
                  </button>
                  <button
                    type="button"
                    :disabled="busy"
                    class="flex h-6 w-6 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c] disabled:opacity-45"
                    :title="locale === 'uk' ? 'Видалити' : 'Delete'"
                    @click="handleDeleteSource(src)"
                  >
                    <Trash2 :size="11" />
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>
