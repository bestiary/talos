/**
 * Density-driven 3D vegetation builder for Map Studio.
 *
 * Uses GPU InstancedMesh with multi-tree cluster geometries (4 staggered trees per instance)
 * so that even 80+ km² of forests on a 25×25 km map render as dense, continuous, impassable-looking
 * woods at real physical tree heights (12–18 m for forests, 4.5–6 m for orchards, 2–3.5 m for scrub)
 * in just 4 WebGL draw calls.
 *
 * Budget is distributed proportionally to each polygon's (area × density), so every forest patch
 * receives trees according to its `density` (0.1..1.0) and `canopyHeightM` properties.
 */
import * as THREE from 'three'
import { mergeGeometries } from 'three/examples/jsm/utils/BufferGeometryUtils.js'
import type { GeoJsonGeometry, GeoJsonObject, HeightmapGrid, MapSurfacePatch } from '../types/gis'

export interface VegGeoProjector {
  geoToLocalXZ: (lon: number, lat: number) => { x: number; z: number }
  sampleLocalY: (lon: number, lat: number) => number
}

interface VegPoint {
  x: number
  y: number
  z: number
  scaleXZ: number
  scaleY: number
  rotY: number
  colorHex: number
}

interface PolygonTask {
  kind: 'CONIFER' | 'BROADLEAF' | 'MIXED' | 'ORCHARD' | 'SCRUB'
  outerXZ: Array<{ x: number; z: number }>
  holesXZ: Array<Array<{ x: number; z: number }>>
  minX: number
  maxX: number
  minZ: number
  maxZ: number
  areaM2: number
  density: number
  canopyHeightM: number
  seed: number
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
  if (geo.type === 'Feature') return geo.geometry ? [geo.geometry] : []
  return [geo as GeoJsonGeometry]
}

function pointInRingXZ(px: number, pz: number, ring: Array<{ x: number; z: number }>): boolean {
  let inside = false
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const a = ring[i]
    const b = ring[j]
    if (!a || !b) continue
    const intersect =
      a.z > pz !== b.z > pz && px < ((b.x - a.x) * (pz - a.z)) / (b.z - a.z + 1e-9) + a.x
    if (intersect) inside = !inside
  }
  return inside
}

function ringAreaXZ(ring: Array<{ x: number; z: number }>): number {
  let sum = 0
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const a = ring[j]
    const b = ring[i]
    if (!a || !b) continue
    sum += a.x * b.z - b.x * a.z
  }
  return Math.abs(sum) * 0.5
}

function readNum(props: Record<string, unknown> | undefined, key: string, fallback: number): number {
  const v = props?.[key]
  if (typeof v === 'number' && Number.isFinite(v)) return v
  if (typeof v === 'string') {
    const n = Number(v)
    if (Number.isFinite(n)) return n
  }
  return fallback
}

function hash2D(x: number, z: number): number {
  const s = Math.sin(x * 12.9898 + z * 78.233) * 43758.5453
  return s - Math.floor(s)
}

function ensureNonIndexedUniform(g: THREE.BufferGeometry): THREE.BufferGeometry {
  const ni = g.index ? g.toNonIndexed() : g
  if (ni !== g) g.dispose()
  if (!ni.getAttribute('normal')) ni.computeVertexNormals()
  if (ni.getAttribute('uv')) ni.deleteAttribute('uv')
  return ni
}

/**
 * Builds a realistic conifer tree geometry (unit radius ~1, unit height ~1, buried root -0.15)
 * or a 4-tree conifer cluster for dense large-scale forests.
 */
function createConiferGeometry(cluster: boolean): THREE.BufferGeometry {
  const parts: THREE.BufferGeometry[] = []
  const offsets: Array<{ dx: number; dz: number; r: number; h: number }> = cluster
    ? [
        { dx: 0.0, dz: 0.0, r: 0.52, h: 1.04 },
        { dx: 0.44, dz: 0.28, r: 0.46, h: 0.9 },
        { dx: -0.42, dz: 0.3, r: 0.48, h: 0.94 },
        { dx: 0.04, dz: -0.46, r: 0.45, h: 0.86 },
      ]
    : [{ dx: 0, dz: 0, r: 0.55, h: 1.0 }]

  for (const o of offsets) {
    // Lower wider foliage tier (starts near ground so dense woods block sightlines from ground level)
    const lower = new THREE.ConeGeometry(o.r, o.h * 0.78, 6)
    lower.translate(o.dx, o.h * 0.34, o.dz)
    parts.push(ensureNonIndexedUniform(lower))

    // Upper tighter foliage tip
    const upper = new THREE.ConeGeometry(o.r * 0.68, o.h * 0.52, 6)
    upper.translate(o.dx, o.h * 0.72, o.dz)
    parts.push(ensureNonIndexedUniform(upper))
  }
  const merged = mergeGeometries(parts, false)
  for (const p of parts) p.dispose()
  return merged ?? new THREE.ConeGeometry(0.55, 1, 6)
}

/**
 * Builds a broadleaf canopy geometry (unit radius ~1, unit height ~1) — either single tree or 4-tree grove.
 */
function createBroadleafGeometry(cluster: boolean): THREE.BufferGeometry {
  const parts: THREE.BufferGeometry[] = []
  const offsets: Array<{ dx: number; dz: number; r: number; h: number }> = cluster
    ? [
        { dx: 0.0, dz: 0.0, r: 0.56, h: 1.0 },
        { dx: 0.46, dz: 0.24, r: 0.48, h: 0.88 },
        { dx: -0.44, dz: 0.28, r: 0.5, h: 0.92 },
        { dx: 0.02, dz: -0.46, r: 0.47, h: 0.84 },
      ]
    : [{ dx: 0, dz: 0, r: 0.62, h: 1.0 }]

  for (const o of offsets) {
    const crown = new THREE.IcosahedronGeometry(o.r, 1)
    crown.scale(1.0, (o.h * 0.72) / (o.r * 2), 1.0)
    crown.translate(o.dx, o.h * 0.54, o.dz)
    parts.push(ensureNonIndexedUniform(crown))

    // Lower skirt to close ground-level sightlines in dense woods
    const skirt = new THREE.CylinderGeometry(o.r * 0.42, o.r * 0.22, o.h * 0.45, 5)
    skirt.translate(o.dx, o.h * 0.14, o.dz)
    parts.push(ensureNonIndexedUniform(skirt))
  }
  const merged = mergeGeometries(parts, false)
  for (const p of parts) p.dispose()
  return merged ?? new THREE.IcosahedronGeometry(0.6, 1)
}

/**
 * Low irregular bush cluster for scrub / undergrowth.
 */
function createScrubGeometry(): THREE.BufferGeometry {
  const parts: THREE.BufferGeometry[] = []
  const blobs = [
    { dx: 0, dz: 0, r: 0.55, h: 0.95 },
    { dx: 0.42, dz: 0.2, r: 0.42, h: 0.72 },
    { dx: -0.38, dz: -0.25, r: 0.45, h: 0.78 },
  ]
  for (const b of blobs) {
    const g = new THREE.IcosahedronGeometry(b.r, 0)
    g.scale(1.15, (b.h * 0.9) / (b.r * 2), 1.15)
    g.translate(b.dx, b.h * 0.35, b.dz)
    parts.push(ensureNonIndexedUniform(g))
  }
  const merged = mergeGeometries(parts, false)
  for (const p of parts) p.dispose()
  return merged ?? new THREE.IcosahedronGeometry(0.5, 0)
}

const CONIFER_COLORS = [0x213a29, 0x26422f, 0x1e3525, 0x2a4834, 0x243e2d]
const BROADLEAF_COLORS = [0x2e4e34, 0x35593b, 0x2a4730, 0x3c613f, 0x335337]
const ORCHARD_COLORS = [0x3d5c3a, 0x456640, 0x3a5738]
const SCRUB_COLORS = [0x45583c, 0x4e6143, 0x3f5137, 0x526444]

function pickPalette(palette: number[], h: number): number {
  return palette[Math.floor(h * palette.length) % palette.length] ?? palette[0] ?? 0x2e4e34
}

export function buildVegetation3DGroup(
  grid: HeightmapGrid,
  patches: MapSurfacePatch[],
  projector: VegGeoProjector,
  verticalExaggeration: number,
): THREE.Group | null {
  const polyTasks: PolygonTask[] = []
  const treeRowLines: Array<{ coords: number[][]; density: number; canopyHeightM: number }> = []

  const lonSpan = Math.max(1e-7, grid.maxLon - grid.minLon)
  const latSpan = Math.max(1e-7, grid.maxLat - grid.minLat)
  const maxExtent = Math.max(grid.widthM, grid.heightM, 200)

  const addPolygonTask = (
    rings: number[][][],
    kind: PolygonTask['kind'],
    density: number,
    canopyHeightM: number,
    seed: number,
  ): void => {
    const outer = rings[0]
    if (!outer || outer.length < 3) return
    const outerXZ: Array<{ x: number; z: number }> = []
    let minX = Infinity
    let maxX = -Infinity
    let minZ = Infinity
    let maxZ = -Infinity
    for (const pt of outer) {
      if (typeof pt[0] !== 'number' || typeof pt[1] !== 'number') continue
      const p = projector.geoToLocalXZ(pt[0], pt[1])
      outerXZ.push(p)
      if (p.x < minX) minX = p.x
      if (p.x > maxX) maxX = p.x
      if (p.z < minZ) minZ = p.z
      if (p.z > maxZ) maxZ = p.z
    }
    if (outerXZ.length < 3) return
    const areaM2 = ringAreaXZ(outerXZ)
    if (areaM2 < 25) return

    const holesXZ: Array<Array<{ x: number; z: number }>> = []
    for (let h = 1; h < rings.length; h += 1) {
      const hr = rings[h]
      if (!hr || hr.length < 3) continue
      const hxz: Array<{ x: number; z: number }> = []
      for (const pt of hr) {
        if (typeof pt[0] === 'number' && typeof pt[1] === 'number') {
          hxz.push(projector.geoToLocalXZ(pt[0], pt[1]))
        }
      }
      if (hxz.length >= 3) holesXZ.push(hxz)
    }

    polyTasks.push({
      kind,
      outerXZ,
      holesXZ,
      minX,
      maxX,
      minZ,
      maxZ,
      areaM2,
      density,
      canopyHeightM,
      seed,
    })
  }

  patches.forEach((patch, idx) => {
    const st = patch.surfaceType
    if (st !== 'FOREST' && st !== 'TREE_ROW' && st !== 'ORCHARD' && st !== 'SCRUB') return
    const defaultDensity =
      st === 'FOREST' ? 0.88 : st === 'TREE_ROW' ? 0.92 : st === 'SCRUB' ? 0.78 : 0.68
    const defaultHeight =
      st === 'FOREST' ? 16.0 : st === 'TREE_ROW' ? 12.5 : st === 'ORCHARD' ? 5.2 : 2.8
    const density = THREE.MathUtils.clamp(readNum(patch.props, 'density', defaultDensity), 0.1, 1.0)
    const canopyHeightM = THREE.MathUtils.clamp(
      readNum(patch.props, 'canopyHeightM', defaultHeight),
      1.5,
      40.0,
    )

    const geoms = extractGeometries(patch.geojson)
    if (st === 'TREE_ROW') {
      for (const g of geoms) {
        if (g.type === 'LineString') {
          treeRowLines.push({ coords: g.coordinates, density, canopyHeightM })
        } else if (g.type === 'MultiLineString') {
          for (const line of g.coordinates) {
            treeRowLines.push({ coords: line, density, canopyHeightM })
          }
        }
      }
      return
    }

    const kind: PolygonTask['kind'] =
      st === 'FOREST'
        ? patch.props?.leafType === 'needleleaved'
          ? 'CONIFER'
          : patch.props?.leafType === 'broadleaved'
            ? 'BROADLEAF'
            : 'MIXED'
        : st === 'ORCHARD'
          ? 'ORCHARD'
          : 'SCRUB'

    for (const g of geoms) {
      if (g.type === 'Polygon') {
        addPolygonTask(g.coordinates, kind, density, canopyHeightM, idx + 1)
      } else if (g.type === 'MultiPolygon') {
        g.coordinates.forEach((poly, pi) => {
          addPolygonTask(poly, kind, density, canopyHeightM, idx * 31 + pi + 1)
        })
      }
    }
  })

  if (polyTasks.length === 0 && treeRowLines.length === 0) return null

  // Compute total weighted area for forests vs orchards vs scrub so EVERY patch gets a proportional share
  let totalForestWeightedArea = 0
  let totalOrchardWeightedArea = 0
  let totalScrubWeightedArea = 0
  for (const t of polyTasks) {
    const wArea = t.areaM2 * t.density
    if (t.kind === 'SCRUB') totalScrubWeightedArea += wArea
    else if (t.kind === 'ORCHARD') totalOrchardWeightedArea += wArea
    else totalForestWeightedArea += wArea
  }

  // GPU instanced budgets — comfortably 60 FPS on WebGL2 in 4 draw calls!
  const FOREST_BUDGET = 28_000
  const ORCHARD_BUDGET = 6_000
  const SCRUB_BUDGET = 8_000
  const TREEROW_BUDGET = 3_500

  // Use 4-tree grove clusters when total forest area is large (>3 km²), single trees on micro maps
  const useForestClusters = totalForestWeightedArea > 3_000_000 || maxExtent > 10_000

  // Compute global adaptive spacing for forests so that crowns physically overlap at density=0.9 (impassable look!)
  const minForestStep = useForestClusters ? 18 : 8.5
  const adaptiveForestStep =
    totalForestWeightedArea > 0
      ? Math.max(minForestStep, Math.sqrt(totalForestWeightedArea / FOREST_BUDGET))
      : minForestStep

  const minOrchardStep = 10
  const adaptiveOrchardStep =
    totalOrchardWeightedArea > 0
      ? Math.max(minOrchardStep, Math.sqrt(totalOrchardWeightedArea / ORCHARD_BUDGET))
      : minOrchardStep

  const minScrubStep = 11
  const adaptiveScrubStep =
    totalScrubWeightedArea > 0
      ? Math.max(minScrubStep, Math.sqrt(totalScrubWeightedArea / SCRUB_BUDGET))
      : minScrubStep

  const coniferPts: VegPoint[] = []
  const broadleafPts: VegPoint[] = []
  const orchardPts: VegPoint[] = []
  const scrubPts: VegPoint[] = []

  const heightScaleFactor = Math.max(1.0, Math.min(1.5, verticalExaggeration))

  for (const task of polyTasks) {
    // Density directly controls spacing: density=1.0 -> tightest overlap, density=0.2 -> sparse woods
    const densitySpacingMult = 1.0 / Math.sqrt(Math.max(0.12, task.density))
    const baseStep =
      task.kind === 'SCRUB'
        ? adaptiveScrubStep
        : task.kind === 'ORCHARD'
          ? adaptiveOrchardStep
          : adaptiveForestStep
    const step = baseStep * densitySpacingMult

    // Keep crown radius proportional to cluster spacing (for continuous canopy at high density),
    // while keeping tree HEIGHT strictly anchored to real physical canopyHeightM!
    const clusterCrownRadius =
      task.kind === 'SCRUB'
        ? THREE.MathUtils.clamp(baseStep * 0.62, 3.2, 18)
        : task.kind === 'ORCHARD'
          ? THREE.MathUtils.clamp(baseStep * 0.42, 2.8, 12)
          : useForestClusters
            ? THREE.MathUtils.clamp(baseStep * 0.82, 10, 32)
            : THREE.MathUtils.clamp(baseStep * 0.68, 4.8, 10)

    const jitterAmp = task.kind === 'ORCHARD' ? 0.12 : 0.72
    const targetCap =
      task.kind === 'SCRUB'
        ? SCRUB_BUDGET
        : task.kind === 'ORCHARD'
          ? ORCHARD_BUDGET
          : FOREST_BUDGET

    let placedInPatch = 0
    for (let x = task.minX + step * 0.35; x < task.maxX; x += step) {
      for (let z = task.minZ + step * 0.35; z < task.maxZ; z += step) {
        if (task.kind === 'SCRUB' && scrubPts.length >= targetCap) break
        if (task.kind === 'ORCHARD' && orchardPts.length >= targetCap) break
        if (
          task.kind !== 'SCRUB' &&
          task.kind !== 'ORCHARD' &&
          coniferPts.length + broadleafPts.length >= targetCap
        ) {
          break
        }

        const h1 = hash2D(x + task.seed * 3.1, z - task.seed * 1.7)
        const h2 = hash2D(z * 1.37 + task.seed, x * 0.73)
        const jx = x + (h1 - 0.5) * step * jitterAmp
        const jz = z + (h2 - 0.5) * step * jitterAmp
        if (!pointInRingXZ(jx, jz, task.outerXZ)) continue
        if (task.holesXZ.some((hr) => pointInRingXZ(jx, jz, hr))) continue

        const lon = (jx / grid.widthM + 0.5) * lonSpan + grid.minLon
        const lat = grid.maxLat - (jz / grid.heightM + 0.5) * latSpan
        const y = projector.sampleLocalY(lon, lat) - 1.2 // embed base slightly into slope

        const sizeVar = 0.84 + h1 * 0.34
        const pt: VegPoint = {
          x: jx,
          y,
          z: jz,
          scaleXZ: clusterCrownRadius * sizeVar,
          scaleY: task.canopyHeightM * heightScaleFactor * (0.85 + h2 * 0.32),
          rotY: h2 * Math.PI * 2,
          colorHex: 0x2e4e34,
        }

        if (task.kind === 'SCRUB') {
          pt.colorHex = pickPalette(SCRUB_COLORS, h1)
          scrubPts.push(pt)
        } else if (task.kind === 'ORCHARD') {
          pt.colorHex = pickPalette(ORCHARD_COLORS, h1)
          orchardPts.push(pt)
        } else if (task.kind === 'CONIFER' || (task.kind === 'MIXED' && h2 < 0.42)) {
          pt.colorHex = pickPalette(CONIFER_COLORS, h1)
          coniferPts.push(pt)
        } else {
          pt.colorHex = pickPalette(BROADLEAF_COLORS, h1)
          broadleafPts.push(pt)
        }
        placedInPatch += 1
      }
    }

    // Guarantee small patches (tiny village groves/scrub) still get at least 1–2 trees at their centroid
    if (placedInPatch === 0 && task.areaM2 >= 60) {
      const cx = 0.5 * (task.minX + task.maxX)
      const cz = 0.5 * (task.minZ + task.maxZ)
      if (pointInRingXZ(cx, cz, task.outerXZ)) {
        const lon = (cx / grid.widthM + 0.5) * lonSpan + grid.minLon
        const lat = grid.maxLat - (cz / grid.heightM + 0.5) * latSpan
        const y = projector.sampleLocalY(lon, lat) - 1.0
        const r = THREE.MathUtils.clamp(Math.sqrt(task.areaM2 / Math.PI) * 0.85, 3.5, 16)
        const pt: VegPoint = {
          x: cx,
          y,
          z: cz,
          scaleXZ: r,
          scaleY: task.canopyHeightM * heightScaleFactor,
          rotY: (task.seed % 6) * 1.05,
          colorHex:
            task.kind === 'SCRUB'
              ? SCRUB_COLORS[0]!
              : task.kind === 'ORCHARD'
                ? ORCHARD_COLORS[0]!
                : task.kind === 'CONIFER'
                  ? CONIFER_COLORS[0]!
                  : BROADLEAF_COLORS[0]!,
        }
        if (task.kind === 'SCRUB') scrubPts.push(pt)
        else if (task.kind === 'ORCHARD') orchardPts.push(pt)
        else if (task.kind === 'CONIFER') coniferPts.push(pt)
        else broadleafPts.push(pt)
      }
    }
  }

  // Dense windbreak tree rows (лісосмуги) along LineStrings
  let treeRowCount = 0
  for (const row of treeRowLines) {
    if (treeRowCount >= TREEROW_BUDGET) break
    const spacing = Math.max(11, 20 / Math.max(0.3, row.density))
    for (let i = 0; i < row.coords.length - 1 && treeRowCount < TREEROW_BUDGET; i += 1) {
      const a = row.coords[i]
      const b = row.coords[i + 1]
      if (!a || !b || typeof a[0] !== 'number' || typeof a[1] !== 'number' || typeof b[0] !== 'number' || typeof b[1] !== 'number') {
        continue
      }
      const pA = projector.geoToLocalXZ(a[0], a[1])
      const pB = projector.geoToLocalXZ(b[0], b[1])
      const segLen = Math.hypot(pB.x - pA.x, pB.z - pA.z)
      const count = Math.max(1, Math.floor(segLen / spacing))
      for (let k = 0; k <= count && treeRowCount < TREEROW_BUDGET; k += 1) {
        const t = count === 0 ? 0.5 : k / count
        const lon = a[0] + (b[0] - a[0]) * t
        const lat = a[1] + (b[1] - a[1]) * t
        const x = pA.x + (pB.x - pA.x) * t
        const z = pA.z + (pB.z - pA.z) * t
        const y = projector.sampleLocalY(lon, lat) - 1.0
        const h = hash2D(x, z)
        const pt: VegPoint = {
          x,
          y,
          z,
          scaleXZ: 8.5 + h * 4.5,
          scaleY: row.canopyHeightM * heightScaleFactor * (0.85 + h * 0.28),
          rotY: h * Math.PI * 2,
          colorHex: pickPalette(BROADLEAF_COLORS, h),
        }
        if ((i + k) % 3 === 0) {
          pt.colorHex = pickPalette(CONIFER_COLORS, h)
          coniferPts.push(pt)
        } else {
          broadleafPts.push(pt)
        }
        treeRowCount += 1
      }
    }
  }

  const group = new THREE.Group()
  group.name = 'vegetation-3d'

  const addInstancedLayer = (points: VegPoint[], geo: THREE.BufferGeometry): void => {
    if (points.length === 0) {
      geo.dispose()
      return
    }
    const mat = new THREE.MeshStandardMaterial({
      color: 0xffffff,
      roughness: 0.93,
      metalness: 0.01,
    })
    const inst = new THREE.InstancedMesh(geo, mat, points.length)
    const dummy = new THREE.Object3D()
    const color = new THREE.Color()
    for (let i = 0; i < points.length; i += 1) {
      const tp = points[i]
      if (!tp) continue
      dummy.position.set(tp.x, tp.y, tp.z)
      dummy.rotation.set(0, tp.rotY, 0)
      dummy.scale.set(tp.scaleXZ, tp.scaleY, tp.scaleXZ)
      dummy.updateMatrix()
      inst.setMatrixAt(i, dummy.matrix)
      color.setHex(tp.colorHex)
      inst.setColorAt(i, color)
    }
    inst.instanceMatrix.needsUpdate = true
    if (inst.instanceColor) inst.instanceColor.needsUpdate = true
    inst.castShadow = false
    inst.receiveShadow = true
    group.add(inst)
  }

  addInstancedLayer(coniferPts, createConiferGeometry(useForestClusters))
  addInstancedLayer(broadleafPts, createBroadleafGeometry(useForestClusters))
  addInstancedLayer(orchardPts, createBroadleafGeometry(false))
  addInstancedLayer(scrubPts, createScrubGeometry())

  return group.children.length > 0 ? group : null
}
