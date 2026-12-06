import React, { useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';
import { useTalosStore } from '../../store/useTalosStore';
import { formatSimTime } from '../../utils/tactical';

export const EventLogBar: React.FC = () => {
  const simState = useTalosStore((s) => s.simState);
  const setFocusCoords = useTalosStore((s) => s.setFocusCoords);
  const [collapsed, setCollapsed] = useState(false);

  const logs = [...(simState?.logs || [])].reverse().slice(0, 30);

  return (
    <div className={`${collapsed ? 'h-7' : 'h-28'} bg-tac-panel border-t border-white/[0.06] flex flex-col shrink-0 transition-all`}>
      <div
        onClick={() => setCollapsed((c) => !c)}
        className="h-7 px-3 bg-[#212327] border-b border-white/[0.04] flex items-center justify-between text-[11px] cursor-pointer hover:bg-[#282b30]"
      >
        <span className="font-medium text-neutral-400">
          Журнал подій ({logs.length})
        </span>
        <span className="text-neutral-500 flex items-center gap-1">
          {collapsed ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
        </span>
      </div>
      {!collapsed && (
        <div className="flex-1 overflow-y-auto px-3 py-1 space-y-0.5 font-mono text-[11px]">
          {logs.length === 0 && <div className="text-neutral-500">Очікування подій...</div>}
          {logs.map((l, idx) => (
            <div
              key={idx}
              onClick={() => l.x != null && l.y != null && setFocusCoords(l.x, l.y)}
              className={`flex items-center gap-2 hover:bg-[#2c2f34] px-1 rounded ${
                l.x != null ? 'cursor-pointer' : ''
              }`}
            >
              <span className="text-neutral-500 shrink-0">[{formatSimTime(l.simTime)}]</span>
              <span className="text-neutral-400 font-semibold w-20 shrink-0">{l.category}</span>
              <span className="text-neutral-200 truncate">{l.message}</span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
