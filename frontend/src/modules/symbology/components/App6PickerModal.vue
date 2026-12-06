<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Check, Library, Search, SlidersHorizontal, X } from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import {
  formatMilStdEntityName,
  getCatalogForStandard,
  useSymbologyStore,
} from '../store/symbologyStore'
import type { SavedSymbol, SymbolSelectionResult, SymbologyStandard } from '../types/symbology'
import {
  DEFAULT_SIDC,
  getMainIconCode,
  parseSidc20,
  sanitizeAmplifierRecord,
  sanitizeSidc20,
  SYMBOL_CATEGORY_OPTIONS,
} from '../utils/sidcCodec'
import App6BuilderPanel from './App6BuilderPanel.vue'
import MilSymbolCanvas from './MilSymbolCanvas.vue'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    initialSidc?: string
    initialStandard?: SymbologyStandard
    initialAmplifiers?: Record<string, string>
    title?: string
  }>(),
  {
    initialSidc: DEFAULT_SIDC,
    initialStandard: 'APP6',
    initialAmplifiers: () => ({}),
    title: undefined,
  },
)

const emit = defineEmits<{
  'update:modelValue': [open: boolean]
  select: [result: SymbolSelectionResult]
}>()

const { locale } = useI18n()
const store = useSymbologyStore()

const activeMode = ref<'library' | 'builder'>('library')
const workingSidc = ref<string>(sanitizeSidc20(props.initialSidc))
const workingStandard = ref<SymbologyStandard>(props.initialStandard)
const workingAmplifiers = ref<Record<string, string>>({ ...props.initialAmplifiers })
const chosenLabel = ref<string>('')

const libraryQuery = ref('')
const libraryCategory = ref('')

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      workingSidc.value = sanitizeSidc20(props.initialSidc)
      workingStandard.value = props.initialStandard
      workingAmplifiers.value = sanitizeAmplifierRecord(props.initialAmplifiers)
      chosenLabel.value = ''
      void store.ensureLoaded()
    }
  },
)

const filteredSaved = computed<SavedSymbol[]>(() => {
  const q = libraryQuery.value.trim().toLowerCase()
  const cat = libraryCategory.value
  return store.savedSymbols.filter((sym) => {
    if (cat && sym.category !== cat) return false
    if (!q) return true
    const hay = `${sym.name} ${sym.sidc20} ${sym.tags.join(' ')} ${sym.notes ?? ''}`.toLowerCase()
    return hay.includes(q)
  })
})

const resolvedLabel = computed<string>(() => {
  if (chosenLabel.value) return chosenLabel.value
  const parsed = parseSidc20(workingSidc.value)
  const code = getMainIconCode(parsed)
  const cat = getCatalogForStandard(workingStandard.value)
  const found = (cat[parsed.symbolSet]?.['main icon'] ?? []).find((i) => i.code === code)
  const fallback = found ? formatMilStdEntityName(found) : workingSidc.value
  return store.translate('ENTITY', parsed.symbolSet, code, fallback, locale.value)
})

function pickFromLibrary(sym: SavedSymbol, confirmImmediately = false): void {
  workingSidc.value = sym.sidc20
  workingStandard.value = sym.standard
  workingAmplifiers.value = { ...sym.amplifiers }
  chosenLabel.value = sym.name
  if (confirmImmediately) {
    confirmSelection()
  }
}

function confirmSelection(): void {
  emit('select', {
    sidc20: sanitizeSidc20(workingSidc.value),
    standard: workingStandard.value,
    amplifiers: sanitizeAmplifierRecord(workingAmplifiers.value),
    label: resolvedLabel.value,
  })
  closeModal()
}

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
</script>

<template>
  <Teleport to="body">
    <div
      v-if="modelValue"
      class="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4"
      @click.self="closeModal()"
    >
      <div
        class="flex h-[84vh] w-full max-w-5xl flex-col overflow-hidden rounded border border-[#414650] bg-[#1b1c1f] text-[#e2e5ea] shadow-2xl"
      >
        <!-- Modal Header -->
        <div
          class="flex h-10 shrink-0 items-center justify-between border-b border-[#32363d] bg-[#212327] px-3"
        >
          <div class="flex items-center gap-3">
            <h3 class="text-xs font-semibold text-[#e2e5ea]">
              {{
                title ??
                (locale === 'uk'
                  ? 'Вибір позначки NATO APP-6D'
                  : 'Select NATO APP-6D Symbol')
              }}
            </h3>
            <div class="inline-flex rounded border border-[#32363d] bg-[#1b1c1f] p-0.5">
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2.5 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  activeMode === 'library'
                    ? 'bg-[#2e3238] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="activeMode = 'library'"
              >
                <Library :size="12" />
                <span>{{ locale === 'uk' ? 'Бібліотека' : 'Library' }} ({{ store.savedSymbols.length }})</span>
              </button>
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2.5 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  activeMode === 'builder'
                    ? 'bg-[#2e3238] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="activeMode = 'builder'"
              >
                <SlidersHorizontal :size="12" />
                <span>{{ locale === 'uk' ? 'Конструктор SIDC' : 'SIDC Builder' }}</span>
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

        <!-- Modal Body -->
        <div class="min-h-0 flex-1 overflow-hidden">
          <!-- Library Quick Picker -->
          <div v-if="activeMode === 'library'" class="flex h-full flex-col">
            <div class="flex shrink-0 flex-wrap items-center gap-2 border-b border-[#32363d] bg-[#1f2126] p-3">
              <div class="relative flex-1 min-w-[200px]">
                <Search
                  :size="13"
                  class="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-[#707784]"
                />
                <input
                  v-model="libraryQuery"
                  type="text"
                  class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-8 pr-2 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:border-[#555c68] focus:outline-none"
                  :placeholder="
                    locale === 'uk'
                      ? 'Пошук за назвою, тегом або SIDC...'
                      : 'Filter by name, tag, or SIDC...'
                  "
                />
              </div>
              <select
                v-model="libraryCategory"
                class="h-8 rounded border border-[#363b43] bg-[#1b1c1f] pl-2.5 pr-7 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option value="">{{ locale === 'uk' ? 'Усі категорії' : 'All categories' }}</option>
                <option v-for="cat in SYMBOL_CATEGORY_OPTIONS" :key="cat.code" :value="cat.code">
                  {{ locale === 'uk' ? cat.labelUk : cat.labelEn }}
                </option>
              </select>
            </div>

            <div class="min-h-0 flex-1 overflow-y-auto p-3">
              <div
                v-if="filteredSaved.length === 0"
                class="py-10 text-center text-xs text-[#7c8390]"
              >
                {{ locale === 'uk' ? 'Збережених позначок не знайдено' : 'No saved symbols found' }}
              </div>
              <div class="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
                <button
                  v-for="sym in filteredSaved"
                  :key="sym.id"
                  type="button"
                  class="flex items-center gap-3 rounded border p-2.5 text-left transition-colors"
                  :class="
                    workingSidc === sym.sidc20 && chosenLabel === sym.name
                      ? 'border-[#5a6270] bg-[#2a2e35]'
                      : 'border-[#32363d] bg-[#212327] hover:bg-[#272a2f]'
                  "
                  @click="pickFromLibrary(sym, false)"
                  @dblclick="pickFromLibrary(sym, true)"
                >
                  <div
                    class="flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded bg-[#cfd4dc] p-1"
                  >
                    <MilSymbolCanvas
                      :sidc="sym.sidc20"
                      :size="22"
                      :amplifiers="sym.amplifiers"
                    />
                  </div>
                  <div class="min-w-0 flex-1">
                    <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ sym.name }}</div>
                    <div class="mt-0.5 font-mono text-[10px] text-[#8c93a0]">{{ sym.sidc20 }}</div>
                    <div v-if="sym.tags.length > 0" class="mt-1 flex flex-wrap gap-1">
                      <span
                        v-for="tag in sym.tags.slice(0, 3)"
                        :key="tag"
                        class="rounded bg-[#1b1c1f] px-1 py-0.2 text-[9px] text-[#8c93a0]"
                      >
                        {{ tag }}
                      </span>
                    </div>
                  </div>
                </button>
              </div>
            </div>
          </div>

          <!-- Full Builder Mode -->
          <App6BuilderPanel
            v-else
            :model-value="workingSidc"
            :standard="workingStandard"
            :amplifiers="workingAmplifiers"
            :show-save-form="false"
            :compact="true"
            @update:model-value="workingSidc = $event; chosenLabel = ''"
            @update:standard="workingStandard = $event"
            @update:amplifiers="workingAmplifiers = $event"
          />
        </div>

        <!-- Modal Footer -->
        <div
          class="flex shrink-0 items-center justify-between gap-3 border-t border-[#32363d] bg-[#212327] px-3 py-2"
        >
          <div class="flex min-w-0 items-center gap-2.5">
            <div class="flex h-9 w-9 shrink-0 items-center justify-center rounded bg-[#cfd4dc]">
              <MilSymbolCanvas
                :sidc="workingSidc"
                :size="22"
                :amplifiers="workingAmplifiers"
              />
            </div>
            <div class="min-w-0">
              <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ resolvedLabel }}</div>
              <div class="font-mono text-[10px] text-[#8c93a0]">
                {{ workingStandard }} · {{ workingSidc }}
              </div>
            </div>
          </div>

          <div class="flex shrink-0 items-center gap-2">
            <button
              type="button"
              class="h-8 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#a1a7b3] hover:bg-[#32363d]"
              @click="closeModal()"
            >
              {{ locale === 'uk' ? 'Скасувати' : 'Cancel' }}
            </button>
            <button
              type="button"
              class="inline-flex h-8 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3.5 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b]"
              @click="confirmSelection()"
            >
              <Check :size="13" />
              <span>{{ locale === 'uk' ? 'Обрати позначку' : 'Select Symbol' }}</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>
