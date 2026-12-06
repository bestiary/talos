import React, { useEffect, useState } from 'react';
import {
  LayoutGrid,
  Play,
  Pause,
  RotateCcw,
  X,
  Users,
  Monitor,
} from 'lucide-react';
import { api } from '../../api/client';
import { useTalosStore, type SeatRole, type ServiceId } from '../../store/useTalosStore';
import { DESKTOP_SHORTCUTS, SERVICE_META } from './services';
import { formatSimTime } from '../../utils/tactical';

interface Props {
  onChangeRole: (role: SeatRole) => void;
}

const PINNED_SERVICES: ServiceId[] = ['SIM', 'MAPS', 'ARMORY', 'SCENARIOS', 'AAR', 'UAV'];

export const TaskbarTray: React.FC<Props> = ({ onChangeRole }) => {
  const activeService = useTalosStore((s) => s.activeService);
  const openServices = useTalosStore((s) => s.openServices);
  const openService = useTalosStore((s) => s.openService);
  const minimizeToDesktop = useTalosStore((s) => s.minimizeToDesktop);
  const closeService = useTalosStore((s) => s.closeService);
  const simState = useTalosStore((s) => s.simState);
  const role = useTalosStore((s) => s.role);
  const wsConnected = useTalosStore((s) => s.wsConnected);

  const [menuOpen, setMenuOpen] = useState(false);
  const [clockText, setClockText] = useState('');

  useEffect(() => {
    const tick = () => {
      const now = new Date();
      setClockText(
        `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`
      );
    };
    tick();
    const id = window.setInterval(tick, 15000);
    return () => clearInterval(id);
  }, []);

  const handleTogglePlay = async () => {
    if (!simState) return;
    if (simState.running) await api.pauseSim();
    else await api.startSim();
  };

  return (
    <footer className="h-11 bg-[#18191c] border-t border-white/[0.07] px-2.5 flex items-center justify-between gap-2 shrink-0 relative z-40">
      {/* Start / App Launcher Popup Menu */}
      {menuOpen && (
        <>
          <div className="fixed inset-0 z-30" onClick={() => setMenuOpen(false)} />
          <div className="absolute bottom-12 left-2 w-72 bg-[#232529] border border-white/[0.08] rounded-lg shadow-2xl p-2 z-50">
            <div className="px-2 py-1.5 text-[11px] font-semibold text-neutral-400 uppercase tracking-wider">
              Сервіси TALOS
            </div>
            <div className="space-y-0.5">
              {DESKTOP_SHORTCUTS.map((sc) => {
                const Icon = sc.icon;
                return (
                  <button
                    key={sc.key}
                    onClick={() => {
                      openService(sc.serviceId, sc.viewMode ? { viewMode: sc.viewMode } : undefined);
                      setMenuOpen(false);
                    }}
                    className="w-full px-2.5 py-2 rounded-md hover:bg-[#303339] flex items-center gap-2.5 text-left transition-colors"
                  >
                    <div className="w-7 h-7 rounded bg-[#2d3036] flex items-center justify-center text-neutral-200 shrink-0">
                      <Icon className="w-3.5 h-3.5" />
                    </div>
                    <div className="min-w-0">
                      <div className="text-xs font-medium text-neutral-200 truncate">{sc.title}</div>
                      <div className="text-[10px] text-neutral-500 truncate">{sc.subtitle}</div>
                    </div>
                  </button>
                );
              })}
            </div>
            <div className="mt-1.5 pt-1.5 border-t border-white/[0.06]">
              <button
                onClick={() => {
                  minimizeToDesktop();
                  setMenuOpen(false);
                }}
                className="w-full px-2.5 py-1.5 rounded hover:bg-[#303339] flex items-center gap-2 text-xs text-neutral-300"
              >
                <Monitor className="w-3.5 h-3.5" />
                <span>Показати робочий стіл</span>
              </button>
            </div>
          </div>
        </>
      )}

      {/* Left: Start Menu + Desktop toggle + Quick Service Tabs */}
      <div className="flex items-center gap-1 min-w-0 overflow-x-auto">
        <button
          onClick={() => setMenuOpen((o) => !o)}
          className={`h-8 px-2.5 rounded flex items-center gap-1.5 text-xs font-semibold transition-colors shrink-0 ${
            menuOpen ? 'bg-[#363940] text-white' : 'bg-[#24262b] hover:bg-[#2f3238] text-neutral-200'
          }`}
          title="Меню сервісів"
        >
          <LayoutGrid className="w-3.5 h-3.5" />
          <span>TALOS</span>
        </button>

        <button
          onClick={minimizeToDesktop}
          className={`h-8 px-2 rounded flex items-center gap-1.5 text-xs transition-colors shrink-0 ${
            activeService === null
              ? 'bg-[#32353b] text-white'
              : 'text-neutral-400 hover:bg-[#25272c] hover:text-neutral-200'
          }`}
          title="Робочий стіл"
        >
          <Monitor className="w-3.5 h-3.5" />
          <span className="hidden md:inline">Стіл</span>
        </button>

        <div className="w-px h-5 bg-white/[0.08] mx-1 shrink-0" />

        {/* Fast Service Switcher in Tray */}
        <div className="flex items-center gap-1">
          {PINNED_SERVICES.map((sid) => {
            const meta = SERVICE_META[sid];
            const Icon = meta.icon;
            const isOpen = openServices.includes(sid);
            const isActive = activeService === sid;
            return (
              <div
                key={sid}
                className={`group relative h-8 rounded flex items-center transition-colors shrink-0 ${
                  isActive
                    ? 'bg-[#34373e] text-white'
                    : isOpen
                      ? 'bg-[#24262b] text-neutral-200 hover:bg-[#2d3036]'
                      : 'text-neutral-400 hover:bg-[#23252a] hover:text-neutral-200'
                }`}
              >
                <button
                  onClick={() => (isActive ? minimizeToDesktop() : openService(sid))}
                  className="h-full px-2.5 flex items-center gap-1.5 text-xs font-medium"
                  title={meta.title}
                >
                  <Icon className="w-3.5 h-3.5 shrink-0" />
                  <span className="whitespace-nowrap">{meta.shortTitle}</span>
                </button>
                {isOpen && (
                  <button
                    onClick={(e) => {
                      e.stopPropagation();
                      closeService(sid);
                    }}
                    className="pr-1.5 pl-0.5 text-neutral-500 hover:text-neutral-200 opacity-0 group-hover:opacity-100 transition-opacity"
                    title="Закрити сервіс"
                  >
                    <X className="w-3 h-3" />
                  </button>
                )}
                {/* Subtle indicator bar for open/active service */}
                {isOpen && (
                  <span
                    className={`absolute bottom-0.5 left-2 right-2 h-[2px] rounded-full ${
                      isActive ? 'bg-neutral-200' : 'bg-neutral-500/60'
                    }`}
                  />
                )}
              </div>
            );
          })}
        </div>
      </div>

      {/* Right: System Tray (Sim control, Role, LAN seats, Clock) */}
      <div className="flex items-center gap-1.5 shrink-0">
        {simState && (
          <div className="flex items-center gap-1 bg-[#222428] rounded px-1.5 h-8">
            <button
              onClick={handleTogglePlay}
              className="w-6 h-6 rounded hover:bg-[#34373e] flex items-center justify-center text-neutral-200"
              title={simState.running ? 'Пауза симуляції' : 'Запустити симуляцію'}
            >
              {simState.running ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
            </button>
            <button
              onClick={() => simState.scenarioId && api.loadScenario(simState.scenarioId, role)}
              className="w-6 h-6 rounded hover:bg-[#34373e] flex items-center justify-center text-neutral-400 hover:text-neutral-200"
              title="Перезапустити сценарій"
            >
              <RotateCcw className="w-3 h-3" />
            </button>
            <span className="font-mono text-[11px] text-neutral-300 px-1">
              T+{formatSimTime(simState.simTime)}
            </span>
            <select
              value={Math.round(simState.timeScale)}
              onChange={(e) => api.setSpeed(Number(e.target.value))}
              className="bg-[#2c2e34] rounded px-1 py-0.5 text-[11px] font-mono text-neutral-200 focus:outline-none cursor-pointer"
              title="Швидкість симуляції"
            >
              <option value={1}>1x</option>
              <option value={2}>2x</option>
              <option value={4}>4x</option>
              <option value={8}>8x</option>
            </select>
          </div>
        )}

        {/* Role switcher in tray */}
        <div className="flex items-center gap-1.5 bg-[#222428] rounded px-2 h-8">
          <span
            className={`w-1.5 h-1.5 rounded-full ${wsConnected ? 'bg-[#7fa68a]' : 'bg-[#b86b6b]'}`}
            title={wsConnected ? 'Підключено до сервера' : 'Немає звʼязку'}
          />
          <select
            value={role}
            onChange={(e) => onChangeRole(e.target.value as SeatRole)}
            className="bg-transparent text-xs font-medium text-neutral-200 focus:outline-none cursor-pointer"
            title="Роль робочого місця (Туман війни)"
          >
            <option value="EXCON" className="bg-[#232529]">EXCON</option>
            <option value="BLUE" className="bg-[#232529]">Сині</option>
            <option value="RED" className="bg-[#232529]">Червоні</option>
          </select>
        </div>

        <div
          className="hidden lg:flex items-center gap-1.5 bg-[#222428] rounded px-2 h-8 text-[11px] text-neutral-400 font-mono"
          title="Активні робочі місця у мережі"
        >
          <Users className="w-3 h-3" />
          <span>{simState?.connectedSeats ?? 1}/30</span>
        </div>

        <div className="px-2 text-xs font-mono text-neutral-300 hidden sm:block">
          {clockText}
        </div>
      </div>
    </footer>
  );
};
