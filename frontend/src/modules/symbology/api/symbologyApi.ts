import { apiRequest } from '@/app/apiClient'
import type {
  CreateSavedSymbolPayload,
  SavedSymbol,
  SidcTranslation,
  SidcValidationResult,
  UpdateSavedSymbolPayload,
  UpsertTranslationPayload,
} from '../types/symbology'

export interface ListSymbolsQuery {
  q?: string
  symbolSet?: string
  category?: string
  tag?: string
}

export const symbologyApi = {
  validateSidc(sidc: string): Promise<SidcValidationResult> {
    const params = new URLSearchParams({ sidc })
    return apiRequest<SidcValidationResult>(`/api/v1/symbology/validate?${params.toString()}`)
  },

  listTranslations(scope?: string, symbolSet?: string): Promise<SidcTranslation[]> {
    const params = new URLSearchParams()
    if (scope) params.set('scope', scope)
    if (symbolSet) params.set('symbolSet', symbolSet)
    const qs = params.toString()
    return apiRequest<SidcTranslation[]>(`/api/v1/symbology/translations${qs ? `?${qs}` : ''}`)
  },

  upsertTranslation(payload: UpsertTranslationPayload): Promise<SidcTranslation> {
    return apiRequest<SidcTranslation>('/api/v1/symbology/translations', {
      method: 'POST',
      body: payload,
    })
  },

  listSymbols(query: ListSymbolsQuery = {}): Promise<SavedSymbol[]> {
    const params = new URLSearchParams()
    if (query.q && query.q.trim()) params.set('q', query.q.trim())
    if (query.symbolSet && query.symbolSet.trim()) params.set('symbolSet', query.symbolSet.trim())
    if (query.category && query.category.trim()) params.set('category', query.category.trim())
    if (query.tag && query.tag.trim()) params.set('tag', query.tag.trim())
    const qs = params.toString()
    return apiRequest<SavedSymbol[]>(`/api/v1/symbology/symbols${qs ? `?${qs}` : ''}`)
  },

  createSymbol(payload: CreateSavedSymbolPayload): Promise<SavedSymbol> {
    return apiRequest<SavedSymbol>('/api/v1/symbology/symbols', {
      method: 'POST',
      body: payload,
    })
  },

  updateSymbol(id: string, payload: UpdateSavedSymbolPayload): Promise<SavedSymbol> {
    return apiRequest<SavedSymbol>(`/api/v1/symbology/symbols/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },

  deleteSymbol(id: string): Promise<void> {
    return apiRequest<void>(`/api/v1/symbology/symbols/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    })
  },
}
