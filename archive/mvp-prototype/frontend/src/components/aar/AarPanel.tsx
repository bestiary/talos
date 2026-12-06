import React, { useEffect, useState } from 'react';
import { Play, Pause, Download, RefreshCw, Film } from 'lucide-react';
import { useTalosStore } from '../../store/useTalosStore';
import { TacticalMap2D } from '../map2d/TacticalMap2D';
import { downloadJson, formatSimTime } from '../../utils/tactical';

export const AarPanel: React.FC = () => {
  const aarData = useTalosStore((s) => s.aarData);
  const refreshAar = useTalosStore((s) => s.refreshAar);
  const aarReplayIndex = useTalosStore((s) => s.aarReplayIndex);
  const setAarReplayIndex = useTalosStore((s) => s.setAarReplayIndex);

  const [playing, setPlaying] = useState(false);
  const [catFilter, setCatFilter] = useState('ALL');

  const snapshots = aarData?.snapshots || [];
  const currentIdx = aarReplayIndex !== null ? Math.min(aarReplayIndex, Math.max(0, snapshots.length - 1)) : Math.max(0, snapshots.length - 1);
  const currentSnap = snapshots[currentIdx] || null;

  useEffect(() => {
    refreshAar();
  }, [refreshAar]);

  useEffect(() => {
    if (!playing || snapshots.length === 0) return;
    const timer = setInterval(() => {
      setAarReplayIndex(currentIdx + 1 >= snapshots.length ? 0 : currentIdx + 1);
    }, 450);
    return () => clearInterval(timer);
  }, [playing, currentIdx, snapshots.length, setAarReplayIndex]);

  const maxUnits = Math.max(
    1,
    ...snapshots.map((s) => Math.max(s.blueAlive + s.blueCasualties, s.redAlive + s.redCasualties))
  );

  const buildPolyline = (getter: (s: (typeof snapshots)[0]) => number) => {
    if (snapshots.length < 2) return '';
    return snapshots
      .map((s, i) => {
        const x = (i / (snapshots.length - 1)) * 320;
        const y = 90 - (getter(s) / maxUnits) * 80;
        return `${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(' ');
  };

  const logs = (aarData?.logs || []).filter((l) => catFilter === 'ALL' || l.category === catFilter);

  return (
    <div className="flex-1 flex h-full bg-tac-bg overflow-hidden">
      {/* Left AAR Analytics & Logs */}
      <aside className="w-[400px] bg-tac-panel border-r border-white/[0.06] flex flex-col h-full shrink-0 overflow-hidden">
        <div className="p-3 border-b border-white/[0.06] flex items-center justify-between">
          <div className="flex items-center gap-2 text-xs font-semibold text-neutral-200">
            <Film className="w-4 h-4 text-neutral-400" /> Аналітика та хронологія
          </div>
          <div className="flex gap-1.5">
            <button onClick={() => refreshAar()} className="tac-btn py-1 px-2">
              <RefreshCw className="w-3 h-3" /> Оновити
            </button>
            <button
              onClick={() => aarData && downloadJson(`talos-aar-${aarData.scenarioId}.json`, aarData)}
              className="tac-btn-primary py-1 px-2"
            >
              <Download className="w-3 h-3" /> Звіт JSON
            </button>
          </div>
        </div>

        {/* Snapshot Summary */}
        {currentSnap && (
          <div className="p-3 border-b border-tac-border space-y-3">
            <div className="grid grid-cols-4 gap-2 text-center text-xs">
              <div className="tac-panel p-1.5">
                <div className="text-[10px] text-slate-400">ЧАС</div>
                <div className="font-mono font-bold text-sky-300">{formatSimTime(currentSnap.simTime)}</div>
              </div>
              <div className="tac-panel p-1.5">
                <div className="text-[10px] text-blue-300">СИНІ ОК</div>
                <div className="font-bold text-blue-100">{currentSnap.blueAlive}</div>
              </div>
              <div className="tac-panel p-1.5">
                <div className="text-[10px] text-red-300">ЧЕРВ. ОК</div>
                <div className="font-bold text-red-100">{currentSnap.redAlive}</div>
              </div>
              <div className="tac-panel p-1.5">
                <div className="text-[10px] text-amber-300">ЗАТРИМ.</div>
                <div className="font-bold text-amber-100">{currentSnap.detainedCount}</div>
              </div>
            </div>

            {/* Dynamics SVG Chart */}
            <div className="tac-panel p-2">
              <div className="text-[10px] text-slate-400 mb-1 flex justify-between">
                <span>Динаміка боєздатних сил у часі</span>
                <span>
                  <span className="text-blue-400 mr-2">● Сині</span>
                  <span className="text-red-400">● Червоні</span>
                </span>
              </div>
              <svg viewBox="0 0 320 96" className="w-full h-24 bg-slate-950/60 rounded">
                <line x1="0" y1="90" x2="320" y2="90" stroke="#334155" strokeWidth="1" />
                <polyline fill="none" stroke="#3b82f6" strokeWidth="2" points={buildPolyline((s) => s.blueAlive)} />
                <polyline fill="none" stroke="#ef4444" strokeWidth="2" points={buildPolyline((s) => s.redAlive)} />
                {snapshots.length > 1 && (
                  <line
                    x1={(currentIdx / (snapshots.length - 1)) * 320}
                    y1="0"
                    x2={(currentIdx / (snapshots.length - 1)) * 320}
                    y2="96"
                    stroke="#38bdf8"
                    strokeDasharray="3 3"
                  />
                )}
              </svg>
            </div>
          </div>
        )}

        {/* Filterable Full Event Chronology */}
        <div className="px-3 py-2 border-b border-white/[0.06] flex items-center gap-1 flex-wrap">
          {['ALL', 'COMBAT', 'DETECTION', 'BORDER', 'ARTILLERY', 'EW', 'ORDER'].map((c) => (
            <button
              key={c}
              onClick={() => setCatFilter(c)}
              className={`px-2 py-0.5 rounded text-[10px] font-medium transition-colors ${
                catFilter === c ? 'bg-[#42464f] text-white' : 'bg-[#1e2024] text-neutral-400'
              }`}
            >
              {c}
            </button>
          ))}
        </div>

        <div className="flex-1 overflow-y-auto px-3 py-2 space-y-1 font-mono text-[11px]">
          {logs.map((l, idx) => (
            <div key={idx} className="border-b border-white/[0.04] pb-1">
              <span className="text-neutral-500 mr-1.5">[{formatSimTime(l.simTime)}]</span>
              <span className="text-neutral-400 font-semibold mr-1.5">{l.category}</span>
              <span className="text-neutral-200">{l.message}</span>
            </div>
          ))}
        </div>
      </aside>

      {/* Right: 2D Replay Map + Timeline Scrubber */}
      <div className="flex-1 flex flex-col h-full overflow-hidden">
        <div className="flex-1 relative">
          <div className="absolute top-2 left-2 z-10 px-2.5 py-1 rounded bg-[#202226]/90 text-neutral-200 text-xs font-medium pointer-events-none">
            Відтворення AAR — {currentSnap ? `T+${formatSimTime(currentSnap.simTime)}` : 'Немає запису'}
          </div>
          <TacticalMap2D />
        </div>

        {/* Scrubber Bar */}
        <div className="h-14 bg-tac-panel border-t border-white/[0.06] px-4 flex items-center gap-3">
          <button
            onClick={() => {
              if (aarReplayIndex === null) setAarReplayIndex(0);
              setPlaying(!playing);
            }}
            className="tac-btn-primary"
            disabled={snapshots.length === 0}
          >
            {playing ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
            {playing ? 'Пауза' : 'Відтворити'}
          </button>

          <input
            type="range"
            min={0}
            max={Math.max(0, snapshots.length - 1)}
            value={currentIdx}
            onChange={(e) => {
              setPlaying(false);
              setAarReplayIndex(Number(e.target.value));
            }}
            className="flex-1"
            disabled={snapshots.length === 0}
          />

          <div className="font-mono text-xs text-neutral-300 w-32 text-right">
            Кадр {snapshots.length > 0 ? currentIdx + 1 : 0} / {snapshots.length}
          </div>
        </div>
      </div>
    </div>
  );
};
