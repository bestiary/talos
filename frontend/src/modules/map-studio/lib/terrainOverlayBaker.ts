/**
 * Bakes all 2D/GIS surface patches (landcover zones, forests, water bodies with island holes,
 * smooth scale-accurate roads with rounded joins, railways with sleepers, KSS/trenches/minefields)
 * onto a CanvasTexture applied to the 3D terrain mesh.
 *
 * Supports both:
 * 1) Full-map base texture (up to 4096×4096) covering the entire terrain extent.
 * 2) Dynamic local high-resolution detail clipmap (2048×2048) covering only a sub-box around
 *    the 3D camera target (down to 0.15–0.5 m/px), blended seamlessly inside the terrain fragment
 *    shader for razor-sharp roads, riverbanks, railways, and fields at any zoom level.
 */
import * as THREE from 'three'
import {
  resolvePatchVisual,
  type GeoJsonGeometry,
  type GeoJsonObject,
  type HeightmapGrid,
  type MapSurfacePatch,
  type ResolvedPatchVisual,
} from '../types/gis'

export type TerrainBakeMode = 'TEXTURE' | 'SOLID' | 'HYPSOMETRIC'

export interface GeoSubBounds {
  minLon: number
  maxLon: number
  minLat: number
  maxLat: number
}

interface GeomBbox {
  minLon: number
  maxLon: number
  minLat: number
  maxLat: number
}

function extractGeometries(geo: GeoJsonObject | null | undefined): GeoJsonGeometry[] {
  if (!geo) return []
  if (geo.type === 'FeatureCollection') {
    const out: GeoJsonGeometry[] = []
    for (const f of geo.features) {
      if (f?.geometry) out.push(f.geometry)
    }
    return out
  }
  if (geo.type === 'Feature') {
    return geo.geometry ? [geo.geometry] : []
  }
  return [geo as GeoJsonGeometry]
}

function computeGeometriesBbox(geoms: GeoJsonGeometry[]): GeomBbox | null {
  let minLon = Infinity
  let maxLon = -Infinity
  let minLat = Infinity
  let maxLat = -Infinity
  const visitPt = (pt: number[]): void => {
    if (typeof pt[0] !== 'number' || typeof pt[1] !== 'number') return
    if (pt[0] < minLon) minLon = pt[0]
    if (pt[0] > maxLon) maxLon = pt[0]
    if (pt[1] < minLat) minLat = pt[1]
    if (pt[1] > maxLat) maxLat = pt[1]
  }
  for (const g of geoms) {
    if (g.type === 'Point') visitPt(g.coordinates)
    else if (g.type === 'MultiPoint' || g.type === 'LineString') {
      for (const p of g.coordinates) visitPt(p)
    } else if (g.type === 'MultiLineString' || g.type === 'Polygon') {
      for (const ring of g.coordinates) for (const p of ring) visitPt(p)
    } else if (g.type === 'MultiPolygon') {
      for (const poly of g.coordinates) for (const ring of poly) for (const p of ring) visitPt(p)
    }
  }
  return Number.isFinite(minLon) ? { minLon, maxLon, minLat, maxLat } : null
}

function bboxesOverlap(a: GeomBbox, b: GeoSubBounds): boolean {
  return !(a.maxLon < b.minLon || a.minLon > b.maxLon || a.maxLat < b.minLat || a.minLat > b.maxLat)
}

interface PreparedDrawItem {
  patch: MapSurfacePatch
  vis: ResolvedPatchVisual
  geoms: GeoJsonGeometry[]
}

function physicalRoadWidthMeters(patch: MapSurfacePatch, vis: ResolvedPatchVisual): number {
  const hw = typeof patch.props?.highway === 'string' ? patch.props.highway.toLowerCase() : ''
  const ww = typeof patch.props?.waterway === 'string' ? patch.props.waterway.toLowerCase() : ''
  if (vis.roadTier === 'RAIL') return 5.0
  if (vis.roadTier === 'WATER_LINE') {
    if (ww === 'river' || ww === 'canal') return 13
    if (ww === 'stream') return 4.2
    return 2.2
  }
  if (hw === 'motorway' || hw === 'trunk' || hw === 'motorway_link' || hw === 'trunk_link') return 13
  if (hw === 'primary' || hw === 'primary_link') return 10.5
  if (hw === 'secondary' || hw === 'secondary_link') return 8.5
  if (hw === 'tertiary' || hw === 'tertiary_link') return 7.0
  if (hw === 'unclassified' || hw === 'residential' || hw === 'living_street') return 5.5
  if (hw === 'service') return 4.0
  if (hw === 'track') return 3.6
  if (hw === 'path' || hw === 'footway' || hw === 'bridleway' || hw === 'steps') return 1.8
  if (patch.surfaceType === 'KSS') return 9.0
  if (patch.surfaceType === 'TRENCH') return 3.5
  if (patch.surfaceType === 'TREE_ROW') return 8.0
  if (patch.surfaceType === 'BORDER_LINE') return 7.0
  if (patch.surfaceType === 'BARRIER') return 1.6
  return 6.0
}

export function bakeTerrainSurfaceTexture(params: {
  grid: HeightmapGrid
  patches: MapSurfacePatch[]
  mode: TerrainBakeMode
  basemapImage: HTMLImageElement | null
  maxTextureSize: number
  anisotropy: number
  subBounds?: GeoSubBounds
  targetSize?: number
}): THREE.CanvasTexture | null {
  if (typeof document === 'undefined') return null
  const { grid, patches, mode, basemapImage, maxTextureSize, anisotropy, subBounds, targetSize } =
    params

  const desired = targetSize ?? (maxTextureSize >= 4096 ? 4096 : 2048)
  const size = Math.min(maxTextureSize, Math.max(512, desired))
  const canvas = document.createElement('canvas')
  canvas.width = size
  canvas.height = size
  const ctx = canvas.getContext('2d')
  if (!ctx) return null

  const fullLonSpan = Math.max(1e-7, grid.maxLon - grid.minLon)
  const fullLatSpan = Math.max(1e-7, grid.maxLat - grid.minLat)

  const bounds: GeoSubBounds = subBounds ?? {
    minLon: grid.minLon,
    maxLon: grid.maxLon,
    minLat: grid.minLat,
    maxLat: grid.maxLat,
  }
  const lonSpan = Math.max(1e-7, bounds.maxLon - bounds.minLon)
  const latSpan = Math.max(1e-7, bounds.maxLat - bounds.minLat)

  const boxWidthM = grid.widthM * (lonSpan / fullLonSpan)
  const boxHeightM = grid.heightM * (latSpan / fullLatSpan)
  const pxPerMeter = 0.5 * (size / Math.max(20, boxWidthM) + size / Math.max(20, boxHeightM))

  const toX = (lon: number): number => ((lon - bounds.minLon) / lonSpan) * size
  const toY = (lat: number): number => ((bounds.maxLat - lat) / latSpan) * size

  // 1. Base background according to shading mode
  if (mode === 'TEXTURE' && basemapImage) {
    if (subBounds) {
      const u0 = Math.max(0, (bounds.minLon - grid.minLon) / fullLonSpan)
      const u1 = Math.min(1, (bounds.maxLon - grid.minLon) / fullLonSpan)
      const v0 = Math.max(0, (grid.maxLat - bounds.maxLat) / fullLatSpan)
      const v1 = Math.min(1, (grid.maxLat - bounds.minLat) / fullLatSpan)
      const sx = u0 * basemapImage.naturalWidth
      const sy = v0 * basemapImage.naturalHeight
      const sw = Math.max(1, (u1 - u0) * basemapImage.naturalWidth)
      const sh = Math.max(1, (v1 - v0) * basemapImage.naturalHeight)
      ctx.drawImage(basemapImage, sx, sy, sw, sh, 0, 0, size, size)
    } else {
      ctx.drawImage(basemapImage, 0, 0, size, size)
    }
  } else if (mode === 'HYPSOMETRIC') {
    // White multiplies cleanly with terrainMesh vertexColors (hypsometric elevation bands)
    ctx.fillStyle = '#ffffff'
    ctx.fillRect(0, 0, size, size)
  } else {
    // Natural matte earthy ground canvas (no basemap)
    ctx.fillStyle = '#4b4336'
    ctx.fillRect(0, 0, size, size)
  }

  const solidMode = mode === 'SOLID' || (mode === 'TEXTURE' && !basemapImage)
  const hasImagery = mode === 'TEXTURE' && basemapImage !== null

  const items: PreparedDrawItem[] = []
  for (const patch of patches) {
    const geoms = extractGeometries(patch.geojson)
    if (geoms.length === 0) continue
    if (subBounds) {
      const gb = computeGeometriesBbox(geoms)
      if (!gb || !bboxesOverlap(gb, bounds)) continue
    }
    items.push({
      patch,
      vis: resolvePatchVisual(patch, solidMode),
      geoms,
    })
  }

  const traceRings = (rings: number[][][]): boolean => {
    let any = false
    for (const ring of rings) {
      if (!ring || ring.length < 3) continue
      let started = false
      for (const pt of ring) {
        if (typeof pt[0] !== 'number' || typeof pt[1] !== 'number') continue
        const x = toX(pt[0])
        const y = toY(pt[1])
        if (!started) {
          ctx.moveTo(x, y)
          started = true
          any = true
        } else {
          ctx.lineTo(x, y)
        }
      }
      if (started) ctx.closePath()
    }
    return any
  }

  const traceLine = (coords: number[][]): boolean => {
    if (!coords || coords.length < 2) return false
    let started = false
    for (const pt of coords) {
      if (typeof pt[0] !== 'number' || typeof pt[1] !== 'number') continue
      const x = toX(pt[0])
      const y = toY(pt[1])
      if (!started) {
        ctx.moveTo(x, y)
        started = true
      } else {
        ctx.lineTo(x, y)
      }
    }
    return started
  }

  const drawPolygonLayer = (
    predicate: (it: PreparedDrawItem) => boolean,
    alphaScale: number,
    strokeAlpha: number,
  ): void => {
    for (const it of items) {
      if (!predicate(it)) continue
      const alpha = Math.min(0.96, it.vis.opacity * alphaScale)
      if (alpha <= 0.02) continue

      ctx.save()
      ctx.beginPath()
      let hasPoly = false
      for (const g of it.geoms) {
        if (g.type === 'Polygon') {
          if (traceRings(g.coordinates)) hasPoly = true
        } else if (g.type === 'MultiPolygon') {
          for (const poly of g.coordinates) {
            if (traceRings(poly)) hasPoly = true
          }
        }
      }
      if (hasPoly) {
        ctx.globalAlpha = alpha
        ctx.fillStyle = it.vis.fillColor
        ctx.fill('evenodd')
        if (strokeAlpha > 0) {
          ctx.globalAlpha = Math.min(0.85, strokeAlpha)
          ctx.strokeStyle = it.vis.strokeColor
          ctx.lineWidth = Math.max(0.85, Math.min(3.5, 1.2 * pxPerMeter))
          if (it.vis.dashed) ctx.setLineDash([6, 4])
          ctx.stroke()
        }
      }
      ctx.restore()
    }
  }

  const drawLines = (
    predicate: (it: PreparedDrawItem) => boolean,
    opts: {
      casing?: boolean
      dashMeters?: [number, number]
      colorOverride?: (it: PreparedDrawItem) => string
      widthFactor?: number
      minPx?: number
      alpha?: number
    },
  ): void => {
    ctx.save()
    ctx.lineCap = 'round'
    ctx.lineJoin = 'round'
    for (const it of items) {
      if (!predicate(it)) continue
      const physW = physicalRoadWidthMeters(it.patch, it.vis)
      const basePx = Math.max(opts.minPx ?? 0.9, physW * pxPerMeter * (opts.widthFactor ?? 1))
      const widthPx = opts.casing ? basePx + Math.max(1.3, basePx * 0.36) : basePx

      ctx.beginPath()
      let hasLine = false
      for (const g of it.geoms) {
        if (g.type === 'LineString') {
          if (traceLine(g.coordinates)) hasLine = true
        } else if (g.type === 'MultiLineString') {
          for (const line of g.coordinates) {
            if (traceLine(line)) hasLine = true
          }
        }
      }
      if (!hasLine) continue
      ctx.globalAlpha = opts.alpha ?? it.vis.opacity
      ctx.strokeStyle = opts.colorOverride
        ? opts.colorOverride(it)
        : opts.casing
          ? it.vis.casingColor
          : it.vis.strokeColor
      ctx.lineWidth = widthPx
      if (opts.dashMeters) {
        const d0 = Math.max(2.0, opts.dashMeters[0] * pxPerMeter)
        const d1 = Math.max(2.0, opts.dashMeters[1] * pxPerMeter)
        ctx.setLineDash([d0, d1])
      } else {
        ctx.setLineDash([])
      }
      ctx.stroke()
    }
    ctx.restore()
  }

  // 2. Polygon landcover layers (Z-ordered)
  if (!hasImagery) {
    const polyAlpha = mode === 'HYPSOMETRIC' ? 0.52 : 1.05
    drawPolygonLayer(
      (it) =>
        it.vis.renderGroup === 'ZONE' &&
        it.patch.surfaceType !== 'MINEFIELD' &&
        it.patch.surfaceType !== 'CONTAMINATION' &&
        it.patch.surfaceType !== 'FIRE',
      polyAlpha,
      0.3,
    )
    drawPolygonLayer(
      (it) =>
        it.patch.surfaceType === 'ORCHARD' ||
        it.patch.surfaceType === 'SCRUB' ||
        it.patch.surfaceType === 'FOREST' ||
        it.patch.surfaceType === 'SWAMP',
      polyAlpha * 1.12,
      0.42,
    )
    drawPolygonLayer(
      (it) => it.patch.surfaceType === 'WATER',
      mode === 'HYPSOMETRIC' ? 0.85 : 1.18,
      0.72,
    )
  }

  drawPolygonLayer(
    (it) =>
      it.patch.surfaceType === 'MINEFIELD' ||
      it.patch.surfaceType === 'CONTAMINATION' ||
      it.patch.surfaceType === 'FIRE',
    hasImagery ? 0.85 : 1.0,
    0.8,
  )

  // 3. Linear waterways
  if (!hasImagery) {
    drawLines((it) => it.vis.roadTier === 'WATER_LINE', {
      minPx: 1.1,
      alpha: 0.92,
    })
  }

  // 4. Other linear features (treelines, fences, trenches, KSS, state border)
  drawLines(
    (it) =>
      it.vis.roadTier === 'OTHER' &&
      (!hasImagery ||
        it.patch.surfaceType === 'KSS' ||
        it.patch.surfaceType === 'TRENCH' ||
        it.patch.surfaceType === 'BORDER_LINE'),
    {
      minPx: 1.3,
      alpha: 0.9,
    },
  )

  // 5. Roads (scale-accurate physical meters, smooth round joins, dash lengths scaled in meters!)
  const roadAlpha = hasImagery ? 0.42 : 0.96
  if (!hasImagery) {
    drawLines((it) => it.vis.roadTier === 'PATH', {
      minPx: 0.85,
      dashMeters: [4, 4],
      alpha: 0.74,
    })
    drawLines((it) => it.vis.roadTier === 'TRACK', {
      minPx: 1.1,
      dashMeters: [10, 4.5],
      alpha: 0.86,
    })
  }
  drawLines(
    (it) =>
      it.vis.roadTier === 'LOCAL' ||
      it.vis.roadTier === 'MAJOR' ||
      it.vis.roadTier === 'HIGHWAY',
    {
      casing: true,
      minPx: 1.1,
      alpha: hasImagery ? 0.35 : 0.92,
    },
  )
  drawLines((it) => it.vis.roadTier === 'LOCAL', {
    minPx: 1.1,
    alpha: roadAlpha,
  })
  drawLines((it) => it.vis.roadTier === 'MAJOR', {
    minPx: 1.5,
    alpha: roadAlpha,
  })
  drawLines((it) => it.vis.roadTier === 'HIGHWAY', {
    minPx: 2.0,
    alpha: hasImagery ? 0.55 : 0.98,
  })
  if (!hasImagery) {
    drawLines((it) => it.vis.roadTier === 'HIGHWAY', {
      widthFactor: 0.14,
      minPx: 0.7,
      dashMeters: [8, 8],
      colorOverride: () => '#e8dfc9',
      alpha: 0.7,
    })
  }

  // 6. Railways (dark ballast + crisp alternating sleeper ties scaled in meters)
  drawLines((it) => it.vis.roadTier === 'RAIL', {
    casing: true,
    minPx: 1.8,
    alpha: hasImagery ? 0.75 : 0.95,
  })
  drawLines((it) => it.vis.roadTier === 'RAIL', {
    widthFactor: 0.82,
    minPx: 1.3,
    dashMeters: [3.2, 3.2],
    alpha: hasImagery ? 0.85 : 0.96,
  })

  const texture = new THREE.CanvasTexture(canvas)
  texture.colorSpace = THREE.SRGBColorSpace
  texture.wrapS = THREE.ClampToEdgeWrapping
  texture.wrapT = THREE.ClampToEdgeWrapping
  texture.generateMipmaps = true
  texture.minFilter = THREE.LinearMipmapLinearFilter
  texture.magFilter = THREE.LinearFilter
  texture.anisotropy = Math.min(8, anisotropy)
  texture.needsUpdate = true
  return texture
}
