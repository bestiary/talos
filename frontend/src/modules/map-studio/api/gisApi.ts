import { ApiClientError, apiRequest } from '@/app/apiClient'
import { useAuthStore } from '@/modules/iam/store/authStore'
import type { ApiErrorPayload } from '@/shared/types/system'
import type {
  BaseTileSource,
  CreateMapObjectPayload,
  CreateSurfacePatchPayload,
  ElevationPoint,
  ExtractMapPayload,
  GeoJsonImportResult,
  HeightmapGrid,
  LosRequest,
  LosResult,
  MapObject,
  MapSurfacePatch,
  PathRequest,
  PathResult,
  RadioHorizonRequest,
  RadioHorizonResult,
  SaveTileSourcePayload,
  TerrainBrushPayload,
  TerrainMap,
  TileArchiveImportResult,
  UpdateMapObjectPayload,
  UpdateMapPayload,
  ViewshedRequest,
  ViewshedResult,
} from '../types/gis'

const BASE = '/api/v1/gis'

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

/**
 * Returns an origin-qualified raster tile proxy URL for MapLibre GL Web Workers.
 */
export function buildTileProxyUrl(sourceCode: string): string {
  return `${window.location.origin}${BASE}/tiles/${encodeURIComponent(sourceCode)}/{z}/{x}/{y}`
}

export interface MapLibreAuthRequestParams {
  url: string
  headers?: Record<string, string>
}

/**
 * Creates a MapLibre GL `transformRequest` handler that injects the current
 * Bearer JWT token whenever MapLibre requests any local `/api/` endpoint.
 */
export function createMapLibreTransformRequest(): (url: string) => MapLibreAuthRequestParams {
  return (url: string): MapLibreAuthRequestParams => {
    const originPrefix = `${window.location.origin}/api/`
    const isLocalApi = url.startsWith('/api/') || url.startsWith(originPrefix)
    if (!isLocalApi) {
      return { url }
    }
    const normalizedUrl = url.startsWith('/api/') ? `${window.location.origin}${url}` : url
    const auth = useAuthStore()
    if (auth.token) {
      return {
        url: normalizedUrl,
        headers: {
          Authorization: `Bearer ${auth.token}`,
        },
      }
    }
    return { url: normalizedUrl }
  }
}

export const gisApi = {
  // ---- Tile / Data Sources ----
  listSources(): Promise<BaseTileSource[]> {
    return apiRequest<BaseTileSource[]>(`${BASE}/sources`)
  },

  createSource(payload: SaveTileSourcePayload): Promise<BaseTileSource> {
    return apiRequest<BaseTileSource>(`${BASE}/sources`, {
      method: 'POST',
      body: payload,
    })
  },

  updateSource(id: string, payload: SaveTileSourcePayload): Promise<BaseTileSource> {
    return apiRequest<BaseTileSource>(`${BASE}/sources/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },

  deleteSource(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/sources/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    })
  },

  async importTileArchive(file: File, sourceCode: string): Promise<TileArchiveImportResult> {
    const form = new FormData()
    form.append('file', file)
    form.append('sourceCode', sourceCode)
    const response = await fetch(`${BASE}/tiles/import-archive`, {
      method: 'POST',
      headers: buildAuthHeaders(),
      body: form,
    })
    return handleMultipartResponse<TileArchiveImportResult>(response)
  },

  // ---- Terrain Maps ----
  listMaps(): Promise<TerrainMap[]> {
    return apiRequest<TerrainMap[]>(`${BASE}/maps`)
  },

  getMap(id: string): Promise<TerrainMap> {
    return apiRequest<TerrainMap>(`${BASE}/maps/${encodeURIComponent(id)}`)
  },

  extractMap(payload: ExtractMapPayload): Promise<TerrainMap> {
    return apiRequest<TerrainMap>(`${BASE}/maps/extract`, {
      method: 'POST',
      body: payload,
    })
  },

  updateMap(id: string, payload: UpdateMapPayload): Promise<TerrainMap> {
    return apiRequest<TerrainMap>(`${BASE}/maps/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: payload,
    })
  },

  deleteMap(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/maps/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    })
  },

  // ---- Heightmap & Terrain Editing ----
  getHeightmap(id: string, lod = 0): Promise<HeightmapGrid> {
    return apiRequest<HeightmapGrid>(
      `${BASE}/maps/${encodeURIComponent(id)}/heightmap?lod=${encodeURIComponent(String(lod))}`,
    )
  },

  async fetchBasemapTextureBlobUrl(id: string, sourceCode: string): Promise<string> {
    const qs = new URLSearchParams({ source: sourceCode })
    const response = await fetch(
      `${BASE}/maps/${encodeURIComponent(id)}/basemap-texture?${qs.toString()}`,
      { headers: buildAuthHeaders() },
    )
    if (!response.ok) {
      throw new ApiClientError(response.status, `HTTP_${response.status}`, response.statusText)
    }
    const blob = await response.blob()
    return URL.createObjectURL(blob)
  },

  reextractOsm(id: string): Promise<TerrainMap> {
    return apiRequest<TerrainMap>(`${BASE}/maps/${encodeURIComponent(id)}/reextract-osm`, {
      method: 'POST',
    })
  },

  applyTerrainBrush(id: string, payload: TerrainBrushPayload): Promise<TerrainMap> {
    return apiRequest<TerrainMap>(`${BASE}/maps/${encodeURIComponent(id)}/terrain/brush`, {
      method: 'POST',
      body: payload,
    })
  },

  async importDem(id: string, file: File): Promise<TerrainMap> {
    const form = new FormData()
    form.append('file', file)
    const response = await fetch(`${BASE}/maps/${encodeURIComponent(id)}/import/dem`, {
      method: 'POST',
      headers: buildAuthHeaders(),
      body: form,
    })
    return handleMultipartResponse<TerrainMap>(response)
  },

  async importGeojson(id: string, file: File): Promise<GeoJsonImportResult> {
    const form = new FormData()
    form.append('file', file)
    const response = await fetch(`${BASE}/maps/${encodeURIComponent(id)}/import/geojson`, {
      method: 'POST',
      headers: buildAuthHeaders(),
      body: form,
    })
    return handleMultipartResponse<GeoJsonImportResult>(response)
  },

  // ---- Map Objects ----
  listObjects(mapId: string): Promise<MapObject[]> {
    return apiRequest<MapObject[]>(`${BASE}/maps/${encodeURIComponent(mapId)}/objects`)
  },

  createObject(mapId: string, payload: CreateMapObjectPayload): Promise<MapObject> {
    return apiRequest<MapObject>(`${BASE}/maps/${encodeURIComponent(mapId)}/objects`, {
      method: 'POST',
      body: payload,
    })
  },

  updateObject(
    mapId: string,
    objectId: string,
    payload: UpdateMapObjectPayload,
  ): Promise<MapObject> {
    return apiRequest<MapObject>(
      `${BASE}/maps/${encodeURIComponent(mapId)}/objects/${encodeURIComponent(objectId)}`,
      {
        method: 'PATCH',
        body: payload,
      },
    )
  },

  deleteObject(mapId: string, objectId: string): Promise<void> {
    return apiRequest<void>(
      `${BASE}/maps/${encodeURIComponent(mapId)}/objects/${encodeURIComponent(objectId)}`,
      {
        method: 'DELETE',
      },
    )
  },

  // ---- Surface Patches ----
  listPatches(mapId: string): Promise<MapSurfacePatch[]> {
    return apiRequest<MapSurfacePatch[]>(`${BASE}/maps/${encodeURIComponent(mapId)}/patches`)
  },

  createPatch(mapId: string, payload: CreateSurfacePatchPayload): Promise<MapSurfacePatch> {
    return apiRequest<MapSurfacePatch>(`${BASE}/maps/${encodeURIComponent(mapId)}/patches`, {
      method: 'POST',
      body: payload,
    })
  },

  deletePatch(mapId: string, patchId: string): Promise<void> {
    return apiRequest<void>(
      `${BASE}/maps/${encodeURIComponent(mapId)}/patches/${encodeURIComponent(patchId)}`,
      {
        method: 'DELETE',
      },
    )
  },

  // ---- Elevation & Tactical Analysis ----
  getElevation(mapId: string, lon: number, lat: number): Promise<ElevationPoint> {
    const qs = new URLSearchParams({
      lon: String(lon),
      lat: String(lat),
    })
    return apiRequest<ElevationPoint>(
      `${BASE}/maps/${encodeURIComponent(mapId)}/elevation?${qs.toString()}`,
    )
  },

  analyzeLos(mapId: string, payload: LosRequest): Promise<LosResult> {
    return apiRequest<LosResult>(`${BASE}/maps/${encodeURIComponent(mapId)}/analysis/los`, {
      method: 'POST',
      body: payload,
    })
  },

  analyzeViewshed(mapId: string, payload: ViewshedRequest): Promise<ViewshedResult> {
    return apiRequest<ViewshedResult>(
      `${BASE}/maps/${encodeURIComponent(mapId)}/analysis/viewshed`,
      {
        method: 'POST',
        body: payload,
      },
    )
  },

  analyzeRadioHorizon(mapId: string, payload: RadioHorizonRequest): Promise<RadioHorizonResult> {
    return apiRequest<RadioHorizonResult>(
      `${BASE}/maps/${encodeURIComponent(mapId)}/analysis/radio-horizon`,
      {
        method: 'POST',
        body: payload,
      },
    )
  },

  analyzePath(mapId: string, payload: PathRequest): Promise<PathResult> {
    return apiRequest<PathResult>(`${BASE}/maps/${encodeURIComponent(mapId)}/analysis/path`, {
      method: 'POST',
      body: payload,
    })
  },
}
