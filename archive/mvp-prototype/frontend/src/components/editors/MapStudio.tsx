import React, { useEffect, useRef, useState } from 'react';
import {
  Mountain,
  Paintbrush,
  Building2,
  Radio,
  Plus,
  Download,
  Upload,
  Globe,
  Trash2,
  Image as ImageIcon,
} from 'lucide-react';
import { api } from '../../api/client';
import { useTalosStore } from '../../store/useTalosStore';
import { SURFACE_DEFS, type TerrainMap } from '../../types/talos';
import { TacticalMap2D } from '../map2d/TacticalMap2D';
import { TacticalView3D } from '../view3d/TacticalView3D';
import { downloadJson } from '../../utils/tactical';

type StudioMode = 'BRUSH' | 'GENERATE' | 'IMPORT_REAL';
type BrushTool = 'RAISE' | 'LOWER' | 'SMOOTH' | 'FLATTEN' | 'SURFACE' | 'BUILDING' | 'TRAP';

export const MapStudio: React.FC = () => {
  const maps = useTalosStore((s) => s.maps);
  const activeMap = useTalosStore((s) => s.activeMap);
  const refreshMaps = useTalosStore((s) => s.refreshMaps);
  const setActiveMapDirect = useTalosStore((s) => s.setActiveMapDirect);

  const [editingMap, setEditingMap] = useState<TerrainMap | null>(activeMap);
  const [studioMode, setStudioMode] = useState<StudioMode>('BRUSH');
  const [brushTool, setBrushTool] = useState<BrushTool>('SURFACE');
  const [surfaceCode, setSurfaceCode] = useState<number>(2); // FOREST
  const [brushRadius, setBrushRadius] = useState<number>(140);
  const [brushStrength, setBrushStrength] = useState<number>(12);
  const [buildingKind, setBuildingKind] = useState<string>('HOUSE');
  const [trapType, setTrapType] = useState<string>('CAMERA_TRAP');
  const [statusMsg, setStatusMsg] = useState<string>('');

  // New map generator fields
  const [genName, setGenName] = useState('Новий район навчань');
  const [genPreset, setGenPreset] = useState('BORDER_FOREST');
  const [genGrid, setGenGrid] = useState(100);
  const [genCellM, setGenCellM] = useState(40);
  const [genLat, setGenLat] = useState(50.45);
  const [genLon, setGenLon] = useState(30.52);

  // Real-world GeoJSON + DEM importer fields
  const [impName, setImpName] = useState('Реальна ділянка (OSM + DEM)');
  const [impWidthKm, setImpWidthKm] = useState(4);
  const [impMinElev, setImpMinElev] = useState(100);
  const [impMaxElev, setImpMaxElev] = useState(260);
  const [impAsciiDem, setImpAsciiDem] = useState('');
  const [impHeightGrid, setImpHeightGrid] = useState<number[] | undefined>(undefined);
  const [impGeoJson, setImpGeoJson] = useState('');
  const [impOverlayUrl, setImpOverlayUrl] = useState<string | undefined>(undefined);

  const lastBrushTs = useRef(0);

  useEffect(() => {
    if (!editingMap && activeMap) setEditingMap(activeMap);
  }, [activeMap, editingMap]);

  const flash = (msg: string) => {
    setStatusMsg(msg);
    setTimeout(() => setStatusMsg(''), 3500);
  };

  const selectMap = async (id: string) => {
    const m = await api.getMap(id);
    setEditingMap(m);
  };

  const handleEditorClick = async (wx: number, wy: number, isDrag: boolean) => {
    if (!editingMap) return;
    if (brushTool === 'BUILDING') {
      if (isDrag) return;
      const heightM = buildingKind === 'TOWER' ? 22 : buildingKind === 'BUNKER' ? 4.5 : buildingKind === 'WAREHOUSE' ? 10 : 7;
      const w = buildingKind === 'TOWER' ? 8 : buildingKind === 'WAREHOUSE' ? 28 : 16;
      const l = buildingKind === 'TOWER' ? 8 : buildingKind === 'WAREHOUSE' ? 18 : 12;
      const updated = await api.addBuilding(editingMap.id, {
        name: `${buildingKind}-${(editingMap.buildings?.length || 0) + 1}`,
        x: wx,
        y: wy,
        widthM: w,
        lengthM: l,
        heightM,
        rotationDeg: 0,
        kind: buildingKind,
        coverFactor: buildingKind === 'BUNKER' ? 0.85 : 0.65,
      });
      setEditingMap(updated);
      if (activeMap?.id === updated.id) setActiveMapDirect(updated);
      return;
    }

    if (brushTool === 'TRAP') {
      if (isDrag) return;
      const updated = await api.addTrap(editingMap.id, {
        name: `${trapType === 'CAMERA_TRAP' ? 'Фотопастка' : 'Сейсмодатчик'}-${(editingMap.sensorTraps?.length || 0) + 1}`,
        faction: 'BLUE',
        x: wx,
        y: wy,
        radiusM: 170,
        sensorType: trapType,
      });
      setEditingMap(updated);
      if (activeMap?.id === updated.id) setActiveMapDirect(updated);
      return;
    }

    // Throttle drag brushes to ~8 calls/sec
    const now = performance.now();
    if (isDrag && now - lastBrushTs.current < 130) return;
    lastBrushTs.current = now;

    const updated = await api.applyBrush(editingMap.id, {
      mode: brushTool,
      worldX: wx,
      worldY: wy,
      radiusM: brushRadius,
      strength: brushStrength,
      surfaceCode,
      targetElevation: 130,
    });
    setEditingMap(updated);
    if (activeMap?.id === updated.id) setActiveMapDirect(updated);
  };

  // Decode uploaded Grayscale PNG heightmap in browser to 100x100 normalized heightGrid
  const handleHeightmapPngUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const c = document.createElement('canvas');
        c.width = 100;
        c.height = 100;
        const ctx = c.getContext('2d');
        if (!ctx) return;
        ctx.drawImage(img, 0, 0, 100, 100);
        const px = ctx.getImageData(0, 0, 100, 100).data;
        const grid: number[] = [];
        for (let i = 0; i < 100 * 100; i++) {
          const lum = (px[i * 4] + px[i * 4 + 1] + px[i * 4 + 2]) / (3 * 255);
          grid.push(Math.round(lum * 1000) / 1000);
        }
        setImpHeightGrid(grid);
        flash('PNG-карту висот декодовано (100×100)!');
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  };

  const handleOverlayUpload = (e: React.ChangeEvent<HTMLInputElement>, attachToCurrent: boolean) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = async () => {
      const dataUrl = String(reader.result);
      if (attachToCurrent && editingMap) {
        const updated = await api.saveMap({ ...editingMap, overlayImageDataUrl: dataUrl, overlayOpacity: 0.65 });
        setEditingMap(updated);
        if (activeMap?.id === updated.id) setActiveMapDirect(updated);
        flash('Супутникову / топографічну підкладку додано!');
      } else {
        setImpOverlayUrl(dataUrl);
        flash('Підкладку підготовлено до імпорту!');
      }
    };
    reader.readAsDataURL(file);
  };

  const handleImportMapJson = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const m = JSON.parse(await file.text()) as TerrainMap;
      const saved = await api.saveMap(m);
      await refreshMaps();
      setEditingMap(saved);
      flash('Карту успішно імпортовано!');
    } catch (err) {
      flash('Помилка JSON: ' + String(err));
    }
    e.target.value = '';
  };

  return (
    <div className="flex-1 flex h-full bg-tac-bg overflow-hidden">
      {/* Left Studio Controls */}
      <aside className="w-80 bg-tac-panel border-r border-tac-border flex flex-col h-full shrink-0 overflow-hidden">
        <div className="p-2.5 border-b border-tac-border space-y-2">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-neutral-200">Карти місцевості ({maps.length})</span>
            <div className="flex gap-1">
              {editingMap && (
                <button
                  onClick={() => downloadJson(`${editingMap.id}.json`, editingMap)}
                  className="tac-btn py-1 px-1.5"
                  title="Експорт карти JSON"
                >
                  <Download className="w-3 h-3" />
                </button>
              )}
              <label className="tac-btn py-1 px-1.5 cursor-pointer" title="Імпорт карти JSON">
                <Upload className="w-3 h-3" />
                <input type="file" accept=".json" className="hidden" onChange={handleImportMapJson} />
              </label>
            </div>
          </div>

          <select
            value={editingMap?.id || ''}
            onChange={(e) => selectMap(e.target.value)}
            className="tac-input"
          >
            {maps.map((m) => (
              <option key={m.id} value={m.id}>
                {m.name} ({(m.widthM / 1000).toFixed(1)}×{(m.heightM / 1000).toFixed(1)} км)
              </option>
            ))}
          </select>

          <div className="grid grid-cols-3 gap-1">
            {(
              [
                ['BRUSH', 'Пензлі'],
                ['GENERATE', 'Створити'],
                ['IMPORT_REAL', 'Реальні Geo'],
              ] as [StudioMode, string][]
            ).map(([m, lbl]) => (
              <button
                key={m}
                onClick={() => setStudioMode(m)}
                className={`py-1 rounded text-[11px] font-medium transition-colors ${
                  studioMode === m ? 'bg-[#42464f] text-white' : 'bg-[#1e2024] text-neutral-400 hover:text-neutral-200'
                }`}
              >
                {lbl}
              </button>
            ))}
          </div>
          {statusMsg && <div className="text-[11px] text-neutral-300">{statusMsg}</div>}
        </div>

        {/* Mode Content */}
        <div className="flex-1 overflow-y-auto p-3 space-y-3 text-xs">
          {studioMode === 'BRUSH' && editingMap && (
            <>
              <div className="text-[11px] text-slate-400">
                ЛКМ по 2D-карті застосовує пензель і <strong className="text-sky-300">миттєво оновлює 3D-рельєф</strong> та серверну фізику (LOS). Shift+ЛКМ або ПКМ — панорама.
              </div>

              <div className="space-y-1.5">
                <div className="text-[11px] font-semibold text-slate-300">Інструмент редагування</div>
                <div className="grid grid-cols-2 gap-1">
                  {(
                    [
                      ['RAISE', 'Підняти висоту', Mountain],
                      ['LOWER', 'Опустити висоту', Mountain],
                      ['SMOOTH', 'Згладити', Mountain],
                      ['FLATTEN', 'Вирівняти', Mountain],
                      ['SURFACE', 'Покриття / ґрунт', Paintbrush],
                      ['BUILDING', '+ Будівля / КПП', Building2],
                      ['TRAP', '+ Фотопастка', Radio],
                    ] as [BrushTool, string, React.FC<{ className?: string }>][]
                  ).map(([t, lbl, Icon]) => (
                    <button
                      key={t}
                      onClick={() => setBrushTool(t)}
                      className={`px-2 py-1.5 rounded text-[11px] flex items-center gap-1.5 transition-colors ${
                        brushTool === t
                          ? 'bg-[#42464f] text-white'
                          : 'bg-[#2c2f34] text-neutral-300 hover:bg-[#353840]'
                      }`}
                    >
                      <Icon className="w-3 h-3 shrink-0" />
                      <span className="truncate">{lbl}</span>
                    </button>
                  ))}
                </div>
              </div>

              {(brushTool === 'RAISE' || brushTool === 'LOWER' || brushTool === 'SMOOTH' || brushTool === 'FLATTEN' || brushTool === 'SURFACE') && (
                <div className="space-y-2 pt-1 border-t border-slate-800">
                  <div>
                    <div className="flex justify-between text-[11px] text-slate-400">
                      <span>Радіус пензля</span>
                      <span className="font-mono text-sky-300">{brushRadius} м</span>
                    </div>
                    <input
                      type="range"
                      min={40}
                      max={500}
                      step={20}
                      value={brushRadius}
                      onChange={(e) => setBrushRadius(Number(e.target.value))}
                      className="w-full"
                    />
                  </div>
                  {brushTool !== 'SURFACE' && (
                    <div>
                      <div className="flex justify-between text-[11px] text-slate-400">
                        <span>Сила (м за клік)</span>
                        <span className="font-mono text-sky-300">{brushStrength} м</span>
                      </div>
                      <input
                        type="range"
                        min={2}
                        max={40}
                        value={brushStrength}
                        onChange={(e) => setBrushStrength(Number(e.target.value))}
                        className="w-full"
                      />
                    </div>
                  )}
                </div>
              )}

              {brushTool === 'SURFACE' && (
                <div className="space-y-1 pt-1 border-t border-slate-800">
                  <div className="text-[11px] font-semibold text-slate-300">Тип поверхні / перешкоди</div>
                  <div className="grid grid-cols-1 gap-1">
                    {SURFACE_DEFS.map((s) => (
                      <button
                        key={s.code}
                        onClick={() => setSurfaceCode(s.code)}
                        className={`px-2 py-1.5 rounded text-left text-[11px] flex items-center gap-2 transition-colors ${
                          surfaceCode === s.code
                            ? 'bg-[#42464f] text-white'
                            : 'bg-[#1e2024] text-neutral-300 hover:bg-[#2c2f34]'
                        }`}
                      >
                        <span className="w-3.5 h-3.5 rounded-sm shrink-0 border border-white/20" style={{ background: s.mapColor }} />
                        <span>{s.label}</span>
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {brushTool === 'BUILDING' && (
                <div className="space-y-1.5 pt-1 border-t border-slate-800">
                  <label className="tac-label">Тип споруди (клік на карті)</label>
                  <select className="tac-input" value={buildingKind} onChange={(e) => setBuildingKind(e.target.value)}>
                    <option value="HOUSE">Будинок (7м)</option>
                    <option value="WAREHOUSE">Ангар / Застава (10м)</option>
                    <option value="TOWER">Спостережна вежа (22м)</option>
                    <option value="CHECKPOINT">КПП / Блокпост (6м)</option>
                    <option value="BUNKER">Бункер / КСП (укриття 85%)</option>
                  </select>
                </div>
              )}

              {brushTool === 'TRAP' && (
                <div className="space-y-1.5 pt-1 border-t border-slate-800">
                  <label className="tac-label">Тип прикордонного датчика</label>
                  <select className="tac-input" value={trapType} onChange={(e) => setTrapType(e.target.value)}>
                    <option value="CAMERA_TRAP">Фотопастка (виявлення + фото)</option>
                    <option value="SEISMIC">Сейсмодатчик (рух техніки/груп)</option>
                  </select>
                </div>
              )}

              {/* Satellite / Topo Overlay upload */}
              <div className="pt-2 border-t border-slate-800 space-y-2">
                <div className="text-[11px] font-semibold text-slate-300 flex items-center gap-1.5">
                  <ImageIcon className="w-3.5 h-3.5 text-sky-400" />
                  Растрова підкладка (супутник / топокарта)
                </div>
                <label className="tac-btn w-full justify-center cursor-pointer">
                  <Upload className="w-3.5 h-3.5" /> Завантажити PNG/JPG підкладку
                  <input type="file" accept="image/*" className="hidden" onChange={(e) => handleOverlayUpload(e, true)} />
                </label>
                {editingMap.overlayImageDataUrl && (
                  <div className="flex items-center gap-2">
                    <input
                      type="range"
                      min={0}
                      max={1}
                      step={0.05}
                      value={editingMap.overlayOpacity}
                      onChange={async (e) => {
                        const updated = await api.saveMap({ ...editingMap, overlayOpacity: Number(e.target.value) });
                        setEditingMap(updated);
                        if (activeMap?.id === updated.id) setActiveMapDirect(updated);
                      }}
                      className="flex-1"
                    />
                    <button
                      onClick={async () => {
                        const updated = await api.saveMap({ ...editingMap, overlayImageDataUrl: null });
                        setEditingMap(updated);
                        if (activeMap?.id === updated.id) setActiveMapDirect(updated);
                      }}
                      className="tac-btn-danger py-1 px-1.5"
                    >
                      <Trash2 className="w-3 h-3" />
                    </button>
                  </div>
                )}
              </div>
            </>
          )}

          {studioMode === 'GENERATE' && (
            <div className="space-y-2.5">
              <div className="text-sky-300 font-semibold">Створити нову карту будь-якого розміру</div>
              <div>
                <label className="tac-label">Назва карти</label>
                <input className="tac-input" value={genName} onChange={(e) => setGenName(e.target.value)} />
              </div>
              <div>
                <label className="tac-label">Шаблон ландшафту</label>
                <select className="tac-input" value={genPreset} onChange={(e) => setGenPreset(e.target.value)}>
                  <option value="BORDER_FOREST">Прикордонний ліс + КСС + КПП + фотопастки</option>
                  <option value="RIVER_CROSSING">Рубіж річки + мости + висоти + ВОП</option>
                  <option value="HILLS_STEPPE">Степ, пагорби, лісосмуги та село</option>
                  <option value="URBAN_VILLAGE">Населений пункт / міський бій</option>
                  <option value="FLAT_BLANK">Чистий аркуш (для малювання вручну)</option>
                </select>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="tac-label">Сітка (вузлів)</label>
                  <input type="number" className="tac-input" min={40} max={180} value={genGrid} onChange={(e) => setGenGrid(Number(e.target.value))} />
                </div>
                <div>
                  <label className="tac-label">Крок клітинки (м)</label>
                  <input type="number" className="tac-input" min={15} max={200} value={genCellM} onChange={(e) => setGenCellM(Number(e.target.value))} />
                </div>
              </div>
              <div className="text-[11px] text-amber-300 font-mono">
                Розмір району: {(((genGrid - 1) * genCellM) / 1000).toFixed(1)} × {(((genGrid - 1) * genCellM) / 1000).toFixed(1)} км
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="tac-label">Широта (Origin Lat)</label>
                  <input type="number" step="0.01" className="tac-input" value={genLat} onChange={(e) => setGenLat(Number(e.target.value))} />
                </div>
                <div>
                  <label className="tac-label">Довгота (Origin Lon)</label>
                  <input type="number" step="0.01" className="tac-input" value={genLon} onChange={(e) => setGenLon(Number(e.target.value))} />
                </div>
              </div>
              <button
                onClick={async () => {
                  const created = await api.generateMap({
                    name: genName,
                    description: `Створено у Map Studio (${genPreset})`,
                    gridWidth: genGrid,
                    gridHeight: genGrid,
                    cellSizeM: genCellM,
                    preset: genPreset,
                    seed: Date.now(),
                    originLat: genLat,
                    originLon: genLon,
                  });
                  await refreshMaps();
                  setEditingMap(created);
                  setStudioMode('BRUSH');
                  flash(`Карту «${created.name}» створено!`);
                }}
                className="tac-btn-primary w-full justify-center"
              >
                <Plus className="w-3.5 h-3.5" /> Згенерувати карту
              </button>
            </div>
          )}

          {studioMode === 'IMPORT_REAL' && (
            <div className="space-y-2.5">
              <div className="text-sky-300 font-semibold flex items-center gap-1.5">
                <Globe className="w-4 h-4" /> Імпорт реального району (OSM + DEM)
              </div>
              <p className="text-[11px] text-slate-400">
                Завантажте реальні дані будь-якої ділянки з QGIS / OpenStreetMap / SRTM: <strong>GeoJSON</strong> (будівлі, дороги, ліси, річки) + <strong>DEM висоти</strong> (`.asc` або PNG heightmap) + супутниковий знімок.
              </p>
              <div>
                <label className="tac-label">Назва реальної карти</label>
                <input className="tac-input" value={impName} onChange={(e) => setImpName(e.target.value)} />
              </div>
              <div className="grid grid-cols-3 gap-2">
                <div>
                  <label className="tac-label">Розмір (км)</label>
                  <input type="number" className="tac-input" min={1} max={20} value={impWidthKm} onChange={(e) => setImpWidthKm(Number(e.target.value))} />
                </div>
                <div>
                  <label className="tac-label">Мін. вис. (м)</label>
                  <input type="number" className="tac-input" value={impMinElev} onChange={(e) => setImpMinElev(Number(e.target.value))} />
                </div>
                <div>
                  <label className="tac-label">Макс. вис. (м)</label>
                  <input type="number" className="tac-input" value={impMaxElev} onChange={(e) => setImpMaxElev(Number(e.target.value))} />
                </div>
              </div>

              <div>
                <label className="tac-label">1. Карта висот DEM (PNG grayscale або .asc)</label>
                <div className="flex gap-1.5">
                  <label className="tac-btn flex-1 justify-center cursor-pointer">
                    PNG висот
                    <input type="file" accept="image/*" className="hidden" onChange={handleHeightmapPngUpload} />
                  </label>
                  <label className="tac-btn flex-1 justify-center cursor-pointer">
                    ESRI .ASC
                    <input
                      type="file"
                      accept=".asc,.txt"
                      className="hidden"
                      onChange={async (e) => {
                        const f = e.target.files?.[0];
                        if (f) {
                          setImpAsciiDem(await f.text());
                          flash('DEM .asc завантажено!');
                        }
                      }}
                    />
                  </label>
                </div>
              </div>

              <div>
                <label className="tac-label">2. GeoJSON (OpenStreetMap / QGIS) — файл або текст</label>
                <label className="tac-btn w-full justify-center mb-1.5 cursor-pointer">
                  <Upload className="w-3.5 h-3.5" /> Завантажити .geojson файл
                  <input
                    type="file"
                    accept=".geojson,.json"
                    className="hidden"
                    onChange={async (e) => {
                      const f = e.target.files?.[0];
                      if (f) {
                        setImpGeoJson(await f.text());
                        flash('GeoJSON завантажено!');
                      }
                    }}
                  />
                </label>
                <textarea
                  rows={4}
                  placeholder='{"type":"FeatureCollection","features":[...]}'
                  className="tac-input font-mono text-[10px]"
                  value={impGeoJson}
                  onChange={(e) => setImpGeoJson(e.target.value)}
                />
              </div>

              <div>
                <label className="tac-label">3. Супутникова підкладка (опціонально)</label>
                <label className="tac-btn w-full justify-center cursor-pointer">
                  <ImageIcon className="w-3.5 h-3.5" /> Обрати супутниковий знімок
                  <input type="file" accept="image/*" className="hidden" onChange={(e) => handleOverlayUpload(e, false)} />
                </label>
              </div>

              <button
                onClick={async () => {
                  const created = await api.importGeoMap({
                    name: impName,
                    description: 'Реальна ділянка місцевості (GeoJSON / DEM)',
                    gridWidth: 100,
                    gridHeight: 100,
                    cellSizeM: (impWidthKm * 1000) / 99,
                    originLat: genLat,
                    originLon: genLon,
                    minElevationM: impMinElev,
                    maxElevationM: impMaxElev,
                    asciiDem: impAsciiDem || undefined,
                    heightGrid: impHeightGrid,
                    geoJson: impGeoJson || undefined,
                    overlayImageDataUrl: impOverlayUrl,
                    overlayOpacity: 0.65,
                  });
                  await refreshMaps();
                  setEditingMap(created);
                  setStudioMode('BRUSH');
                  flash(`Реальну карту «${created.name}» імпортовано!`);
                }}
                className="tac-btn-primary w-full justify-center"
              >
                <Globe className="w-3.5 h-3.5" /> Зібрати карту з геоданих
              </button>
            </div>
          )}
        </div>
      </aside>

      {/* Split 2D Editor Canvas + Live Correlated 3D Preview */}
      <div className="flex-1 grid grid-cols-2 divide-x divide-white/[0.06] h-full overflow-hidden">
        <div className="relative h-full">
          <div className="absolute top-2 left-2 z-10 px-2.5 py-0.5 rounded bg-[#202226]/90 text-[11px] font-medium text-neutral-200 pointer-events-none">
            2D Редактор — {editingMap?.name || '—'}
          </div>
          <TacticalMap2D
            editorMode
            overrideMap={editingMap}
            onEditorClick={handleEditorClick}
            editorBrushRadiusM={brushRadius}
          />
        </div>
        <div className="relative h-full">
          <TacticalView3D overrideMap={editingMap} />
        </div>
      </div>
    </div>
  );
};
