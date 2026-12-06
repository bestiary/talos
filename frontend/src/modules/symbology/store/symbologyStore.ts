import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { app6d, ms2525d, type MilStdCatalog, type MilStdMainIcon } from 'milstd'
import type { Locale } from '@/shared/types/system'
import { symbologyApi, type ListSymbolsQuery } from '../api/symbologyApi'
import type {
  CreateSavedSymbolPayload,
  EntitySearchHit,
  SavedSymbol,
  SidcTranslation,
  SymbologyStandard,
  UpdateSavedSymbolPayload,
  UpsertTranslationPayload,
} from '../types/symbology'
import { KNOWN_SYMBOL_SET_CODES } from '../utils/sidcCodec'

function translationKey(scope: string, symbolSet: string, code: string): string {
  return `${scope.toUpperCase()}|${symbolSet}|${code}`
}

export function formatMilStdEntityName(icon: MilStdMainIcon): string {
  const parts: string[] = []
  if (icon.entity) parts.push(icon.entity)
  if (icon['entity type']) parts.push(icon['entity type'])
  if (icon['entity subtype']) parts.push(icon['entity subtype'])
  return parts.join(' — ') || icon.code
}

export function getCatalogForStandard(standard: SymbologyStandard): MilStdCatalog {
  return standard === 'MS2525D' ? ms2525d : app6d
}

export const useSymbologyStore = defineStore('symbology', () => {
  const translations = ref<SidcTranslation[]>([])
  const savedSymbols = ref<SavedSymbol[]>([])
  const translationsLoaded = ref(false)
  const symbolsLoaded = ref(false)
  const loading = ref(false)
  const error = ref<string | null>(null)

  const translationMap = computed<Map<string, SidcTranslation>>(() => {
    const map = new Map<string, SidcTranslation>()
    for (const item of translations.value) {
      map.set(translationKey(item.scope, item.symbolSet, item.code), item)
    }
    return map
  })

  async function ensureLoaded(): Promise<void> {
    const tasks: Promise<void>[] = []
    if (!translationsLoaded.value) {
      tasks.push(fetchTranslations())
    }
    if (!symbolsLoaded.value) {
      tasks.push(fetchSymbols())
    }
    if (tasks.length > 0) {
      await Promise.all(tasks)
    }
  }

  async function fetchTranslations(force = false): Promise<void> {
    if (translationsLoaded.value && !force) return
    try {
      translations.value = await symbologyApi.listTranslations()
      translationsLoaded.value = true
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Failed to load symbology translations'
    }
  }

  async function fetchSymbols(query: ListSymbolsQuery = {}): Promise<void> {
    loading.value = true
    error.value = null
    try {
      savedSymbols.value = await symbologyApi.listSymbols(query)
      symbolsLoaded.value = true
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Failed to load saved symbols'
    } finally {
      loading.value = false
    }
  }

  async function createSymbol(payload: CreateSavedSymbolPayload): Promise<SavedSymbol> {
    const created = await symbologyApi.createSymbol(payload)
    savedSymbols.value = [created, ...savedSymbols.value]
    return created
  }

  async function updateSymbol(id: string, payload: UpdateSavedSymbolPayload): Promise<SavedSymbol> {
    const updated = await symbologyApi.updateSymbol(id, payload)
    const idx = savedSymbols.value.findIndex((s) => s.id === updated.id)
    if (idx !== -1) {
      savedSymbols.value[idx] = updated
    }
    return updated
  }

  async function deleteSymbol(id: string): Promise<void> {
    await symbologyApi.deleteSymbol(id)
    savedSymbols.value = savedSymbols.value.filter((s) => s.id !== id)
  }

  async function upsertTranslation(payload: UpsertTranslationPayload): Promise<SidcTranslation> {
    const saved = await symbologyApi.upsertTranslation(payload)
    const idx = translations.value.findIndex(
      (t) => t.scope === saved.scope && t.symbolSet === saved.symbolSet && t.code === saved.code,
    )
    if (idx !== -1) {
      translations.value[idx] = saved
    } else {
      translations.value = [...translations.value, saved]
    }
    return saved
  }

  function findTranslation(
    scope: string,
    symbolSet: string,
    code: string,
  ): SidcTranslation | undefined {
    return (
      translationMap.value.get(translationKey(scope, symbolSet, code)) ??
      translationMap.value.get(translationKey(scope, '', code))
    )
  }

  function translate(
    scope: string,
    symbolSet: string,
    code: string,
    fallback: string,
    locale: Locale,
  ): string {
    const found = findTranslation(scope, symbolSet, code)
    if (!found) return fallback
    if (locale === 'uk') {
      return found.nameUk || found.nameEn || fallback
    }
    return found.nameEn || found.nameUk || fallback
  }

  function searchEntities(
    rawQuery: string,
    standard: SymbologyStandard,
    locale: Locale,
    contextDigit: string,
    identityDigit: string,
    limit = 40,
  ): EntitySearchHit[] {
    const q = rawQuery.trim().toLowerCase()
    if (q.length === 0) return []

    const tokens = q.split(/\s+/).filter((t) => t.length > 0)
    const catalog = getCatalogForStandard(standard)
    const hits: EntitySearchHit[] = []

    const setCodes = Object.keys(catalog).filter((k) =>
      (KNOWN_SYMBOL_SET_CODES as readonly string[]).includes(k),
    )

    for (const ssCode of setCodes) {
      const symbolSetObj = catalog[ssCode]
      if (!symbolSetObj) continue
      const ssLabel = translate('SYMBOL_SET', '', ssCode, symbolSetObj.name, locale)
      const icons = symbolSetObj['main icon'] ?? []

      for (const icon of icons) {
        if (!icon.code || icon.code.length !== 6) continue
        const enName = formatMilStdEntityName(icon)
        const tr = findTranslation('ENTITY', ssCode, icon.code)
        const ukName = tr?.nameUk ?? ''
        const keywords = tr?.keywordsUk ?? ''

        const haystack = `${icon.code} ${enName} ${ukName} ${keywords} ${ssLabel}`.toLowerCase()
        const matched = tokens.every((tok) => haystack.includes(tok))
        if (!matched) continue

        const primaryLabel = locale === 'uk' ? ukName || enName : enName
        const secondaryLabel = locale === 'uk' && ukName ? enName : ukName

        hits.push({
          symbolSet: ssCode,
          symbolSetLabel: ssLabel,
          code: icon.code,
          label: primaryLabel,
          secondaryLabel,
          previewSidc: `10${contextDigit}${identityDigit}${ssCode}0000${icon.code}0000`,
        })

        if (hits.length >= limit) {
          return hits
        }
      }
    }

    return hits
  }

  return {
    translations,
    savedSymbols,
    translationsLoaded,
    symbolsLoaded,
    loading,
    error,
    ensureLoaded,
    fetchTranslations,
    fetchSymbols,
    createSymbol,
    updateSymbol,
    deleteSymbol,
    upsertTranslation,
    findTranslation,
    translate,
    searchEntities,
  }
})
