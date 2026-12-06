import React from 'react';
import {
  Map as MapIcon,
  Box,
  Columns,
  Compass,
  Wrench,
  Layers,
  Film,
  Video,
} from 'lucide-react';
import type { ServiceId, ViewMode } from '../../store/useTalosStore';

export interface DesktopAppShortcut {
  key: string;
  serviceId: ServiceId;
  viewMode?: ViewMode;
  title: string;
  subtitle: string;
  icon: React.FC<{ className?: string }>;
}

export const DESKTOP_SHORTCUTS: DesktopAppShortcut[] = [
  {
    key: 'sim-split',
    serviceId: 'SIM',
    viewMode: 'SPLIT',
    title: 'Симуляція 2D+3D',
    subtitle: 'Єдиний робочий простір',
    icon: Columns,
  },
  {
    key: 'sim-2d',
    serviceId: 'SIM',
    viewMode: '2D',
    title: 'Карта КШН (2D)',
    subtitle: 'Управління штабу APP-6',
    icon: MapIcon,
  },
  {
    key: 'sim-3d',
    serviceId: 'SIM',
    viewMode: '3D',
    title: '3D Тактика',
    subtitle: 'Рельєф, КСП, бойові порядки',
    icon: Box,
  },
  {
    key: 'uav-station',
    serviceId: 'UAV',
    title: 'Станція БПЛА',
    subtitle: 'Камера EO та тепловізор FLIR',
    icon: Video,
  },
  {
    key: 'maps',
    serviceId: 'MAPS',
    title: 'Конструктор карт',
    subtitle: 'Рельєф, пензлі, GeoJSON / DEM',
    icon: Compass,
  },
  {
    key: 'armory',
    serviceId: 'ARMORY',
    title: 'Озброєння і техніка',
    subtitle: 'Зброя, сенсори, РЕБ, платформи',
    icon: Wrench,
  },
  {
    key: 'scenarios',
    serviceId: 'SCENARIOS',
    title: 'Сценарії та ОШС',
    subtitle: 'Розстановка сил і завдань',
    icon: Layers,
  },
  {
    key: 'aar',
    serviceId: 'AAR',
    title: 'Розбір дій (AAR)',
    subtitle: 'Повтор, графіки та журнал',
    icon: Film,
  },
];

export const SERVICE_META: Record<
  ServiceId,
  { title: string; shortTitle: string; icon: React.FC<{ className?: string }> }
> = {
  SIM: { title: 'Тактична симуляція (2D / 3D)', shortTitle: 'Симуляція', icon: Columns },
  UAV: { title: 'Станція БПЛА (Оптика / FLIR)', shortTitle: 'БПЛА', icon: Video },
  MAPS: { title: 'Конструктор карт місцевості', shortTitle: 'Карти', icon: Compass },
  ARMORY: { title: 'Конструктор озброєння та техніки', shortTitle: 'Озброєння', icon: Wrench },
  SCENARIOS: { title: 'Редактор сценаріїв та ОШС', shortTitle: 'Сценарії', icon: Layers },
  AAR: { title: 'Розбір дій (AAR)', shortTitle: 'AAR', icon: Film },
};
