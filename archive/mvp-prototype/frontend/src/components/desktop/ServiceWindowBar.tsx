import React from 'react';
import { Minus, X } from 'lucide-react';
import { useTalosStore, type ServiceId } from '../../store/useTalosStore';
import { SERVICE_META } from './services';

interface Props {
  serviceId: ServiceId;
  children?: React.ReactNode;
}

export const ServiceWindowBar: React.FC<Props> = ({ serviceId, children }) => {
  const minimizeToDesktop = useTalosStore((s) => s.minimizeToDesktop);
  const closeService = useTalosStore((s) => s.closeService);
  const meta = SERVICE_META[serviceId];
  const Icon = meta.icon;

  return (
    <header className="h-10 bg-[#232529] border-b border-white/[0.06] px-3 flex items-center justify-between gap-3 shrink-0">
      <div className="flex items-center gap-2 min-w-0">
        <Icon className="w-3.5 h-3.5 text-neutral-400 shrink-0" />
        <span className="text-xs font-semibold text-neutral-200 truncate">{meta.title}</span>
      </div>

      {children && <div className="flex items-center gap-2 min-w-0">{children}</div>}

      <div className="flex items-center gap-1 shrink-0">
        <button
          onClick={minimizeToDesktop}
          className="w-7 h-7 rounded hover:bg-[#34373e] flex items-center justify-center text-neutral-400 hover:text-neutral-100 transition-colors"
          title="Згорнути на робочий стіл"
        >
          <Minus className="w-3.5 h-3.5" />
        </button>
        <button
          onClick={() => closeService(serviceId)}
          className="w-7 h-7 rounded hover:bg-[#3b2c2e] flex items-center justify-center text-neutral-400 hover:text-[#e8b4b8] transition-colors"
          title="Закрити сервіс"
        >
          <X className="w-3.5 h-3.5" />
        </button>
      </div>
    </header>
  );
};
