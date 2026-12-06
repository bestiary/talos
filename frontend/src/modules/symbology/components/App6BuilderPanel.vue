<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  Check,
  Copy,
  Download,
  Image as ImageIcon,
  RotateCcw,
  Save,
  Search,
  SlidersHorizontal,
  Tag,
  X,
} from 'lucide-vue-next'
import ms from 'milsymbol'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { useAuthStore } from '@/modules/iam/store/authStore'
import { symbologyApi } from '../api/symbologyApi'
import {
  formatMilStdEntityName,
  getCatalogForStandard,
  useSymbologyStore,
} from '../store/symbologyStore'
import type {
  EntitySearchHit,
  SavedSymbol,
  SidcParts,
  SymbologyStandard,
} from '../types/symbology'
import {
  applyMainIconCode,
  buildSidc20,
  CONTEXT_OPTIONS,
  DEFAULT_SIDC,
  escapeHtml,
  getAmplifierGroupForSymbolSet,
  getAmplifiersForSymbolSet,
  getMainIconCode,
  HQTFD_OPTIONS,
  isValidSidc20,
  KNOWN_SYMBOL_SET_CODES,
  parseSidc20,
  sanitizeAmplifierRecord,
  sanitizeSidc20,
  STANDARD_IDENTITY_OPTIONS,
  STATUS_OPTIONS,
  SYMBOL_CATEGORY_OPTIONS,
} from '../utils/sidcCodec'
import MilSymbolCanvas from './MilSymbolCanvas.vue'

const props = withDefaults(
  defineProps<{
    modelValue: string
    standard?: SymbologyStandard
    amplifiers?: Record<string, string>
    showSaveForm?: boolean
    editingSymbol?: SavedSymbol | null
    compact?: boolean
  }>(),
  {
    standard: 'APP6',
    amplifiers: () => ({}),
    showSaveForm: true,
    editingSymbol: null,
    compact: false,
  },
)

const emit = defineEmits<{
  'update:modelValue': [sidc: string]
  'update:standard': [standard: SymbologyStandard]
  'update:amplifiers': [amplifiers: Record<string, string>]
  saved: [symbol: SavedSymbol]
  cancelEdit: []
}>()

const { locale } = useI18n()
const auth = useAuthStore()
const store = useSymbologyStore()

const activeSection = ref<'code' | 'amplifiers' | 'save'>('code')
const parts = ref<SidcParts>(parseSidc20(props.modelValue))
const localStandard = ref<SymbologyStandard>(props.standard)
const localAmplifiers = ref<Record<string, string>>({ ...props.amplifiers })
const manualSidcInput = ref<string>(sanitizeSidc20(props.modelValue))
const simpleStatusModifier = ref(false)
const lightBackdrop = ref(true)

// Search across milstd entities
const searchQuery = ref('')
const searchDropdownOpen = ref(false)
const iconFilterText = ref('')

// Copy & validation feedback
const copied = ref(false)
const validationState = ref<'idle' | 'valid' | 'invalid'>('valid')
const validationMessage = ref('')

// Save form state
const saveName = ref('')
const saveCategory = ref('TACTICAL_BLUE')
const saveTagsRaw = ref('')
const saveNotes = ref('')
const saveAsPreset = ref(false)
const saving = ref(false)
const saveFeedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

const isAdmin = computed(() => auth.activeRole === 'ADMIN')

const currentSidc = computed<string>(() => buildSidc20(parts.value))
const currentCatalog = computed(() => getCatalogForStandard(localStandard.value))
const currentSymbolSetObj = computed(() => currentCatalog.value[parts.value.symbolSet])

const formattedSidcGroups = computed<string[]>(() => {
  const s = currentSidc.value
  return [
    s.slice(0, 2),
    s.slice(2, 3),
    s.slice(3, 4),
    s.slice(4, 6),
    s.slice(6, 7),
    s.slice(7, 8),
    s.slice(8, 10),
    s.slice(10, 16),
    s.slice(16, 18),
    s.slice(18, 20),
  ]
})

const symbolSetOptions = computed(() => {
  const catalog = currentCatalog.value
  return KNOWN_SYMBOL_SET_CODES.filter((code) => Boolean(catalog[code])).map((code) => {
    const fallbackEn = catalog[code]?.name ?? code
    return {
      code,
      label: store.translate('SYMBOL_SET', '', code, fallbackEn, locale.value),
    }
  })
})

const amplifierGroup = computed(() => getAmplifierGroupForSymbolSet(parts.value.symbolSet))

const mainIconOptions = computed(() => {
  const icons = currentSymbolSetObj.value?.['main icon'] ?? []
  const filter = iconFilterText.value.trim().toLowerCase()
  const mapped = icons
    .filter((i) => typeof i.code === 'string' && i.code.length === 6)
    .map((icon) => {
      const enName = formatMilStdEntityName(icon)
      const tr = store.findTranslation('ENTITY', parts.value.symbolSet, icon.code)
      const label = locale.value === 'uk' ? tr?.nameUk || enName : enName
      const secondary = locale.value === 'uk' && tr?.nameUk ? enName : tr?.nameUk ?? ''
      const keywords = tr?.keywordsUk ?? ''
      return {
        code: icon.code,
        label,
        secondary,
        searchable: `${icon.code} ${label} ${secondary} ${keywords}`.toLowerCase(),
      }
    })
  if (!filter) return mapped
  return mapped.filter((item) => item.searchable.includes(filter))
})

const modifierOneOptions = computed(() => {
  const mods = currentSymbolSetObj.value?.['modifier 1'] ?? []
  const list = mods.map((m) => ({
    code: m.code,
    label: store.translate('MODIFIER_1', parts.value.symbolSet, m.code, m.modifier, locale.value),
  }))
  if (!list.some((m) => m.code === '00')) {
    list.unshift({
      code: '00',
      label: locale.value === 'uk' ? 'Не вказано' : 'Unspecified',
    })
  }
  return list
})

const modifierTwoOptions = computed(() => {
  const mods = currentSymbolSetObj.value?.['modifier 2'] ?? []
  const list = mods.map((m) => ({
    code: m.code,
    label: store.translate('MODIFIER_2', parts.value.symbolSet, m.code, m.modifier, locale.value),
  }))
  if (!list.some((m) => m.code === '00')) {
    list.unshift({
      code: '00',
      label: locale.value === 'uk' ? 'Не вказано' : 'Unspecified',
    })
  }
  return list
})

const applicableAmplifiers = computed(() => getAmplifiersForSymbolSet(parts.value.symbolSet))

const activeAmplifierCount = computed(
  () => Object.values(localAmplifiers.value).filter((v) => v && v.trim().length > 0).length,
)

const currentEntityLabel = computed<string>(() => {
  const code = getMainIconCode(parts.value)
  const found = (currentSymbolSetObj.value?.['main icon'] ?? []).find((i) => i.code === code)
  const fallbackEn = found ? formatMilStdEntityName(found) : code
  return store.translate('ENTITY', parts.value.symbolSet, code, fallbackEn, locale.value)
})

const searchHits = computed<EntitySearchHit[]>(() => {
  if (!searchQuery.value.trim()) return []
  return store.searchEntities(
    searchQuery.value,
    localStandard.value,
    locale.value,
    parts.value.context,
    parts.value.standardIdentity,
    30,
  )
})

// Sync external props into internal state
watch(
  () => props.modelValue,
  (next) => {
    const clean = sanitizeSidc20(next)
    if (clean !== currentSidc.value) {
      parts.value = parseSidc20(clean)
      manualSidcInput.value = clean
    }
  },
)

watch(
  () => props.standard,
  (next) => {
    if (next && next !== localStandard.value) {
      localStandard.value = next
    }
  },
)

watch(
  () => props.amplifiers,
  (next) => {
    const clean = sanitizeAmplifierRecord(next)
    const cur = sanitizeAmplifierRecord(localAmplifiers.value)
    if (JSON.stringify(clean) !== JSON.stringify(cur)) {
      localAmplifiers.value = { ...clean }
    }
  },
  { deep: true },
)

watch(
  () => props.editingSymbol,
  (sym) => {
    if (sym) {
      saveName.value = sym.name
      saveCategory.value = sym.category ?? 'CUSTOM'
      saveTagsRaw.value = sym.tags.join(', ')
      saveNotes.value = sym.notes ?? ''
      saveAsPreset.value = sym.systemPreset
    } else {
      saveName.value = ''
      saveTagsRaw.value = ''
      saveNotes.value = ''
      saveAsPreset.value = false
    }
  },
  { immediate: true },
)

function emitCurrentSidc(): void {
  const code = currentSidc.value
  manualSidcInput.value = code
  validationState.value = isValidSidc20(code) ? 'valid' : 'invalid'
  validationMessage.value = ''
  emit('update:modelValue', code)
}

function updatePart<K extends keyof SidcParts>(key: K, value: SidcParts[K]): void {
  const next: SidcParts = { ...parts.value, [key]: value }
  if (key === 'symbolSet') {
    // Reset incompatible sub-fields when symbol set changes
    const group = getAmplifierGroupForSymbolSet(value)
    if (!group.options.some((opt) => opt.code === next.amplifier)) {
      next.amplifier = '00'
    }
    const icons = currentCatalog.value[value]?.['main icon'] ?? []
    const currentIcon = getMainIconCode(next)
    if (!icons.some((i) => i.code === currentIcon)) {
      const firstValid = icons.find((i) => i.code && i.code.length === 6)
      const fallbackCode = firstValid?.code ?? '000000'
      Object.assign(next, applyMainIconCode(next, fallbackCode))
    }
    next.modifierOne = '00'
    next.modifierTwo = '00'
    iconFilterText.value = ''
  }
  parts.value = next
  emitCurrentSidc()
}

function updateMainIcon(iconCode: string): void {
  parts.value = applyMainIconCode(parts.value, iconCode)
  emitCurrentSidc()
}

function setStandard(std: SymbologyStandard): void {
  localStandard.value = std
  emit('update:standard', std)
}

function updateAmplifier(key: string, value: string): void {
  const next = { ...localAmplifiers.value }
  if (value.trim().length === 0) {
    delete next[key]
  } else {
    next[key] = value
  }
  localAmplifiers.value = next
  emit('update:amplifiers', sanitizeAmplifierRecord(next))
}

function clearAmplifiers(): void {
  localAmplifiers.value = {}
  emit('update:amplifiers', {})
}

function handleManualSidcApply(): void {
  const raw = manualSidcInput.value.replace(/\D/g, '')
  if (raw.length !== 20 || !isValidSidc20(raw)) {
    validationState.value = 'invalid'
    validationMessage.value =
      locale.value === 'uk'
        ? 'Код SIDC має містити рівно 20 коректних цифр APP-6D'
        : 'SIDC must be exactly 20 valid APP-6D numeric digits'
    return
  }
  parts.value = parseSidc20(raw)
  validationState.value = 'valid'
  validationMessage.value = ''
  emit('update:modelValue', raw)
}

async function validateOnServer(): Promise<void> {
  try {
    await symbologyApi.validateSidc(currentSidc.value)
    validationState.value = 'valid'
    validationMessage.value =
      locale.value === 'uk' ? 'Перевірено сервером: ОК' : 'Server validated: OK'
  } catch (err) {
    validationState.value = 'invalid'
    validationMessage.value =
      err instanceof ApiClientError ? err.message : 'Validation failed'
  }
}

function selectSearchHit(hit: EntitySearchHit): void {
  const next = parseSidc20(currentSidc.value)
  next.symbolSet = hit.symbolSet
  const group = getAmplifierGroupForSymbolSet(hit.symbolSet)
  if (!group.options.some((o) => o.code === next.amplifier)) {
    next.amplifier = '00'
  }
  const withIcon = applyMainIconCode(next, hit.code)
  withIcon.modifierOne = '00'
  withIcon.modifierTwo = '00'
  parts.value = withIcon
  searchQuery.value = ''
  searchDropdownOpen.value = false
  emitCurrentSidc()
}

function resetToDefault(): void {
  parts.value = parseSidc20(DEFAULT_SIDC)
  localAmplifiers.value = {}
  emit('update:amplifiers', {})
  emitCurrentSidc()
}

async function copySidc(): Promise<void> {
  try {
    await navigator.clipboard.writeText(currentSidc.value)
    copied.value = true
    window.setTimeout(() => {
      copied.value = false
    }, 1800)
  } catch {
    // Clipboard fallback silently ignored in restricted contexts
  }
}

function buildEscapedAmplifiers(): Record<string, string> {
  const out: Record<string, string> = {}
  for (const [k, v] of Object.entries(localAmplifiers.value)) {
    if (v && v.trim()) out[k] = escapeHtml(v.trim())
  }
  return out
}

function downloadSvg(): void {
  const sym = new ms.Symbol(
    currentSidc.value,
    { size: 80, simpleStatusModifier: simpleStatusModifier.value },
    buildEscapedAmplifiers(),
  )
  const blob = new Blob([sym.asSVG()], { type: 'image/svg+xml;charset=utf-8' })
  triggerDownload(blob, `talos-${currentSidc.value}.svg`)
}

function downloadPng(): void {
  const sym = new ms.Symbol(
    currentSidc.value,
    { size: 96, simpleStatusModifier: simpleStatusModifier.value },
    buildEscapedAmplifiers(),
  )
  const canvas = sym.asCanvas(2)
  canvas.toBlob((blob) => {
    if (blob) {
      triggerDownload(blob, `talos-${currentSidc.value}.png`)
    }
  }, 'image/png')
}

function triggerDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

async function handleSaveSymbol(): Promise<void> {
  const trimmedName = saveName.value.trim() || currentEntityLabel.value
  if (!trimmedName) return
  saving.value = true
  saveFeedback.value = null
  try {
    const tags = saveTagsRaw.value
      .split(',')
      .map((t) => t.trim())
      .filter((t) => t.length > 0)
    const cleanAmps = sanitizeAmplifierRecord(localAmplifiers.value)
    let result: SavedSymbol
    if (props.editingSymbol) {
      result = await store.updateSymbol(props.editingSymbol.id, {
        name: trimmedName,
        standard: localStandard.value,
        sidc20: currentSidc.value,
        amplifiers: cleanAmps,
        tags,
        category: saveCategory.value || null,
        notes: saveNotes.value.trim() || null,
      })
      saveFeedback.value = {
        type: 'ok',
        text: locale.value === 'uk' ? `Оновлено: ${result.name}` : `Updated: ${result.name}`,
      }
    } else {
      result = await store.createSymbol({
        name: trimmedName,
        standard: localStandard.value,
        sidc20: currentSidc.value,
        amplifiers: cleanAmps,
        tags,
        category: saveCategory.value || null,
        notes: saveNotes.value.trim() || null,
        systemPreset: isAdmin.value && saveAsPreset.value,
      })
      saveFeedback.value = {
        type: 'ok',
        text: locale.value === 'uk' ? `Збережено: ${result.name}` : `Saved: ${result.name}`,
      }
      saveName.value = ''
      saveTagsRaw.value = ''
      saveNotes.value = ''
    }
    emit('saved', result)
  } catch (err) {
    saveFeedback.value = {
      type: 'err',
      text: err instanceof ApiClientError ? err.message : 'Save failed',
    }
  } finally {
    saving.value = false
  }
}

function optionLabel(scope: string, symbolSet: string, code: string, fallbackUk: string, fallbackEn: string): string {
  const fallback = locale.value === 'uk' ? fallbackUk : fallbackEn
  return store.translate(scope, symbolSet, code, fallback, locale.value)
}

onMounted(() => {
  void store.ensureLoaded()
})
</script>

<template>
  <div class="flex h-full min-h-0 flex-col bg-[#1b1c1f] text-[#e2e5ea]">
    <!-- Top Preview & Quick Search Strip -->
    <div class="shrink-0 border-b border-[#32363d] bg-[#212327] p-3">
      <div class="flex flex-col gap-3 lg:flex-row lg:items-center">
        <!-- Live Preview Box -->
        <div
          class="relative flex shrink-0 flex-col items-center justify-center rounded border border-[#363b43] transition-colors"
          :class="[
            compact ? 'h-28 w-40' : 'h-36 w-52',
            lightBackdrop ? 'bg-[#cfd4dc]' : 'bg-[#262930]',
          ]"
        >
          <MilSymbolCanvas
            :sidc="currentSidc"
            :size="compact ? 54 : 68"
            :simple-status-modifier="simpleStatusModifier"
            :amplifiers="localAmplifiers"
          />
          <button
            type="button"
            class="absolute bottom-1.5 right-1.5 rounded border px-1.5 py-0.5 text-[10px] transition-colors"
            :class="
              lightBackdrop
                ? 'border-[#aeb5c0] bg-[#dfe3ea]/90 text-[#2b2f36] hover:bg-[#ebeef3]'
                : 'border-[#3d424b] bg-[#1e2024]/90 text-[#a1a7b3] hover:text-[#e2e5ea]'
            "
            @click="lightBackdrop = !lightBackdrop"
          >
            {{
              lightBackdrop
                ? locale === 'uk'
                  ? 'Світлий фон'
                  : 'Light'
                : locale === 'uk'
                  ? 'Темний фон'
                  : 'Dark'
            }}
          </button>
        </div>

        <!-- Right side of preview strip: Standard, 20-digit SIDC, Export, Search -->
        <div class="flex min-w-0 flex-1 flex-col gap-2">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div class="flex items-center gap-1.5">
              <div class="inline-flex rounded border border-[#363b43] bg-[#1b1c1f] p-0.5">
                <button
                  type="button"
                  class="rounded px-2 py-0.5 text-[11px] font-medium transition-colors"
                  :class="
                    localStandard === 'APP6'
                      ? 'bg-[#32363d] text-[#e2e5ea]'
                      : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                  "
                  @click="setStandard('APP6')"
                >
                  APP-6D
                </button>
                <button
                  type="button"
                  class="rounded px-2 py-0.5 text-[11px] font-medium transition-colors"
                  :class="
                    localStandard === 'MS2525D'
                      ? 'bg-[#32363d] text-[#e2e5ea]'
                      : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                  "
                  @click="setStandard('MS2525D')"
                >
                  MIL-STD-2525D
                </button>
              </div>

              <label class="flex cursor-pointer items-center gap-1.5 text-[11px] text-[#9ca3af]">
                <input
                  v-model="simpleStatusModifier"
                  type="checkbox"
                  class="accent-[#68987b]"
                />
                <span>{{ locale === 'uk' ? 'Спрощений статус' : 'Simple status' }}</span>
              </label>
            </div>

            <div class="flex items-center gap-1">
              <button
                type="button"
                class="inline-flex h-7 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#c4c9d1] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                :title="locale === 'uk' ? 'Експорт SVG' : 'Download SVG'"
                @click="downloadSvg()"
              >
                <Download :size="12" />
                <span>SVG</span>
              </button>
              <button
                type="button"
                class="inline-flex h-7 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#c4c9d1] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                :title="locale === 'uk' ? 'Експорт PNG' : 'Download PNG'"
                @click="downloadPng()"
              >
                <ImageIcon :size="12" />
                <span>PNG</span>
              </button>
              <button
                type="button"
                class="inline-flex h-7 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                :title="locale === 'uk' ? 'Скинути за замовчуванням' : 'Reset to default'"
                @click="resetToDefault()"
              >
                <RotateCcw :size="12" />
              </button>
            </div>
          </div>

          <!-- 20-digit SIDC Input + Copy + Server Validate -->
          <div class="flex flex-wrap items-center gap-1.5">
            <div class="relative flex-1 min-w-[210px]">
              <input
                v-model="manualSidcInput"
                type="text"
                maxlength="20"
                spellcheck="false"
                class="h-8 w-full rounded border bg-[#1b1c1f] px-2.5 font-mono text-xs tracking-wider text-[#e2e5ea] focus:outline-none"
                :class="
                  validationState === 'invalid'
                    ? 'border-[#8a5555]'
                    : 'border-[#363b43] focus:border-[#555c68]'
                "
                @keyup.enter="handleManualSidcApply()"
                @blur="handleManualSidcApply()"
              />
            </div>
            <button
              type="button"
              class="inline-flex h-8 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-[11px] text-[#d5d9e0] hover:bg-[#32363d]"
              @click="copySidc()"
            >
              <Check v-if="copied" :size="12" class="text-[#68987b]" />
              <Copy v-else :size="12" />
              <span>{{ copied ? (locale === 'uk' ? 'Скопійовано' : 'Copied') : 'SIDC' }}</span>
            </button>
            <button
              type="button"
              class="inline-flex h-8 items-center rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-[11px] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
              @click="validateOnServer()"
            >
              {{ locale === 'uk' ? 'Перевірити' : 'Validate' }}
            </button>
          </div>

          <!-- Digit breakdown + current entity title -->
          <div class="flex flex-wrap items-center justify-between gap-2 text-[11px]">
            <div class="flex flex-wrap items-center gap-1 font-mono text-[10px] text-[#8c93a0]">
              <span
                v-for="(grp, idx) in formattedSidcGroups"
                :key="idx"
                class="rounded bg-[#1b1c1f] px-1 py-0.5 border border-[#2c3037]"
              >
                {{ grp }}
              </span>
            </div>
            <span class="truncate text-[#a1a7b3]">
              {{ currentEntityLabel }}
            </span>
          </div>

          <p
            v-if="validationMessage"
            class="text-[11px]"
            :class="validationState === 'invalid' ? 'text-[#c98b8b]' : 'text-[#8eb89e]'"
          >
            {{ validationMessage }}
          </p>

          <!-- Instant Bilingual Search Box -->
          <div class="relative">
            <Search
              :size="13"
              class="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-[#707784]"
            />
            <input
              v-model="searchQuery"
              type="text"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-8 pr-7 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:border-[#555c68] focus:outline-none"
              :placeholder="
                locale === 'uk'
                  ? 'Швидкий пошук позначки (укр/англ): танк, БПЛА, КПП, артилерія, ДРГ, infantry...'
                  : 'Quick symbol search (UA/EN): tank, UAV, artillery, checkpoint, infantry...'
              "
              @focus="searchDropdownOpen = true"
            />
            <button
              v-if="searchQuery"
              type="button"
              class="absolute right-2 top-1/2 -translate-y-1/2 text-[#8c93a0] hover:text-[#e2e5ea]"
              @click="searchQuery = ''; searchDropdownOpen = false"
            >
              <X :size="13" />
            </button>

            <!-- Search results dropdown -->
            <div
              v-if="searchDropdownOpen && searchQuery.trim().length > 0"
              class="absolute left-0 right-0 top-full z-30 mt-1 max-h-64 overflow-y-auto rounded border border-[#414650] bg-[#212327] shadow-lg"
            >
              <div
                v-if="searchHits.length === 0"
                class="px-3 py-3 text-center text-xs text-[#7c8390]"
              >
                {{ locale === 'uk' ? 'Збігів не знайдено' : 'No matching symbols' }}
              </div>
              <button
                v-for="hit in searchHits"
                :key="`${hit.symbolSet}-${hit.code}`"
                type="button"
                class="flex w-full items-center gap-2.5 border-b border-[#2b2e35] px-2.5 py-1.5 text-left transition-colors last:border-b-0 hover:bg-[#2c3037]"
                @click="selectSearchHit(hit)"
              >
                <div class="flex h-8 w-8 shrink-0 items-center justify-center rounded bg-[#cfd4dc]">
                  <MilSymbolCanvas :sidc="hit.previewSidc" :size="20" />
                </div>
                <div class="min-w-0 flex-1">
                  <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ hit.label }}</div>
                  <div class="flex items-center gap-2 text-[10px] text-[#8c93a0]">
                    <span class="truncate">{{ hit.symbolSetLabel }}</span>
                    <span v-if="hit.secondaryLabel" class="truncate text-[#707784]">
                      · {{ hit.secondaryLabel }}
                    </span>
                  </div>
                </div>
                <span class="shrink-0 font-mono text-[10px] text-[#7c8390]">
                  {{ hit.symbolSet }}:{{ hit.code }}
                </span>
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Section Tabs -->
    <div class="flex shrink-0 items-center justify-between border-b border-[#32363d] bg-[#212327] px-3 py-1.5">
      <div class="flex items-center gap-1">
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs font-medium transition-colors"
          :class="
            activeSection === 'code'
              ? 'bg-[#2e3238] text-[#e2e5ea]'
              : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
          "
          @click="activeSection = 'code'"
        >
          <SlidersHorizontal :size="12" />
          <span>{{ locale === 'uk' ? 'Поля коду SIDC' : 'SIDC Fields' }}</span>
        </button>

        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs font-medium transition-colors"
          :class="
            activeSection === 'amplifiers'
              ? 'bg-[#2e3238] text-[#e2e5ea]'
              : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
          "
          @click="activeSection = 'amplifiers'"
        >
          <Tag :size="12" />
          <span>{{ locale === 'uk' ? 'Текстові підсилювачі' : 'Text Amplifiers' }}</span>
          <span
            v-if="activeAmplifierCount > 0"
            class="rounded bg-[#393e47] px-1.5 py-0.2 font-mono text-[10px] text-[#d5d9e0]"
          >
            {{ activeAmplifierCount }}
          </span>
        </button>

        <button
          v-if="showSaveForm"
          type="button"
          class="inline-flex items-center gap-1.5 rounded px-2.5 py-1 text-xs font-medium transition-colors"
          :class="
            activeSection === 'save'
              ? 'bg-[#2e3238] text-[#e2e5ea]'
              : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
          "
          @click="activeSection = 'save'"
        >
          <Save :size="12" />
          <span>
            {{
              editingSymbol
                ? locale === 'uk'
                  ? 'Оновити в бібліотеці'
                  : 'Update Library'
                : locale === 'uk'
                  ? 'Зберегти в бібліотеку'
                  : 'Save to Library'
            }}
          </span>
        </button>
      </div>

      <button
        v-if="editingSymbol"
        type="button"
        class="text-[11px] text-[#a1a7b3] underline hover:text-[#e2e5ea]"
        @click="emit('cancelEdit')"
      >
        {{ locale === 'uk' ? 'Скасувати редагування' : 'Cancel edit' }}
      </button>
    </div>

    <!-- Scrollable Body -->
    <div class="min-h-0 flex-1 overflow-y-auto p-3">
      <!-- TAB 1: 9 SIDC FIELDS -->
      <div v-if="activeSection === 'code'" class="space-y-3">
        <div class="grid grid-cols-1 gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
          <!-- 1. Context -->
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '1. Контекст (поз. 3)' : '1. Context (pos 3)' }}
            </span>
            <select
              :value="parts.context"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('context', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in CONTEXT_OPTIONS" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ optionLabel('CONTEXT', '', opt.code, opt.labelUk, opt.labelEn) }}
              </option>
            </select>
          </label>

          <!-- 2. Standard Identity -->
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '2. Приналежність / Сторона (поз. 4)' : '2. Standard Identity (pos 4)' }}
            </span>
            <select
              :value="parts.standardIdentity"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('standardIdentity', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in STANDARD_IDENTITY_OPTIONS" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ optionLabel('SID', '', opt.code, opt.labelUk, opt.labelEn) }}
              </option>
            </select>
          </label>

          <!-- 3. Symbol Set -->
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '3. Набір символів (поз. 5–6)' : '3. Symbol Set (pos 5–6)' }}
            </span>
            <select
              :value="parts.symbolSet"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('symbolSet', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in symbolSetOptions" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ opt.label }}
              </option>
            </select>
          </label>

          <!-- 4. Status -->
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '4. Статус / Стан (поз. 7)' : '4. Status (pos 7)' }}
            </span>
            <select
              :value="parts.status"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('status', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in STATUS_OPTIONS" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ optionLabel('STATUS', '', opt.code, opt.labelUk, opt.labelEn) }}
              </option>
            </select>
          </label>

          <!-- 5. HQ / TF / Dummy -->
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '5. Штаб / ТГр / Макет (поз. 8)' : '5. HQ / TF / Dummy (pos 8)' }}
            </span>
            <select
              :value="parts.hqtfd"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('hqtfd', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in HQTFD_OPTIONS" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ optionLabel('HQTFD', '', opt.code, opt.labelUk, opt.labelEn) }}
              </option>
            </select>
          </label>

          <!-- 6. Echelon / Mobility / Leadership / Towed Array -->
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              6. {{ locale === 'uk' ? amplifierGroup.labelUk : amplifierGroup.labelEn }} (поз. 9–10)
            </span>
            <select
              :value="parts.amplifier"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('amplifier', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in amplifierGroup.options" :key="opt.code" :value="opt.code">
                {{ opt.code }} —
                {{ optionLabel(amplifierGroup.scope, parts.symbolSet, opt.code, opt.labelUk, opt.labelEn) }}
              </option>
            </select>
          </label>
        </div>

        <!-- 7. Main Icon (Entity + Type + SubType) with filter -->
        <div class="rounded border border-[#32363d] bg-[#212327] p-2.5">
          <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
            <span class="text-[11px] font-medium text-[#c4c9d1]">
              {{ locale === 'uk' ? '7. Основний знак / Сутність (поз. 11–16)' : '7. Main Icon / Entity (pos 11–16)' }}
              <span class="ml-1 font-mono text-[10px] text-[#7c8390]">
                ({{ mainIconOptions.length }})
              </span>
            </span>
            <input
              v-model="iconFilterText"
              type="text"
              class="h-7 w-56 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:border-[#555c68] focus:outline-none"
              :placeholder="locale === 'uk' ? 'Фільтр сутностей...' : 'Filter entities...'"
            />
          </div>

          <select
            :value="getMainIconCode(parts)"
            size="7"
            class="w-full rounded border border-[#32363d] bg-[#1b1c1f] p-1 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            @change="updateMainIcon(($event.target as HTMLSelectElement).value)"
          >
            <option
              v-for="item in mainIconOptions"
              :key="item.code"
              :value="item.code"
              class="rounded px-2 py-1 checked:bg-[#32363d]"
            >
              {{ item.code }} — {{ item.label }}{{ item.secondary ? ` (${item.secondary})` : '' }}
            </option>
          </select>
        </div>

        <!-- 8 & 9. Modifier 1 & Modifier 2 -->
        <div class="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '8. Модифікатор 1 (поз. 17–18)' : '8. Modifier 1 (pos 17–18)' }}
            </span>
            <select
              :value="parts.modifierOne"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('modifierOne', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in modifierOneOptions" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ opt.label }}
              </option>
            </select>
          </label>

          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? '9. Модифікатор 2 (поз. 19–20)' : '9. Modifier 2 (pos 19–20)' }}
            </span>
            <select
              :value="parts.modifierTwo"
              class="h-8 rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              @change="updatePart('modifierTwo', ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="opt in modifierTwoOptions" :key="opt.code" :value="opt.code">
                {{ opt.code }} — {{ opt.label }}
              </option>
            </select>
          </label>
        </div>
      </div>

      <!-- TAB 2: TEXT AMPLIFIERS -->
      <div v-else-if="activeSection === 'amplifiers'" class="space-y-2.5">
        <div class="flex items-center justify-between">
          <p class="text-[11px] text-[#9ca3af]">
            {{
              locale === 'uk'
                ? `Доступні текстові підсилювачі APP-6D для набору ${parts.symbolSet}:`
                : `Applicable APP-6D text amplifiers for symbol set ${parts.symbolSet}:`
            }}
          </p>
          <button
            v-if="activeAmplifierCount > 0"
            type="button"
            class="rounded border border-[#363b43] bg-[#272a2f] px-2 py-1 text-[11px] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            @click="clearAmplifiers()"
          >
            {{ locale === 'uk' ? 'Очистити всі' : 'Clear all' }}
          </button>
        </div>

        <div class="grid grid-cols-1 gap-2 sm:grid-cols-2">
          <label
            v-for="spec in applicableAmplifiers"
            :key="spec.key"
            class="flex flex-col gap-1 rounded border border-[#2d3138] bg-[#212327] p-2"
          >
            <div class="flex items-center justify-between gap-2">
              <span class="truncate text-[11px] text-[#c4c9d1]">
                {{ store.translate('AMPLIFIER', '', spec.key, locale === 'uk' ? spec.labelUk : spec.labelEn, locale) }}
              </span>
              <span class="shrink-0 rounded bg-[#1b1c1f] px-1.5 py-0.5 font-mono text-[10px] text-[#8c93a0]">
                {{ spec.fieldCode }}
              </span>
            </div>
            <input
              type="text"
              :value="localAmplifiers[spec.key] ?? ''"
              :placeholder="locale === 'uk' ? spec.placeholderUk : spec.placeholderEn"
              class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] placeholder:text-[#666d7a] focus:border-[#555c68] focus:outline-none"
              @input="updateAmplifier(spec.key, ($event.target as HTMLInputElement).value)"
            />
          </label>
        </div>
      </div>

      <!-- TAB 3: SAVE TO POSTGRESQL LIBRARY -->
      <form
        v-else-if="activeSection === 'save' && showSaveForm"
        class="mx-auto max-w-xl space-y-3 rounded border border-[#32363d] bg-[#212327] p-4"
        @submit.prevent="handleSaveSymbol()"
      >
        <div class="text-xs font-medium text-[#e2e5ea]">
          {{
            editingSymbol
              ? locale === 'uk'
                ? `Редагування позначки: ${editingSymbol.name}`
                : `Editing saved symbol: ${editingSymbol.name}`
              : locale === 'uk'
                ? 'Збереження позначки у бібліотеку PostgreSQL'
                : 'Save symbol preset to PostgreSQL library'
          }}
        </div>

        <div class="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <label class="flex flex-col gap-1 sm:col-span-2">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? 'Назва позначки *' : 'Symbol name *' }}
            </span>
            <input
              v-model="saveName"
              type="text"
              required
              :placeholder="currentEntityLabel"
              class="h-8 rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            />
          </label>

          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? 'Категорія' : 'Category' }}
            </span>
            <select
              v-model="saveCategory"
              class="h-8 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            >
              <option v-for="cat in SYMBOL_CATEGORY_OPTIONS" :key="cat.code" :value="cat.code">
                {{ locale === 'uk' ? cat.labelUk : cat.labelEn }}
              </option>
            </select>
          </label>

          <label class="flex flex-col gap-1">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? 'Теги (через кому)' : 'Tags (comma-separated)' }}
            </span>
            <input
              v-model="saveTagsRaw"
              type="text"
              :placeholder="locale === 'uk' ? 'ЗСУ, взвод, БМП' : 'BLUE, platoon, IFV'"
              class="h-8 rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            />
          </label>

          <label class="flex flex-col gap-1 sm:col-span-2">
            <span class="text-[11px] text-[#9ca3af]">
              {{ locale === 'uk' ? 'Примітки' : 'Notes' }}
            </span>
            <textarea
              v-model="saveNotes"
              rows="2"
              class="rounded border border-[#363b43] bg-[#1b1c1f] p-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            />
          </label>
        </div>

        <label
          v-if="isAdmin && !editingSymbol"
          class="flex cursor-pointer items-center gap-2 text-xs text-[#a1a7b3]"
        >
          <input v-model="saveAsPreset" type="checkbox" class="accent-[#68987b]" />
          <span>
            {{ locale === 'uk' ? 'Позначити як системний пресет (лише ADMIN)' : 'Mark as system preset (ADMIN only)' }}
          </span>
        </label>

        <div
          v-if="saveFeedback"
          class="rounded border px-3 py-1.5 text-xs"
          :class="
            saveFeedback.type === 'ok'
              ? 'border-[#33463a] bg-[#212b25] text-[#9fc5ae]'
              : 'border-[#5c3d3f] bg-[#2c2224] text-[#d6a2a2]'
          "
        >
          {{ saveFeedback.text }}
        </div>

        <div class="flex items-center justify-end gap-2">
          <button
            v-if="editingSymbol"
            type="button"
            class="h-8 rounded border border-[#363b43] bg-[#272a2f] px-3 text-xs text-[#a1a7b3] hover:bg-[#32363d]"
            @click="emit('cancelEdit')"
          >
            {{ locale === 'uk' ? 'Скасувати' : 'Cancel' }}
          </button>
          <button
            type="submit"
            :disabled="saving"
            class="inline-flex h-8 items-center gap-1.5 rounded border border-[#454b56] bg-[#30343c] px-4 text-xs font-medium text-[#e2e5ea] hover:bg-[#3a3f49] disabled:opacity-50"
          >
            <Save :size="13" />
            <span>
              {{
                saving
                  ? locale === 'uk'
                    ? 'Збереження...'
                    : 'Saving...'
                  : editingSymbol
                    ? locale === 'uk'
                      ? 'Оновити позначку'
                      : 'Update Symbol'
                    : locale === 'uk'
                      ? 'Зберегти позначку'
                      : 'Save Symbol'
              }}
            </span>
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
