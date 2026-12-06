import { ApiClientError, apiRequest } from '@/app/apiClient'
import { useAuthStore } from '@/modules/iam/store/authStore'
import type { ApiErrorPayload } from '@/shared/types/system'
import type {
  AmmoDef,
  CatalogSummary,
  CommsDef,
  EwDef,
  MapObjectTemplate,
  PackImportReport,
  SaveAmmoPayload,
  SaveCommsPayload,
  SaveEwPayload,
  SaveMapObjectTemplatePayload,
  SaveSensorPayload,
  SaveUnitTemplatePayload,
  SaveWeaponPayload,
  SensorDef,
  UnitTemplate,
  WeaponDef,
} from '../types/catalog'

const BASE = '/api/v1/catalog'

function buildAuthHeaders(): Record<string, string> {
  const auth = useAuthStore()
  const headers: Record<string, string> = {}
  if (auth.token) {
    headers['Authorization'] = `Bearer ${auth.token}`
  }
  return headers
}

async function parseErrorResponse(response: Response): Promise<ApiClientError> {
  const contentType = response.headers.get('content-type') ?? ''
  let payload: Partial<ApiErrorPayload> = {}
  if (contentType.includes('application/json')) {
    try {
      payload = (await response.json()) as Partial<ApiErrorPayload>
    } catch {
      // Fallback to HTTP status text
    }
  }
  return new ApiClientError(
    response.status,
    payload.code ?? `HTTP_${response.status}`,
    payload.message ?? response.statusText,
    payload.fieldErrors ?? {},
  )
}

function extractDownloadFilename(disposition: string | null, fallback: string): string {
  if (!disposition) return fallback
  const utf8Match = /filename\*=UTF-8''([^;\n]+)/i.exec(disposition)
  if (utf8Match && utf8Match[1]) {
    try {
      return decodeURIComponent(utf8Match[1].trim())
    } catch {
      return utf8Match[1].trim()
    }
  }
  const simpleMatch = /filename="?([^";\n]+)"?/i.exec(disposition)
  if (simpleMatch && simpleMatch[1]) {
    return simpleMatch[1].trim()
  }
  return fallback
}

export interface ExportPackResult {
  blob: Blob
  filename: string
}

export const catalogApi = {
  // ---- Summary ----
  getSummary(): Promise<CatalogSummary> {
    return apiRequest<CatalogSummary>(`${BASE}/summary`)
  },

  // ---- Ammo ----
  listAmmo(): Promise<AmmoDef[]> {
    return apiRequest<AmmoDef[]>(`${BASE}/ammo`)
  },
  createAmmo(payload: SaveAmmoPayload): Promise<AmmoDef> {
    return apiRequest<AmmoDef>(`${BASE}/ammo`, { method: 'POST', body: payload })
  },
  updateAmmo(id: string, payload: SaveAmmoPayload): Promise<AmmoDef> {
    return apiRequest<AmmoDef>(`${BASE}/ammo/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteAmmo(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/ammo/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- Weapons ----
  listWeapons(): Promise<WeaponDef[]> {
    return apiRequest<WeaponDef[]>(`${BASE}/weapons`)
  },
  createWeapon(payload: SaveWeaponPayload): Promise<WeaponDef> {
    return apiRequest<WeaponDef>(`${BASE}/weapons`, { method: 'POST', body: payload })
  },
  updateWeapon(id: string, payload: SaveWeaponPayload): Promise<WeaponDef> {
    return apiRequest<WeaponDef>(`${BASE}/weapons/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteWeapon(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/weapons/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- Sensors ----
  listSensors(): Promise<SensorDef[]> {
    return apiRequest<SensorDef[]>(`${BASE}/sensors`)
  },
  createSensor(payload: SaveSensorPayload): Promise<SensorDef> {
    return apiRequest<SensorDef>(`${BASE}/sensors`, { method: 'POST', body: payload })
  },
  updateSensor(id: string, payload: SaveSensorPayload): Promise<SensorDef> {
    return apiRequest<SensorDef>(`${BASE}/sensors/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteSensor(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/sensors/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- Comms ----
  listComms(): Promise<CommsDef[]> {
    return apiRequest<CommsDef[]>(`${BASE}/comms`)
  },
  createComms(payload: SaveCommsPayload): Promise<CommsDef> {
    return apiRequest<CommsDef>(`${BASE}/comms`, { method: 'POST', body: payload })
  },
  updateComms(id: string, payload: SaveCommsPayload): Promise<CommsDef> {
    return apiRequest<CommsDef>(`${BASE}/comms/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteComms(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/comms/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- EW ----
  listEw(): Promise<EwDef[]> {
    return apiRequest<EwDef[]>(`${BASE}/ew`)
  },
  createEw(payload: SaveEwPayload): Promise<EwDef> {
    return apiRequest<EwDef>(`${BASE}/ew`, { method: 'POST', body: payload })
  },
  updateEw(id: string, payload: SaveEwPayload): Promise<EwDef> {
    return apiRequest<EwDef>(`${BASE}/ew/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteEw(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/ew/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- Unit Templates ----
  listUnits(): Promise<UnitTemplate[]> {
    return apiRequest<UnitTemplate[]>(`${BASE}/units`)
  },
  getUnit(id: string): Promise<UnitTemplate> {
    return apiRequest<UnitTemplate>(`${BASE}/units/${encodeURIComponent(id)}`)
  },
  createUnit(payload: SaveUnitTemplatePayload): Promise<UnitTemplate> {
    return apiRequest<UnitTemplate>(`${BASE}/units`, { method: 'POST', body: payload })
  },
  updateUnit(id: string, payload: SaveUnitTemplatePayload): Promise<UnitTemplate> {
    return apiRequest<UnitTemplate>(`${BASE}/units/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteUnit(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/units/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- Map Object Templates ----
  listMapObjects(): Promise<MapObjectTemplate[]> {
    return apiRequest<MapObjectTemplate[]>(`${BASE}/map-objects`)
  },
  getMapObject(id: string): Promise<MapObjectTemplate> {
    return apiRequest<MapObjectTemplate>(`${BASE}/map-objects/${encodeURIComponent(id)}`)
  },
  createMapObject(payload: SaveMapObjectTemplatePayload): Promise<MapObjectTemplate> {
    return apiRequest<MapObjectTemplate>(`${BASE}/map-objects`, { method: 'POST', body: payload })
  },
  updateMapObject(id: string, payload: SaveMapObjectTemplatePayload): Promise<MapObjectTemplate> {
    return apiRequest<MapObjectTemplate>(`${BASE}/map-objects/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    })
  },
  deleteMapObject(id: string): Promise<void> {
    return apiRequest<void>(`${BASE}/map-objects/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  // ---- Packs & JSON Import ----
  async exportPack(includeAssets = true): Promise<ExportPackResult> {
    const url = `${BASE}/packs/export?includeAssets=${includeAssets ? 'true' : 'false'}`
    const response = await fetch(url, {
      method: 'GET',
      headers: buildAuthHeaders(),
    })
    if (!response.ok) {
      throw await parseErrorResponse(response)
    }
    const blob = await response.blob()
    const filename = extractDownloadFilename(
      response.headers.get('content-disposition'),
      'talos-catalog.talos-pack.zip',
    )
    return { blob, filename }
  },

  async importPack(file: File): Promise<PackImportReport> {
    const form = new FormData()
    form.append('file', file)
    const response = await fetch(`${BASE}/packs/import`, {
      method: 'POST',
      headers: buildAuthHeaders(),
      body: form,
    })
    if (!response.ok) {
      throw await parseErrorResponse(response)
    }
    return (await response.json()) as PackImportReport
  },

  importJson(payload: unknown): Promise<PackImportReport> {
    return apiRequest<PackImportReport>(`${BASE}/import/json`, {
      method: 'POST',
      body: payload,
    })
  },
}
