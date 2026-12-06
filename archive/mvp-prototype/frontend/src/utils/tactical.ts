import ms from 'milsymbol';
import type { TerrainMap } from '../types/talos';

const symbolImageCache = new Map<string, HTMLImageElement>();

export function getMilSymbolImage(sidc: string, factionOverride?: string, size = 28): HTMLImageElement | null {
  let code = sidc && sidc.length >= 10 ? sidc : 'SFGPUCI----B---';
  if (factionOverride) {
    const ch =
      factionOverride === 'BLUE'
        ? 'F'
        : factionOverride === 'RED'
          ? 'H'
          : factionOverride === 'CIVILIAN'
            ? 'N'
            : 'U';
    code = code[0] + ch + code.slice(2);
  }
  const key = `${code}_${size}`;
  const cached = symbolImageCache.get(key);
  if (cached) return cached;

  try {
    const sym = new ms.Symbol(code, {
      size,
      outlineWidth: 2,
      outlineColor: 'rgba(11,15,20,0.85)',
    });
    const img = new Image();
    img.src = sym.toDataURL();
    symbolImageCache.set(key, img);
    return img;
  } catch {
    return null;
  }
}

export function getElevationAt(map: TerrainMap | null, x: number, y: number): number {
  if (!map || !map.elevations || map.elevations.length === 0) return 0;
  const w = map.gridWidth;
  const h = map.gridHeight;
  const cs = map.cellSizeM;
  const gx = Math.max(0, Math.min(w - 1.0001, x / cs));
  const gy = Math.max(0, Math.min(h - 1.0001, y / cs));
  const x0 = Math.floor(gx);
  const y0 = Math.floor(gy);
  const x1 = Math.min(x0 + 1, w - 1);
  const y1 = Math.min(y0 + 1, h - 1);
  const tx = gx - x0;
  const ty = gy - y0;
  const el = map.elevations;
  const top = el[y0 * w + x0] * (1 - tx) + el[y0 * w + x1] * tx;
  const bot = el[y1 * w + x0] * (1 - tx) + el[y1 * w + x1] * tx;
  return top * (1 - ty) + bot * ty;
}

export function formatSimTime(sec: number): string {
  const s = Math.max(0, Math.floor(sec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`;
}

export function formatClock(hours: number): string {
  const h = Math.floor(((hours % 24) + 24) % 24);
  const m = Math.floor((hours - Math.floor(hours)) * 60);
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

export function metersToLatLon(map: TerrainMap, x: number, y: number): { lat: number; lon: number } {
  const dLat = -y / 111320;
  const dLon = x / (111320 * Math.cos((map.originLat * Math.PI) / 180));
  return {
    lat: map.originLat + dLat,
    lon: map.originLon + dLon,
  };
}

export function downloadJson(filename: string, data: unknown) {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
