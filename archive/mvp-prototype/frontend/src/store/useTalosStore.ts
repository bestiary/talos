import { create } from 'zustand';
import { api } from '../api/client';
import type {
  AarResponse,
  CatalogBundle,
  LosResult,
  ScenarioDef,
  SimStateView,
  TerrainMap,
  TerrainMapSummary,
  ViewshedResult,
} from '../types/talos';

export type ServiceId = 'SIM' | 'MAPS' | 'ARMORY' | 'SCENARIOS' | 'AAR' | 'UAV';
export type ViewMode = '2D' | '3D' | 'SPLIT';
export type SeatRole = 'EXCON' | 'BLUE' | 'RED';
export type Camera3DMode = 'FREE' | 'KSP_EYE' | 'FOLLOW' | 'UAV_EO' | 'UAV_FLIR';
export type MapTool =
  | 'SELECT'
  | 'MOVE'
  | 'ATTACK_MOVE'
  | 'PATROL'
  | 'FIRE_MISSION'
  | 'UAV_ORBIT'
  | 'FPV_STRIKE'
  | 'SEARCH_AREA'
  | 'LOS_LINE'
  | 'VIEWSHED'
  | 'SPAWN_UNIT'
  | 'DRAW_LINE';

interface TalosStore {
  // PC Desktop & Taskbar state
  activeService: ServiceId | null; // null = Desktop Home Screen
  openServices: ServiceId[];

  viewMode: ViewMode;
  role: SeatRole;
  camera3DMode: Camera3DMode;
  activeTool: MapTool;
  activeFormation: 'COLUMN' | 'LINE' | 'WEDGE' | 'ECHELON';
  spawnTemplateId: string;
  spawnFaction: 'BLUE' | 'RED' | 'CIVILIAN';
  spawnDisguised: boolean;

  wsConnected: boolean;
  simState: SimStateView | null;
  activeMap: TerrainMap | null;
  catalog: CatalogBundle;
  maps: TerrainMapSummary[];
  scenarios: ScenarioDef[];
  aarData: AarResponse | null;
  aarReplayIndex: number | null;

  selectedEntityIds: string[];
  activeUavId: string | null;
  showUavPip: boolean;
  uavThermalMode: boolean;

  losOverlay: { x1: number; y1: number; x2: number; y2: number; result: LosResult } | null;
  viewshedOverlay: ViewshedResult | null;
  focusCoords: { x: number; y: number; ts: number } | null;

  // Desktop Window actions
  openService: (id: ServiceId, opts?: { viewMode?: ViewMode }) => void;
  minimizeToDesktop: () => void;
  closeService: (id: ServiceId) => void;

  // Simulation / UI actions
  setViewMode: (m: ViewMode) => void;
  setRole: (r: SeatRole) => void;
  setCamera3DMode: (c: Camera3DMode) => void;
  setActiveTool: (t: MapTool) => void;
  setActiveFormation: (f: 'COLUMN' | 'LINE' | 'WEDGE' | 'ECHELON') => void;
  setSpawnConfig: (templateId: string, faction: 'BLUE' | 'RED' | 'CIVILIAN', disguised?: boolean) => void;
  setSelectedEntityIds: (ids: string[]) => void;
  toggleSelectEntity: (id: string, multi?: boolean) => void;
  setActiveUavId: (id: string | null) => void;
  setShowUavPip: (show: boolean) => void;
  setUavThermalMode: (thermal: boolean) => void;
  setLosOverlay: (los: { x1: number; y1: number; x2: number; y2: number; result: LosResult } | null) => void;
  setViewshedOverlay: (v: ViewshedResult | null) => void;
  setFocusCoords: (x: number, y: number) => void;
  setAarReplayIndex: (idx: number | null) => void;

  bootstrap: () => Promise<void>;
  refreshCatalog: () => Promise<void>;
  refreshMaps: () => Promise<void>;
  refreshScenarios: () => Promise<void>;
  refreshActiveMap: (mapId: string) => Promise<void>;
  refreshAar: () => Promise<void>;
  setSimStateFromWs: (state: SimStateView) => void;
  setWsConnected: (connected: boolean) => void;
  setActiveMapDirect: (map: TerrainMap) => void;
}

export const useTalosStore = create<TalosStore>((set, get) => ({
  activeService: null, // Starts on PC Desktop Home!
  openServices: [],

  viewMode: 'SPLIT',
  role: 'EXCON',
  camera3DMode: 'FREE',
  activeTool: 'SELECT',
  activeFormation: 'WEDGE',
  spawnTemplateId: 'tpl-inf-squad',
  spawnFaction: 'BLUE',
  spawnDisguised: false,

  wsConnected: false,
  simState: null,
  activeMap: null,
  catalog: { weapons: [], sensors: [], ewSystems: [], templates: [] },
  maps: [],
  scenarios: [],
  aarData: null,
  aarReplayIndex: null,

  selectedEntityIds: [],
  activeUavId: null,
  showUavPip: false,
  uavThermalMode: true,

  losOverlay: null,
  viewshedOverlay: null,
  focusCoords: null,

  openService: (id, opts) => {
    set((s) => ({
      activeService: id,
      openServices: s.openServices.includes(id) ? s.openServices : [...s.openServices, id],
      viewMode: opts?.viewMode ?? s.viewMode,
      aarReplayIndex: id === 'AAR' ? s.aarReplayIndex : null,
    }));
    if (id === 'AAR') {
      get().refreshAar();
    }
  },

  minimizeToDesktop: () => set({ activeService: null }),

  closeService: (id) =>
    set((s) => {
      const nextOpen = s.openServices.filter((x) => x !== id);
      const nextActive =
        s.activeService === id ? (nextOpen.length > 0 ? nextOpen[nextOpen.length - 1] : null) : s.activeService;
      return {
        openServices: nextOpen,
        activeService: nextActive,
        aarReplayIndex: id === 'AAR' ? null : s.aarReplayIndex,
      };
    }),

  setViewMode: (viewMode) => set({ viewMode }),
  setRole: (role) => set({ role, selectedEntityIds: [] }),
  setCamera3DMode: (camera3DMode) => set({ camera3DMode }),
  setActiveTool: (activeTool) => set({ activeTool }),
  setActiveFormation: (activeFormation) => set({ activeFormation }),
  setSpawnConfig: (spawnTemplateId, spawnFaction, spawnDisguised = false) =>
    set({ spawnTemplateId, spawnFaction, spawnDisguised }),
  setSelectedEntityIds: (selectedEntityIds) => set({ selectedEntityIds }),
  toggleSelectEntity: (id, multi = false) =>
    set((s) => {
      if (!multi) return { selectedEntityIds: [id] };
      return {
        selectedEntityIds: s.selectedEntityIds.includes(id)
          ? s.selectedEntityIds.filter((x) => x !== id)
          : [...s.selectedEntityIds, id],
      };
    }),
  setActiveUavId: (activeUavId) => set({ activeUavId }),
  setShowUavPip: (showUavPip) => set({ showUavPip }),
  setUavThermalMode: (uavThermalMode) => set({ uavThermalMode }),
  setLosOverlay: (losOverlay) => set({ losOverlay }),
  setViewshedOverlay: (viewshedOverlay) => set({ viewshedOverlay }),
  setFocusCoords: (x, y) => set({ focusCoords: { x, y, ts: Date.now() } }),
  setAarReplayIndex: (aarReplayIndex) => set({ aarReplayIndex }),
  setWsConnected: (wsConnected) => set({ wsConnected }),
  setActiveMapDirect: (activeMap) => set({ activeMap }),

  bootstrap: async () => {
    const [catalog, maps, scenarios, simState] = await Promise.all([
      api.getCatalog(),
      api.listMaps(),
      api.listScenarios(),
      api.getSimState(get().role),
    ]);
    set({ catalog, maps, scenarios, simState });
    if (simState?.mapId) {
      await get().refreshActiveMap(simState.mapId);
    }
    const firstUav = simState?.entities.find((e) => {
      const tpl = catalog.templates.find((t) => t.id === e.templateId);
      return tpl && (tpl.category === 'UAV_RECON' || tpl.category === 'UAV_FPV');
    });
    if (firstUav) {
      set({ activeUavId: firstUav.id });
    }
  },

  refreshCatalog: async () => {
    const catalog = await api.getCatalog();
    set({ catalog });
  },

  refreshMaps: async () => {
    const maps = await api.listMaps();
    set({ maps });
  },

  refreshScenarios: async () => {
    const scenarios = await api.listScenarios();
    set({ scenarios });
  },

  refreshActiveMap: async (mapId: string) => {
    const map = await api.getMap(mapId);
    set({ activeMap: map, losOverlay: null, viewshedOverlay: null });
  },

  refreshAar: async () => {
    const aarData = await api.getAar();
    set({ aarData });
  },

  setSimStateFromWs: (simState) => {
    const prevMapId = get().activeMap?.id;
    const prevUav = get().activeUavId;
    set({ simState });
    if (simState.mapId && simState.mapId !== prevMapId) {
      get().refreshActiveMap(simState.mapId);
    }
    if (!prevUav || !simState.entities.some((e) => e.id === prevUav)) {
      const catalog = get().catalog;
      const firstUav = simState.entities.find((e) => {
        const tpl = catalog.templates.find((t) => t.id === e.templateId);
        return tpl && (tpl.category === 'UAV_RECON' || tpl.category === 'UAV_FPV') && e.alive;
      });
      if (firstUav) set({ activeUavId: firstUav.id });
    }
  },
}));
