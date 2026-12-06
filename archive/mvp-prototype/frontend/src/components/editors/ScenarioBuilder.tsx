import React, { useEffect, useState } from 'react';
import { Plus, Save, Play, Trash2, Download, Upload, Users } from 'lucide-react';
import { api } from '../../api/client';
import { useTalosStore } from '../../store/useTalosStore';
import type { Faction, ScenarioDef, TerrainMap, UnitPlacement, WeatherType } from '../../types/talos';
import { TacticalMap2D } from '../map2d/TacticalMap2D';
import { downloadJson } from '../../utils/tactical';

export const ScenarioBuilder: React.FC = () => {
  const scenarios = useTalosStore((s) => s.scenarios);
  const maps = useTalosStore((s) => s.maps);
  const catalog = useTalosStore((s) => s.catalog);
  const role = useTalosStore((s) => s.role);
  const refreshScenarios = useTalosStore((s) => s.refreshScenarios);
  const openService = useTalosStore((s) => s.openService);

  const [draft, setDraft] = useState<ScenarioDef>(
    scenarios[0] || {
      id: '',
      name: 'Новий сценарій навчань',
      description: '',
      mode: 'COMBINED_ARMS',
      mapId: maps[0]?.id || '',
      timeOfDayHours: 9.0,
      weather: 'CLEAR',
      placements: [],
      graphics: [],
    }
  );
  const [previewMap, setPreviewMap] = useState<TerrainMap | null>(null);
  const [placeTplId, setPlaceTplId] = useState<string>(catalog.templates[0]?.id || '');
  const [placeFaction, setPlaceFaction] = useState<Faction>('BLUE');
  const [placeOrder, setPlaceOrder] = useState<string>('OVERWATCH');
  const [placeDisguised, setPlaceDisguised] = useState(false);
  const [notice, setNotice] = useState('');

  useEffect(() => {
    if (draft.mapId) {
      api.getMap(draft.mapId).then(setPreviewMap).catch(() => {});
    }
  }, [draft.mapId]);

  useEffect(() => {
    if (!placeTplId && catalog.templates.length > 0) {
      setPlaceTplId(catalog.templates[0].id);
    }
  }, [catalog.templates, placeTplId]);

  const flash = (msg: string) => {
    setNotice(msg);
    setTimeout(() => setNotice(''), 3000);
  };

  const handlePlaceOnMap = (wx: number, wy: number, isDrag: boolean) => {
    if (isDrag || !placeTplId) return;
    const tpl = catalog.templates.find((t) => t.id === placeTplId);
    const idx = draft.placements.length + 1;
    const newUnit: UnitPlacement = {
      id: `u-${Date.now().toString(36)}-${idx}`,
      callsign: `${tpl?.shortName || 'Юніт'}-${idx}`,
      templateId: placeTplId,
      faction: placeFaction,
      parentId: null,
      seatRole: `${placeFaction}_CMD`,
      x: Math.round(wx),
      y: Math.round(wy),
      headingDeg: placeFaction === 'RED' ? 180 : 0,
      disguisedAsCivilian: placeDisguised,
      isViolator: placeDisguised,
      initialOrderType: placeOrder,
      targetX: placeOrder === 'PATROL' || placeOrder === 'ATTACK_MOVE' || placeOrder === 'UAV_ORBIT' ? Math.round(wx + (placeFaction === 'RED' ? -800 : 800)) : null,
      targetY: placeOrder === 'PATROL' || placeOrder === 'ATTACK_MOVE' || placeOrder === 'UAV_ORBIT' ? Math.round(wy) : null,
    };
    setDraft({ ...draft, placements: [...draft.placements, newUnit] });
  };

  const handleSaveAndRun = async (runNow: boolean) => {
    const saved = await api.saveScenario(draft);
    await refreshScenarios();
    setDraft(saved);
    flash('Сценарій збережено!');
    if (runNow) {
      await api.loadScenario(saved.id, role);
      openService('SIM');
    }
  };

  const handleImportScenario = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const f = e.target.files?.[0];
    if (!f) return;
    try {
      const sc = JSON.parse(await f.text()) as ScenarioDef;
      const saved = await api.saveScenario(sc);
      await refreshScenarios();
      setDraft(saved);
      flash('Сценарій імпортовано!');
    } catch (err) {
      flash('Помилка JSON: ' + String(err));
    }
    e.target.value = '';
  };

  return (
    <div className="flex-1 flex h-full bg-tac-bg overflow-hidden">
      {/* Left: Scenario list & settings */}
      <aside className="w-80 bg-tac-panel border-r border-white/[0.06] flex flex-col h-full shrink-0 overflow-hidden">
        <div className="p-3 border-b border-white/[0.06] space-y-2">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-neutral-200">Сценарії ({scenarios.length})</span>
            <div className="flex gap-1">
              <button
                onClick={() =>
                  setDraft({
                    id: '',
                    name: 'Новий сценарій',
                    description: 'Власний сценарій навчань',
                    mode: 'COMBINED_ARMS',
                    mapId: maps[0]?.id || '',
                    timeOfDayHours: 9.0,
                    weather: 'CLEAR',
                    placements: [],
                    graphics: [],
                  })
                }
                className="tac-btn-primary py-1 px-2"
              >
                <Plus className="w-3 h-3" /> Новий
              </button>
              <button onClick={() => downloadJson(`${draft.id || 'scenario'}.json`, draft)} className="tac-btn py-1 px-1.5">
                <Download className="w-3 h-3" />
              </button>
              <label className="tac-btn py-1 px-1.5 cursor-pointer">
                <Upload className="w-3 h-3" />
                <input type="file" accept=".json" className="hidden" onChange={handleImportScenario} />
              </label>
            </div>
          </div>

          <select
            value={draft.id}
            onChange={(e) => {
              const found = scenarios.find((s) => s.id === e.target.value);
              if (found) setDraft(found);
            }}
            className="tac-input"
          >
            {!draft.id && <option value="">— Новий незбережений сценарій —</option>}
            {scenarios.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </select>
          {notice && <div className="text-[11px] text-emerald-400">{notice}</div>}
        </div>

        <div className="flex-1 overflow-y-auto p-3 space-y-3 text-xs">
          <div>
            <label className="tac-label">Назва сценарію</label>
            <input className="tac-input" value={draft.name} onChange={(e) => setDraft({ ...draft, name: e.target.value })} />
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="tac-label">Карта місцевості</label>
              <select className="tac-input" value={draft.mapId} onChange={(e) => setDraft({ ...draft, mapId: e.target.value })}>
                {maps.map((m) => (
                  <option key={m.id} value={m.id}>
                    {m.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="tac-label">Тип навчань</label>
              <select className="tac-input" value={draft.mode} onChange={(e) => setDraft({ ...draft, mode: e.target.value })}>
                <option value="COMBINED_ARMS">Загальновійськовий бій (КШН)</option>
                <option value="BORDER_SECURITY">Прикордонна комендатура / пошук</option>
              </select>
            </div>
            <div>
              <label className="tac-label">Час початку (год 0–24)</label>
              <input
                type="number"
                step="0.5"
                min={0}
                max={23.5}
                className="tac-input"
                value={draft.timeOfDayHours}
                onChange={(e) => setDraft({ ...draft, timeOfDayHours: Number(e.target.value) })}
              />
            </div>
            <div>
              <label className="tac-label">Погода</label>
              <select
                className="tac-input"
                value={draft.weather}
                onChange={(e) => setDraft({ ...draft, weather: e.target.value as WeatherType })}
              >
                <option value="CLEAR">Ясно</option>
                <option value="OVERCAST">Хмарно</option>
                <option value="FOG">Туман</option>
                <option value="RAIN">Дощ</option>
              </select>
            </div>
          </div>

          {/* Unit Placement Brush */}
          <div className="bg-[#1e2024] rounded-md p-2.5 space-y-2">
            <div className="text-neutral-200 font-semibold flex items-center gap-1.5">
              <Users className="w-3.5 h-3.5" /> Розміщення підрозділів (клік по карті)
            </div>
            <div>
              <label className="tac-label">Шаблон юніта (включно з кастомними)</label>
              <select className="tac-input" value={placeTplId} onChange={(e) => setPlaceTplId(e.target.value)}>
                {catalog.templates.map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.name} ({t.category})
                  </option>
                ))}
              </select>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="tac-label">Сторона</label>
                <select className="tac-input" value={placeFaction} onChange={(e) => setPlaceFaction(e.target.value as Faction)}>
                  <option value="BLUE">СИНІ (Наші)</option>
                  <option value="RED">ЧЕРВОНІ (Противник / ДРГ)</option>
                  <option value="CIVILIAN">ЦИВІЛЬНІ</option>
                </select>
              </div>
              <div>
                <label className="tac-label">Стартовий наказ</label>
                <select className="tac-input" value={placeOrder} onChange={(e) => setPlaceOrder(e.target.value)}>
                  <option value="OVERWATCH">Оборона / Спостереження</option>
                  <option value="HOLD">На місці</option>
                  <option value="ATTACK_MOVE">Наступ із боєм</option>
                  <option value="PATROL">Патрулювання</option>
                  <option value="UAV_ORBIT">Розвідка БПЛА (орбіта)</option>
                  <option value="SEARCH_AREA">Пошукові дії</option>
                </select>
              </div>
            </div>
            <label className="flex items-center gap-2 text-slate-300 cursor-pointer">
              <input type="checkbox" checked={placeDisguised} onChange={(e) => setPlaceDisguised(e.target.checked)} />
              <span>Маскування під цивільних (ДРГ / порушник)</span>
            </label>
          </div>

          {/* Placed Units List */}
          <div>
            <div className="text-[11px] font-semibold text-slate-300 mb-1">
              Розміщені підрозділи ОШС ({draft.placements.length})
            </div>
            <div className="max-h-56 overflow-y-auto divide-y divide-slate-800 border border-slate-800 rounded">
              {draft.placements.map((p) => (
                <div key={p.id} className="px-2 py-1.5 flex items-center justify-between gap-2 text-[11px] bg-slate-900/50">
                  <div className="min-w-0">
                    <span
                      className={`inline-block w-2 h-2 rounded-full mr-1.5 ${
                        p.faction === 'BLUE' ? 'bg-blue-500' : p.faction === 'RED' ? 'bg-red-500' : 'bg-emerald-500'
                      }`}
                    />
                    <span className="font-medium text-slate-200">{p.callsign}</span>
                    <span className="text-slate-500 ml-1">({Math.round(p.x)}, {Math.round(p.y)})</span>
                  </div>
                  <button
                    onClick={() =>
                      setDraft({ ...draft, placements: draft.placements.filter((x) => x.id !== p.id) })
                    }
                    className="text-red-400 hover:text-red-300"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>

        <div className="p-3 border-t border-tac-border flex gap-2">
          <button onClick={() => handleSaveAndRun(false)} className="tac-btn flex-1 justify-center">
            <Save className="w-3.5 h-3.5" /> Зберегти
          </button>
          <button onClick={() => handleSaveAndRun(true)} className="tac-btn-primary flex-1 justify-center">
            <Play className="w-3.5 h-3.5" /> Зберегти і запустити
          </button>
        </div>
      </aside>

      {/* Right: Interactive Placement Map */}
      <div className="flex-1 relative h-full">
        <div className="absolute top-2 left-2 z-10 px-3 py-1 rounded bg-[#202226]/90 text-xs text-neutral-200 pointer-events-none">
          ЛКМ по карті — розмістити «{catalog.templates.find((t) => t.id === placeTplId)?.name || 'юніт'}» ({placeFaction}) • Всього: {draft.placements.length}
        </div>
        <TacticalMap2D
          editorMode
          overrideMap={previewMap}
          previewPlacements={draft.placements}
          onEditorClick={handlePlaceOnMap}
          editorBrushRadiusM={30}
        />
        <div className="pointer-events-none absolute bottom-10 right-3 px-2.5 py-1.5 rounded bg-[#202226]/90 text-[11px] text-neutral-300">
          Сині: {draft.placements.filter((p) => p.faction === 'BLUE').length} • Червоні:{' '}
          {draft.placements.filter((p) => p.faction === 'RED').length} • Цивільні:{' '}
          {draft.placements.filter((p) => p.faction === 'CIVILIAN').length}
        </div>
      </div>
    </div>
  );
};
