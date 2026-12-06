import React, { useState } from 'react';
import {
  Crosshair,
  Navigation,
  Eye,
  Radio,
  Search,
  Hand,
  Target,
  PlusCircle,
  Trash2,
  RefreshCw,
  ShieldAlert,
  Plane,
  Flame,
  PenTool,
  Compass,
} from 'lucide-react';
import { api } from '../../api/client';
import { useTalosStore, type MapTool } from '../../store/useTalosStore';

export const TacticalSidebar: React.FC = () => {
  const simState = useTalosStore((s) => s.simState);
  const catalog = useTalosStore((s) => s.catalog);
  const role = useTalosStore((s) => s.role);
  const selectedEntityIds = useTalosStore((s) => s.selectedEntityIds);
  const toggleSelectEntity = useTalosStore((s) => s.toggleSelectEntity);
  const setSelectedEntityIds = useTalosStore((s) => s.setSelectedEntityIds);
  const activeTool = useTalosStore((s) => s.activeTool);
  const setActiveTool = useTalosStore((s) => s.setActiveTool);
  const activeFormation = useTalosStore((s) => s.activeFormation);
  const setActiveFormation = useTalosStore((s) => s.setActiveFormation);
  const spawnTemplateId = useTalosStore((s) => s.spawnTemplateId);
  const spawnFaction = useTalosStore((s) => s.spawnFaction);
  const spawnDisguised = useTalosStore((s) => s.spawnDisguised);
  const setSpawnConfig = useTalosStore((s) => s.setSpawnConfig);
  const setFocusCoords = useTalosStore((s) => s.setFocusCoords);
  const setCamera3DMode = useTalosStore((s) => s.setCamera3DMode);
  const setActiveUavId = useTalosStore((s) => s.setActiveUavId);

  const [oobFilter, setOobFilter] = useState<'ALL' | 'BLUE' | 'RED' | 'CIV'>('ALL');
  const [section, setSection] = useState<'OOB' | 'EXCON'>('OOB');

  if (!simState) return null;

  const selectedUnits = simState.entities.filter((e) => selectedEntityIds.includes(e.id));
  const primaryUnit = selectedUnits[0] || null;
  const primaryTpl = primaryUnit ? catalog.templates.find((t) => t.id === primaryUnit.templateId) : null;

  const filteredEntities = simState.entities.filter((e) => {
    if (oobFilter === 'BLUE') return e.faction === 'BLUE';
    if (oobFilter === 'RED') return e.faction === 'RED';
    if (oobFilter === 'CIV') return e.faction === 'CIVILIAN' || e.faction === 'NEUTRAL';
    return true;
  });

  const issueImmediateOrder = async (type: string) => {
    if (selectedEntityIds.length === 0) return;
    await api.issueOrder(selectedEntityIds, { type, formation: activeFormation }, role);
  };

  const issueBorderAction = async (type: 'INSPECT_TARGET' | 'DETAIN_TARGET', targetId: string) => {
    if (selectedEntityIds.length === 0) return;
    await api.issueOrder(
      selectedEntityIds,
      { type, targetEntityId: targetId, formation: activeFormation },
      role
    );
  };

  const nearbyTargets = primaryUnit
    ? (role === 'EXCON'
        ? simState.entities
            .filter((e) => e.id !== primaryUnit.id && e.alive && !e.detained && e.faction !== primaryUnit.faction)
            .map((e) => ({
              id: e.id,
              label: e.callsign,
              dist: Math.hypot(e.x - primaryUnit.x, e.y - primaryUnit.y),
            }))
        : (simState.contacts || [])
            .filter((c) => !c.detained)
            .map((c) => ({
              id: c.entityId,
              label: c.perceivedCallsign,
              dist: Math.hypot(c.x - primaryUnit.x, c.y - primaryUnit.y),
            }))
      )
        .sort((a, b) => a.dist - b.dist)
        .slice(0, 4)
    : [];

  return (
    <aside className="w-72 bg-tac-panel border-r border-white/[0.06] flex flex-col h-full shrink-0 overflow-hidden">
      {/* Minimalist Force Counters */}
      <div className="p-2 border-b border-white/[0.06] grid grid-cols-4 gap-1 text-center">
        <div className="rounded bg-[#1e2024] py-1">
          <div className="text-[10px] text-neutral-400">Сині</div>
          <div className="text-xs font-semibold text-neutral-200 font-mono">
            {simState.stats.blueAlive}/{simState.stats.blueTotal}
          </div>
        </div>
        <div className="rounded bg-[#1e2024] py-1">
          <div className="text-[10px] text-neutral-400">Черв.</div>
          <div className="text-xs font-semibold text-neutral-200 font-mono">
            {simState.stats.redAlive}/{simState.stats.redTotal}
          </div>
        </div>
        <div className="rounded bg-[#1e2024] py-1">
          <div className="text-[10px] text-neutral-400">Затр.</div>
          <div className="text-xs font-semibold text-neutral-200 font-mono">{simState.stats.detainedCount}</div>
        </div>
        <div className="rounded bg-[#1e2024] py-1">
          <div className="text-[10px] text-neutral-400">Вогонь</div>
          <div className="text-xs font-semibold text-neutral-200 font-mono">{simState.stats.shotsFired}</div>
        </div>
      </div>

      {/* Analysis Tools */}
      <div className="p-2 border-b border-white/[0.06] space-y-1.5">
        <div className="text-[10px] uppercase tracking-wider text-neutral-500 font-medium">
          Інструменти
        </div>
        <div className="grid grid-cols-2 gap-1">
          {(
            [
              ['SELECT', 'Вибір', Compass],
              ['LOS_LINE', 'Лінія LOS', Eye],
              ['VIEWSHED', 'Зона огляду', Radio],
              ['DRAW_LINE', 'Рубіж', PenTool],
            ] as [MapTool, string, React.FC<{ className?: string }>][]
          ).map(([tool, lbl, Icon]) => (
            <button
              key={tool}
              onClick={() => setActiveTool(tool)}
              className={`px-2 py-1 rounded text-[11px] flex items-center gap-1.5 transition-colors ${
                activeTool === tool
                  ? 'bg-[#42464f] text-white'
                  : 'bg-[#2c2f34] text-neutral-300 hover:bg-[#353940]'
              }`}
            >
              <Icon className="w-3 h-3 shrink-0" />
              <span className="truncate">{lbl}</span>
            </button>
          ))}
        </div>
      </div>

      {/* Selected Unit Inspector & Orders */}
      {primaryUnit && (
        <div className="p-2.5 border-b border-white/[0.06] bg-[#202226] space-y-2 max-h-[46%] overflow-y-auto">
          <div className="flex items-start justify-between gap-2">
            <div className="min-w-0">
              <div className="text-xs font-semibold text-neutral-100 truncate">
                {selectedUnits.length > 1 ? `Обрано: ${selectedUnits.length}` : primaryUnit.callsign}
              </div>
              <div className="text-[11px] text-neutral-400 truncate">
                {primaryTpl?.name || primaryUnit.templateId} • {primaryUnit.statusText}
              </div>
            </div>
            <button
              onClick={() => {
                setFocusCoords(primaryUnit.x, primaryUnit.y);
                setCamera3DMode('KSP_EYE');
              }}
              className="tac-btn text-[10px] py-1 px-2 shrink-0"
              title="Огляд місцевості у 3D очима цього підрозділу"
            >
              <Eye className="w-3 h-3" />
              КСП
            </button>
          </div>

          <div className="grid grid-cols-3 gap-1.5 text-[10px]">
            <div>
              <div className="flex justify-between text-neutral-400">
                <span>Стан</span>
                <span className="font-mono">{Math.round((primaryUnit.health / Math.max(1, primaryUnit.maxHealth)) * 100)}%</span>
              </div>
              <div className="h-1 bg-[#18191c] rounded overflow-hidden mt-1">
                <div
                  className="h-full bg-neutral-300"
                  style={{ width: `${Math.round((primaryUnit.health / Math.max(1, primaryUnit.maxHealth)) * 100)}%` }}
                />
              </div>
            </div>
            <div>
              <div className="flex justify-between text-neutral-400">
                <span>Придуш.</span>
                <span className="font-mono">{Math.round(primaryUnit.suppression * 100)}%</span>
              </div>
              <div className="h-1 bg-[#18191c] rounded overflow-hidden mt-1">
                <div
                  className="h-full bg-neutral-400"
                  style={{ width: `${Math.round(primaryUnit.suppression * 100)}%` }}
                />
              </div>
            </div>
            <div>
              <div className="flex justify-between text-neutral-400">
                <span>{primaryTpl?.mobility.batteryMinutes ? 'Заряд' : 'Пальне'}</span>
                <span className="font-mono">
                  {Math.round(primaryTpl?.mobility.batteryMinutes ? primaryUnit.batteryPct : primaryUnit.fuelPct)}%
                </span>
              </div>
              <div className="h-1 bg-[#18191c] rounded overflow-hidden mt-1">
                <div
                  className="h-full bg-neutral-400"
                  style={{
                    width: `${Math.round(
                      primaryTpl?.mobility.batteryMinutes ? primaryUnit.batteryPct : primaryUnit.fuelPct
                    )}%`,
                  }}
                />
              </div>
            </div>
          </div>

          {/* Formation */}
          <div className="flex items-center gap-1">
            {(['COLUMN', 'LINE', 'WEDGE', 'ECHELON'] as const).map((f) => (
              <button
                key={f}
                onClick={() => setActiveFormation(f)}
                className={`flex-1 py-0.5 rounded text-[10px] transition-colors ${
                  activeFormation === f ? 'bg-[#42464f] text-white' : 'bg-[#2a2c31] text-neutral-400'
                }`}
              >
                {f === 'COLUMN' ? 'Колона' : f === 'LINE' ? 'Лінія' : f === 'WEDGE' ? 'Клин' : 'Уступ'}
              </button>
            ))}
          </div>

          {/* Order Buttons */}
          <div className="grid grid-cols-2 gap-1">
            <button onClick={() => setActiveTool('MOVE')} className={`tac-btn ${activeTool === 'MOVE' ? 'tac-btn-active' : ''}`}>
              <Navigation className="w-3 h-3" /> Рух
            </button>
            <button onClick={() => setActiveTool('ATTACK_MOVE')} className={`tac-btn ${activeTool === 'ATTACK_MOVE' ? 'tac-btn-active' : ''}`}>
              <Crosshair className="w-3 h-3" /> Наступ
            </button>
            <button onClick={() => setActiveTool('PATROL')} className={`tac-btn ${activeTool === 'PATROL' ? 'tac-btn-active' : ''}`}>
              <RefreshCw className="w-3 h-3" /> Патруль
            </button>
            <button onClick={() => setActiveTool('SEARCH_AREA')} className={`tac-btn ${activeTool === 'SEARCH_AREA' ? 'tac-btn-active' : ''}`}>
              <Search className="w-3 h-3" /> Пошук
            </button>
            <button onClick={() => issueImmediateOrder('OVERWATCH')} className="tac-btn">
              <ShieldAlert className="w-3 h-3" /> Оборона
            </button>
            <button onClick={() => issueImmediateOrder('HOLD')} className="tac-btn">
              <Hand className="w-3 h-3" /> Стоп
            </button>

            {primaryTpl?.category === 'ARTILLERY' && (
              <button onClick={() => setActiveTool('FIRE_MISSION')} className="tac-btn col-span-2 justify-center">
                <Flame className="w-3 h-3" /> Вогневий наліт
              </button>
            )}
            {(primaryTpl?.category === 'UAV_RECON' || primaryTpl?.category === 'UAV_FPV') && (
              <>
                <button
                  onClick={() => setActiveTool(primaryTpl.category === 'UAV_FPV' ? 'FPV_STRIKE' : 'UAV_ORBIT')}
                  className="tac-btn"
                >
                  <Plane className="w-3 h-3" />
                  {primaryTpl.category === 'UAV_FPV' ? 'Удар FPV' : 'Орбіта'}
                </button>
                <button
                  onClick={() => {
                    setActiveUavId(primaryUnit.id);
                    setCamera3DMode('UAV_FLIR');
                  }}
                  className="tac-btn"
                >
                  <Target className="w-3 h-3" /> FLIR
                </button>
              </>
            )}
          </div>

          {(primaryTpl?.canInspect || primaryTpl?.canDetain) && nearbyTargets.length > 0 && (
            <div className="pt-1.5 border-t border-white/[0.06] space-y-1">
              <div className="text-[10px] text-neutral-400">Перевірка / затримання:</div>
              {nearbyTargets.map((nt) => (
                <div key={nt.id} className="flex items-center justify-between gap-1 text-[11px] bg-[#26282d] px-2 py-1 rounded">
                  <span className="truncate text-neutral-300">
                    {nt.label} ({Math.round(nt.dist)}м)
                  </span>
                  <div className="flex gap-1 shrink-0">
                    {primaryTpl.canInspect && (
                      <button
                        onClick={() => issueBorderAction('INSPECT_TARGET', nt.id)}
                        className="px-1.5 py-0.5 rounded bg-[#383c44] hover:bg-[#464a54] text-[10px] text-neutral-100"
                      >
                        Перевір.
                      </button>
                    )}
                    {primaryTpl.canDetain && (
                      <button
                        onClick={() => issueBorderAction('DETAIN_TARGET', nt.id)}
                        className="px-1.5 py-0.5 rounded bg-[#4a4438] hover:bg-[#5c5444] text-[10px] text-neutral-100"
                      >
                        Затрим.
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}

          {Object.keys(primaryUnit.ammo || {}).length > 0 && (
            <div className="pt-1.5 border-t border-white/[0.06] space-y-0.5">
              <div className="text-[10px] text-neutral-500">Озброєння та БК</div>
              {Object.entries(primaryUnit.ammo).map(([wId, count]) => {
                const w = catalog.weapons.find((x) => x.id === wId);
                return (
                  <div key={wId} className="flex justify-between text-[11px]">
                    <span className="text-neutral-300 truncate">{w?.name || wId}</span>
                    <span className="font-mono text-neutral-200">{count}</span>
                  </div>
                );
              })}
            </div>
          )}

          {role === 'EXCON' && (
            <div className="flex gap-1 pt-1.5 border-t border-white/[0.06]">
              <button onClick={() => api.resupplyEntity(primaryUnit.id)} className="tac-btn flex-1 justify-center">
                <RefreshCw className="w-3 h-3" /> Поповнити
              </button>
              <button
                onClick={() => {
                  api.deleteEntity(primaryUnit.id);
                  setSelectedEntityIds([]);
                }}
                className="tac-btn-danger flex-1 justify-center"
              >
                <Trash2 className="w-3 h-3" /> Видалити
              </button>
            </div>
          )}
        </div>
      )}

      {/* OOB / EXCON Tabs */}
      <div className="flex border-b border-white/[0.06] text-xs">
        <button
          onClick={() => setSection('OOB')}
          className={`flex-1 py-1.5 font-medium transition-colors ${
            section === 'OOB' ? 'bg-[#2e3136] text-neutral-100' : 'text-neutral-400 hover:text-neutral-200'
          }`}
        >
          Підрозділи ({simState.entities.length})
        </button>
        {role === 'EXCON' && (
          <button
            onClick={() => setSection('EXCON')}
            className={`flex-1 py-1.5 font-medium transition-colors ${
              section === 'EXCON' ? 'bg-[#2e3136] text-neutral-100' : 'text-neutral-400 hover:text-neutral-200'
            }`}
          >
            + Додати
          </button>
        )}
      </div>

      {section === 'OOB' ? (
        <div className="flex-1 flex flex-col overflow-hidden">
          {role === 'EXCON' && (
            <div className="p-1.5 flex gap-1 border-b border-white/[0.05]">
              {(['ALL', 'BLUE', 'RED', 'CIV'] as const).map((f) => (
                <button
                  key={f}
                  onClick={() => setOobFilter(f)}
                  className={`flex-1 py-0.5 rounded text-[10px] font-medium ${
                    oobFilter === f ? 'bg-[#3d4149] text-white' : 'bg-[#1e2024] text-neutral-400'
                  }`}
                >
                  {f === 'ALL' ? 'Всі' : f === 'BLUE' ? 'Сині' : f === 'RED' ? 'Черв.' : 'Цив.'}
                </button>
              ))}
            </div>
          )}

          <div className="flex-1 overflow-y-auto divide-y divide-white/[0.04]">
            {filteredEntities.map((u) => {
              const isSel = selectedEntityIds.includes(u.id);
              const hpPct = Math.round((u.health / Math.max(1, u.maxHealth)) * 100);
              return (
                <div
                  key={u.id}
                  onClick={(e) => {
                    toggleSelectEntity(u.id, e.ctrlKey || e.metaKey || e.shiftKey);
                    setFocusCoords(u.x, u.y);
                  }}
                  className={`px-2.5 py-1.5 cursor-pointer flex items-center justify-between gap-2 text-xs transition-colors ${
                    isSel ? 'bg-[#353840]' : 'hover:bg-[#2c2f34]'
                  } ${!u.alive ? 'opacity-40 line-through' : ''}`}
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span
                        className={`w-1.5 h-1.5 rounded-full shrink-0 ${
                          u.faction === 'BLUE'
                            ? 'bg-[#6b8eb8]'
                            : u.faction === 'RED'
                              ? 'bg-[#b86b6b]'
                              : 'bg-[#6ea87e]'
                        }`}
                      />
                      <span className="font-medium text-neutral-200 truncate">{u.callsign}</span>
                    </div>
                    <div className="text-[10px] text-neutral-500 truncate pl-3">{u.statusText}</div>
                  </div>
                  <div className="text-right shrink-0 font-mono text-[10px] text-neutral-400">
                    <div>{hpPct}%</div>
                    {u.detained && <div className="text-neutral-300">ЗАТР.</div>}
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      ) : (
        <div className="flex-1 overflow-y-auto p-3 space-y-2.5 text-xs">
          <div className="text-neutral-200 font-medium">Швидке додавання підрозділу</div>
          <div>
            <label className="tac-label">Шаблон</label>
            <select
              value={spawnTemplateId}
              onChange={(e) => setSpawnConfig(e.target.value, spawnFaction, spawnDisguised)}
              className="tac-input"
            >
              {catalog.templates.map((t) => (
                <option key={t.id} value={t.id} className="bg-[#232529]">
                  {t.name}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="tac-label">Сторона</label>
            <div className="grid grid-cols-3 gap-1">
              {(['BLUE', 'RED', 'CIVILIAN'] as const).map((f) => (
                <button
                  key={f}
                  onClick={() => setSpawnConfig(spawnTemplateId, f, spawnDisguised)}
                  className={`py-1 rounded text-[11px] font-medium ${
                    spawnFaction === f ? 'bg-[#42464f] text-white' : 'bg-[#1e2024] text-neutral-400'
                  }`}
                >
                  {f === 'BLUE' ? 'Сині' : f === 'RED' ? 'Червоні' : 'Цивільні'}
                </button>
              ))}
            </div>
          </div>
          <label className="flex items-center gap-2 text-xs text-neutral-300 cursor-pointer">
            <input
              type="checkbox"
              checked={spawnDisguised}
              onChange={(e) => setSpawnConfig(spawnTemplateId, spawnFaction, e.target.checked)}
            />
            <span>Маскувати під цивільних</span>
          </label>
          <button
            onClick={() => setActiveTool(activeTool === 'SPAWN_UNIT' ? 'SELECT' : 'SPAWN_UNIT')}
            className={`w-full justify-center ${
              activeTool === 'SPAWN_UNIT' ? 'tac-btn-danger' : 'tac-btn-primary'
            }`}
          >
            <PlusCircle className="w-3.5 h-3.5" />
            {activeTool === 'SPAWN_UNIT' ? 'Зупинити розміщення' : 'Поставити на 2D-карті'}
          </button>
        </div>
      )}
    </aside>
  );
};
