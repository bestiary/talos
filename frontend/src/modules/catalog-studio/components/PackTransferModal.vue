<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  AlertTriangle,
  CheckCircle2,
  Download,
  FileJson,
  Package,
  Upload,
  X,
} from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { useAssetStudioStore } from '@/modules/asset-studio/store/assetStudioStore'
import { catalogApi } from '../api/catalogApi'
import { useCatalogStore } from '../store/catalogStore'
import type { PackImportReport } from '../types/catalog'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [open: boolean]
  imported: [report: PackImportReport]
}>()

type ModalTab = 'export' | 'importPack' | 'importJson'

const { locale } = useI18n()
const catalogStore = useCatalogStore()
const assetStore = useAssetStudioStore()

const activeTab = ref<ModalTab>('export')
const includeAssets = ref(true)
const exporting = ref(false)
const exportDoneText = ref<string | null>(null)

const packFile = ref<File | null>(null)
const importingPack = ref(false)

const jsonText = ref('')
const importingJson = ref(false)

const errorMsg = ref<string | null>(null)
const lastReport = ref<PackImportReport | null>(null)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      errorMsg.value = null
      exportDoneText.value = null
      lastReport.value = null
    }
  },
)

const reportCounters = computed<{ label: string; value: number }[]>(() => {
  const r = lastReport.value
  if (!r) return []
  const isUk = locale.value === 'uk'
  return [
    { label: isUk ? 'Шаблони юнітів' : 'Unit Templates', value: r.unitTemplatesUpserted },
    { label: isUk ? 'Обʼєкти карти' : 'Map Objects', value: r.mapObjectTemplatesUpserted },
    { label: isUk ? 'Озброєння' : 'Weapons', value: r.weaponsUpserted },
    { label: isUk ? 'Боєприпаси' : 'Ammo', value: r.ammoUpserted },
    { label: isUk ? 'Сенсори' : 'Sensors', value: r.sensorsUpserted },
    { label: isUk ? 'Звʼязок' : 'Comms', value: r.commsUpserted },
    { label: isUk ? 'Комплекси РЕБ' : 'EW Systems', value: r.ewUpserted },
    { label: isUk ? '3D моделі (.glb)' : '3D Models', value: r.modelsImported },
    { label: isUk ? 'Текстурні пакети' : 'Texture Packs', value: r.texturePacksImported },
    { label: isUk ? 'Пресети матеріалів' : 'Material Presets', value: r.materialPresetsImported },
  ]
})

function closeModal(): void {
  emit('update:modelValue', false)
}

function handleKeydown(ev: KeyboardEvent): void {
  if (props.modelValue && ev.key === 'Escape') {
    closeModal()
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeydown)
})

async function handleExport(): Promise<void> {
  exporting.value = true
  errorMsg.value = null
  exportDoneText.value = null
  try {
    const { blob, filename } = await catalogApi.exportPack(includeAssets.value)
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = filename
    document.body.appendChild(a)
    a.click()
    a.remove()
    URL.revokeObjectURL(url)
    exportDoneText.value =
      locale.value === 'uk'
        ? `Пакет завантажено: ${filename}`
        : `Package downloaded: ${filename}`
  } catch (err) {
    errorMsg.value =
      err instanceof ApiClientError
        ? err.message
        : err instanceof Error
          ? err.message
          : 'Export failed'
  } finally {
    exporting.value = false
  }
}

function handlePackFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  packFile.value = input.files?.[0] ?? null
}

async function handleImportPack(): Promise<void> {
  if (!packFile.value) return
  importingPack.value = true
  errorMsg.value = null
  lastReport.value = null
  try {
    const report = await catalogStore.importPack(packFile.value)
    await assetStore.loadAll()
    lastReport.value = report
    emit('imported', report)
  } catch (err) {
    errorMsg.value =
      err instanceof ApiClientError
        ? err.message
        : err instanceof Error
          ? err.message
          : 'Pack import failed'
  } finally {
    importingPack.value = false
  }
}

function handleJsonFileLoad(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    if (typeof reader.result === 'string') {
      jsonText.value = reader.result
    }
  }
  reader.readAsText(file)
}

async function handleImportJson(): Promise<void> {
  errorMsg.value = null
  lastReport.value = null
  const raw = jsonText.value.trim()
  if (!raw) return

  let parsed: unknown
  try {
    parsed = JSON.parse(raw) as unknown
  } catch (err) {
    errorMsg.value =
      locale.value === 'uk'
        ? `Невалідний JSON: ${err instanceof Error ? err.message : 'syntax error'}`
        : `Invalid JSON: ${err instanceof Error ? err.message : 'syntax error'}`
    return
  }

  importingJson.value = true
  try {
    const report = await catalogStore.importJson(parsed)
    lastReport.value = report
    emit('imported', report)
  } catch (err) {
    errorMsg.value =
      err instanceof ApiClientError
        ? err.message
        : err instanceof Error
          ? err.message
          : 'JSON import failed'
  } finally {
    importingJson.value = false
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="modelValue"
      class="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4"
      @click.self="closeModal()"
    >
      <div
        class="flex max-h-[86vh] w-full max-w-2xl flex-col overflow-hidden rounded border border-[#414650] bg-[#1b1c1f] text-[#e2e5ea] shadow-2xl"
      >
        <!-- Header -->
        <div
          class="flex h-10 shrink-0 items-center justify-between border-b border-[#32363d] bg-[#212327] px-3.5"
        >
          <div class="flex items-center gap-2">
            <Package :size="14" class="text-[#a1a7b3]" />
            <h3 class="text-xs font-semibold text-[#e2e5ea]">
              {{
                locale === 'uk'
                  ? 'Контент-пакети (.talos-pack.zip) та Імпорт ТТХ'
                  : 'Content Packs (.talos-pack.zip) & JSON Import'
              }}
            </h3>
          </div>
          <button
            type="button"
            class="flex h-6 w-6 items-center justify-center rounded text-[#8c93a0] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            @click="closeModal()"
          >
            <X :size="14" />
          </button>
        </div>

        <!-- Tabs -->
        <div class="flex shrink-0 items-center gap-1 border-b border-[#32363d] bg-[#1f2126] px-3.5 py-2">
          <button
            type="button"
            class="inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
            :class="
              activeTab === 'export'
                ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
                : 'text-[#8c93a0] hover:text-[#d5d9e0]'
            "
            @click="activeTab = 'export'; errorMsg = null"
          >
            <Download :size="12" />
            <span>{{ locale === 'uk' ? 'Експорт пакета' : 'Export Pack' }}</span>
          </button>
          <button
            type="button"
            class="inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
            :class="
              activeTab === 'importPack'
                ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
                : 'text-[#8c93a0] hover:text-[#d5d9e0]'
            "
            @click="activeTab = 'importPack'; errorMsg = null"
          >
            <Upload :size="12" />
            <span>{{ locale === 'uk' ? 'Імпорт .talos-pack.zip' : 'Import .talos-pack.zip' }}</span>
          </button>
          <button
            type="button"
            class="inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
            :class="
              activeTab === 'importJson'
                ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
                : 'text-[#8c93a0] hover:text-[#d5d9e0]'
            "
            @click="activeTab = 'importJson'; errorMsg = null"
          >
            <FileJson :size="12" />
            <span>{{ locale === 'uk' ? 'Швидкий JSON ТТХ' : 'Quick JSON Import' }}</span>
          </button>
        </div>

        <!-- Body -->
        <div class="min-h-0 flex-1 space-y-3.5 overflow-y-auto p-4">
          <!-- Error Alert -->
          <div
            v-if="errorMsg"
            class="flex items-start gap-2 rounded border border-[#5c3d3f] bg-[#2c2224] px-3 py-2 text-xs text-[#d6a2a2]"
          >
            <AlertTriangle :size="14" class="mt-0.5 shrink-0" />
            <span>{{ errorMsg }}</span>
          </div>

          <!-- TAB 1: EXPORT -->
          <div v-if="activeTab === 'export'" class="space-y-3.5">
            <p class="text-xs leading-relaxed text-[#a1a7b3]">
              {{
                locale === 'uk'
                  ? 'Створіть автономний архів .talos-pack.zip для перенесення каталогу озброєння, шаблонів юнітів, обʼєктів карти та (за вибором) 3D-моделей і текстур на інший сервер навчального класу.'
                  : 'Generate a self-contained .talos-pack.zip archive to transfer weapons, ammo, sensors, unit/map templates, and optionally 3D models & textures between classroom servers.'
              }}
            </p>

            <div class="grid grid-cols-2 gap-2 rounded border border-[#32363d] bg-[#212327] p-3 sm:grid-cols-4">
              <div>
                <div class="text-[10px] text-[#7c8390]">
                  {{ locale === 'uk' ? 'Юніти' : 'Units' }}
                </div>
                <div class="font-mono text-sm font-semibold text-[#e2e5ea]">
                  {{ catalogStore.summary.unitTemplateCount }}
                </div>
              </div>
              <div>
                <div class="text-[10px] text-[#7c8390]">
                  {{ locale === 'uk' ? 'Обʼєкти карти' : 'Map Objects' }}
                </div>
                <div class="font-mono text-sm font-semibold text-[#e2e5ea]">
                  {{ catalogStore.summary.mapObjectTemplateCount }}
                </div>
              </div>
              <div>
                <div class="text-[10px] text-[#7c8390]">
                  {{ locale === 'uk' ? 'Зброя / БК' : 'Weapons / Ammo' }}
                </div>
                <div class="font-mono text-sm font-semibold text-[#e2e5ea]">
                  {{ catalogStore.summary.weaponCount }} / {{ catalogStore.summary.ammoCount }}
                </div>
              </div>
              <div>
                <div class="text-[10px] text-[#7c8390]">
                  {{ locale === 'uk' ? 'Сенс. / Звʼяз. / РЕБ' : 'Sens / Comms / EW' }}
                </div>
                <div class="font-mono text-sm font-semibold text-[#e2e5ea]">
                  {{ catalogStore.summary.sensorCount }} / {{ catalogStore.summary.commsCount }} / {{ catalogStore.summary.ewCount }}
                </div>
              </div>
            </div>

            <label
              class="flex cursor-pointer items-center gap-2.5 rounded border border-[#32363d] bg-[#212327] px-3 py-2.5 text-xs text-[#d5d9e0]"
            >
              <input
                v-model="includeAssets"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>
                {{
                  locale === 'uk'
                    ? 'Включити привʼязані 3D-моделі (.glb) та текстурні пакети'
                    : 'Include referenced 3D models (.glb) and texture packs'
                }}
              </span>
            </label>

            <div
              v-if="exportDoneText"
              class="flex items-center gap-2 rounded border border-[#33463a] bg-[#212b25] px-3 py-2 text-xs text-[#9fc5ae]"
            >
              <CheckCircle2 :size="14" class="shrink-0" />
              <span>{{ exportDoneText }}</span>
            </div>

            <div class="flex justify-end">
              <button
                type="button"
                :disabled="exporting"
                class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-4 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                @click="handleExport()"
              >
                <Download :size="13" />
                <span>
                  {{
                    exporting
                      ? locale === 'uk'
                        ? 'Формування архіву...'
                        : 'Building archive...'
                      : locale === 'uk'
                        ? 'Експортувати .talos-pack.zip'
                        : 'Export .talos-pack.zip'
                  }}
                </span>
              </button>
            </div>
          </div>

          <!-- TAB 2: IMPORT PACK -->
          <div v-else-if="activeTab === 'importPack'" class="space-y-3.5">
            <p class="text-xs leading-relaxed text-[#a1a7b3]">
              {{
                locale === 'uk'
                  ? 'Оберіть файл .talos-pack.zip. Нові записи каталогу та 3D-асети будуть додані або оновлені локально у PostgreSQL і сховищі сервера.'
                  : 'Select a .talos-pack.zip archive. Catalog definitions and bundled 3D assets will be imported locally into PostgreSQL and server storage.'
              }}
            </p>

            <div class="rounded border border-[#32363d] bg-[#212327] p-3">
              <label class="mb-1.5 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Файл архіву (.talos-pack.zip)' : 'Package File (.talos-pack.zip)' }}
              </label>
              <input
                type="file"
                accept=".zip,.talos-pack.zip"
                class="block w-full text-xs text-[#c4c9d1] file:mr-3 file:rounded file:border file:border-[#414650] file:bg-[#272a2f] file:px-3 file:py-1.5 file:text-xs file:text-[#e2e5ea] hover:file:bg-[#32363d]"
                @change="handlePackFileChange"
              />
              <div v-if="packFile" class="mt-2 font-mono text-[11px] text-[#8c93a0]">
                {{ packFile.name }} · {{ (packFile.size / 1024).toFixed(1) }} KB
              </div>
            </div>

            <div class="flex justify-end">
              <button
                type="button"
                :disabled="!packFile || importingPack"
                class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-4 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                @click="handleImportPack()"
              >
                <Upload :size="13" />
                <span>
                  {{
                    importingPack
                      ? locale === 'uk'
                        ? 'Імпортування...'
                        : 'Importing...'
                      : locale === 'uk'
                        ? 'Імпортувати пакет'
                        : 'Import Pack'
                  }}
                </span>
              </button>
            </div>
          </div>

          <!-- TAB 3: IMPORT JSON -->
          <div v-else class="space-y-3">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <p class="text-xs text-[#a1a7b3]">
                {{
                  locale === 'uk'
                    ? 'Вставте JSON-пакет ТТХ або завантажте .json файл для пакетного імпорту.'
                    : 'Paste a catalog JSON payload or load a .json file for batch TTX import.'
                }}
              </p>
              <label
                class="inline-flex h-7 cursor-pointer items-center gap-1.5 rounded border border-[#3d424b] bg-[#272a2f] px-2.5 text-[11px] text-[#d5d9e0] hover:bg-[#32363d]"
              >
                <FileJson :size="12" />
                <span>{{ locale === 'uk' ? 'Завантажити .json' : 'Load .json file' }}</span>
                <input
                  type="file"
                  accept=".json,application/json"
                  class="hidden"
                  @change="handleJsonFileLoad"
                />
              </label>
            </div>

            <textarea
              v-model="jsonText"
              rows="9"
              class="w-full rounded border border-[#363b43] bg-[#16171a] p-2.5 font-mono text-[11px] text-[#e2e5ea] placeholder:text-[#5c6370] focus:border-[#555c68] focus:outline-none"
              placeholder='{ "packName": "custom-ttx", "ammo": [], "weapons": [], "sensors": [], "comms": [], "ew": [], "unitTemplates": [], "mapObjectTemplates": [] }'
            />

            <div class="flex justify-end">
              <button
                type="button"
                :disabled="!jsonText.trim() || importingJson"
                class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-4 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
                @click="handleImportJson()"
              >
                <Upload :size="13" />
                <span>
                  {{
                    importingJson
                      ? locale === 'uk'
                        ? 'Імпортування...'
                        : 'Importing...'
                      : locale === 'uk'
                        ? 'Імпортувати JSON'
                        : 'Import JSON'
                  }}
                </span>
              </button>
            </div>
          </div>

          <!-- Import Report Summary -->
          <div
            v-if="lastReport"
            class="space-y-2 rounded border border-[#33463a] bg-[#1e2621] p-3"
          >
            <div class="flex items-center justify-between gap-2 text-xs font-medium text-[#9fc5ae]">
              <span class="inline-flex items-center gap-1.5">
                <CheckCircle2 :size="14" />
                <span>{{ locale === 'uk' ? 'Імпорт завершено' : 'Import Completed' }}</span>
              </span>
              <span v-if="lastReport.packName" class="font-mono text-[10px] text-[#8eb29c]">
                {{ lastReport.packName }}
                <template v-if="lastReport.formatVersion">· v{{ lastReport.formatVersion }}</template>
              </span>
            </div>
            <div class="grid grid-cols-2 gap-1.5 sm:grid-cols-3">
              <div
                v-for="entry in reportCounters"
                :key="entry.label"
                class="flex items-center justify-between rounded bg-[#1b1c1f] px-2.5 py-1.5 text-xs"
              >
                <span class="text-[#a1a7b3]">{{ entry.label }}</span>
                <span class="font-mono font-semibold text-[#e2e5ea]">{{ entry.value }}</span>
              </div>
            </div>
            <div v-if="lastReport.warnings.length > 0" class="space-y-1 pt-1">
              <div class="text-[11px] font-medium text-[#c9b180]">
                {{ locale === 'uk' ? 'Попередження:' : 'Warnings:' }}
              </div>
              <ul class="list-disc space-y-0.5 pl-4 text-[11px] text-[#c9b180]">
                <li v-for="(w, i) in lastReport.warnings" :key="i">{{ w }}</li>
              </ul>
            </div>
          </div>
        </div>

        <!-- Footer -->
        <div
          class="flex shrink-0 items-center justify-end border-t border-[#32363d] bg-[#212327] px-3.5 py-2"
        >
          <button
            type="button"
            class="h-7 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            @click="closeModal()"
          >
            {{ locale === 'uk' ? 'Закрити' : 'Close' }}
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>
