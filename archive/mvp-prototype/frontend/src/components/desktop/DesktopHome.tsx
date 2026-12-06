import React from 'react';
import { DESKTOP_SHORTCUTS } from './services';
import { useTalosStore } from '../../store/useTalosStore';
import { formatSimTime } from '../../utils/tactical';

export const DesktopHome: React.FC = () => {
  const openService = useTalosStore((s) => s.openService);
  const openServices = useTalosStore((s) => s.openServices);
  const simState = useTalosStore((s) => s.simState);
  const maps = useTalosStore((s) => s.maps);
  const catalog = useTalosStore((s) => s.catalog);
  const scenarios = useTalosStore((s) => s.scenarios);

  return (
    <div
      className="flex-1 h-full w-full relative overflow-hidden flex flex-col justify-between p-8"
      style={{
        backgroundColor: '#1e2024',
        backgroundImage:
          'radial-gradient(circle at 20% 20%, rgba(255,255,255,0.025) 0%, transparent 50%), radial-gradient(circle at 80% 80%, rgba(0,0,0,0.22) 0%, transparent 60%)',
      }}
    >
      {/* Top minimal desktop header */}
      <div className="flex items-start justify-between">
        <div>
          <div className="text-xs font-semibold tracking-[0.18em] text-neutral-400 uppercase">
            TALOS WORKSTATION
          </div>
          <div className="text-[11px] text-neutral-500 mt-0.5">
            Автономний комплекс тактико-оперативного моделювання
          </div>
        </div>

        {/* Minimal monochrome desktop status widget */}
        {simState && (
          <div className="bg-[#25272b]/85 rounded-lg px-4 py-2.5 text-right space-y-0.5">
            <div className="text-xs font-medium text-neutral-200">{simState.scenarioName}</div>
            <div className="text-[11px] text-neutral-400 font-mono flex items-center justify-end gap-2.5">
              <span>{simState.running ? 'Активна' : 'Пауза'}</span>
              <span>•</span>
              <span>T+{formatSimTime(simState.simTime)}</span>
              <span>•</span>
              <span>
                Юніти: {simState.stats.blueAlive + simState.stats.redAlive}
              </span>
            </div>
          </div>
        )}
      </div>

      {/* PC Desktop Icons Grid */}
      <div className="my-auto max-w-4xl">
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          {DESKTOP_SHORTCUTS.map((item) => {
            const Icon = item.icon;
            const isRunning = openServices.includes(item.serviceId);
            return (
              <button
                key={item.key}
                onClick={() => openService(item.serviceId, item.viewMode ? { viewMode: item.viewMode } : undefined)}
                className="group flex flex-col items-center text-center p-4 rounded-xl bg-transparent hover:bg-[#2a2c31]/85 active:bg-[#32353b] transition-colors cursor-pointer"
              >
                <div className="relative w-14 h-14 rounded-2xl bg-[#2a2c31] group-hover:bg-[#34373e] flex items-center justify-center text-neutral-200 shadow-sm transition-colors mb-2.5">
                  <Icon className="w-6 h-6 stroke-[1.6]" />
                  {isRunning && (
                    <span
                      className="absolute -bottom-1 w-1.5 h-1.5 rounded-full bg-neutral-300"
                      title="Сервіс відкрито"
                    />
                  )}
                </div>
                <span className="text-xs font-medium text-neutral-200 leading-snug">
                  {item.title}
                </span>
                <span className="text-[10px] text-neutral-500 mt-0.5 leading-tight">
                  {item.subtitle}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Subtle bottom desktop summary */}
      <div className="flex items-center justify-between text-[11px] text-neutral-500">
        <div className="flex items-center gap-4">
          <span>Карт: {maps.length}</span>
          <span>Платформ: {catalog.templates.length}</span>
          <span>Озброєння: {catalog.weapons.length}</span>
          <span>Сценаріїв: {scenarios.length}</span>
        </div>
        <div>Натисніть на іконку для запуску або перемикайтесь через трей знизу</div>
      </div>
    </div>
  );
};
