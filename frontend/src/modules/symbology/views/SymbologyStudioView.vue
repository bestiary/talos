<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  BookOpen,
  Edit3,
  ExternalLink,
  RefreshCw,
  Search,
  Trash2,
} from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { useAuthStore } from '@/modules/iam/store/authStore'
import App6BuilderPanel from '../components/App6BuilderPanel.vue'
import App6PickerModal from '../components/App6PickerModal.vue'
import MilSymbolCanvas from '../components/MilSymbolCanvas.vue'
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
  SYMBOL_CATEGORY_OPTIONS,
} from '../utils/sidcCodec'

const { locale } = useI18n()
const auth = useAuthStore()
const store = useSymbologyStore()

const activeSidc = ref<string>(DEFAULT_SIDC)
const activeStandard = ref<SymbologyStandard>('APP6')
const activeAmplifiers = ref<Record<string, string>>({})
const editingSymbol = ref<SavedSymbol | null>(null)

// Library filters
const libSearch = ref('')
const libCategory = ref('')
const feedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

// Picker modal test state
const pickerOpen = ref(false)
const lastPickerSelection = ref<SymbolSelectionResult | null>(null)

// UA Dictionary quick editor (ADMIN / EXCON)
const showDictEditor = ref(false)
const dictNameUk = ref('')
const dictKeywordsUk = ref('')
const dictSaving = ref(false)

const canManageDict = computed(
  () => auth.activeRole === 'ADMIN' || auth.activeRole === 'EXCON',
)

const filteredSymbols = computed<SavedSymbol[]>(() => {
  const q = libSearch.value.trim().toLowerCase()
  const cat = libCategory.value
  return store.savedSymbols.filter((sym) => {
    if (cat && sym.category !== cat) return false
    if (!q) return true
    const hay = `${sym.name} ${sym.sidc20} ${sym.tags.join(' ')} ${sym.notes ?? ''}`.toLowerCase()
    return hay.includes(q)
  })
})

function notify(type: 'ok' | 'err', text: string): void {
  feedback.value = { type, text }
  window.setTimeout(() => {
    if (feedback.value?.text === text) {
      feedback.value = null
    }
  }, 4000)
}

function canEditOrDelete(sym: SavedSymbol): boolean {
  if (sym.systemPreset) return auth.activeRole === 'ADMIN'
  if (auth.activeRole === 'ADMIN' || auth.activeRole === 'EXCON') return true
  return sym.ownerId !== null && sym.ownerId === auth.actor?.userId
}

function loadSymbolIntoBuilder(sym: SavedSymbol, startEditing = false): void {
  activeSidc.value = sym.sidc20
  activeStandard.value = sym.standard
  activeAmplifiers.value = { ...sym.amplifiers }
  editingSymbol.value = startEditing ? sym : null
}

async function handleDeleteSymbol(sym: SavedSymbol): Promise<void> {
  try {
    await store.deleteSymbol(sym.id)
    if (editingSymbol.value?.id === sym.id) {
      editingSymbol.value = null
    }
    notify('ok', locale.value === 'uk' ? `Видалено: ${sym.name}` : `Deleted: ${sym.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete failed')
  }
}

function handleBuilderSaved(sym: SavedSymbol): void {
  editingSymbol.value = null
  notify('ok', locale.value === 'uk' ? `Бібліотеку оновлено: ${sym.name}` : `Library updated: ${sym.name}`)
}

function handlePickerSelect(result: SymbolSelectionResult): void {
  lastPickerSelection.value = result
  activeSidc.value = result.sidc20
  activeStandard.value = result.standard
  activeAmplifiers.value = { ...result.amplifiers }
}

function openDictEditorForCurrent(): void {
  const parsed = parseSidc20(activeSidc.value)
  const code = getMainIconCode(parsed)
  const existing = store.findTranslation('ENTITY', parsed.symbolSet, code)
  dictNameUk.value = existing?.nameUk ?? ''
  dictKeywordsUk.value = existing?.keywordsUk ?? ''
  showDictEditor.value = !showDictEditor.value
}

async function saveCurrentEntityTranslation(): Promise<void> {
  const parsed = parseSidc20(activeSidc.value)
  const code = getMainIconCode(parsed)
  const cat = getCatalogForStandard(activeStandard.value)
  const found = (cat[parsed.symbolSet]?.['main icon'] ?? []).find((i) => i.code === code)
  const nameEn = found ? formatMilStdEntityName(found) : code
  if (!dictNameUk.value.trim()) return

  dictSaving.value = true
  try {
    await store.upsertTranslation({
      scope: 'ENTITY',
      symbolSet: parsed.symbolSet,
      code,
      nameUk: dictNameUk.value.trim(),
      nameEn,
      keywordsUk: dictKeywordsUk.value.trim(),
    })
    showDictEditor.value = false
    notify(
      'ok',
      locale.value === 'uk'
        ? `Переклад збережено (${parsed.symbolSet}:${code})`
        : `Translation saved (${parsed.symbolSet}:${code})`,
    )
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Failed to save translation')
  } finally {
    dictSaving.value = false
  }
}

async function refreshLibrary(): Promise<void> {
  await Promise.all([store.fetchSymbols(), store.fetchTranslations(true)])
}

onMounted(() => {
  void store.ensureLoaded()
})
</script>

<template>
  <div class="flex h-full min-h-0 flex-col bg-[#1b1c1f] text-[#e2e5ea]">
    <!-- Feedback Banner -->
    <div
      v-if="feedback"
      class="shrink-0 border-b px-3 py-1.5 text-xs"
      :class="
        feedback.type === 'ok'
          ? 'border-[#33463a] bg-[#212b25] text-[#9fc5ae]'
          : 'border-[#5c3d3f] bg-[#2c2224] text-[#d6a2a2]'
      "
    >
      {{ feedback.text }}
    </div>

    <!-- Main Split Layout -->
    <div class="flex min-h-0 flex-1 flex-col lg:flex-row">
      <!-- Left/Center: APP-6D Builder -->
      <div class="flex min-h-0 min-w-0 flex-1 flex-col">
        <!-- Quick utility strip for Picker test & UA Dictionary -->
        <div
          class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#1f2126] px-3 py-1.5 text-[11px]"
        >
          <div class="flex items-center gap-2 text-[#8c93a0]">
            <span>NATO APP-6D / MIL-STD-2525D</span>
            <span v-if="lastPickerSelection" class="font-mono text-[10px] text-[#9fc5ae]">
              · Picker: {{ lastPickerSelection.label }} ({{ lastPickerSelection.sidc20 }})
            </span>
          </div>

          <div class="flex items-center gap-1.5">
            <button
              v-if="canManageDict"
              type="button"
              class="inline-flex h-6 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#c4c9d1] hover:bg-[#32363d]"
              @click="openDictEditorForCurrent()"
            >
              <BookOpen :size="11" />
              <span>{{ locale === 'uk' ? 'UA-словник сутності' : 'UA Dictionary' }}</span>
            </button>
            <button
              type="button"
              class="inline-flex h-6 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#c4c9d1] hover:bg-[#32363d]"
              @click="pickerOpen = true"
            >
              <ExternalLink :size="11" />
              <span>{{ locale === 'uk' ? 'Вікно вибору (Picker)' : 'Test Picker Modal' }}</span>
            </button>
          </div>
        </div>

        <!-- Inline UA Dictionary Quick Editor -->
        <form
          v-if="showDictEditor && canManageDict"
          class="flex shrink-0 flex-wrap items-center gap-2 border-b border-[#32363d] bg-[#24272d] px-3 py-2 text-xs"
          @submit.prevent="saveCurrentEntityTranslation()"
        >
          <span class="font-mono text-[11px] text-[#8c93a0]">
            ENTITY {{ parseSidc20(activeSidc).symbolSet }}:{{ getMainIconCode(parseSidc20(activeSidc)) }}
          </span>
          <input
            v-model="dictNameUk"
            type="text"
            required
            class="h-7 min-w-[180px] flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
            :placeholder="locale === 'uk' ? 'Українська назва сутності' : 'Ukrainian entity name'"
          />
          <input
            v-model="dictKeywordsUk"
            type="text"
            class="h-7 min-w-[160px] flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
            :placeholder="locale === 'uk' ? 'Ключові слова пошуку' : 'Ukrainian search keywords'"
          />
          <button
            type="submit"
            :disabled="dictSaving"
            class="h-7 rounded border border-[#454b56] bg-[#32363d] px-2.5 text-xs text-[#e2e5ea] hover:bg-[#3c414b]"
          >
            {{ locale === 'uk' ? 'Зберегти переклад' : 'Save' }}
          </button>
        </form>

        <div class="min-h-0 flex-1">
          <App6BuilderPanel
            v-model="activeSidc"
            v-model:standard="activeStandard"
            v-model:amplifiers="activeAmplifiers"
            :editing-symbol="editingSymbol"
            @saved="handleBuilderSaved"
            @cancel-edit="editingSymbol = null"
          />
        </div>
      </div>

      <!-- Right Sidebar: Saved PostgreSQL Library -->
      <aside
        class="flex h-72 shrink-0 flex-col border-t border-[#32363d] bg-[#212327] lg:h-full lg:w-88 lg:border-l lg:border-t-0"
      >
        <div class="flex shrink-0 items-center justify-between border-b border-[#32363d] px-3 py-2">
          <div class="flex items-center gap-2">
            <span class="text-xs font-semibold text-[#e2e5ea]">
              {{ locale === 'uk' ? 'Бібліотека позначок' : 'Saved Library' }}
            </span>
            <span class="rounded bg-[#2c3037] px-1.5 py-0.5 font-mono text-[10px] text-[#a1a7b3]">
              {{ filteredSymbols.length }}
            </span>
          </div>
          <button
            type="button"
            class="flex h-6 w-6 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            :title="locale === 'uk' ? 'Оновити' : 'Refresh'"
            @click="refreshLibrary()"
          >
            <RefreshCw :size="11" :class="{ 'animate-spin': store.loading }" />
          </button>
        </div>

        <!-- Library Filters -->
        <div class="shrink-0 space-y-1.5 border-b border-[#32363d] p-2.5">
          <div class="relative">
            <Search
              :size="12"
              class="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-[#707784]"
            />
            <input
              v-model="libSearch"
              type="text"
              class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-7 pr-2 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:border-[#555c68] focus:outline-none"
              :placeholder="locale === 'uk' ? 'Фільтр бібліотеки...' : 'Filter library...'"
            />
          </div>
          <select
            v-model="libCategory"
            class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
          >
            <option value="">{{ locale === 'uk' ? 'Усі категорії' : 'All categories' }}</option>
            <option v-for="cat in SYMBOL_CATEGORY_OPTIONS" :key="cat.code" :value="cat.code">
              {{ locale === 'uk' ? cat.labelUk : cat.labelEn }}
            </option>
          </select>
        </div>

        <!-- Symbol List -->
        <div class="min-h-0 flex-1 space-y-1.5 overflow-y-auto p-2">
          <div
            v-if="filteredSymbols.length === 0"
            class="py-8 text-center text-xs text-[#7c8390]"
          >
            {{ locale === 'uk' ? 'Позначок не знайдено' : 'No saved symbols' }}
          </div>

          <div
            v-for="sym in filteredSymbols"
            :key="sym.id"
            class="group flex cursor-pointer items-start gap-2.5 rounded border p-2 transition-colors"
            :class="
              editingSymbol?.id === sym.id
                ? 'border-[#555c68] bg-[#2c3037]'
                : 'border-[#2e3239] bg-[#1d1f23] hover:border-[#3e434d] hover:bg-[#25282e]'
            "
            @click="loadSymbolIntoBuilder(sym, false)"
          >
            <div
              class="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded bg-[#cfd4dc] p-1"
            >
              <MilSymbolCanvas :sidc="sym.sidc20" :size="20" :amplifiers="sym.amplifiers" />
            </div>

            <div class="min-w-0 flex-1">
              <div class="flex items-start justify-between gap-1">
                <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ sym.name }}</div>
                <span
                  v-if="sym.systemPreset"
                  class="shrink-0 rounded bg-[#2c3037] px-1 py-0.2 font-mono text-[9px] text-[#8c93a0]"
                >
                  SYS
                </span>
              </div>
              <div class="mt-0.5 font-mono text-[10px] text-[#7c8390]">{{ sym.sidc20 }}</div>
              <div v-if="sym.tags.length > 0" class="mt-1 flex flex-wrap gap-1">
                <span
                  v-for="tag in sym.tags.slice(0, 4)"
                  :key="tag"
                  class="rounded bg-[#272a2f] px-1 py-0.2 text-[9px] text-[#9ca3af]"
                >
                  {{ tag }}
                </span>
              </div>
            </div>

            <div
              v-if="canEditOrDelete(sym)"
              class="flex shrink-0 flex-col gap-1 opacity-75 group-hover:opacity-100"
              @click.stop
            >
              <button
                type="button"
                class="flex h-6 w-6 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                :title="locale === 'uk' ? 'Редагувати' : 'Edit'"
                @click="loadSymbolIntoBuilder(sym, true)"
              >
                <Edit3 :size="11" />
              </button>
              <button
                type="button"
                class="flex h-6 w-6 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c]"
                :title="locale === 'uk' ? 'Видалити' : 'Delete'"
                @click="handleDeleteSymbol(sym)"
              >
                <Trash2 :size="11" />
              </button>
            </div>
          </div>
        </div>
      </aside>
    </div>

    <!-- Reusable Picker Modal -->
    <App6PickerModal
      v-model="pickerOpen"
      :initial-sidc="activeSidc"
      :initial-standard="activeStandard"
      :initial-amplifiers="activeAmplifiers"
      @select="handlePickerSelect"
    />
  </div>
</template>
