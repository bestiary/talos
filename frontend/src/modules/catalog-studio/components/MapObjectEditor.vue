<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  Box,
  Copy,
  Save,
  Sliders,
  Trash2,
  X,
} from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import { assetsApi } from '@/modules/asset-studio/api/assetsApi'
import AuthorizedImage from '@/modules/asset-studio/components/AuthorizedImage.vue'
import { useAssetStudioStore } from '@/modules/asset-studio/store/assetStudioStore'
import type { MaterialPreset, ModelAsset } from '@/modules/asset-studio/types/assets'
import App6PickerModal from '@/modules/symbology/components/App6PickerModal.vue'
import MilSymbolCanvas from '@/modules/symbology/components/MilSymbolCanvas.vue'
import type { SymbolSelectionResult } from '@/modules/symbology/types/symbology'
import {
  MAP_OBJECT_CATEGORY_LABELS,
  PASSABILITY_LABELS,
  createEmptyMapObjectPayload,
  getBilingualLabel,
  type MapObjectCategory,
  type MapObjectTemplate,
  type PassabilityType,
  type SaveMapObjectTemplatePayload,
} from '../types/catalog'

const props = defineProps<{
  draftKey: string
  item: MapObjectTemplate | null
  seedPayload: SaveMapObjectTemplatePayload | null
  isNew: boolean
  saving: boolean
  canDelete: boolean
}>()

const emit = defineEmits<{
  save: [payload: SaveMapObjectTemplatePayload]
  clone: []
  delete: []
}>()

const { locale } = useI18n()
const assetStore = useAssetStudioStore()

const form = ref<SaveMapObjectTemplatePayload>(createEmptyMapObjectPayload())
const tagsRaw = ref('')
const osmTagsRaw = ref('')
const pickerOpen = ref(false)

const modelPresets = ref<MaterialPreset[]>([])
const loadingPresets = ref(false)
let presetsFetchGen = 0

const MAP_OBJECT_CATEGORIES = Object.keys(MAP_OBJECT_CATEGORY_LABELS) as MapObjectCategory[]
const PASSABILITY_TYPES = Object.keys(PASSABILITY_LABELS) as PassabilityType[]

const selectedModel = computed<ModelAsset | null>(
  () => assetStore.models.find((m) => m.id === form.value.defaultAssetId) ?? null,
)

const parsedOsmTags = computed<string[]>(() =>
  osmTagsRaw.value
    .split(',')
    .map((s) => s.trim())
    .filter((s) => s.length > 0),
)

const canSave = computed<boolean>(
  () => form.value.name.trim().length > 0 && form.value.code.trim().length > 0 && !props.saving,
)

function parseCsvList(raw: string): string[] {
  return raw
    .split(',')
    .map((s) => s.trim())
    .filter((s) => s.length > 0)
}

async function fetchPresetsForModel(
  modelId: string | null,
  preserveMaterialId: boolean,
): Promise<void> {
  const gen = ++presetsFetchGen
  modelPresets.value = []
  if (!modelId) {
    if (!preserveMaterialId) {
      form.value.defaultMaterialId = null
    }
    return
  }

  loadingPresets.value = true
  try {
    const list = await assetsApi.listPresets(modelId)
    if (gen !== presetsFetchGen) return
    modelPresets.value = list
    if (
      form.value.defaultMaterialId &&
      !list.some((p) => p.id === form.value.defaultMaterialId) &&
      !preserveMaterialId
    ) {
      form.value.defaultMaterialId = null
    }
  } catch {
    if (gen === presetsFetchGen) {
      modelPresets.value = []
    }
  } finally {
    if (gen === presetsFetchGen) {
      loadingPresets.value = false
    }
  }
}

function hydrate(): void {
  const src = props.seedPayload ?? props.item
  if (src) {
    form.value = {
      code: src.code,
      name: src.name,
      description: src.description ?? '',
      category: src.category,
      sidc20: src.sidc20 ?? null,
      vectorStyle: {
        fillColor: src.vectorStyle?.fillColor ?? '#4c525d',
        strokeColor: src.vectorStyle?.strokeColor ?? '#7a8291',
        opacity: src.vectorStyle?.opacity ?? 0.75,
      },
      defaultAssetId: src.defaultAssetId ?? null,
      defaultMaterialId: src.defaultMaterialId ?? null,
      physics: {
        heightM: src.physics.heightM,
        widthM: src.physics.widthM,
        lengthM: src.physics.lengthM,
        blocksLos: Boolean(src.physics.blocksLos),
        losOpacity: src.physics.losOpacity,
        passability: src.physics.passability,
        coverLevel: src.physics.coverLevel,
        protectionRhaMm: src.physics.protectionRhaMm,
        maxHp: src.physics.maxHp,
        destructible: Boolean(src.physics.destructible),
        bridgeCapacityTons: src.physics.bridgeCapacityTons,
        garrisonCapacity: src.physics.garrisonCapacity,
        osmMatchTags: [...(src.physics.osmMatchTags ?? [])],
      },
      tags: [...(src.tags ?? [])],
    }
    tagsRaw.value = (src.tags ?? []).join(', ')
    osmTagsRaw.value = (src.physics.osmMatchTags ?? []).join(', ')
  } else {
    form.value = createEmptyMapObjectPayload()
    tagsRaw.value = ''
    osmTagsRaw.value = form.value.physics.osmMatchTags.join(', ')
  }
  void fetchPresetsForModel(form.value.defaultAssetId, true)
}

watch(() => props.draftKey, hydrate, { immediate: true })

function handleModelChange(event: Event): void {
  const val = (event.target as HTMLSelectElement).value
  form.value.defaultAssetId = val || null
  form.value.defaultMaterialId = null
  void fetchPresetsForModel(form.value.defaultAssetId, false)
}

function handleMaterialChange(event: Event): void {
  const val = (event.target as HTMLSelectElement).value
  form.value.defaultMaterialId = val || null
}

function handlePickerSelect(result: SymbolSelectionResult): void {
  form.value.sidc20 = result.sidc20
}

function clearSidc(): void {
  form.value.sidc20 = null
}

function handleSubmit(): void {
  if (!canSave.value) return
  emit('save', {
    ...form.value,
    code: form.value.code.trim(),
    name: form.value.name.trim(),
    sidc20: form.value.sidc20 ? form.value.sidc20.trim() : null,
    description: (form.value.description ?? '').trim() || null,
    tags: parseCsvList(tagsRaw.value),
    physics: {
      ...form.value.physics,
      osmMatchTags: parseCsvList(osmTagsRaw.value),
    },
  })
}
</script>

<template>
  <form class="flex h-full min-h-0 flex-col bg-[#1b1c1f]" @submit.prevent="handleSubmit()">
    <!-- Header Bar -->
    <div
      class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#212327] px-4 py-2.5"
    >
      <div class="flex min-w-0 items-center gap-2.5">
        <div
          v-if="form.sidc20"
          class="flex h-8 w-8 shrink-0 items-center justify-center overflow-hidden rounded bg-[#cfd4dc] p-0.5"
        >
          <MilSymbolCanvas :sidc="form.sidc20" :size="18" />
        </div>
        <div
          v-else
          class="flex h-8 w-8 shrink-0 items-center justify-center rounded border"
          :style="{
            backgroundColor: form.vectorStyle.fillColor,
            borderColor: form.vectorStyle.strokeColor,
            opacity: Math.max(0.25, form.vectorStyle.opacity),
          }"
        />

        <div class="min-w-0">
          <div class="flex items-center gap-2">
            <h2 class="truncate text-sm font-semibold text-[#e2e5ea]">
              {{
                form.name.trim() ||
                (locale === 'uk' ? 'Новий обʼєкт карти' : 'New Map Object Template')
              }}
            </h2>
            <span
              v-if="isNew"
              class="rounded border border-[#414650] bg-[#272a2f] px-1.5 py-0.5 text-[10px] text-[#c4c9d1]"
            >
              {{ locale === 'uk' ? 'НОВИЙ' : 'NEW' }}
            </span>
            <span
              v-else-if="item?.createdBy === 'system'"
              class="rounded bg-[#2c3037] px-1.5 py-0.5 font-mono text-[10px] text-[#8c93a0]"
            >
              SYS
            </span>
          </div>
          <div class="font-mono text-[10px] text-[#8c93a0]">
            {{ form.code.trim() || '—' }} · {{ getBilingualLabel(MAP_OBJECT_CATEGORY_LABELS, form.category, locale) }}
          </div>
        </div>
      </div>

      <div class="flex shrink-0 items-center gap-1.5">
        <button
          v-if="!isNew"
          type="button"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-xs text-[#c4c9d1] hover:bg-[#32363d]"
          @click="emit('clone')"
        >
          <Copy :size="12" />
          <span>{{ locale === 'uk' ? 'Клонувати' : 'Clone' }}</span>
        </button>
        <button
          v-if="!isNew && canDelete"
          type="button"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4f393b] bg-[#2a2123] px-2.5 text-xs text-[#c98b8b] hover:bg-[#382a2c]"
          @click="emit('delete')"
        >
          <Trash2 :size="12" />
          <span>{{ locale === 'uk' ? 'Видалити' : 'Delete' }}</span>
        </button>
        <button
          type="submit"
          :disabled="!canSave"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
        >
          <Save :size="12" />
          <span>
            {{
              saving
                ? locale === 'uk'
                  ? 'Збереження...'
                  : 'Saving...'
                : locale === 'uk'
                  ? 'Зберегти'
                  : 'Save'
            }}
          </span>
        </button>
      </div>
    </div>

    <!-- Scrollable Form Content -->
    <div class="min-h-0 flex-1 space-y-4 overflow-y-auto p-4">
      <!-- Identity -->
      <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
        <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
          {{ locale === 'uk' ? 'Основні дані обʼєкта карти' : 'Map Object Identity' }}
        </div>
        <div class="grid grid-cols-1 gap-3 md:grid-cols-3">
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Назва *' : 'Name *' }}
            </label>
            <input
              v-model="form.name"
              type="text"
              required
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Код шаблону *' : 'Template Code *' }}
            </label>
            <input
              v-model="form.code"
              type="text"
              required
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              placeholder="OBJ_WATCHTOWER"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Категорія' : 'Category' }}
            </label>
            <select
              v-model="form.category"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
            >
              <option v-for="c in MAP_OBJECT_CATEGORIES" :key="c" :value="c">
                {{ getBilingualLabel(MAP_OBJECT_CATEGORY_LABELS, c, locale) }}
              </option>
            </select>
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Теги (через кому)' : 'Tags (comma-separated)' }}
            </label>
            <input
              v-model="tagsRaw"
              type="text"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div class="md:col-span-2">
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Опис / Примітки' : 'Description / Notes' }}
            </label>
            <input
              v-model="form.description"
              type="text"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
        </div>
      </section>

      <!-- 2D APP-6D + Vector Style & 3D Model -->
      <div class="grid grid-cols-1 gap-4 xl:grid-cols-2">
        <!-- 2D Presentation -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? '2D Відображення (APP-6D + Вектор)' : '2D Display (APP-6D & Vector)' }}
            </div>
            <div class="flex shrink-0 items-center gap-1.5">
              <button
                v-if="form.sidc20"
                type="button"
                class="inline-flex h-6 items-center gap-1 rounded border border-[#423234] bg-[#271f21] px-2 text-[11px] text-[#c98b8b] hover:bg-[#342729]"
                @click="clearSidc()"
              >
                <X :size="11" />
                <span>{{ locale === 'uk' ? 'Очистити SIDC' : 'Clear SIDC' }}</span>
              </button>
              <button
                type="button"
                class="inline-flex h-6 items-center gap-1 rounded border border-[#4a505c] bg-[#2e3238] px-2 text-[11px] text-[#e2e5ea] hover:bg-[#383d46]"
                @click="pickerOpen = true"
              >
                <Sliders :size="11" />
                <span>{{ locale === 'uk' ? 'Обрати APP-6D' : 'Select APP-6D' }}</span>
              </button>
            </div>
          </div>

          <div class="flex items-start gap-3">
            <div
              class="flex h-20 w-20 shrink-0 items-center justify-center overflow-hidden rounded border border-[#3d424b]"
              :class="form.sidc20 ? 'bg-[#cfd4dc] p-1.5' : 'bg-[#1b1c1f]'"
            >
              <MilSymbolCanvas v-if="form.sidc20" :sidc="form.sidc20" :size="36" />
              <div
                v-else
                class="h-10 w-12 rounded-sm border-2"
                :style="{
                  backgroundColor: form.vectorStyle.fillColor,
                  borderColor: form.vectorStyle.strokeColor,
                  opacity: form.vectorStyle.opacity,
                }"
              />
            </div>

            <div class="min-w-0 flex-1 space-y-2.5">
              <div>
                <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'SIDC (необовʼязково)' : 'Optional 20-Digit SIDC' }}
                </label>
                <input
                  :value="form.sidc20 ?? ''"
                  type="text"
                  maxlength="20"
                  class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] placeholder:text-[#656c78] focus:outline-none"
                  :placeholder="locale === 'uk' ? 'Не задано (векторний контур)' : 'None (vector footprint)'"
                  @input="form.sidc20 = ($event.target as HTMLInputElement).value.trim() || null"
                />
              </div>

              <div class="grid grid-cols-3 gap-2">
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Заливка' : 'Fill' }}
                  </label>
                  <div class="flex items-center gap-1">
                    <input
                      v-model="form.vectorStyle.fillColor"
                      type="color"
                      class="h-7 w-7 shrink-0 cursor-pointer rounded border border-[#363b43] bg-[#1b1c1f] p-0.5"
                    />
                    <input
                      v-model="form.vectorStyle.fillColor"
                      type="text"
                      class="h-7 min-w-0 flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 font-mono text-[10px] text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Контур' : 'Stroke' }}
                  </label>
                  <div class="flex items-center gap-1">
                    <input
                      v-model="form.vectorStyle.strokeColor"
                      type="color"
                      class="h-7 w-7 shrink-0 cursor-pointer rounded border border-[#363b43] bg-[#1b1c1f] p-0.5"
                    />
                    <input
                      v-model="form.vectorStyle.strokeColor"
                      type="text"
                      class="h-7 min-w-0 flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 font-mono text-[10px] text-[#e2e5ea] focus:outline-none"
                    />
                  </div>
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Прозорість' : 'Opacity' }}
                    <span class="font-mono text-[#e2e5ea]">
                      {{ Math.round(form.vectorStyle.opacity * 100) }}%
                    </span>
                  </label>
                  <input
                    v-model.number="form.vectorStyle.opacity"
                    type="range"
                    min="0"
                    max="1"
                    step="0.05"
                    class="mt-1.5 w-full accent-[#6384a8]"
                  />
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- 3D Model & Material Preset -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? '3D Модель (.glb) та Текстура' : '3D Model (.glb) & Material Preset' }}
          </div>

          <div class="flex items-start gap-3">
            <div
              class="flex h-20 w-20 shrink-0 items-center justify-center overflow-hidden rounded border border-[#363b43] bg-[#1b1c1f]"
            >
              <AuthorizedImage
                v-if="selectedModel?.thumbnailUrl"
                :src="selectedModel.thumbnailUrl"
                :cache-key="selectedModel.updatedAt"
                :alt="selectedModel.name"
              >
                <Box :size="22" class="text-[#555c68]" />
              </AuthorizedImage>
              <Box v-else :size="22" class="text-[#555c68]" />
            </div>

            <div class="min-w-0 flex-1 space-y-2.5">
              <div>
                <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? '3D Модель зі Студії асетів' : '3D Model Asset' }}
                </label>
                <select
                  :value="form.defaultAssetId ?? ''"
                  class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  @change="handleModelChange"
                >
                  <option value="">
                    {{ locale === 'uk' ? '— Процедурна коробка / Без .glb —' : '— Procedural box / No .glb —' }}
                  </option>
                  <option v-for="m in assetStore.models" :key="m.id" :value="m.id">
                    {{ m.name }} [{{ m.category }} · {{ m.damageState }}]
                  </option>
                </select>
              </div>

              <div>
                <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Пресет матеріалів / текстур' : 'Material Preset' }}
                </label>
                <select
                  :value="form.defaultMaterialId ?? ''"
                  :disabled="!form.defaultAssetId || loadingPresets"
                  class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] disabled:opacity-45 focus:outline-none"
                  @change="handleMaterialChange"
                >
                  <option value="">
                    {{
                      loadingPresets
                        ? locale === 'uk'
                          ? 'Завантаження...'
                          : 'Loading...'
                        : locale === 'uk'
                          ? '— Базовий матеріал .glb —'
                          : '— Default .glb material —'
                    }}
                  </option>
                  <option v-for="p in modelPresets" :key="p.id" :value="p.id">
                    {{ p.name }}{{ p.isDefault ? ' ★' : '' }}
                  </option>
                </select>
              </div>
            </div>
          </div>
        </section>
      </div>

      <!-- Physics, LOS, Protection & OSM Auto-Mapping -->
      <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
        <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
          {{
            locale === 'uk'
              ? 'Фізика, 3D LOS, прохідність та укриття'
              : 'Physics, 3D LOS, Passability & Cover'
          }}
        </div>

        <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Висота (м)' : 'Height (m)' }}
            </label>
            <input
              v-model.number="form.physics.heightM"
              type="number"
              step="0.5"
              min="0"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Ширина (м)' : 'Width (m)' }}
            </label>
            <input
              v-model.number="form.physics.widthM"
              type="number"
              step="0.5"
              min="0"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Довжина (м)' : 'Length (m)' }}
            </label>
            <input
              v-model.number="form.physics.lengthM"
              type="number"
              step="0.5"
              min="0"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Прохідність' : 'Passability' }}
            </label>
            <select
              v-model="form.physics.passability"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
            >
              <option v-for="p in PASSABILITY_TYPES" :key="p" :value="p">
                {{ getBilingualLabel(PASSABILITY_LABELS, p, locale) }}
              </option>
            </select>
          </div>

          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Захист (мм RHA)' : 'Protection (mm RHA)' }}
            </label>
            <input
              v-model.number="form.physics.protectionRhaMm"
              type="number"
              min="0"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Міцність (Max HP)' : 'Max HP' }}
            </label>
            <input
              v-model.number="form.physics.maxHp"
              type="number"
              min="1"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Вантаж. мосту (т)' : 'Bridge Capacity (tons)' }}
            </label>
            <input
              v-model.number="form.physics.bridgeCapacityTons"
              type="number"
              min="0"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Місткість гарнізону (осіб)' : 'Garrison Capacity' }}
            </label>
            <input
              v-model.number="form.physics.garrisonCapacity"
              type="number"
              min="0"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
            />
          </div>
        </div>

        <!-- Sliders + Flags -->
        <div class="mt-4 grid grid-cols-1 gap-4 border-t border-[#2c3037] pt-3 md:grid-cols-3">
          <div>
            <div class="mb-1 flex items-center justify-between text-[11px]">
              <span class="text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Непрозорість для LOS' : 'LOS Opacity' }}
              </span>
              <span class="font-mono text-[#e2e5ea]">
                {{ Math.round(form.physics.losOpacity * 100) }}%
              </span>
            </div>
            <input
              v-model.number="form.physics.losOpacity"
              type="range"
              min="0"
              max="1"
              step="0.05"
              class="w-full accent-[#6384a8]"
            />
          </div>
          <div>
            <div class="mb-1 flex items-center justify-between text-[11px]">
              <span class="text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Рівень укриття (Cover)' : 'Cover Level' }}
              </span>
              <span class="font-mono text-[#e2e5ea]">
                {{ Math.round(form.physics.coverLevel * 100) }}%
              </span>
            </div>
            <input
              v-model.number="form.physics.coverLevel"
              type="range"
              min="0"
              max="1"
              step="0.05"
              class="w-full accent-[#6384a8]"
            />
          </div>
          <div class="flex flex-col justify-center gap-2">
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="form.physics.blocksLos"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Блокує лінію видимості (3D LOS)' : 'Blocks Line of Sight (3D LOS)' }}</span>
            </label>
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="form.physics.destructible"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Руйнівний обʼєкт' : 'Destructible object' }}</span>
            </label>
          </div>
        </div>

        <!-- OSM Auto-Mapping Tags -->
        <div class="mt-4 border-t border-[#2c3037] pt-3">
          <label class="mb-1 block text-[11px] text-[#a1a7b3]">
            {{
              locale === 'uk'
                ? 'Правила зіставлення OpenStreetMap (OSM теги через кому, для автоімпорту карт)'
                : 'OpenStreetMap Auto-Mapping Tag Rules (comma-separated, for Map Studio OSM import)'
            }}
          </label>
          <input
            v-model="osmTagsRaw"
            type="text"
            class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 font-mono text-xs text-[#e2e5ea] placeholder:text-[#656c78] focus:outline-none"
            placeholder="building=yes, man_made=tower, barrier=checkpoint"
          />
          <div v-if="parsedOsmTags.length > 0" class="mt-2 flex flex-wrap gap-1.5">
            <span
              v-for="tag in parsedOsmTags"
              :key="tag"
              class="rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 py-0.5 font-mono text-[10px] text-[#a1a7b3]"
            >
              {{ tag }}
            </span>
          </div>
        </div>
      </section>
    </div>

    <App6PickerModal
      v-model="pickerOpen"
      :initial-sidc="form.sidc20 ?? undefined"
      @select="handlePickerSelect"
    />
  </form>
</template>
