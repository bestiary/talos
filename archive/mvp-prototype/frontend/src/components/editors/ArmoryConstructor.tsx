import React, { useState } from 'react';
import { Plus, Save, Trash2, Download, Upload, Copy, Shield, Crosshair, Radio, Radar } from 'lucide-react';
import { api } from '../../api/client';
import { useTalosStore } from '../../store/useTalosStore';
import type {
  EwDef,
  MobilityDomain,
  SensorDef,
  SensorType,
  UnitCategory,
  UnitTemplate,
  WeaponCategory,
  WeaponDef,
} from '../../types/talos';
import { downloadJson, getMilSymbolImage } from '../../utils/tactical';

type SubTab = 'TEMPLATES' | 'WEAPONS' | 'SENSORS' | 'EW';

const BLANK_WEAPON: WeaponDef = {
  id: '',
  name: 'Нове озброєння',
  category: 'DIRECT_FIRE',
  caliberMm: 30,
  minRangeM: 0,
  effectiveRangeM: 1200,
  maxRangeM: 2000,
  penetrationMm: 50,
  heDamage: 35,
  splashRadiusM: 4,
  suppressionPower: 0.35,
  rateOfFireRpm: 120,
  projectileSpeedMs: 900,
  accuracyCepM: 6,
  defaultAmmo: 150,
  guided: false,
  antiAir: false,
  description: '',
};

const BLANK_SENSOR: SensorDef = {
  id: '',
  name: 'Новий сенсор',
  type: 'THERMAL',
  maxRangeM: 2000,
  fovDeg: 60,
  detectionPower: 0.95,
  nightEfficiency: 1.0,
  foliagePenetration: 0.5,
  detectsThermal: true,
  detectsFootprints: false,
  description: '',
};

const BLANK_EW: EwDef = {
  id: '',
  name: 'Новий комплекс РЕБ',
  radiusM: 800,
  jamUavControl: true,
  jamGnss: true,
  jamRadioComms: false,
  power: 0.9,
  description: '',
};

const BLANK_TEMPLATE: UnitTemplate = {
  id: '',
  name: 'Нова платформа (комбінована)',
  shortName: 'Кастом-1',
  category: 'VEHICLE_LIGHT',
  defaultFaction: 'BLUE',
  sidc: 'SFGPUCRV---A---',
  archetype3d: 'VEHICLE_LIGHT',
  personnelCount: 4,
  maxHealth: 110,
  thermalSignature: 0.85,
  visualSignature: 0.85,
  radarCrossSection: 0.8,
  radioRangeM: 5000,
  armor: { frontMm: 12, sideMm: 8, rearMm: 6, topMm: 4 },
  mobility: {
    domain: 'WHEELED',
    maxSpeedKmh: 95,
    offroadFactor: 0.75,
    forestFactor: 0.45,
    slopeLimitDeg: 30,
    amphibious: false,
    cruiseAltitudeM: 0,
    batteryMinutes: 0,
  },
  weaponIds: [],
  sensorIds: ['sns-optics'],
  ewIds: [],
  canInspect: true,
  canDetain: true,
  canDeployTraps: false,
  description: 'Створено у конструкторі TALOS',
};

export const ArmoryConstructor: React.FC = () => {
  const catalog = useTalosStore((s) => s.catalog);
  const refreshCatalog = useTalosStore((s) => s.refreshCatalog);

  const [subTab, setSubTab] = useState<SubTab>('TEMPLATES');
  const [tplDraft, setTplDraft] = useState<UnitTemplate>(catalog.templates[0] || BLANK_TEMPLATE);
  const [wpnDraft, setWpnDraft] = useState<WeaponDef>(catalog.weapons[0] || BLANK_WEAPON);
  const [snsDraft, setSnsDraft] = useState<SensorDef>(catalog.sensors[0] || BLANK_SENSOR);
  const [ewDraft, setEwDraft] = useState<EwDef>(catalog.ewSystems[0] || BLANK_EW);
  const [notice, setNotice] = useState<string>('');

  const flash = (msg: string) => {
    setNotice(msg);
    setTimeout(() => setNotice(''), 3000);
  };

  const handleImportCatalogFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const parsed = JSON.parse(await file.text());
      await api.importCatalog(parsed, false);
      await refreshCatalog();
      flash('Каталог успішно імпортовано та обʼєднано!');
    } catch (err) {
      flash('Помилка імпорту JSON: ' + String(err));
    }
    e.target.value = '';
  };

  const toggleId = (list: string[], id: string) =>
    list.includes(id) ? list.filter((x) => x !== id) : [...list, id];

  const symPreview = getMilSymbolImage(tplDraft.sidc, tplDraft.defaultFaction, 42);

  return (
    <div className="flex-1 flex flex-col h-full bg-tac-bg overflow-hidden">
      {/* Header bar */}
      <div className="px-4 py-2 bg-tac-panel border-b border-white/[0.06] flex items-center justify-between gap-4">
        <div className="flex items-center gap-1">
          {(
            [
              ['TEMPLATES', `Платформи (${catalog.templates.length})`, Shield],
              ['WEAPONS', `Озброєння (${catalog.weapons.length})`, Crosshair],
              ['SENSORS', `Сенсори (${catalog.sensors.length})`, Radar],
              ['EW', `РЕБ (${catalog.ewSystems.length})`, Radio],
            ] as [SubTab, string, React.FC<{ className?: string }>][]
          ).map(([id, lbl, Icon]) => (
            <button
              key={id}
              onClick={() => setSubTab(id)}
              className={`px-3 py-1.5 rounded text-xs font-medium flex items-center gap-1.5 transition-colors ${
                subTab === id ? 'bg-[#42464f] text-white' : 'bg-[#2c2f34] text-neutral-300 hover:bg-[#353840]'
              }`}
            >
              <Icon className="w-3.5 h-3.5" />
              {lbl}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-2">
          {notice && <span className="text-xs text-neutral-300">{notice}</span>}
          <button
            onClick={() => downloadJson('talos-catalog.json', catalog)}
            className="tac-btn"
          >
            <Download className="w-3.5 h-3.5" /> Експорт JSON
          </button>
          <label className="tac-btn cursor-pointer">
            <Upload className="w-3.5 h-3.5" /> Імпорт JSON
            <input type="file" accept=".json" className="hidden" onChange={handleImportCatalogFile} />
          </label>
        </div>
      </div>

      {/* Main Split: List + Editor */}
      <div className="flex-1 flex overflow-hidden">
        {/* === TEMPLATES COMPOSITE CONSTRUCTOR === */}
        {subTab === 'TEMPLATES' && (
          <>
            <div className="w-72 bg-tac-panel border-r border-white/[0.06] flex flex-col">
              <div className="p-2 border-b border-white/[0.06] flex gap-1.5">
                <button
                  onClick={() => setTplDraft({ ...BLANK_TEMPLATE })}
                  className="tac-btn-primary flex-1 justify-center"
                >
                  <Plus className="w-3.5 h-3.5" /> Створити платформу
                </button>
              </div>
              <div className="flex-1 overflow-y-auto divide-y divide-white/[0.04]">
                {catalog.templates.map((t) => (
                  <div
                    key={t.id}
                    onClick={() => setTplDraft(t)}
                    className={`px-3 py-2 cursor-pointer text-xs transition-colors ${
                      tplDraft.id === t.id ? 'bg-[#353840]' : 'hover:bg-[#2c2f34]'
                    }`}
                  >
                    <div className="font-medium text-neutral-100">{t.name}</div>
                    <div className="text-[10px] text-neutral-400 flex justify-between mt-0.5">
                      <span>{t.category} • {t.mobility.domain}</span>
                      <span>
                        Збр:{t.weaponIds.length} | Сенс:{t.sensorIds.length} | РЕБ:{t.ewIds.length}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </div>

            <div className="flex-1 overflow-y-auto p-5">
              <div className="max-w-5xl mx-auto space-y-5">
                <div className="flex items-center justify-between border-b border-tac-border pb-3">
                  <div className="flex items-center gap-3">
                    {symPreview && (
                      <img
                        src={symPreview.src}
                        alt="APP-6"
                        className="w-11 h-11 object-contain bg-slate-900/80 rounded p-1 border border-slate-700"
                      />
                    )}
                    <div>
                      <h2 className="text-base font-bold text-slate-100">
                        Композитний конструктор техніки / підрозділу
                      </h2>
                      <p className="text-xs text-slate-400">
                        Комбінуйте будь-яке озброєння, сенсори, РЕБ, броню та рухливість на одній платформі
                      </p>
                    </div>
                  </div>
                  <div className="flex gap-2">
                    <button
                      onClick={() => setTplDraft({ ...tplDraft, id: '', name: tplDraft.name + ' (копія)' })}
                      className="tac-btn"
                    >
                      <Copy className="w-3.5 h-3.5" /> Клонувати
                    </button>
                    {tplDraft.id && (
                      <button
                        onClick={async () => {
                          await api.deleteTemplate(tplDraft.id);
                          await refreshCatalog();
                          setTplDraft({ ...BLANK_TEMPLATE });
                          flash('Шаблон видалено');
                        }}
                        className="tac-btn-danger"
                      >
                        <Trash2 className="w-3.5 h-3.5" /> Видалити
                      </button>
                    )}
                    <button
                      onClick={async () => {
                        const saved = await api.saveTemplate(tplDraft);
                        await refreshCatalog();
                        setTplDraft(saved);
                        flash('Шаблон збережено у data/catalog/templates.json!');
                      }}
                      className="tac-btn-primary"
                    >
                      <Save className="w-3.5 h-3.5" /> Зберегти шаблон
                    </button>
                  </div>
                </div>

                {/* Basic Identity */}
                <div className="grid grid-cols-4 gap-3 tac-panel p-3.5">
                  <div className="col-span-2">
                    <label className="tac-label">Назва платформи / підрозділу</label>
                    <input
                      className="tac-input"
                      value={tplDraft.name}
                      onChange={(e) => setTplDraft({ ...tplDraft, name: e.target.value })}
                    />
                  </div>
                  <div>
                    <label className="tac-label">Короткий позивний</label>
                    <input
                      className="tac-input"
                      value={tplDraft.shortName}
                      onChange={(e) => setTplDraft({ ...tplDraft, shortName: e.target.value })}
                    />
                  </div>
                  <div>
                    <label className="tac-label">Категорія</label>
                    <select
                      className="tac-input"
                      value={tplDraft.category}
                      onChange={(e) => setTplDraft({ ...tplDraft, category: e.target.value as UnitCategory })}
                    >
                      {[
                        'INFANTRY', 'BORDER_PATROL', 'VEHICLE_LIGHT', 'MRAP', 'IFV_APC',
                        'TANK', 'ARTILLERY', 'UAV_RECON', 'UAV_FPV', 'EW_STATION',
                        'COMMAND_POST', 'CHECKPOINT', 'CIVILIAN',
                      ].map((c) => (
                        <option key={c} value={c}>{c}</option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="tac-label">APP-6D SIDC код (знак на карті)</label>
                    <input
                      className="tac-input font-mono"
                      value={tplDraft.sidc}
                      onChange={(e) => setTplDraft({ ...tplDraft, sidc: e.target.value })}
                    />
                  </div>
                  <div>
                    <label className="tac-label">3D Модель (архетип)</label>
                    <select
                      className="tac-input"
                      value={tplDraft.archetype3d}
                      onChange={(e) => setTplDraft({ ...tplDraft, archetype3d: e.target.value })}
                    >
                      {['INFANTRY', 'VEHICLE_LIGHT', 'MRAP', 'IFV', 'TANK', 'ARTILLERY', 'UAV', 'UAV_FIXED', 'COMMAND_POST', 'CHECKPOINT', 'CIVILIAN_CAR'].map((a) => (
                        <option key={a} value={a}>{a}</option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="tac-label">Запас міцності (HP)</label>
                    <input
                      type="number"
                      className="tac-input"
                      value={tplDraft.maxHealth}
                      onChange={(e) => setTplDraft({ ...tplDraft, maxHealth: Number(e.target.value) })}
                    />
                  </div>
                  <div>
                    <label className="tac-label">Особовий склад / екіпаж</label>
                    <input
                      type="number"
                      className="tac-input"
                      value={tplDraft.personnelCount}
                      onChange={(e) => setTplDraft({ ...tplDraft, personnelCount: Number(e.target.value) })}
                    />
                  </div>
                </div>

                {/* Armor & Mobility & Signatures */}
                <div className="grid grid-cols-2 gap-4">
                  <div className="tac-panel p-3.5 space-y-2.5">
                    <div className="text-xs font-semibold text-neutral-200">Бронювання (мм RHA) та помітність</div>
                    <div className="grid grid-cols-4 gap-2">
                      {(['frontMm', 'sideMm', 'rearMm', 'topMm'] as const).map((k) => (
                        <div key={k}>
                          <label className="tac-label">
                            {k === 'frontMm' ? 'Лоб' : k === 'sideMm' ? 'Борт' : k === 'rearMm' ? 'Корма' : 'Дах'}
                          </label>
                          <input
                            type="number"
                            className="tac-input"
                            value={tplDraft.armor[k]}
                            onChange={(e) =>
                              setTplDraft({ ...tplDraft, armor: { ...tplDraft.armor, [k]: Number(e.target.value) } })
                            }
                          />
                        </div>
                      ))}
                    </div>
                    <div className="grid grid-cols-3 gap-2">
                      <div>
                        <label className="tac-label">Теплова сігн. (0–2)</label>
                        <input
                          type="number"
                          step="0.05"
                          className="tac-input"
                          value={tplDraft.thermalSignature}
                          onChange={(e) => setTplDraft({ ...tplDraft, thermalSignature: Number(e.target.value) })}
                        />
                      </div>
                      <div>
                        <label className="tac-label">Візуальна сігн.</label>
                        <input
                          type="number"
                          step="0.05"
                          className="tac-input"
                          value={tplDraft.visualSignature}
                          onChange={(e) => setTplDraft({ ...tplDraft, visualSignature: Number(e.target.value) })}
                        />
                      </div>
                      <div>
                        <label className="tac-label">ЕПР (РЛС)</label>
                        <input
                          type="number"
                          step="0.05"
                          className="tac-input"
                          value={tplDraft.radarCrossSection}
                          onChange={(e) => setTplDraft({ ...tplDraft, radarCrossSection: Number(e.target.value) })}
                        />
                      </div>
                    </div>
                    <div className="flex flex-wrap gap-4 pt-1 text-xs text-slate-300">
                      <label className="flex items-center gap-1.5 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={tplDraft.canInspect}
                          onChange={(e) => setTplDraft({ ...tplDraft, canInspect: e.target.checked })}
                        />
                        Перевірка (КПП / викриття ДРГ)
                      </label>
                      <label className="flex items-center gap-1.5 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={tplDraft.canDetain}
                          onChange={(e) => setTplDraft({ ...tplDraft, canDetain: e.target.checked })}
                        />
                        Затримання порушників
                      </label>
                    </div>
                  </div>

                  <div className="tac-panel p-3.5 space-y-2.5">
                    <div className="text-xs font-semibold text-neutral-200">Рухливість та середовище</div>
                    <div className="grid grid-cols-3 gap-2">
                      <div>
                        <label className="tac-label">Тип руху</label>
                        <select
                          className="tac-input"
                          value={tplDraft.mobility.domain}
                          onChange={(e) =>
                            setTplDraft({
                              ...tplDraft,
                              mobility: { ...tplDraft.mobility, domain: e.target.value as MobilityDomain },
                            })
                          }
                        >
                          {['FOOT', 'WHEELED', 'TRACKED', 'AIR_ROTARY', 'AIR_FIXED', 'STATIONARY'].map((d) => (
                            <option key={d} value={d}>{d}</option>
                          ))}
                        </select>
                      </div>
                      <div>
                        <label className="tac-label">Швидкість (км/год)</label>
                        <input
                          type="number"
                          className="tac-input"
                          value={tplDraft.mobility.maxSpeedKmh}
                          onChange={(e) =>
                            setTplDraft({
                              ...tplDraft,
                              mobility: { ...tplDraft.mobility, maxSpeedKmh: Number(e.target.value) },
                            })
                          }
                        />
                      </div>
                      <div>
                        <label className="tac-label">Макс. схил (°)</label>
                        <input
                          type="number"
                          className="tac-input"
                          value={tplDraft.mobility.slopeLimitDeg}
                          onChange={(e) =>
                            setTplDraft({
                              ...tplDraft,
                              mobility: { ...tplDraft.mobility, slopeLimitDeg: Number(e.target.value) },
                            })
                          }
                        />
                      </div>
                      <div>
                        <label className="tac-label">Висота польоту (м)</label>
                        <input
                          type="number"
                          className="tac-input"
                          value={tplDraft.mobility.cruiseAltitudeM}
                          onChange={(e) =>
                            setTplDraft({
                              ...tplDraft,
                              mobility: { ...tplDraft.mobility, cruiseAltitudeM: Number(e.target.value) },
                            })
                          }
                        />
                      </div>
                      <div>
                        <label className="tac-label">Батарея БПЛА (хв)</label>
                        <input
                          type="number"
                          className="tac-input"
                          value={tplDraft.mobility.batteryMinutes}
                          onChange={(e) =>
                            setTplDraft({
                              ...tplDraft,
                              mobility: { ...tplDraft.mobility, batteryMinutes: Number(e.target.value) },
                            })
                          }
                        />
                      </div>
                      <label className="flex items-center gap-1.5 text-xs text-slate-300 pt-4 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={tplDraft.mobility.amphibious}
                          onChange={(e) =>
                            setTplDraft({
                              ...tplDraft,
                              mobility: { ...tplDraft.mobility, amphibious: e.target.checked },
                            })
                          }
                        />
                        Амфібія
                      </label>
                    </div>
                  </div>
                </div>

                {/* COMPOSABLE MODULES: WEAPONS + SENSORS + EW */}
                <div className="grid grid-cols-3 gap-4">
                  <div className="tac-panel p-3.5">
                    <div className="text-xs font-semibold text-neutral-200 mb-2">
                      Озброєння ({tplDraft.weaponIds.length})
                    </div>
                    <div className="space-y-1 max-h-64 overflow-y-auto pr-1">
                      {catalog.weapons.map((w) => {
                        const checked = tplDraft.weaponIds.includes(w.id);
                        return (
                          <label
                            key={w.id}
                            className={`flex items-start gap-2 p-1.5 rounded text-xs cursor-pointer transition-colors ${
                              checked
                                ? 'bg-[#363a42] text-white'
                                : 'bg-[#1e2024] text-neutral-300 hover:bg-[#2c2f34]'
                            }`}
                          >
                            <input
                              type="checkbox"
                              className="mt-0.5"
                              checked={checked}
                              onChange={() =>
                                setTplDraft({ ...tplDraft, weaponIds: toggleId(tplDraft.weaponIds, w.id) })
                              }
                            />
                            <div className="min-w-0">
                              <div className="font-medium truncate">{w.name}</div>
                              <div className="text-[10px] text-neutral-400">
                                {w.maxRangeM}м • Проб:{w.penetrationMm}мм • ОФ:{w.heDamage}
                              </div>
                            </div>
                          </label>
                        );
                      })}
                    </div>
                  </div>

                  <div className="tac-panel p-3.5">
                    <div className="text-xs font-semibold text-neutral-200 mb-2">
                      Сенсори ({tplDraft.sensorIds.length})
                    </div>
                    <div className="space-y-1 max-h-64 overflow-y-auto pr-1">
                      {catalog.sensors.map((s) => {
                        const checked = tplDraft.sensorIds.includes(s.id);
                        return (
                          <label
                            key={s.id}
                            className={`flex items-start gap-2 p-1.5 rounded text-xs cursor-pointer transition-colors ${
                              checked
                                ? 'bg-[#363a42] text-white'
                                : 'bg-[#1e2024] text-neutral-300 hover:bg-[#2c2f34]'
                            }`}
                          >
                            <input
                              type="checkbox"
                              className="mt-0.5"
                              checked={checked}
                              onChange={() =>
                                setTplDraft({ ...tplDraft, sensorIds: toggleId(tplDraft.sensorIds, s.id) })
                              }
                            />
                            <div className="min-w-0">
                              <div className="font-medium truncate">{s.name}</div>
                              <div className="text-[10px] text-neutral-400">
                                {s.type} • {s.maxRangeM}м {s.detectsThermal ? '• ТПВ' : ''} {s.detectsFootprints ? '• Сліди' : ''}
                              </div>
                            </div>
                          </label>
                        );
                      })}
                    </div>
                  </div>

                  <div className="tac-panel p-3.5">
                    <div className="text-xs font-semibold text-neutral-200 mb-2">
                      Комплекси РЕБ ({tplDraft.ewIds.length})
                    </div>
                    <div className="space-y-1 max-h-64 overflow-y-auto pr-1">
                      {catalog.ewSystems.map((ew) => {
                        const checked = tplDraft.ewIds.includes(ew.id);
                        return (
                          <label
                            key={ew.id}
                            className={`flex items-start gap-2 p-1.5 rounded text-xs cursor-pointer transition-colors ${
                              checked
                                ? 'bg-[#363a42] text-white'
                                : 'bg-[#1e2024] text-neutral-300 hover:bg-[#2c2f34]'
                            }`}
                          >
                            <input
                              type="checkbox"
                              className="mt-0.5"
                              checked={checked}
                              onChange={() =>
                                setTplDraft({ ...tplDraft, ewIds: toggleId(tplDraft.ewIds, ew.id) })
                              }
                            />
                            <div className="min-w-0">
                              <div className="font-medium truncate">{ew.name}</div>
                              <div className="text-[10px] text-neutral-400">
                                R={ew.radiusM}м {ew.jamUavControl ? '• БПЛА' : ''} {ew.jamRadioComms ? '• Радіо' : ''}
                              </div>
                            </div>
                          </label>
                        );
                      })}
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </>
        )}

        {/* === WEAPONS CONSTRUCTOR === */}
        {subTab === 'WEAPONS' && (
          <>
            <div className="w-80 bg-tac-panel border-r border-tac-border flex flex-col">
              <div className="p-2 border-b border-tac-border">
                <button
                  onClick={() => setWpnDraft({ ...BLANK_WEAPON })}
                  className="tac-btn-primary w-full justify-center"
                >
                  <Plus className="w-3.5 h-3.5" /> Додати нову зброю
                </button>
              </div>
              <div className="flex-1 overflow-y-auto divide-y divide-slate-800">
                {catalog.weapons.map((w) => (
                  <div
                    key={w.id}
                    onClick={() => setWpnDraft(w)}
                    className={`px-3 py-2 cursor-pointer text-xs ${
                      wpnDraft.id === w.id ? 'bg-[#353840]' : 'hover:bg-[#2c2f34]'
                    }`}
                  >
                    <div className="font-semibold text-slate-100">{w.name}</div>
                    <div className="text-[10px] text-slate-400">
                      {w.category} • {w.maxRangeM}м • Пробиття {w.penetrationMm}мм
                    </div>
                  </div>
                ))}
              </div>
            </div>

            <div className="flex-1 overflow-y-auto p-5">
              <div className="max-w-3xl mx-auto tac-panel p-4 space-y-4">
                <div className="flex justify-between items-center border-b border-tac-border pb-3">
                  <h2 className="text-base font-bold text-slate-100">Конструктор системи озброєння</h2>
                  <div className="flex gap-2">
                    {wpnDraft.id && (
                      <button
                        onClick={async () => {
                          await api.deleteWeapon(wpnDraft.id);
                          await refreshCatalog();
                          setWpnDraft({ ...BLANK_WEAPON });
                          flash('Озброєння видалено');
                        }}
                        className="tac-btn-danger"
                      >
                        <Trash2 className="w-3.5 h-3.5" /> Видалити
                      </button>
                    )}
                    <button
                      onClick={async () => {
                        const saved = await api.saveWeapon(wpnDraft);
                        await refreshCatalog();
                        setWpnDraft(saved);
                        flash('Озброєння збережено!');
                      }}
                      className="tac-btn-primary"
                    >
                      <Save className="w-3.5 h-3.5" /> Зберегти
                    </button>
                  </div>
                </div>

                <div className="grid grid-cols-3 gap-3">
                  <div className="col-span-2">
                    <label className="tac-label">Назва озброєння</label>
                    <input className="tac-input" value={wpnDraft.name} onChange={(e) => setWpnDraft({ ...wpnDraft, name: e.target.value })} />
                  </div>
                  <div>
                    <label className="tac-label">Клас / Тип</label>
                    <select className="tac-input" value={wpnDraft.category} onChange={(e) => setWpnDraft({ ...wpnDraft, category: e.target.value as WeaponCategory })}>
                      {['DIRECT_FIRE', 'AUTOCANNON', 'TANK_CANNON', 'ATGM', 'INDIRECT_MORTAR', 'INDIRECT_ARTILLERY', 'DRONE_DROP', 'FPV_KAMIKAZE', 'NON_LETHAL'].map((c) => (
                        <option key={c} value={c}>{c}</option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="tac-label">Калібр (мм)</label>
                    <input type="number" className="tac-input" value={wpnDraft.caliberMm} onChange={(e) => setWpnDraft({ ...wpnDraft, caliberMm: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Мін. дальність (м)</label>
                    <input type="number" className="tac-input" value={wpnDraft.minRangeM} onChange={(e) => setWpnDraft({ ...wpnDraft, minRangeM: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Макс. дальність (м)</label>
                    <input type="number" className="tac-input" value={wpnDraft.maxRangeM} onChange={(e) => setWpnDraft({ ...wpnDraft, maxRangeM: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Бронепробиття (мм RHA)</label>
                    <input type="number" className="tac-input" value={wpnDraft.penetrationMm} onChange={(e) => setWpnDraft({ ...wpnDraft, penetrationMm: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">ОФ / Урон (HE)</label>
                    <input type="number" className="tac-input" value={wpnDraft.heDamage} onChange={(e) => setWpnDraft({ ...wpnDraft, heDamage: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Радіус ураження (м)</label>
                    <input type="number" className="tac-input" value={wpnDraft.splashRadiusM} onChange={(e) => setWpnDraft({ ...wpnDraft, splashRadiusM: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Скорострільність (постр/хв)</label>
                    <input type="number" className="tac-input" value={wpnDraft.rateOfFireRpm} onChange={(e) => setWpnDraft({ ...wpnDraft, rateOfFireRpm: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Швидкість снаряда (м/с)</label>
                    <input type="number" className="tac-input" value={wpnDraft.projectileSpeedMs} onChange={(e) => setWpnDraft({ ...wpnDraft, projectileSpeedMs: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Розсіювання CEP (м)</label>
                    <input type="number" className="tac-input" value={wpnDraft.accuracyCepM} onChange={(e) => setWpnDraft({ ...wpnDraft, accuracyCepM: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Боєкомплект (БК)</label>
                    <input type="number" className="tac-input" value={wpnDraft.defaultAmmo} onChange={(e) => setWpnDraft({ ...wpnDraft, defaultAmmo: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Придушення (0–1)</label>
                    <input type="number" step="0.05" className="tac-input" value={wpnDraft.suppressionPower} onChange={(e) => setWpnDraft({ ...wpnDraft, suppressionPower: Number(e.target.value) })} />
                  </div>
                  <div className="flex items-center gap-4 pt-4 text-xs text-slate-300">
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={wpnDraft.guided} onChange={(e) => setWpnDraft({ ...wpnDraft, guided: e.target.checked })} />
                      Керована
                    </label>
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={wpnDraft.antiAir} onChange={(e) => setWpnDraft({ ...wpnDraft, antiAir: e.target.checked })} />
                      Проти БПЛА/ППО
                    </label>
                  </div>
                  <div className="col-span-3">
                    <label className="tac-label">Опис</label>
                    <input className="tac-input" value={wpnDraft.description} onChange={(e) => setWpnDraft({ ...wpnDraft, description: e.target.value })} />
                  </div>
                </div>
              </div>
            </div>
          </>
        )}

        {/* === SENSORS CONSTRUCTOR === */}
        {subTab === 'SENSORS' && (
          <>
            <div className="w-80 bg-tac-panel border-r border-tac-border flex flex-col">
              <div className="p-2 border-b border-tac-border">
                <button onClick={() => setSnsDraft({ ...BLANK_SENSOR })} className="tac-btn-primary w-full justify-center">
                  <Plus className="w-3.5 h-3.5" /> Додати сенсор
                </button>
              </div>
              <div className="flex-1 overflow-y-auto divide-y divide-slate-800">
                {catalog.sensors.map((s) => (
                  <div
                    key={s.id}
                    onClick={() => setSnsDraft(s)}
                    className={`px-3 py-2 cursor-pointer text-xs ${
                      snsDraft.id === s.id ? 'bg-[#353840]' : 'hover:bg-[#2c2f34]'
                    }`}
                  >
                    <div className="font-semibold text-slate-100">{s.name}</div>
                    <div className="text-[10px] text-slate-400">{s.type} • {s.maxRangeM}м</div>
                  </div>
                ))}
              </div>
            </div>
            <div className="flex-1 overflow-y-auto p-5">
              <div className="max-w-3xl mx-auto tac-panel p-4 space-y-4">
                <div className="flex justify-between items-center border-b border-tac-border pb-3">
                  <h2 className="text-base font-bold text-slate-100">Конструктор сенсора / розвідзасобу</h2>
                  <div className="flex gap-2">
                    {snsDraft.id && (
                      <button
                        onClick={async () => {
                          await api.deleteSensor(snsDraft.id);
                          await refreshCatalog();
                          setSnsDraft({ ...BLANK_SENSOR });
                          flash('Сенсор видалено');
                        }}
                        className="tac-btn-danger"
                      >
                        <Trash2 className="w-3.5 h-3.5" /> Видалити
                      </button>
                    )}
                    <button
                      onClick={async () => {
                        const saved = await api.saveSensor(snsDraft);
                        await refreshCatalog();
                        setSnsDraft(saved);
                        flash('Сенсор збережено!');
                      }}
                      className="tac-btn-primary"
                    >
                      <Save className="w-3.5 h-3.5" /> Зберегти
                    </button>
                  </div>
                </div>
                <div className="grid grid-cols-3 gap-3">
                  <div className="col-span-2">
                    <label className="tac-label">Назва сенсора</label>
                    <input className="tac-input" value={snsDraft.name} onChange={(e) => setSnsDraft({ ...snsDraft, name: e.target.value })} />
                  </div>
                  <div>
                    <label className="tac-label">Тип</label>
                    <select className="tac-input" value={snsDraft.type} onChange={(e) => setSnsDraft({ ...snsDraft, type: e.target.value as SensorType })}>
                      {['OPTICAL', 'NVG', 'THERMAL', 'GROUND_RADAR', 'UAV_EO_IR', 'ACOUSTIC', 'SEISMIC_TRAP', 'K9_TRACKER', 'SIGINT'].map((t) => (
                        <option key={t} value={t}>{t}</option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="tac-label">Макс. дальність (м)</label>
                    <input type="number" className="tac-input" value={snsDraft.maxRangeM} onChange={(e) => setSnsDraft({ ...snsDraft, maxRangeM: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Потужність виявлення (0–1.5)</label>
                    <input type="number" step="0.05" className="tac-input" value={snsDraft.detectionPower} onChange={(e) => setSnsDraft({ ...snsDraft, detectionPower: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Ефективність вночі (0–1)</label>
                    <input type="number" step="0.05" className="tac-input" value={snsDraft.nightEfficiency} onChange={(e) => setSnsDraft({ ...snsDraft, nightEfficiency: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Проникнення крізь ліс (0–1)</label>
                    <input type="number" step="0.05" className="tac-input" value={snsDraft.foliagePenetration} onChange={(e) => setSnsDraft({ ...snsDraft, foliagePenetration: Number(e.target.value) })} />
                  </div>
                  <div className="col-span-2 flex items-center gap-4 pt-4 text-xs text-slate-300">
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={snsDraft.detectsThermal} onChange={(e) => setSnsDraft({ ...snsDraft, detectsThermal: e.target.checked })} />
                      Тепловізійний канал (ТПВ)
                    </label>
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={snsDraft.detectsFootprints} onChange={(e) => setSnsDraft({ ...snsDraft, detectsFootprints: e.target.checked })} />
                      Виявляє сліди (КСС / K9)
                    </label>
                  </div>
                </div>
              </div>
            </div>
          </>
        )}

        {/* === EW SYSTEMS CONSTRUCTOR === */}
        {subTab === 'EW' && (
          <>
            <div className="w-80 bg-tac-panel border-r border-tac-border flex flex-col">
              <div className="p-2 border-b border-tac-border">
                <button onClick={() => setEwDraft({ ...BLANK_EW })} className="tac-btn-primary w-full justify-center">
                  <Plus className="w-3.5 h-3.5" /> Додати РЕБ
                </button>
              </div>
              <div className="flex-1 overflow-y-auto divide-y divide-slate-800">
                {catalog.ewSystems.map((ew) => (
                  <div
                    key={ew.id}
                    onClick={() => setEwDraft(ew)}
                    className={`px-3 py-2 cursor-pointer text-xs ${
                      ewDraft.id === ew.id ? 'bg-[#353840]' : 'hover:bg-[#2c2f34]'
                    }`}
                  >
                    <div className="font-semibold text-slate-100">{ew.name}</div>
                    <div className="text-[10px] text-slate-400">Радіус {ew.radiusM}м</div>
                  </div>
                ))}
              </div>
            </div>
            <div className="flex-1 overflow-y-auto p-5">
              <div className="max-w-2xl mx-auto tac-panel p-4 space-y-4">
                <div className="flex justify-between items-center border-b border-tac-border pb-3">
                  <h2 className="text-base font-bold text-slate-100">Конструктор комплексу РЕБ</h2>
                  <div className="flex gap-2">
                    {ewDraft.id && (
                      <button
                        onClick={async () => {
                          await api.deleteEw(ewDraft.id);
                          await refreshCatalog();
                          setEwDraft({ ...BLANK_EW });
                          flash('РЕБ видалено');
                        }}
                        className="tac-btn-danger"
                      >
                        <Trash2 className="w-3.5 h-3.5" /> Видалити
                      </button>
                    )}
                    <button
                      onClick={async () => {
                        const saved = await api.saveEw(ewDraft);
                        await refreshCatalog();
                        setEwDraft(saved);
                        flash('Комплекс РЕБ збережено!');
                      }}
                      className="tac-btn-primary"
                    >
                      <Save className="w-3.5 h-3.5" /> Зберегти
                    </button>
                  </div>
                </div>
                <div className="grid grid-cols-2 gap-3">
                  <div className="col-span-2">
                    <label className="tac-label">Назва комплексу РЕБ</label>
                    <input className="tac-input" value={ewDraft.name} onChange={(e) => setEwDraft({ ...ewDraft, name: e.target.value })} />
                  </div>
                  <div>
                    <label className="tac-label">Радіус придушення (м)</label>
                    <input type="number" className="tac-input" value={ewDraft.radiusM} onChange={(e) => setEwDraft({ ...ewDraft, radiusM: Number(e.target.value) })} />
                  </div>
                  <div>
                    <label className="tac-label">Потужність (0–1)</label>
                    <input type="number" step="0.05" className="tac-input" value={ewDraft.power} onChange={(e) => setEwDraft({ ...ewDraft, power: Number(e.target.value) })} />
                  </div>
                  <div className="col-span-2 flex flex-wrap gap-4 text-xs text-slate-300 pt-1">
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={ewDraft.jamUavControl} onChange={(e) => setEwDraft({ ...ewDraft, jamUavControl: e.target.checked })} />
                      Придушення каналів БПЛА / FPV
                    </label>
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={ewDraft.jamGnss} onChange={(e) => setEwDraft({ ...ewDraft, jamGnss: e.target.checked })} />
                      Придушення GPS / GNSS
                    </label>
                    <label className="flex items-center gap-1.5 cursor-pointer">
                      <input type="checkbox" checked={ewDraft.jamRadioComms} onChange={(e) => setEwDraft({ ...ewDraft, jamRadioComms: e.target.checked })} />
                      Придушення тактичного радіозвʼязку
                    </label>
                  </div>
                </div>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
};
