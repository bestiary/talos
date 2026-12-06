import React, { useEffect, useRef, useState } from 'react';
import { Map as MapIcon, Box, Columns, Video, Sun, CloudRain } from 'lucide-react';
import { api } from './api/client';
import { DesktopHome } from './components/desktop/DesktopHome';
import { TaskbarTray } from './components/desktop/TaskbarTray';
import { ServiceWindowBar } from './components/desktop/ServiceWindowBar';
import { TacticalSidebar } from './components/hud/TacticalSidebar';
import { EventLogBar } from './components/hud/EventLogBar';
import { TacticalMap2D } from './components/map2d/TacticalMap2D';
import { TacticalView3D } from './components/view3d/TacticalView3D';
import { ArmoryConstructor } from './components/editors/ArmoryConstructor';
import { MapStudio } from './components/editors/MapStudio';
import { ScenarioBuilder } from './components/editors/ScenarioBuilder';
import { AarPanel } from './components/aar/AarPanel';
import { useTalosStore, type SeatRole, type ViewMode } from './store/useTalosStore';
import type { WeatherType } from './types/talos';

export default function App() {
  const activeService = useTalosStore((s) => s.activeService);
  const viewMode = useTalosStore((s) => s.viewMode);
  const setViewMode = useTalosStore((s) => s.setViewMode);
  const role = useTalosStore((s) => s.role);
  const setRole = useTalosStore((s) => s.setRole);
  const simState = useTalosStore((s) => s.simState);
  const scenarios = useTalosStore((s) => s.scenarios);
  const showUavPip = useTalosStore((s) => s.showUavPip);
  const setShowUavPip = useTalosStore((s) => s.setShowUavPip);
  const setActiveTool = useTalosStore((s) => s.setActiveTool);
  const setCamera3DMode = useTalosStore((s) => s.setCamera3DMode);
  const setFocusCoords = useTalosStore((s) => s.setFocusCoords);
  const setAarReplayIndex = useTalosStore((s) => s.setAarReplayIndex);
  const bootstrap = useTalosStore((s) => s.bootstrap);
  const setSimStateFromWs = useTalosStore((s) => s.setSimStateFromWs);
  const setWsConnected = useTalosStore((s) => s.setWsConnected);

  const wsRef = useRef<WebSocket | null>(null);
  const [bootError, setBootError] = useState<string | null>(null);

  useEffect(() => {
    bootstrap().catch((err) => setBootError(String(err)));
  }, [bootstrap]);

  useEffect(() => {
    let closed = false;
    let reconnectTimer: number | null = null;

    const connect = () => {
      if (closed) return;
      const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
      const currentRole = useTalosStore.getState().role;
      const ws = new WebSocket(`${proto}//${window.location.host}/ws/sim?role=${currentRole}`);
      wsRef.current = ws;

      ws.onopen = () => setWsConnected(true);
      ws.onmessage = (evt) => {
        try {
          const data = JSON.parse(evt.data);
          setSimStateFromWs(data);
        } catch {
          // ignore malformed frames
        }
      };
      ws.onclose = () => {
        setWsConnected(false);
        if (!closed) {
          reconnectTimer = window.setTimeout(connect, 2000);
        }
      };
      ws.onerror = () => ws.close();
    };

    connect();
    return () => {
      closed = true;
      if (reconnectTimer) clearTimeout(reconnectTimer);
      wsRef.current?.close();
    };
  }, [setSimStateFromWs, setWsConnected]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setActiveTool('SELECT');
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [setActiveTool]);

  const handleChangeRole = (nextRole: SeatRole) => {
    setRole(nextRole);
    if (wsRef.current && wsRef.current.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ type: 'SET_ROLE', role: nextRole }));
    }
  };

  const handleLoadScenario = async (scenId: string) => {
    setAarReplayIndex(null);
    await api.loadScenario(scenId, role);
  };

  return (
    <div className="w-screen h-screen flex flex-col bg-tac-bg text-neutral-200 overflow-hidden">
      {bootError && (
        <div className="bg-[#382729] px-4 py-1.5 text-xs text-[#e8b4b8] shrink-0">
          Помилка підключення до сервера TALOS: {bootError}
        </div>
      )}

      {/* Main Workspace Area: Desktop Home OR Active Service Window */}
      <div className="flex-1 flex flex-col overflow-hidden min-h-0">
        {activeService === null && <DesktopHome />}

        {activeService === 'SIM' && (
          <div className="flex-1 flex flex-col overflow-hidden">
            <ServiceWindowBar serviceId="SIM">
              {simState && (
                <>
                  <select
                    value={simState.scenarioId || ''}
                    onChange={(e) => handleLoadScenario(e.target.value)}
                    className="bg-[#1b1c1f] border border-white/[0.08] rounded px-2 py-1 text-xs text-neutral-200 max-w-[230px] truncate"
                    title="Обрати активний сценарій"
                  >
                    {scenarios.map((sc) => (
                      <option key={sc.id} value={sc.id} className="bg-[#232529]">
                        {sc.name}
                      </option>
                    ))}
                  </select>

                  <div className="flex items-center bg-[#1b1c1f] rounded p-0.5">
                    {(
                      [
                        ['2D', '2D', MapIcon],
                        ['SPLIT', '2D+3D', Columns],
                        ['3D', '3D', Box],
                      ] as [ViewMode, string, React.FC<{ className?: string }>][]
                    ).map(([m, lbl, Icon]) => (
                      <button
                        key={m}
                        onClick={() => setViewMode(m)}
                        className={`px-2 py-0.5 rounded text-[11px] font-medium flex items-center gap-1 transition-colors ${
                          viewMode === m ? 'bg-[#3c4048] text-white' : 'text-neutral-400 hover:text-neutral-200'
                        }`}
                      >
                        <Icon className="w-3 h-3" />
                        <span>{lbl}</span>
                      </button>
                    ))}
                  </div>

                  {viewMode === '2D' && (
                    <button
                      onClick={() => setShowUavPip(!showUavPip)}
                      className={`px-2 py-1 rounded text-[11px] flex items-center gap-1 transition-colors ${
                        showUavPip ? 'bg-[#3c4048] text-white' : 'bg-[#2c2f35] text-neutral-300 hover:bg-[#353840]'
                      }`}
                    >
                      <Video className="w-3 h-3" />
                      <span>БПЛА</span>
                    </button>
                  )}

                  <div className="hidden lg:flex items-center gap-1.5 bg-[#1b1c1f] rounded px-2 py-1 text-[11px] text-neutral-300">
                    <Sun className="w-3 h-3 text-neutral-400" />
                    <select
                      value={Math.floor(simState.timeOfDayHours)}
                      onChange={(e) => api.setEnvironment(Number(e.target.value), undefined)}
                      className="bg-transparent focus:outline-none cursor-pointer"
                    >
                      <option value={6} className="bg-[#232529]">06:00</option>
                      <option value={10} className="bg-[#232529]">10:00</option>
                      <option value={18} className="bg-[#232529]">18:00</option>
                      <option value={23} className="bg-[#232529]">23:00</option>
                    </select>
                    <span className="text-neutral-600">|</span>
                    <CloudRain className="w-3 h-3 text-neutral-400" />
                    <select
                      value={simState.weather}
                      onChange={(e) => api.setEnvironment(undefined, e.target.value as WeatherType)}
                      className="bg-transparent focus:outline-none cursor-pointer"
                    >
                      <option value="CLEAR" className="bg-[#232529]">Ясно</option>
                      <option value="OVERCAST" className="bg-[#232529]">Хмарно</option>
                      <option value="FOG" className="bg-[#232529]">Туман</option>
                      <option value="RAIN" className="bg-[#232529]">Дощ</option>
                    </select>
                  </div>
                </>
              )}
            </ServiceWindowBar>

            <div className="flex-1 flex overflow-hidden">
              <TacticalSidebar />
              <main className="flex-1 flex flex-col overflow-hidden">
                <div className="flex-1 relative flex overflow-hidden">
                  {(viewMode === '2D' || viewMode === 'SPLIT') && (
                    <div
                      className={`relative h-full ${
                        viewMode === 'SPLIT' ? 'w-1/2 border-r border-white/[0.06]' : 'w-full'
                      }`}
                    >
                      <TacticalMap2D
                        onUnitDoubleClick={(unit) => {
                          setFocusCoords(unit.x, unit.y);
                          setCamera3DMode('FOLLOW');
                        }}
                      />
                      {viewMode === '2D' && showUavPip && (
                        <div className="absolute bottom-3 right-3 w-80 h-52 rounded-md overflow-hidden border border-white/15 shadow-2xl z-10 bg-[#1b1c1f]">
                          <TacticalView3D compactUavOnly />
                        </div>
                      )}
                    </div>
                  )}

                  {(viewMode === '3D' || viewMode === 'SPLIT') && (
                    <div className={`relative h-full ${viewMode === 'SPLIT' ? 'w-1/2' : 'w-full'}`}>
                      <TacticalView3D />
                    </div>
                  )}
                </div>
                <EventLogBar />
              </main>
            </div>
          </div>
        )}

        {activeService === 'UAV' && (
          <div className="flex-1 flex flex-col overflow-hidden">
            <ServiceWindowBar serviceId="UAV" />
            <div className="flex-1 relative overflow-hidden">
              <TacticalView3D compactUavOnly />
            </div>
          </div>
        )}

        {activeService === 'MAPS' && (
          <div className="flex-1 flex flex-col overflow-hidden">
            <ServiceWindowBar serviceId="MAPS" />
            <MapStudio />
          </div>
        )}

        {activeService === 'ARMORY' && (
          <div className="flex-1 flex flex-col overflow-hidden">
            <ServiceWindowBar serviceId="ARMORY" />
            <ArmoryConstructor />
          </div>
        )}

        {activeService === 'SCENARIOS' && (
          <div className="flex-1 flex flex-col overflow-hidden">
            <ServiceWindowBar serviceId="SCENARIOS" />
            <ScenarioBuilder />
          </div>
        )}

        {activeService === 'AAR' && (
          <div className="flex-1 flex flex-col overflow-hidden">
            <ServiceWindowBar serviceId="AAR" />
            <AarPanel />
          </div>
        )}
      </div>

      {/* Persistent OS-style Bottom Taskbar & System Tray */}
      <TaskbarTray onChangeRole={handleChangeRole} />
    </div>
  );
}
