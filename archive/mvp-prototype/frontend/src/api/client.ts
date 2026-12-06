import type {
  AarResponse,
  BuildingFeature,
  CatalogBundle,
  EwDef,
  LosResult,
  ScenarioDef,
  SensorDef,
  SensorTrapFeature,
  SimEntity,
  SimOrder,
  SimStateView,
  TacticalGraphic,
  TerrainMap,
  TerrainMapSummary,
  UnitPlacement,
  UnitTemplate,
  ViewshedResult,
  WeaponDef,
  WeatherType,
} from '../types/talos';

async function jsonFetch<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, {
    headers: { 'Content-Type': 'application/json', ...(init?.headers || {}) },
    ...init,
  });
  if (!res.ok) {
    const msg = await res.text().catch(() => res.statusText);
    throw new Error(`HTTP ${res.status}: ${msg}`);
  }
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  return text ? (JSON.parse(text) as T) : (undefined as T);
}

export const api = {
  // Catalog
  getCatalog: () => jsonFetch<CatalogBundle>('/api/catalog'),
  importCatalog: (bundle: CatalogBundle, replace = false) =>
    jsonFetch<CatalogBundle>(`/api/catalog/import?replace=${replace}`, {
      method: 'POST',
      body: JSON.stringify(bundle),
    }),
  saveWeapon: (w: WeaponDef) =>
    jsonFetch<WeaponDef>('/api/catalog/weapons', { method: 'POST', body: JSON.stringify(w) }),
  deleteWeapon: (id: string) =>
    jsonFetch<void>(`/api/catalog/weapons/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  saveSensor: (s: SensorDef) =>
    jsonFetch<SensorDef>('/api/catalog/sensors', { method: 'POST', body: JSON.stringify(s) }),
  deleteSensor: (id: string) =>
    jsonFetch<void>(`/api/catalog/sensors/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  saveEw: (e: EwDef) =>
    jsonFetch<EwDef>('/api/catalog/ew', { method: 'POST', body: JSON.stringify(e) }),
  deleteEw: (id: string) =>
    jsonFetch<void>(`/api/catalog/ew/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  saveTemplate: (t: UnitTemplate) =>
    jsonFetch<UnitTemplate>('/api/catalog/templates', { method: 'POST', body: JSON.stringify(t) }),
  deleteTemplate: (id: string) =>
    jsonFetch<void>(`/api/catalog/templates/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Maps
  listMaps: () => jsonFetch<TerrainMapSummary[]>('/api/maps'),
  getMap: (id: string) => jsonFetch<TerrainMap>(`/api/maps/${encodeURIComponent(id)}`),
  saveMap: (m: TerrainMap) =>
    jsonFetch<TerrainMap>('/api/maps', { method: 'POST', body: JSON.stringify(m) }),
  deleteMap: (id: string) =>
    jsonFetch<void>(`/api/maps/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  generateMap: (req: {
    name: string;
    description: string;
    gridWidth: number;
    gridHeight: number;
    cellSizeM: number;
    preset: string;
    seed: number;
    originLat: number;
    originLon: number;
  }) => jsonFetch<TerrainMap>('/api/maps/generate', { method: 'POST', body: JSON.stringify(req) }),
  importGeoMap: (req: {
    name: string;
    description: string;
    gridWidth: number;
    gridHeight: number;
    cellSizeM: number;
    originLat: number;
    originLon: number;
    minElevationM: number;
    maxElevationM: number;
    asciiDem?: string;
    heightGrid?: number[];
    geoJson?: string;
    overlayImageDataUrl?: string;
    overlayOpacity?: number;
  }) => jsonFetch<TerrainMap>('/api/maps/import-geo', { method: 'POST', body: JSON.stringify(req) }),
  applyBrush: (
    mapId: string,
    req: {
      mode: string;
      worldX: number;
      worldY: number;
      radiusM: number;
      strength: number;
      surfaceCode: number;
      targetElevation: number;
    }
  ) =>
    jsonFetch<TerrainMap>(`/api/maps/${encodeURIComponent(mapId)}/brush`, {
      method: 'POST',
      body: JSON.stringify(req),
    }),
  addBuilding: (mapId: string, b: Partial<BuildingFeature>) =>
    jsonFetch<TerrainMap>(`/api/maps/${encodeURIComponent(mapId)}/buildings`, {
      method: 'POST',
      body: JSON.stringify(b),
    }),
  deleteBuilding: (mapId: string, bId: string) =>
    jsonFetch<TerrainMap>(`/api/maps/${encodeURIComponent(mapId)}/buildings/${encodeURIComponent(bId)}`, {
      method: 'DELETE',
    }),
  addTrap: (mapId: string, t: Partial<SensorTrapFeature>) =>
    jsonFetch<TerrainMap>(`/api/maps/${encodeURIComponent(mapId)}/traps`, {
      method: 'POST',
      body: JSON.stringify(t),
    }),
  deleteTrap: (mapId: string, tId: string) =>
    jsonFetch<TerrainMap>(`/api/maps/${encodeURIComponent(mapId)}/traps/${encodeURIComponent(tId)}`, {
      method: 'DELETE',
    }),
  checkLos: (mapId: string, x1: number, y1: number, h1: number, x2: number, y2: number, h2: number) =>
    jsonFetch<LosResult>(
      `/api/maps/${encodeURIComponent(mapId)}/los?x1=${x1}&y1=${y1}&h1=${h1}&x2=${x2}&y2=${y2}&h2=${h2}`
    ),
  computeViewshed: (mapId: string, x: number, y: number, height = 3.0, range = 1800) =>
    jsonFetch<ViewshedResult>(
      `/api/maps/${encodeURIComponent(mapId)}/viewshed?x=${x}&y=${y}&height=${height}&range=${range}`
    ),

  // Scenarios
  listScenarios: () => jsonFetch<ScenarioDef[]>('/api/scenarios'),
  getScenario: (id: string) => jsonFetch<ScenarioDef>(`/api/scenarios/${encodeURIComponent(id)}`),
  saveScenario: (s: ScenarioDef) =>
    jsonFetch<ScenarioDef>('/api/scenarios', { method: 'POST', body: JSON.stringify(s) }),
  deleteScenario: (id: string) =>
    jsonFetch<void>(`/api/scenarios/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  // Simulation
  getSimState: (role: string) => jsonFetch<SimStateView>(`/api/sim/state?role=${encodeURIComponent(role)}`),
  loadScenario: (scenarioId: string, role: string) =>
    jsonFetch<SimStateView>(`/api/sim/load/${encodeURIComponent(scenarioId)}?role=${encodeURIComponent(role)}`, {
      method: 'POST',
    }),
  startSim: () => jsonFetch('/api/sim/start', { method: 'POST' }),
  pauseSim: () => jsonFetch('/api/sim/pause', { method: 'POST' }),
  setSpeed: (timeScale: number) =>
    jsonFetch('/api/sim/speed', { method: 'POST', body: JSON.stringify({ timeScale }) }),
  setEnvironment: (timeOfDayHours?: number, weather?: WeatherType) =>
    jsonFetch('/api/sim/environment', {
      method: 'POST',
      body: JSON.stringify({ timeOfDayHours, weather }),
    }),
  issueOrder: (entityIds: string[], order: SimOrder, role: string) =>
    jsonFetch('/api/sim/orders', { method: 'POST', body: JSON.stringify({ entityIds, order, role }) }),
  spawnEntity: (placement: UnitPlacement) =>
    jsonFetch<SimEntity>('/api/sim/entities', { method: 'POST', body: JSON.stringify(placement) }),
  deleteEntity: (id: string) =>
    jsonFetch<void>(`/api/sim/entities/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  resupplyEntity: (id: string) =>
    jsonFetch<void>(`/api/sim/entities/${encodeURIComponent(id)}/resupply`, { method: 'POST' }),
  addGraphic: (g: Partial<TacticalGraphic>) =>
    jsonFetch<TacticalGraphic>('/api/sim/graphics', { method: 'POST', body: JSON.stringify(g) }),
  deleteGraphic: (id: string) =>
    jsonFetch<void>(`/api/sim/graphics/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  getAar: () => jsonFetch<AarResponse>('/api/sim/aar'),
};
