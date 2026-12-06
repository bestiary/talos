import React, { useEffect, useRef, useState, useCallback } from 'react';
import { api } from '../../api/client';
import { useTalosStore } from '../../store/useTalosStore';
import { SURFACE_DEFS, type SimEntity, type TerrainMap, type UnitPlacement } from '../../types/talos';
import { getElevationAt, getMilSymbolImage, metersToLatLon } from '../../utils/tactical';

interface Props {
  onUnitDoubleClick?: (entity: SimEntity) => void;
  editorMode?: boolean;
  onEditorClick?: (wx: number, wy: number, isDrag: boolean) => void;
  editorBrushRadiusM?: number;
  overrideMap?: TerrainMap | null;
  previewPlacements?: UnitPlacement[];
}

const SURFACE_RGB: Record<number, [number, number, number]> = {
  0: [72, 92, 62],     // OPEN
  1: [148, 140, 128],  // ROAD
  2: [34, 70, 44],     // FOREST
  3: [32, 94, 142],    // WATER
  4: [96, 100, 112],   // URBAN
  5: [52, 86, 82],     // SWAMP
  6: [196, 140, 62],   // KSS (Border trace strip)
  7: [142, 48, 48],    // MINEFIELD
  8: [122, 92, 62],    // TRENCH
  9: [198, 206, 214],  // BRIDGE
};

export const TacticalMap2D: React.FC<Props> = ({
  onUnitDoubleClick,
  editorMode = false,
  onEditorClick,
  editorBrushRadiusM = 120,
  overrideMap,
  previewPlacements,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const terrainOffscreenRef = useRef<HTMLCanvasElement | null>(null);
  const overlayImgRef = useRef<HTMLImageElement | null>(null);

  const storeMap = useTalosStore((s) => s.activeMap);
  const map = overrideMap !== undefined ? overrideMap : storeMap;
  const simState = useTalosStore((s) => s.simState);
  const catalog = useTalosStore((s) => s.catalog);
  const role = useTalosStore((s) => s.role);
  const activeTool = useTalosStore((s) => s.activeTool);
  const activeFormation = useTalosStore((s) => s.activeFormation);
  const selectedEntityIds = useTalosStore((s) => s.selectedEntityIds);
  const toggleSelectEntity = useTalosStore((s) => s.toggleSelectEntity);
  const setSelectedEntityIds = useTalosStore((s) => s.setSelectedEntityIds);
  const setActiveTool = useTalosStore((s) => s.setActiveTool);
  const losOverlay = useTalosStore((s) => s.losOverlay);
  const setLosOverlay = useTalosStore((s) => s.setLosOverlay);
  const viewshedOverlay = useTalosStore((s) => s.viewshedOverlay);
  const setViewshedOverlay = useTalosStore((s) => s.setViewshedOverlay);
  const spawnTemplateId = useTalosStore((s) => s.spawnTemplateId);
  const spawnFaction = useTalosStore((s) => s.spawnFaction);
  const spawnDisguised = useTalosStore((s) => s.spawnDisguised);
  const focusCoords = useTalosStore((s) => s.focusCoords);
  const aarData = useTalosStore((s) => s.aarData);
  const aarReplayIndex = useTalosStore((s) => s.aarReplayIndex);

  const [cam, setCam] = useState({ cx: 2000, cy: 2000, zoom: 0.18 }); // zoom = px per meter
  const [cursorWorld, setCursorWorld] = useState<{ x: number; y: number } | null>(null);
  const [losStart, setLosStart] = useState<{ x: number; y: number } | null>(null);
  const [drawPoints, setDrawPoints] = useState<[number, number][]>([]);
  const dragRef = useRef<{
    dragging: boolean;
    button: number;
    startX: number;
    startY: number;
    startCx: number;
    startCy: number;
    moved: boolean;
    boxSelect: boolean;
    curX: number;
    curY: number;
  }>({
    dragging: false,
    button: 0,
    startX: 0,
    startY: 0,
    startCx: 2000,
    startCy: 2000,
    moved: false,
    boxSelect: false,
    curX: 0,
    curY: 0,
  });

  // Fit map initially when map id changes
  const lastFittedMapId = useRef<string | null>(null);
  useEffect(() => {
    if (!map || !canvasRef.current) return;
    if (lastFittedMapId.current !== map.id) {
      lastFittedMapId.current = map.id;
      const rect = canvasRef.current.getBoundingClientRect();
      const w = Math.max(400, rect.width);
      const h = Math.max(300, rect.height);
      const zoom = Math.min((w - 40) / map.widthM, (h - 40) / map.heightM);
      setCam({ cx: map.widthM / 2, cy: map.heightM / 2, zoom: Math.max(0.05, zoom) });
    }
  }, [map?.id]);

  // Focus coords jump (from logs / OOB)
  useEffect(() => {
    if (focusCoords) {
      setCam((c) => ({ ...c, cx: focusCoords.x, cy: focusCoords.y, zoom: Math.max(c.zoom, 0.32) }));
    }
  }, [focusCoords]);

  // Load optional satellite/topo image overlay
  useEffect(() => {
    if (map?.overlayImageDataUrl) {
      const img = new Image();
      img.onload = () => {
        overlayImgRef.current = img;
      };
      img.src = map.overlayImageDataUrl;
    } else {
      overlayImgRef.current = null;
    }
  }, [map?.overlayImageDataUrl]);

  // Pre-render topographic terrain raster (hillshade + surfaces + contour lines)
  useEffect(() => {
    if (!map || !map.elevations?.length) return;
    const gw = map.gridWidth;
    const gh = map.gridHeight;
    const scale = 4; // 400x400 sharp terrain raster
    const off = document.createElement('canvas');
    off.width = gw * scale;
    off.height = gh * scale;
    const ctx = off.getContext('2d');
    if (!ctx) return;

    const imgData = ctx.createImageData(off.width, off.height);
    const data = imgData.data;
    const elev = map.elevations;
    const surf = map.surfaces;

    let minE = Infinity,
      maxE = -Infinity;
    for (let i = 0; i < elev.length; i++) {
      if (elev[i] < minE) minE = elev[i];
      if (elev[i] > maxE) maxE = elev[i];
    }
    const spanE = Math.max(1, maxE - minE);

    for (let py = 0; py < off.height; py++) {
      const gyF = (py / off.height) * (gh - 1);
      const gy0 = Math.floor(gyF);
      const gy1 = Math.min(gh - 1, gy0 + 1);
      const ty = gyF - gy0;
      const gyNear = Math.min(gh - 1, Math.round(gyF));

      for (let px = 0; px < off.width; px++) {
        const gxF = (px / off.width) * (gw - 1);
        const gx0 = Math.floor(gxF);
        const gx1 = Math.min(gw - 1, gx0 + 1);
        const tx = gxF - gx0;
        const gxNear = Math.min(gw - 1, Math.round(gxF));

        const e00 = elev[gy0 * gw + gx0];
        const e10 = elev[gy0 * gw + gx1];
        const e01 = elev[gy1 * gw + gx0];
        const e11 = elev[gy1 * gw + gx1];
        const eVal = (e00 * (1 - tx) + e10 * tx) * (1 - ty) + (e01 * (1 - tx) + e11 * tx) * ty;

        // Hillshade normal
        const dzdx = (e10 - e00) / Math.max(1, map.cellSizeM);
        const dzdy = (e01 - e00) / Math.max(1, map.cellSizeM);
        const shade = Math.max(0.62, Math.min(1.28, 1.0 - dzdx * 2.2 - dzdy * 2.2));
        const elevTint = 0.88 + ((eVal - minE) / spanE) * 0.25;

        const sCode = surf[gyNear * gw + gxNear] ?? 0;
        const base = SURFACE_RGB[sCode] ?? SURFACE_RGB[0];
        let r = base[0] * shade * elevTint;
        let g = base[1] * shade * elevTint;
        let b = base[2] * shade * elevTint;

        // Topographic contour lines every 10m (bold every 50m)
        const mod10 = Math.abs(eVal % 10);
        const mod50 = Math.abs(eVal % 50);
        if (sCode !== 3) {
          if (mod50 < 0.7) {
            r *= 0.62;
            g *= 0.62;
            b *= 0.58;
          } else if (mod10 < 0.45) {
            r *= 0.82;
            g *= 0.82;
            b *= 0.78;
          }
        }

        // Subtle hatching for minefield
        if (sCode === 7 && (px + py) % 6 < 2) {
          r = 225;
          g = 70;
          b = 70;
        }
        // Subtle dashed stripe for KSS border trace strip
        if (sCode === 6 && (px + py) % 8 < 2) {
          r = 245;
          g = 190;
          b = 90;
        }

        const idx = (py * off.width + px) * 4;
        data[idx] = Math.min(255, Math.max(0, r));
        data[idx + 1] = Math.min(255, Math.max(0, g));
        data[idx + 2] = Math.min(255, Math.max(0, b));
        data[idx + 3] = 255;
      }
    }
    ctx.putImageData(imgData, 0, 0);
    terrainOffscreenRef.current = off;
  }, [map]);

  const worldToScreen = useCallback(
    (wx: number, wy: number, w: number, h: number) => ({
      sx: w / 2 + (wx - cam.cx) * cam.zoom,
      sy: h / 2 + (wy - cam.cy) * cam.zoom,
    }),
    [cam]
  );

  const screenToWorld = useCallback(
    (sx: number, sy: number, w: number, h: number) => ({
      wx: cam.cx + (sx - w / 2) / cam.zoom,
      wy: cam.cy + (sy - h / 2) / cam.zoom,
    }),
    [cam]
  );

  // Main render loop
  useEffect(() => {
    let rafId = 0;
    const render = () => {
      const canvas = canvasRef.current;
      if (!canvas || !map) {
        rafId = requestAnimationFrame(render);
        return;
      }
      const dpr = window.devicePixelRatio || 1;
      const rect = canvas.getBoundingClientRect();
      const w = Math.max(100, Math.floor(rect.width));
      const h = Math.max(100, Math.floor(rect.height));
      if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
        canvas.width = w * dpr;
        canvas.height = h * dpr;
      }

      const ctx = canvas.getContext('2d');
      if (!ctx) return;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

      // Background
      ctx.fillStyle = '#1b1c1f';
      ctx.fillRect(0, 0, w, h);

      const tl = worldToScreen(0, 0, w, h);
      const mapScreenW = map.widthM * cam.zoom;
      const mapScreenH = map.heightM * cam.zoom;

      // 1. Pre-rendered topographic terrain
      if (terrainOffscreenRef.current) {
        ctx.imageSmoothingEnabled = true;
        ctx.drawImage(terrainOffscreenRef.current, tl.sx, tl.sy, mapScreenW, mapScreenH);
      }

      // 1b. Optional satellite / topo raster overlay
      if (overlayImgRef.current && map.overlayOpacity > 0) {
        ctx.save();
        ctx.globalAlpha = Math.max(0, Math.min(1, map.overlayOpacity));
        ctx.drawImage(overlayImgRef.current, tl.sx, tl.sy, mapScreenW, mapScreenH);
        ctx.restore();
      }

      // Night / Fog atmospheric tint
      if (!editorMode && simState) {
        const isNight = simState.timeOfDayHours < 5.5 || simState.timeOfDayHours > 20.5;
        if (isNight) {
          ctx.fillStyle = 'rgba(8, 16, 36, 0.42)';
          ctx.fillRect(tl.sx, tl.sy, mapScreenW, mapScreenH);
        } else if (simState.weather === 'FOG') {
          ctx.fillStyle = 'rgba(180, 195, 210, 0.22)';
          ctx.fillRect(tl.sx, tl.sy, mapScreenW, mapScreenH);
        }
      }

      // 2. Viewshed LOS overlay
      if (viewshedOverlay && !editorMode) {
        const vs = viewshedOverlay;
        const cellPx = vs.stepM * cam.zoom;
        for (let gy = 0; gy < vs.sampleGridH; gy++) {
          for (let gx = 0; gx < vs.sampleGridW; gx++) {
            const val = vs.visibility[gy * vs.sampleGridW + gx];
            if (val === 0) continue;
            const wx = vs.minX + gx * vs.stepM;
            const wy = vs.minY + gy * vs.stepM;
            const p = worldToScreen(wx, wy, w, h);
            ctx.fillStyle = val === 2 ? 'rgba(34, 197, 94, 0.26)' : 'rgba(245, 158, 11, 0.22)';
            ctx.fillRect(p.sx, p.sy, cellPx + 0.5, cellPx + 0.5);
          }
        }
        const op = worldToScreen(vs.originX, vs.originY, w, h);
        ctx.strokeStyle = '#22c55e';
        ctx.lineWidth = 1.5;
        ctx.beginPath();
        ctx.arc(op.sx, op.sy, vs.maxRangeM * cam.zoom, 0, Math.PI * 2);
        ctx.stroke();
      }

      // 3. Tactical Metric Grid (500m / 1000m)
      const gridStep = cam.zoom > 0.4 ? 250 : cam.zoom > 0.16 ? 500 : 1000;
      ctx.strokeStyle = 'rgba(226, 232, 240, 0.14)';
      ctx.lineWidth = 1;
      ctx.font = '10px monospace';
      ctx.fillStyle = 'rgba(203, 213, 225, 0.55)';
      for (let gx = 0; gx <= map.widthM; gx += gridStep) {
        const p1 = worldToScreen(gx, 0, w, h);
        const p2 = worldToScreen(gx, map.heightM, w, h);
        ctx.beginPath();
        ctx.moveTo(p1.sx, p1.sy);
        ctx.lineTo(p2.sx, p2.sy);
        ctx.stroke();
        ctx.fillText(`${(gx / 1000).toFixed(1)}k`, p1.sx + 3, Math.max(12, p1.sy + 12));
      }
      for (let gy = 0; gy <= map.heightM; gy += gridStep) {
        const p1 = worldToScreen(0, gy, w, h);
        const p2 = worldToScreen(map.widthM, gy, w, h);
        ctx.beginPath();
        ctx.moveTo(p1.sx, p1.sy);
        ctx.lineTo(p2.sx, p2.sy);
        ctx.stroke();
        ctx.fillText(`${(gy / 1000).toFixed(1)}k`, Math.max(4, p1.sx + 4), p1.sy - 3);
      }

      // Map border (subtle matte gray)
      ctx.strokeStyle = 'rgba(255, 255, 255, 0.14)';
      ctx.lineWidth = 1;
      ctx.strokeRect(tl.sx, tl.sy, mapScreenW, mapScreenH);

      // 4. Buildings
      for (const b of map.buildings || []) {
        const p = worldToScreen(b.x, b.y, w, h);
        const bw = Math.max(4, b.widthM * cam.zoom);
        const bl = Math.max(4, b.lengthM * cam.zoom);
        ctx.save();
        ctx.translate(p.sx, p.sy);
        ctx.rotate((b.rotationDeg * Math.PI) / 180);
        ctx.fillStyle =
          b.kind === 'CHECKPOINT'
            ? '#eab308'
            : b.kind === 'TOWER'
              ? '#38bdf8'
              : b.kind === 'BUNKER'
                ? '#78716c'
                : '#cbd5e1';
        ctx.strokeStyle = '#0f172a';
        ctx.lineWidth = 1;
        ctx.fillRect(-bw / 2, -bl / 2, bw, bl);
        ctx.strokeRect(-bw / 2, -bl / 2, bw, bl);
        ctx.restore();
        if (cam.zoom > 0.22 && (b.kind === 'CHECKPOINT' || b.kind === 'TOWER' || b.kind === 'BUNKER')) {
          ctx.fillStyle = '#fef08a';
          ctx.font = 'bold 10px sans-serif';
          ctx.fillText(b.name, p.sx + bw / 2 + 3, p.sy + 3);
        }
      }

      // 5. Border Sensor Traps (Camera Traps / Seismic)
      for (const tr of map.sensorTraps || []) {
        if (!editorMode && role !== 'EXCON' && tr.faction !== role) continue;
        const p = worldToScreen(tr.x, tr.y, w, h);
        const rPx = tr.radiusM * cam.zoom;
        ctx.save();
        ctx.strokeStyle = 'rgba(250, 204, 21, 0.55)';
        ctx.setLineDash([4, 4]);
        ctx.lineWidth = 1.2;
        ctx.beginPath();
        ctx.arc(p.sx, p.sy, rPx, 0, Math.PI * 2);
        ctx.stroke();
        ctx.fillStyle = 'rgba(250, 204, 21, 0.08)';
        ctx.fill();
        ctx.setLineDash([]);
        ctx.fillStyle = '#facc15';
        ctx.beginPath();
        ctx.arc(p.sx, p.sy, 4, 0, Math.PI * 2);
        ctx.fill();
        if (cam.zoom > 0.18) {
          ctx.font = '10px sans-serif';
          ctx.fillText(tr.name, p.sx + 6, p.sy - 4);
        }
        ctx.restore();
      }

      // 5b. Scenario Builder Placement Previews
      if (editorMode && previewPlacements && previewPlacements.length > 0) {
        for (const pl of previewPlacements) {
          const p = worldToScreen(pl.x, pl.y, w, h);
          const tpl = catalog.templates.find((t) => t.id === pl.templateId);
          const sym = getMilSymbolImage(tpl?.sidc || 'SFGPUCI----B---', pl.faction, 24);
          ctx.save();
          if (sym && sym.complete) {
            ctx.drawImage(sym, p.sx - sym.width / 2, p.sy - sym.height / 2);
          } else {
            ctx.fillStyle = pl.faction === 'BLUE' ? '#3b82f6' : pl.faction === 'RED' ? '#ef4444' : '#22c55e';
            ctx.beginPath();
            ctx.arc(p.sx, p.sy, 7, 0, Math.PI * 2);
            ctx.fill();
          }
          ctx.fillStyle = pl.faction === 'BLUE' ? '#bae6fd' : pl.faction === 'RED' ? '#fecaca' : '#bbf7d0';
          ctx.font = 'bold 10px sans-serif';
          ctx.fillText(pl.callsign + (pl.disguisedAsCivilian ? ' [МАСК.]' : ''), p.sx + 14, p.sy + 3);
          ctx.restore();
        }
      }

      // Simulation live layers (skip in Map Studio editor)
      if (!editorMode && simState) {
        // 6. Tactical Graphics
        for (const g of simState.graphics || []) {
          if (!g.points || g.points.length < 2) continue;
          ctx.save();
          ctx.strokeStyle = g.color || '#38bdf8';
          ctx.lineWidth = 2;
          ctx.setLineDash(g.type === 'BOUNDARY' || g.type === 'PHASE_LINE' ? [10, 6] : []);
          ctx.beginPath();
          g.points.forEach(([px, py], idx) => {
            const sp = worldToScreen(px, py, w, h);
            if (idx === 0) ctx.moveTo(sp.sx, sp.sy);
            else ctx.lineTo(sp.sx, sp.sy);
          });
          if (g.type === 'OBJ' || g.type === 'ZONE') {
            ctx.closePath();
            ctx.fillStyle = (g.color || '#38bdf8') + '18';
            ctx.fill();
          }
          ctx.stroke();
          const first = worldToScreen(g.points[0][0], g.points[0][1], w, h);
          ctx.fillStyle = g.color || '#38bdf8';
          ctx.font = 'bold 10px sans-serif';
          ctx.fillText(g.label, first.sx + 6, first.sy - 6);
          ctx.restore();
        }

        // Draft drawing line
        if (drawPoints.length > 0) {
          ctx.save();
          ctx.strokeStyle = '#38bdf8';
          ctx.lineWidth = 2;
          ctx.setLineDash([6, 4]);
          ctx.beginPath();
          drawPoints.forEach(([px, py], i) => {
            const sp = worldToScreen(px, py, w, h);
            if (i === 0) ctx.moveTo(sp.sx, sp.sy);
            else ctx.lineTo(sp.sx, sp.sy);
          });
          ctx.stroke();
          ctx.restore();
        }

        // 7. EW Jamming Domes
        for (const ew of simState.ewZones || []) {
          const p = worldToScreen(ew.x, ew.y, w, h);
          const rPx = ew.radiusM * cam.zoom;
          ctx.save();
          ctx.strokeStyle = ew.faction === 'BLUE' ? 'rgba(168, 85, 247, 0.55)' : 'rgba(244, 63, 94, 0.55)';
          ctx.fillStyle = ew.faction === 'BLUE' ? 'rgba(168, 85, 247, 0.08)' : 'rgba(244, 63, 94, 0.08)';
          ctx.setLineDash([6, 5]);
          ctx.lineWidth = 1.5;
          ctx.beginPath();
          ctx.arc(p.sx, p.sy, rPx, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
          ctx.restore();
        }

        // 8. Border Footprints / KSS Tracks
        for (const tr of simState.tracks || []) {
          const p = worldToScreen(tr.x, tr.y, w, h);
          ctx.save();
          ctx.translate(p.sx, p.sy);
          ctx.rotate((tr.headingDeg * Math.PI) / 180);
          ctx.fillStyle = tr.onKss ? '#fb923c' : '#fbbf24';
          ctx.beginPath();
          ctx.moveTo(5, 0);
          ctx.lineTo(-4, -3.5);
          ctx.lineTo(-2, 0);
          ctx.lineTo(-4, 3.5);
          ctx.closePath();
          ctx.fill();
          ctx.restore();
        }

        // AAR Replay mode vs Live mode
        const aarSnap =
          aarReplayIndex !== null && aarData?.snapshots?.[aarReplayIndex]
            ? aarData.snapshots[aarReplayIndex]
            : null;

        if (aarSnap) {
          for (const e of aarSnap.entities) {
            const p = worldToScreen(e.x, e.y, w, h);
            const tpl = catalog.templates.find((t) => t.id === e.templateId);
            const sym = getMilSymbolImage(tpl?.sidc || 'SFGPUCI----B---', e.faction, 24);
            ctx.save();
            ctx.globalAlpha = e.alive ? 1 : 0.35;
            if (sym && sym.complete) {
              ctx.drawImage(sym, p.sx - sym.width / 2, p.sy - sym.height / 2);
            } else {
              ctx.fillStyle = e.faction === 'BLUE' ? '#3b82f6' : e.faction === 'RED' ? '#ef4444' : '#22c55e';
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, 6, 0, Math.PI * 2);
              ctx.fill();
            }
            ctx.fillStyle = '#e2e8f0';
            ctx.font = '10px sans-serif';
            ctx.fillText(e.callsign + (e.detained ? ' [ЗАТР.]' : ''), p.sx + 14, p.sy + 3);
            ctx.restore();
          }
        } else {
          // 9. Paths & Range Rings for Selected Units
          for (const e of simState.entities) {
            const isSel = selectedEntityIds.includes(e.id);
            if (!e.alive) continue;
            const p = worldToScreen(e.x, e.y, w, h);

            if (isSel) {
              const tpl = catalog.templates.find((t) => t.id === e.templateId);
              if (tpl) {
                const maxWpnRange = Math.max(
                  0,
                  ...tpl.weaponIds.map((wid) => catalog.weapons.find((x) => x.id === wid)?.maxRangeM || 0)
                );
                const maxSnsRange = Math.max(
                  0,
                  ...tpl.sensorIds.map((sid) => catalog.sensors.find((x) => x.id === sid)?.maxRangeM || 0)
                );
                if (maxSnsRange > 0) {
                  ctx.strokeStyle = 'rgba(56, 189, 248, 0.32)';
                  ctx.setLineDash([4, 4]);
                  ctx.lineWidth = 1;
                  ctx.beginPath();
                  ctx.arc(p.sx, p.sy, maxSnsRange * cam.zoom, 0, Math.PI * 2);
                  ctx.stroke();
                  ctx.setLineDash([]);
                }
                if (maxWpnRange > 0) {
                  ctx.strokeStyle = 'rgba(239, 68, 68, 0.42)';
                  ctx.lineWidth = 1.2;
                  ctx.beginPath();
                  ctx.arc(p.sx, p.sy, maxWpnRange * cam.zoom, 0, Math.PI * 2);
                  ctx.stroke();
                }
              }
            }

            // Active movement path / order line
            if (isSel || role === 'EXCON' || e.faction === role) {
              if (e.currentPath && e.currentPath.length > e.pathIndex) {
                ctx.save();
                ctx.strokeStyle = isSel ? '#38bdf8' : 'rgba(148, 163, 184, 0.35)';
                ctx.lineWidth = isSel ? 2 : 1;
                ctx.setLineDash([5, 4]);
                ctx.beginPath();
                ctx.moveTo(p.sx, p.sy);
                for (let i = e.pathIndex; i < e.currentPath.length; i++) {
                  const wp = worldToScreen(e.currentPath[i][0], e.currentPath[i][1], w, h);
                  ctx.lineTo(wp.sx, wp.sy);
                }
                ctx.stroke();
                ctx.restore();
              } else if (
                e.currentOrder &&
                (e.currentOrder.type === 'FIRE_MISSION' || e.currentOrder.type === 'UAV_ORBIT' || e.currentOrder.type === 'FPV_STRIKE') &&
                e.currentOrder.targetX != null &&
                e.currentOrder.targetY != null
              ) {
                const tp = worldToScreen(e.currentOrder.targetX, e.currentOrder.targetY, w, h);
                ctx.save();
                ctx.strokeStyle = e.currentOrder.type === 'FIRE_MISSION' ? '#f97316' : '#22d3ee';
                ctx.setLineDash([4, 4]);
                ctx.lineWidth = 1.5;
                ctx.beginPath();
                ctx.moveTo(p.sx, p.sy);
                ctx.lineTo(tp.sx, tp.sy);
                ctx.stroke();
                ctx.beginPath();
                ctx.arc(tp.sx, tp.sy, e.currentOrder.type === 'UAV_ORBIT' ? 180 * cam.zoom : 12, 0, Math.PI * 2);
                ctx.stroke();
                ctx.restore();
              }
            }
          }

          // 10. Enemy / Unidentified Contacts (Fog of War!)
          if (role !== 'EXCON') {
            for (const c of simState.contacts || []) {
              const p = worldToScreen(c.x, c.y, w, h);
              const tpl = catalog.templates.find((t) => t.id === c.perceivedTemplateId);
              const sym = getMilSymbolImage(tpl?.sidc || 'SUGPU------B---', c.perceivedFaction, 24);
              ctx.save();
              ctx.globalAlpha = Math.max(0.45, c.confidence);
              if (sym && sym.complete) {
                ctx.drawImage(sym, p.sx - sym.width / 2, p.sy - sym.height / 2);
              } else {
                ctx.fillStyle = c.perceivedFaction === 'RED' ? '#ef4444' : c.perceivedFaction === 'CIVILIAN' ? '#22c55e' : '#eab308';
                ctx.beginPath();
                ctx.arc(p.sx, p.sy, 7, 0, Math.PI * 2);
                ctx.fill();
              }
              ctx.fillStyle = c.perceivedFaction === 'RED' ? '#fca5a5' : c.perceivedFaction === 'CIVILIAN' ? '#86efac' : '#fde047';
              ctx.font = 'bold 10px sans-serif';
              ctx.fillText(c.perceivedCallsign + (c.detained ? ' [ЗАТР.]' : ''), p.sx + 15, p.sy + 3);
              ctx.restore();
            }
          }

          // 11. Entities (Full state)
          for (const e of simState.entities) {
            const p = worldToScreen(e.x, e.y, w, h);
            const tpl = catalog.templates.find((t) => t.id === e.templateId);
            const isSel = selectedEntityIds.includes(e.id);
            const sym = getMilSymbolImage(tpl?.sidc || 'SFGPUCI----B---', e.faction, 26);

            ctx.save();
            if (!e.alive) ctx.globalAlpha = 0.3;

            // Heading arrow
            if (e.alive) {
              const rad = (e.headingDeg * Math.PI) / 180;
              ctx.strokeStyle = e.faction === 'BLUE' ? '#60a5fa' : e.faction === 'RED' ? '#f87171' : '#4ade80';
              ctx.lineWidth = 2;
              ctx.beginPath();
              ctx.moveTo(p.sx, p.sy);
              ctx.lineTo(p.sx + Math.cos(rad) * 20, p.sy + Math.sin(rad) * 20);
              ctx.stroke();
            }

            // Selection highlight
            if (isSel) {
              ctx.strokeStyle = '#38bdf8';
              ctx.lineWidth = 2.5;
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, 19, 0, Math.PI * 2);
              ctx.stroke();
            }

            // Symbol
            if (sym && sym.complete) {
              ctx.drawImage(sym, p.sx - sym.width / 2, p.sy - sym.height / 2);
            } else {
              ctx.fillStyle = e.faction === 'BLUE' ? '#3b82f6' : e.faction === 'RED' ? '#ef4444' : '#22c55e';
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, 8, 0, Math.PI * 2);
              ctx.fill();
            }

            // Health bar
            if (e.alive && e.maxHealth > 0) {
              const bw = 28;
              const hpPct = Math.max(0, Math.min(1, e.health / e.maxHealth));
              ctx.fillStyle = 'rgba(0,0,0,0.7)';
              ctx.fillRect(p.sx - bw / 2, p.sy + 14, bw, 3.5);
              ctx.fillStyle = hpPct > 0.6 ? '#22c55e' : hpPct > 0.3 ? '#f59e0b' : '#ef4444';
              ctx.fillRect(p.sx - bw / 2, p.sy + 14, bw * hpPct, 3.5);
            }

            // Label & badges
            ctx.fillStyle = e.faction === 'BLUE' ? '#e0f2fe' : e.faction === 'RED' ? '#fecaca' : '#dcfce7';
            ctx.font = isSel ? 'bold 11px sans-serif' : '10px sans-serif';
            const badge =
              (e.detained ? ' [ЗАТР.]' : '') +
              (e.disguisedAsCivilian && !e.revealedHostile && role === 'EXCON' ? ' [МАСК.]' : '') +
              (e.underEwJamming ? ' [РЕБ!]' : '');
            ctx.fillText(e.callsign + badge, p.sx + 16, p.sy + 3);
            ctx.restore();
          }

          // 12. Projectiles & Explosions
          for (const prj of simState.projectiles || []) {
            const p = worldToScreen(prj.x, prj.y, w, h);
            const sp = worldToScreen(prj.startX, prj.startY, w, h);
            ctx.save();
            ctx.strokeStyle =
              prj.category === 'INDIRECT_ARTILLERY' || prj.category === 'INDIRECT_MORTAR'
                ? 'rgba(251, 146, 60, 0.7)'
                : 'rgba(253, 224, 71, 0.85)';
            ctx.lineWidth = prj.category === 'INDIRECT_ARTILLERY' ? 2 : 1.4;
            ctx.beginPath();
            ctx.moveTo(sp.sx + (p.sx - sp.sx) * 0.72, sp.sy + (p.sy - sp.sy) * 0.72);
            ctx.lineTo(p.sx, p.sy);
            ctx.stroke();
            ctx.fillStyle = '#fef08a';
            ctx.beginPath();
            ctx.arc(p.sx, p.sy, 2.5, 0, Math.PI * 2);
            ctx.fill();
            ctx.restore();
          }

          for (const ef of simState.effects || []) {
            const p = worldToScreen(ef.x, ef.y, w, h);
            const age = Math.max(0, (simState.simTime - ef.createdSimTime) / Math.max(0.1, ef.durationSec));
            const alpha = Math.max(0, 1 - age);
            const r = Math.max(5, ef.radiusM * cam.zoom * (0.4 + age * 0.7));
            ctx.save();
            ctx.globalAlpha = alpha;
            if (ef.type === 'EXPLOSION' || ef.type === 'MORTAR_BURST') {
              ctx.fillStyle = '#f97316';
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, r, 0, Math.PI * 2);
              ctx.fill();
              ctx.strokeStyle = '#fef08a';
              ctx.lineWidth = 2;
              ctx.stroke();
            } else if (ef.type === 'SMOKE') {
              ctx.fillStyle = 'rgba(100,116,139,0.55)';
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, r, 0, Math.PI * 2);
              ctx.fill();
            } else if (ef.type === 'TRAP_ALERT') {
              ctx.strokeStyle = '#facc15';
              ctx.lineWidth = 2.5;
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, r, 0, Math.PI * 2);
              ctx.stroke();
            } else if (ef.type === 'DETAIN') {
              ctx.strokeStyle = '#38bdf8';
              ctx.lineWidth = 3;
              ctx.beginPath();
              ctx.arc(p.sx, p.sy, r, 0, Math.PI * 2);
              ctx.stroke();
            }
            ctx.restore();
          }
        }
      }

      // 13. LOS Measurement Line
      if (losOverlay) {
        const p1 = worldToScreen(losOverlay.x1, losOverlay.y1, w, h);
        const p2 = worldToScreen(losOverlay.x2, losOverlay.y2, w, h);
        ctx.save();
        ctx.lineWidth = 2.5;
        if (losOverlay.result.visible) {
          ctx.strokeStyle = '#22c55e';
          ctx.beginPath();
          ctx.moveTo(p1.sx, p1.sy);
          ctx.lineTo(p2.sx, p2.sy);
          ctx.stroke();
        } else {
          const pb = worldToScreen(losOverlay.result.blockedX, losOverlay.result.blockedY, w, h);
          ctx.strokeStyle = '#22c55e';
          ctx.beginPath();
          ctx.moveTo(p1.sx, p1.sy);
          ctx.lineTo(pb.sx, pb.sy);
          ctx.stroke();
          ctx.strokeStyle = '#ef4444';
          ctx.setLineDash([5, 4]);
          ctx.beginPath();
          ctx.moveTo(pb.sx, pb.sy);
          ctx.lineTo(p2.sx, p2.sy);
          ctx.stroke();
          ctx.fillStyle = '#ef4444';
          ctx.beginPath();
          ctx.arc(pb.sx, pb.sy, 5, 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.fillStyle = '#0f172a';
        ctx.fillRect((p1.sx + p2.sx) / 2 - 68, (p1.sy + p2.sy) / 2 - 22, 136, 20);
        ctx.fillStyle = losOverlay.result.visible ? '#4ade80' : '#fca5a5';
        ctx.font = 'bold 11px monospace';
        ctx.fillText(
          `${Math.round(losOverlay.result.distanceM)}м | ${losOverlay.result.visible ? 'ВИДИМІСТЬ ОК' : 'ПЕРЕКРИТО: ' + losOverlay.result.blockedReason}`,
          (p1.sx + p2.sx) / 2 - 64,
          (p1.sy + p2.sy) / 2 - 8
        );
        ctx.restore();
      }

      // 14. Editor Brush Cursor OR Box Selection
      if (editorMode && cursorWorld) {
        const cp = worldToScreen(cursorWorld.x, cursorWorld.y, w, h);
        ctx.save();
        ctx.strokeStyle = '#38bdf8';
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.arc(cp.sx, cp.sy, Math.max(6, editorBrushRadiusM * cam.zoom), 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }

      if (dragRef.current.dragging && dragRef.current.boxSelect) {
        const d = dragRef.current;
        ctx.save();
        ctx.strokeStyle = '#38bdf8';
        ctx.fillStyle = 'rgba(56, 189, 248, 0.14)';
        ctx.lineWidth = 1.5;
        const bx = Math.min(d.startX, d.curX);
        const by = Math.min(d.startY, d.curY);
        const bw = Math.abs(d.curX - d.startX);
        const bh = Math.abs(d.curY - d.startY);
        ctx.fillRect(bx, by, bw, bh);
        ctx.strokeRect(bx, by, bw, bh);
        ctx.restore();
      }

      rafId = requestAnimationFrame(render);
    };

    rafId = requestAnimationFrame(render);
    return () => cancelAnimationFrame(rafId);
  }, [
    map,
    simState,
    catalog,
    cam,
    selectedEntityIds,
    role,
    losOverlay,
    viewshedOverlay,
    editorMode,
    cursorWorld,
    editorBrushRadiusM,
    previewPlacements,
    drawPoints,
    aarData,
    aarReplayIndex,
    worldToScreen,
  ]);

  const handleWheel = (e: React.WheelEvent<HTMLCanvasElement>) => {
    e.preventDefault();
    const rect = e.currentTarget.getBoundingClientRect();
    const mx = e.clientX - rect.left;
    const my = e.clientY - rect.top;
    const before = screenToWorld(mx, my, rect.width, rect.height);
    const factor = e.deltaY < 0 ? 1.16 : 0.86;
    const newZoom = Math.max(0.05, Math.min(2.5, cam.zoom * factor));
    const newCx = before.wx - (mx - rect.width / 2) / newZoom;
    const newCy = before.wy - (my - rect.height / 2) / newZoom;
    setCam({ cx: newCx, cy: newCy, zoom: newZoom });
  };

  const handleMouseDown = (e: React.MouseEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const sx = e.clientX - rect.left;
    const sy = e.clientY - rect.top;

    if (editorMode && e.button === 0 && !e.shiftKey) {
      const pt = screenToWorld(sx, sy, rect.width, rect.height);
      onEditorClick?.(pt.wx, pt.wy, false);
      dragRef.current = {
        dragging: true,
        button: 0,
        startX: sx,
        startY: sy,
        startCx: cam.cx,
        startCy: cam.cy,
        moved: false,
        boxSelect: false,
        curX: sx,
        curY: sy,
      };
      return;
    }

    const boxSelect = !editorMode && e.button === 0 && e.shiftKey;
    dragRef.current = {
      dragging: true,
      button: e.button,
      startX: sx,
      startY: sy,
      startCx: cam.cx,
      startCy: cam.cy,
      moved: false,
      boxSelect,
      curX: sx,
      curY: sy,
    };
  };

  const handleMouseMove = (e: React.MouseEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const sx = e.clientX - rect.left;
    const sy = e.clientY - rect.top;
    const pt = screenToWorld(sx, sy, rect.width, rect.height);
    setCursorWorld({ x: pt.wx, y: pt.wy });

    const d = dragRef.current;
    if (!d.dragging) return;
    d.curX = sx;
    d.curY = sy;

    if (editorMode && d.button === 0 && !e.shiftKey) {
      onEditorClick?.(pt.wx, pt.wy, true);
      return;
    }

    if (Math.hypot(sx - d.startX, sy - d.startY) > 4) {
      d.moved = true;
    }

    if (d.boxSelect) return;

    // Pan on middle button, right-drag, or left-drag in SELECT mode (or shift+drag in editor)
    if (d.button === 1 || (d.button === 0 && (activeTool === 'SELECT' || editorMode)) || (d.button === 2 && editorMode)) {
      setCam((c) => ({
        ...c,
        cx: d.startCx - (sx - d.startX) / c.zoom,
        cy: d.startCy - (sy - d.startY) / c.zoom,
      }));
    }
  };

  const handleMouseUp = async (e: React.MouseEvent<HTMLCanvasElement>) => {
    const d = dragRef.current;
    d.dragging = false;
    if (editorMode || !map || !simState) return;

    const rect = e.currentTarget.getBoundingClientRect();
    const sx = e.clientX - rect.left;
    const sy = e.clientY - rect.top;
    const pt = screenToWorld(sx, sy, rect.width, rect.height);

    // Finish box multi-selection
    if (d.boxSelect && d.moved) {
      const p1 = screenToWorld(Math.min(d.startX, sx), Math.min(d.startY, sy), rect.width, rect.height);
      const p2 = screenToWorld(Math.max(d.startX, sx), Math.max(d.startY, sy), rect.width, rect.height);
      const inBox = simState.entities
        .filter(
          (u) =>
            u.alive &&
            u.x >= p1.wx &&
            u.x <= p2.wx &&
            u.y >= p1.wy &&
            u.y <= p2.wy &&
            (role === 'EXCON' || u.faction === role)
        )
        .map((u) => u.id);
      setSelectedEntityIds(inBox);
      return;
    }

    if (d.moved) return;

    // Right click -> quick tactical order for selected units
    if (e.button === 2 && selectedEntityIds.length > 0) {
      const clickedEnemy = findClickedTarget(pt.wx, pt.wy);
      const firstUnit = simState.entities.find((u) => u.id === selectedEntityIds[0]);
      const tpl = catalog.templates.find((t) => t.id === firstUnit?.templateId);

      let orderType = 'MOVE';
      if (clickedEnemy) {
        orderType = tpl?.canDetain && clickedEnemy.perceivedFaction !== 'RED' ? 'INSPECT_TARGET' : 'ATTACK_TARGET';
      } else if (tpl?.category === 'UAV_RECON') {
        orderType = 'UAV_ORBIT';
      } else if (tpl?.category === 'UAV_FPV') {
        orderType = 'FPV_STRIKE';
      } else if (tpl?.category === 'ARTILLERY') {
        orderType = 'FIRE_MISSION';
      }

      await api.issueOrder(
        selectedEntityIds,
        {
          type: orderType,
          targetX: pt.wx,
          targetY: pt.wy,
          targetEntityId: clickedEnemy?.id || null,
          formation: activeFormation,
        },
        role
      );
      return;
    }

    if (e.button !== 0) return;

    // Active map tools
    if (activeTool === 'LOS_LINE') {
      if (!losStart) {
        setLosStart({ x: pt.wx, y: pt.wy });
      } else {
        const res = await api.checkLos(map.id, losStart.x, losStart.y, 2.5, pt.wx, pt.wy, 2.0);
        setLosOverlay({ x1: losStart.x, y1: losStart.y, x2: pt.wx, y2: pt.wy, result: res });
        setLosStart(null);
      }
      return;
    }

    if (activeTool === 'VIEWSHED') {
      const vs = await api.computeViewshed(map.id, pt.wx, pt.wy, 3.0, 1800);
      setViewshedOverlay(vs);
      setActiveTool('SELECT');
      return;
    }

    if (activeTool === 'SPAWN_UNIT') {
      const tpl = catalog.templates.find((t) => t.id === spawnTemplateId);
      const num = simState.entities.length + 1;
      await api.spawnEntity({
        id: '',
        callsign: `${tpl?.shortName || 'Юніт'}-${num}`,
        templateId: spawnTemplateId,
        faction: spawnFaction,
        x: pt.wx,
        y: pt.wy,
        headingDeg: spawnFaction === 'RED' ? 180 : 0,
        disguisedAsCivilian: spawnDisguised,
        isViolator: spawnDisguised,
      });
      return;
    }

    if (activeTool === 'DRAW_LINE') {
      const next: [number, number][] = [...drawPoints, [pt.wx, pt.wy]];
      setDrawPoints(next);
      return;
    }

    if (
      activeTool === 'MOVE' ||
      activeTool === 'ATTACK_MOVE' ||
      activeTool === 'PATROL' ||
      activeTool === 'FIRE_MISSION' ||
      activeTool === 'UAV_ORBIT' ||
      activeTool === 'FPV_STRIKE' ||
      activeTool === 'SEARCH_AREA'
    ) {
      if (selectedEntityIds.length > 0) {
        const clickedEnemy = findClickedTarget(pt.wx, pt.wy);
        await api.issueOrder(
          selectedEntityIds,
          {
            type: activeTool,
            targetX: pt.wx,
            targetY: pt.wy,
            targetEntityId: clickedEnemy?.id || null,
            formation: activeFormation,
          },
          role
        );
        setActiveTool('SELECT');
      }
      return;
    }

    // SELECT mode: pick entity
    const hit = findClickedEntity(pt.wx, pt.wy);
    if (hit) {
      toggleSelectEntity(hit.id, e.ctrlKey || e.metaKey || e.shiftKey);
    } else {
      setSelectedEntityIds([]);
    }
  };

  const handleDoubleClick = async (e: React.MouseEvent<HTMLCanvasElement>) => {
    if (editorMode || !map || !simState) return;
    if (activeTool === 'DRAW_LINE' && drawPoints.length >= 2) {
      await api.addGraphic({
        faction: role === 'RED' ? 'RED' : 'BLUE',
        type: 'PHASE_LINE',
        label: `РУБІЖ-${(simState.graphics?.length || 0) + 1}`,
        color: role === 'RED' ? '#ef4444' : '#38bdf8',
        points: drawPoints,
      });
      setDrawPoints([]);
      setActiveTool('SELECT');
      return;
    }
    const rect = e.currentTarget.getBoundingClientRect();
    const pt = screenToWorld(e.clientX - rect.left, e.clientY - rect.top, rect.width, rect.height);
    const hit = findClickedEntity(pt.wx, pt.wy);
    if (hit && onUnitDoubleClick) {
      onUnitDoubleClick(hit);
    }
  };

  const findClickedEntity = (wx: number, wy: number): SimEntity | null => {
    if (!simState) return null;
    const hitRad = Math.max(22, 18 / cam.zoom);
    let best: SimEntity | null = null;
    let bestD = hitRad;
    for (const u of simState.entities) {
      const d = Math.hypot(u.x - wx, u.y - wy);
      if (d < bestD) {
        bestD = d;
        best = u;
      }
    }
    return best;
  };

  const findClickedTarget = (wx: number, wy: number): { id: string; perceivedFaction: string } | null => {
    if (!simState) return null;
    const hitRad = Math.max(26, 20 / cam.zoom);
    if (role !== 'EXCON') {
      for (const c of simState.contacts || []) {
        if (Math.hypot(c.x - wx, c.y - wy) < hitRad) {
          return { id: c.entityId, perceivedFaction: c.perceivedFaction };
        }
      }
    }
    for (const u of simState.entities) {
      if (!selectedEntityIds.includes(u.id) && Math.hypot(u.x - wx, u.y - wy) < hitRad) {
        return { id: u.id, perceivedFaction: u.faction };
      }
    }
    return null;
  };

  const cursorElev = map && cursorWorld ? getElevationAt(map, cursorWorld.x, cursorWorld.y) : 0;
  const cursorSurfCode =
    map && cursorWorld
      ? map.surfaces[
          Math.max(0, Math.min(map.gridHeight - 1, Math.round(cursorWorld.y / map.cellSizeM))) * map.gridWidth +
            Math.max(0, Math.min(map.gridWidth - 1, Math.round(cursorWorld.x / map.cellSizeM)))
        ]
      : 0;
  const cursorSurfLabel = SURFACE_DEFS.find((s) => s.code === cursorSurfCode)?.label || '—';
  const latLon = map && cursorWorld ? metersToLatLon(map, cursorWorld.x, cursorWorld.y) : null;

  return (
    <div className="relative w-full h-full overflow-hidden bg-[#1b1c1f]">
      <canvas
        ref={canvasRef}
        className="w-full h-full block cursor-crosshair"
        onWheel={handleWheel}
        onMouseDown={handleMouseDown}
        onMouseMove={handleMouseMove}
        onMouseUp={handleMouseUp}
        onDoubleClick={handleDoubleClick}
        onContextMenu={(e) => e.preventDefault()}
      />

      {/* Minimal coordinate & surface HUD */}
      {map && cursorWorld && (
        <div className="absolute bottom-2 left-2 px-2.5 py-1 rounded bg-[#202226]/90 text-[11px] font-mono text-neutral-300 flex items-center gap-3 pointer-events-none">
          <span>
            X:{Math.round(cursorWorld.x)}м Y:{Math.round(cursorWorld.y)}м
          </span>
          <span>H:{cursorElev.toFixed(1)}м</span>
          <span className="text-neutral-400">{cursorSurfLabel}</span>
          {latLon && (
            <span className="text-neutral-500">
              {latLon.lat.toFixed(5)}°, {latLon.lon.toFixed(5)}°
            </span>
          )}
        </div>
      )}

      {/* Active tool hint */}
      {!editorMode && activeTool !== 'SELECT' && (
        <div className="absolute top-2 left-1/2 -translate-x-1/2 px-3 py-1 rounded bg-[#2c2f36]/95 text-neutral-100 text-xs font-medium shadow flex items-center gap-2">
          <span>
            Режим: {activeTool}
            {activeTool === 'LOS_LINE' && (losStart ? ' — оберіть 2-гу точку' : ' — оберіть 1-шу точку')}
            {activeTool === 'DRAW_LINE' && ' — клікайте точки, 2x-клік завершити'}
            {activeTool === 'SPAWN_UNIT' && ' — клікніть на карті'}
          </span>
          <button
            className="ml-1 px-1.5 py-0.5 rounded bg-[#1b1c1f] hover:bg-[#3a3e47] text-[10px]"
            onClick={() => {
              setActiveTool('SELECT');
              setLosStart(null);
              setDrawPoints([]);
            }}
          >
            ESC
          </button>
        </div>
      )}

      {/* Clear LOS / Viewshed badge */}
      {!editorMode && (losOverlay || viewshedOverlay) && (
        <button
          onClick={() => {
            setLosOverlay(null);
            setViewshedOverlay(null);
          }}
          className="absolute top-2 right-2 px-2.5 py-1 rounded bg-[#25272b]/95 text-[11px] text-neutral-200 hover:bg-[#34373e]"
        >
          Очистити LOS ✕
        </button>
      )}
    </div>
  );
};
