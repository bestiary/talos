import { ApiClientError, apiRequest } from '@/app/apiClient'
import { useAuthStore } from '@/modules/iam/store/authStore'
import type { ApiErrorPayload } from '@/shared/types/system'
import type {
  AssetCategory,
  DamageState,
  HitboxSpec,
  MaterialPreset,
  ModelAsset,
  NodeMapping,
  SlotMaterialOverride,
  TextureCategory,
  TextureMapSlot,
  TexturePack,
} from '../types/assets'

function buildAuthHeaders(): Record<string, string> {
  const auth = useAuthStore()
  const headers: Record<string, string> = {}
  if (auth.token) {
    headers['Authorization'] = `Bearer ${auth.token}`
  }
  return headers
}

async function handleMultipartResponse<T>(response: Response): Promise<T> {
  if (response.status === 204) {
    return undefined as T
  }
  const contentType = response.headers.get('content-type') ?? ''
  const isJson = contentType.includes('application/json')

  if (!response.ok) {
    let payload: Partial<ApiErrorPayload> = {}
    if (isJson) {
      try {
        payload = (await response.json()) as Partial<ApiErrorPayload>
      } catch {
        // Fallback to HTTP status text
      }
    }
    throw new ApiClientError(
      response.status,
      payload.code ?? `HTTP_${response.status}`,
      payload.message ?? response.statusText,
      payload.fieldErrors ?? {},
    )
  }

  return (await response.json()) as T
}

export async function fetchAuthorizedArrayBuffer(url: string): Promise<ArrayBuffer> {
  const response = await fetch(url, {
    method: 'GET',
    headers: buildAuthHeaders(),
  })
  if (!response.ok) {
    throw new ApiClientError(
      response.status,
      `HTTP_${response.status}`,
      `Failed to fetch asset binary (${response.status} ${response.statusText})`,
    )
  }
  return response.arrayBuffer()
}

export async function fetchAuthorizedBlobUrl(url: string): Promise<string> {
  const response = await fetch(url, {
    method: 'GET',
    headers: buildAuthHeaders(),
  })
  if (!response.ok) {
    throw new ApiClientError(
      response.status,
      `HTTP_${response.status}`,
      `Failed to fetch asset resource (${response.status} ${response.statusText})`,
    )
  }
  const blob = await response.blob()
  return URL.createObjectURL(blob)
}

export interface ListModelsQuery {
  category?: AssetCategory | ''
  q?: string
  damageState?: DamageState | ''
}

export interface UpdateModelPayload {
  name?: string
  category?: AssetCategory
  damageState?: DamageState
  scale?: number
  rotationOffsetDeg?: number
  pivotY?: number
  nodeMapping?: NodeMapping
  hitbox?: HitboxSpec
  intactAssetId?: string | null
  clearIntactAssetId?: boolean
  damagedAssetId?: string | null
  clearDamagedAssetId?: boolean
  destroyedAssetId?: string | null
  clearDestroyedAssetId?: boolean
  tags?: string[]
}

export interface CreateTexturePackPayload {
  name: string
  description?: string | null
  category: TextureCategory
  baseColorHex?: string
  roughnessFactor?: number
  metalnessFactor?: number
  thermalHeatLevel?: number
}

export interface UpdateTexturePackPayload {
  name?: string
  description?: string | null
  category?: TextureCategory
  baseColorHex?: string
  roughnessFactor?: number
  metalnessFactor?: number
  thermalHeatLevel?: number
}

export interface SaveMaterialPresetPayload {
  name: string
  slotOverrides: Record<string, SlotMaterialOverride>
  isDefault: boolean
}

export const assetsApi = {
  // ---- Models ----
  listModels(query: ListModelsQuery = {}): Promise<ModelAsset[]> {
    const params = new URLSearchParams()
    if (query.category) params.set('category', query.category)
    if (query.q && query.q.trim()) params.set('q', query.q.trim())
    if (query.damageState) params.set('damageState', query.damageState)
    const qs = params.toString()
    return apiRequest<ModelAsset[]>(`/api/v1/assets/models${qs ? `?${qs}` : ''}`)
  },

  getModel(id: string): Promise<ModelAsset> {
    return apiRequest<ModelAsset>(`/api/v1/assets/models/${encodeURIComponent(id)}`)
  },

  async uploadModel(
    file: File,
    name: string,
    category: AssetCategory,
    damageState: DamageState,
  ): Promise<ModelAsset> {
    const form = new FormData()
    form.append('file', file)
    if (name.trim()) form.append('name', name.trim())
    form.append('category', category)
    form.append('damageState', damageState)

    const response = await fetch('/api/v1/assets/models', {
      method: 'POST',
      headers: buildAuthHeaders(),
      body: form,
    })
    return handleMultipartResponse<ModelAsset>(response)
  },

  importModelByUrl(
    url: string,
    name: string,
    category: AssetCategory,
    damageState: DamageState,
  ): Promise<ModelAsset> {
    return apiRequest<ModelAsset>('/api/v1/assets/models/import-url', {
      method: 'POST',
      body: {
        url: url.trim(),
        name: name.trim() || undefined,
        category,
        damageState,
      },
    })
  },

  updateModel(id: string, payload: UpdateModelPayload): Promise<ModelAsset> {
    return apiRequest<ModelAsset>(`/api/v1/assets/models/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: payload,
    })
  },

  deleteModel(id: string): Promise<void> {
    return apiRequest<void>(`/api/v1/assets/models/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    })
  },

  async uploadThumbnail(modelId: string, blob: Blob): Promise<ModelAsset> {
    const form = new FormData()
    form.append('file', blob, 'thumbnail.png')
    const response = await fetch(`/api/v1/assets/models/${encodeURIComponent(modelId)}/thumbnail`, {
      method: 'POST',
      headers: buildAuthHeaders(),
      body: form,
    })
    return handleMultipartResponse<ModelAsset>(response)
  },

  // ---- Texture Packs ----
  listTextures(category?: TextureCategory | '', q?: string): Promise<TexturePack[]> {
    const params = new URLSearchParams()
    if (category) params.set('category', category)
    if (q && q.trim()) params.set('q', q.trim())
    const qs = params.toString()
    return apiRequest<TexturePack[]>(`/api/v1/assets/textures${qs ? `?${qs}` : ''}`)
  },

  createTexture(payload: CreateTexturePackPayload): Promise<TexturePack> {
    return apiRequest<TexturePack>('/api/v1/assets/textures', {
      method: 'POST',
      body: payload,
    })
  },

  updateTexture(id: string, payload: UpdateTexturePackPayload): Promise<TexturePack> {
    return apiRequest<TexturePack>(`/api/v1/assets/textures/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: payload,
    })
  },

  async uploadTextureMap(
    packId: string,
    slot: TextureMapSlot,
    file: File,
  ): Promise<TexturePack> {
    const form = new FormData()
    form.append('file', file)
    const response = await fetch(
      `/api/v1/assets/textures/${encodeURIComponent(packId)}/maps/${encodeURIComponent(slot)}`,
      {
        method: 'POST',
        headers: buildAuthHeaders(),
        body: form,
      },
    )
    return handleMultipartResponse<TexturePack>(response)
  },

  deleteTexture(id: string): Promise<void> {
    return apiRequest<void>(`/api/v1/assets/textures/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    })
  },

  // ---- Material Presets ----
  listPresets(modelId: string): Promise<MaterialPreset[]> {
    return apiRequest<MaterialPreset[]>(
      `/api/v1/assets/models/${encodeURIComponent(modelId)}/presets`,
    )
  },

  createPreset(modelId: string, payload: SaveMaterialPresetPayload): Promise<MaterialPreset> {
    return apiRequest<MaterialPreset>(
      `/api/v1/assets/models/${encodeURIComponent(modelId)}/presets`,
      {
        method: 'POST',
        body: payload,
      },
    )
  },

  updatePreset(presetId: string, payload: SaveMaterialPresetPayload): Promise<MaterialPreset> {
    return apiRequest<MaterialPreset>(
      `/api/v1/assets/presets/${encodeURIComponent(presetId)}`,
      {
        method: 'PUT',
        body: payload,
      },
    )
  },

  deletePreset(presetId: string): Promise<void> {
    return apiRequest<void>(`/api/v1/assets/presets/${encodeURIComponent(presetId)}`, {
      method: 'DELETE',
    })
  },
}
