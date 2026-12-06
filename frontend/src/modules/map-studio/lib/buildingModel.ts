/**
 * Procedural 3D buildings for Map Studio.
 *
 * OSM footprints are turned into walls (with a repeating window facade), pitched/hipped/flat roofs and
 * per-building colours that come from the OSM tags stored in the object's `overrideProps`
 * (`osmBuilding`, `buildingLevels`, `roofShape`, `wallColor`, `roofColor`, `wallMaterial`, `roofMaterial`, `heightM`).
 * Everything missing is filled with deterministic variation seeded from the OSM id, so that a village does not look
 * like a field of identical grey boxes.
 *
 * All buildings of a map are merged into three draw calls (windowed walls, plain walls, roofs).
 */
import * as THREE from 'three'
import { mergeGeometries } from 'three/examples/jsm/utils/BufferGeometryUtils.js'

export type BuildingKind = 'house' | 'apartments' | 'industrial' | 'public' | 'shed'
export type RoofShape = 'flat' | 'gabled' | 'hipped'

export interface BuildingInput {
  /** Footprint ring in local metres relative to the object origin (x = east, y = north). */
  ring: ReadonlyArray<readonly [number, number]>
  originX: number
  originZ: number
  groundMinY: number
  groundMaxY: number
  seedKey: string
  props: Readonly<Record<string, unknown>>
  templateCode: string | null
  /** Vertical scale for very large maps where real heights would be invisible. */
  heightBoost: number
}

export interface BuildingStyle {
  kind: BuildingKind
  roofShape: RoofShape
  wallHex: string
  roofHex: string
  wallHeightM: number
  roofHeightM: number
  windows: boolean
}

export interface OrientedBox {
  cx: number
  cy: number
  /** Unit vector of the long axis. */
  ux: number
  uy: number
  /** Half extent along the long axis (>= b). */
  a: number
  b: number
  theta: number
  polygonAreaM2: number
}

const FOUNDATION_M = 1.5
const FLOOR_M = 3.0
const FACADE_TILE_W = 3.2

// ---------------------------------------------------------------------------
// Deterministic pseudo-random helpers
// ---------------------------------------------------------------------------

function hashString(s: string): number {
  let h = 2166136261
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i)
    h = Math.imul(h, 16777619)
  }
  return h >>> 0
}

function rand01(seed: number, salt: number): number {
  let x = (seed ^ Math.imul(salt + 1, 0x9e3779b1)) >>> 0
  x = Math.imul(x ^ (x >>> 16), 0x85ebca6b) >>> 0
  x = Math.imul(x ^ (x >>> 13), 0xc2b2ae35) >>> 0
  x = (x ^ (x >>> 16)) >>> 0
  return x / 4294967296
}

// ---------------------------------------------------------------------------
// Geometry helpers
// ---------------------------------------------------------------------------

export function polygonArea(ring: ReadonlyArray<readonly [number, number]>): number {
  let sum = 0
  for (let i = 0; i < ring.length; i++) {
    const p = ring[i]
    const q = ring[(i + 1) % ring.length]
    if (!p || !q) continue
    sum += p[0] * q[1] - q[0] * p[1]
  }
  return Math.abs(sum) / 2
}

/** Minimum-area oriented bounding rectangle (rotating over polygon edge directions). */
export function minAreaRect(ring: ReadonlyArray<readonly [number, number]>): OrientedBox | null {
  const n = ring.length
  if (n < 3) return null
  const step = Math.max(1, Math.floor(n / 64))
  let best: { area: number; ux: number; uy: number; minU: number; maxU: number; minV: number; maxV: number } | null =
    null
  for (let i = 0; i < n; i += step) {
    const p = ring[i]
    const q = ring[(i + 1) % n]
    if (!p || !q) continue
    const dx = q[0] - p[0]
    const dy = q[1] - p[1]
    const len = Math.hypot(dx, dy)
    if (len < 0.3) continue
    const ux = dx / len
    const uy = dy / len
    let minU = Infinity
    let maxU = -Infinity
    let minV = Infinity
    let maxV = -Infinity
    for (const pt of ring) {
      const u = pt[0] * ux + pt[1] * uy
      const v = -pt[0] * uy + pt[1] * ux
      if (u < minU) minU = u
      if (u > maxU) maxU = u
      if (v < minV) minV = v
      if (v > maxV) maxV = v
    }
    const area = (maxU - minU) * (maxV - minV)
    if (!best || area < best.area) best = { area, ux, uy, minU, maxU, minV, maxV }
  }
  if (!best || best.area <= 0) return null

  let ux = best.ux
  let uy = best.uy
  let a = (best.maxU - best.minU) / 2
  let b = (best.maxV - best.minV) / 2
  const cu = (best.minU + best.maxU) / 2
  const cv = (best.minV + best.maxV) / 2
  const cx = cu * best.ux - cv * best.uy
  const cy = cu * best.uy + cv * best.ux
  if (b > a) {
    const nux = -uy
    const nuy = ux
    ux = nux
    uy = nuy
    ;[a, b] = [b, a]
  }
  return { cx, cy, ux, uy, a, b, theta: Math.atan2(uy, ux), polygonAreaM2: polygonArea(ring) }
}

// ---------------------------------------------------------------------------
// Style resolution (OSM tags -> look)
// ---------------------------------------------------------------------------

const HOUSE_TAGS = new Set(['house', 'detached', 'semidetached_house', 'bungalow', 'terrace', 'farm'])
const APARTMENT_TAGS = new Set(['apartments', 'residential', 'dormitory', 'hotel'])
const INDUSTRIAL_TAGS = new Set(['industrial', 'warehouse', 'factory', 'manufacture', 'hangar'])
const SHED_TAGS = new Set([
  'shed',
  'garage',
  'garages',
  'barn',
  'farm_auxiliary',
  'cabin',
  'hut',
  'roof',
  'carport',
  'greenhouse',
  'service',
  'stable',
  'cowshed',
])
const PUBLIC_TAGS = new Set([
  'church',
  'chapel',
  'cathedral',
  'school',
  'kindergarten',
  'university',
  'hospital',
  'public',
  'civic',
  'government',
  'commercial',
  'retail',
  'office',
  'supermarket',
  'train_station',
  'religious',
])

const WALL_PALETTE: Record<BuildingKind, string[]> = {
  house: ['#e1d9c6', '#d5c9ae', '#cdb99a', '#e8e2d2', '#c6b79f', '#d9cdb4', '#bfc3bd', '#d7c0a3'],
  apartments: ['#c4c1b8', '#d0cdc2', '#b6b6b1', '#cfc6b0', '#bdb7a8'],
  industrial: ['#a3a8aa', '#b1b0a6', '#98a0a3', '#a9a396'],
  public: ['#e3ddcf', '#d2c9b5', '#e9e6dc', '#cfc3aa'],
  shed: ['#9d8d73', '#8f877a', '#a89c86', '#7f7a70'],
}

const ROOF_PALETTE: Record<BuildingKind, string[]> = {
  house: ['#8a4a3b', '#7a4538', '#6b3f35', '#5d6269', '#4d535a', '#8d6a52', '#74513f'],
  apartments: ['#5d6064', '#6a6d70', '#4f5357'],
  industrial: ['#70777c', '#62696e', '#7e8486'],
  public: ['#7a4a3d', '#5a5f66', '#6c4638'],
  shed: ['#6b6f73', '#76523f', '#5c6166'],
}

const NAMED_ROOF_MATERIAL: Record<string, string> = {
  metal: '#7b8288',
  roof_tiles: '#8a4b3c',
  tile: '#8a4b3c',
  tiles: '#8a4b3c',
  concrete: '#6c6f72',
  tar_paper: '#4b4d50',
  asphalt: '#4b4d50',
  slate: '#4d5258',
  thatch: '#9a8250',
  eternit: '#8a8d8e',
  glass: '#7f949f',
}

const NAMED_WALL_MATERIAL: Record<string, string> = {
  brick: '#b0715a',
  wood: '#a38962',
  concrete: '#bdbcb6',
  panel: '#bdbcb6',
  plaster: '#ddd6c6',
  stone: '#a39c90',
  metal: '#a3a8aa',
  cement_block: '#b2b0a8',
}

function parseColor(raw: unknown): THREE.Color | null {
  if (typeof raw !== 'string') return null
  const v = raw.trim().toLowerCase()
  if (!v) return null
  const isHex = /^#[0-9a-f]{3}([0-9a-f]{3})?$/.test(v)
  const isNamed = Object.prototype.hasOwnProperty.call(THREE.Color.NAMES, v)
  if (!isHex && !isNamed) return null
  const c = new THREE.Color(v)
  // Tame saturated/very dark tags so that a single "red" wall does not dominate the whole map.
  const hsl = { h: 0, s: 0, l: 0 }
  c.getHSL(hsl)
  c.setHSL(hsl.h, Math.min(hsl.s, 0.5), THREE.MathUtils.clamp(hsl.l, 0.32, 0.86))
  return c
}

function pickColor(
  explicit: unknown,
  material: unknown,
  named: Record<string, string>,
  palette: string[],
  seed: number,
  salt: number,
): THREE.Color {
  const fromTag = parseColor(explicit)
  if (fromTag) return fromTag
  if (typeof material === 'string') {
    const hex = named[material.trim().toLowerCase()]
    if (hex) return new THREE.Color(hex)
  }
  const idx = Math.floor(rand01(seed, salt) * palette.length) % palette.length
  return new THREE.Color(palette[idx] ?? '#c4c1b8')
}

function classifyKind(
  props: Readonly<Record<string, unknown>>,
  templateCode: string | null,
  areaM2: number,
): BuildingKind {
  const b = typeof props.osmBuilding === 'string' ? props.osmBuilding.trim().toLowerCase() : ''
  if (HOUSE_TAGS.has(b)) return 'house'
  if (APARTMENT_TAGS.has(b)) return 'apartments'
  if (INDUSTRIAL_TAGS.has(b)) return 'industrial'
  if (SHED_TAGS.has(b)) return 'shed'
  if (PUBLIC_TAGS.has(b)) return 'public'
  switch (templateCode) {
    case 'MAPOBJ-BLDG-INDUSTRIAL':
      return 'industrial'
    case 'MAPOBJ-BLDG-OUTBUILDING':
      return 'shed'
    case 'MAPOBJ-BLDG-PUBLIC':
      return 'public'
    default:
      break
  }
  // building=yes / unknown / legacy objects: guess from footprint size
  if (areaM2 < 24) return 'shed'
  if (areaM2 < 320) return 'house'
  if (areaM2 < 1600) return 'apartments'
  return 'industrial'
}

function normalizeRoofShape(raw: unknown): RoofShape | null {
  if (typeof raw !== 'string') return null
  const v = raw.trim().toLowerCase()
  if (v === 'flat') return 'flat'
  if (v === 'gabled' || v === 'gable' || v === 'skillion' || v === 'saltbox') return 'gabled'
  if (v === 'hipped' || v === 'half-hipped' || v === 'pyramidal' || v === 'hip') return 'hipped'
  return null
}

export function resolveBuildingStyle(input: BuildingInput, box: OrientedBox | null): BuildingStyle {
  const seed = hashString(input.seedKey)
  const areaM2 = box?.polygonAreaM2 ?? polygonArea(input.ring)
  const kind = classifyKind(input.props, input.templateCode, areaM2)

  const rectangular = box !== null && box.b >= 1.4 && areaM2 / (4 * box.a * box.b) > 0.8
  let roofShape: RoofShape = 'flat'
  const tagged = normalizeRoofShape(input.props.roofShape)
  if (rectangular) {
    if (tagged) {
      roofShape = tagged
    } else {
      const r = rand01(seed, 11)
      switch (kind) {
        case 'house':
          roofShape = r < 0.6 ? 'gabled' : 'hipped'
          break
        case 'shed':
          roofShape = r < 0.55 ? 'gabled' : 'flat'
          break
        case 'public':
          roofShape = r < 0.5 ? 'hipped' : 'gabled'
          break
        case 'industrial':
          roofShape = r < 0.65 ? 'gabled' : 'flat'
          break
        case 'apartments':
          roofShape = r < 0.78 ? 'flat' : 'gabled'
          break
      }
    }
  }

  const minSide = box ? Math.min(2 * box.a, 2 * box.b) : 6
  let roofH = 0
  if (roofShape !== 'flat') {
    const factor = kind === 'industrial' ? 0.12 : kind === 'apartments' ? 0.16 : 0.27
    const cap = kind === 'industrial' ? 2.2 : 4.4
    roofH = THREE.MathUtils.clamp(minSide * factor, 0.9, cap)
  }

  const explicitHeight = typeof input.props.heightM === 'number' && input.props.heightM > 1 ? input.props.heightM : null
  const levelsRaw = Number(input.props.buildingLevels)
  let wallH: number
  if (explicitHeight !== null) {
    wallH = Math.max(2.2, explicitHeight - roofH)
  } else if (Number.isFinite(levelsRaw) && levelsRaw >= 1 && levelsRaw <= 60) {
    wallH = levelsRaw * FLOOR_M
  } else {
    switch (kind) {
      case 'house':
        wallH = (rand01(seed, 21) < 0.38 ? 2 : 1) * FLOOR_M
        break
      case 'apartments':
        wallH = (3 + Math.floor(rand01(seed, 22) * 4)) * FLOOR_M
        break
      case 'industrial':
        wallH = 5.5 + rand01(seed, 23) * 3
        break
      case 'public':
        wallH = (1 + Math.floor(rand01(seed, 24) * 3)) * FLOOR_M + 0.5
        break
      case 'shed':
        wallH = 2.4 + rand01(seed, 25) * 0.8
        break
    }
  }

  const wall = pickColor(
    input.props.wallColor,
    input.props.wallMaterial,
    NAMED_WALL_MATERIAL,
    WALL_PALETTE[kind],
    seed,
    31,
  )
  const roof = pickColor(
    input.props.roofColor,
    input.props.roofMaterial,
    NAMED_ROOF_MATERIAL,
    roofShape === 'flat' ? ['#5a5e62', '#666a6d', '#505458'] : ROOF_PALETTE[kind],
    seed,
    32,
  )
  // Small per-building lightness jitter keeps neighbouring houses distinguishable.
  const jitter = (rand01(seed, 41) - 0.5) * 0.08
  wall.offsetHSL(0, 0, jitter)
  roof.offsetHSL(0, 0, jitter * 0.7)

  return {
    kind,
    roofShape,
    wallHex: `#${wall.getHexString()}`,
    roofHex: `#${roof.getHexString()}`,
    wallHeightM: wallH * input.heightBoost,
    roofHeightM: roofH * input.heightBoost,
    windows: kind === 'house' || kind === 'apartments' || kind === 'public',
  }
}

// ---------------------------------------------------------------------------
// Geometry construction
// ---------------------------------------------------------------------------

function sliceGeometry(src: THREE.BufferGeometry, start: number, count: number): THREE.BufferGeometry {
  const out = new THREE.BufferGeometry()
  for (const name of ['position', 'normal', 'uv'] as const) {
    const attr = src.getAttribute(name) as THREE.BufferAttribute | undefined
    if (!attr) continue
    const size = attr.itemSize
    const arr = (attr.array as Float32Array).slice(start * size, (start + count) * size)
    out.setAttribute(name, new THREE.BufferAttribute(arr, size))
  }
  return out
}

function paint(geo: THREE.BufferGeometry, color: THREE.Color): void {
  const count = geo.getAttribute('position').count
  const arr = new Float32Array(count * 3)
  for (let i = 0; i < count; i++) {
    arr[i * 3] = color.r
    arr[i * 3 + 1] = color.g
    arr[i * 3 + 2] = color.b
  }
  geo.setAttribute('color', new THREE.BufferAttribute(arr, 3))
}

function ensureUv(geo: THREE.BufferGeometry): void {
  if (geo.getAttribute('uv')) return
  const count = geo.getAttribute('position').count
  geo.setAttribute('uv', new THREE.BufferAttribute(new Float32Array(count * 2), 2))
}

function buildRoofGeometry(
  box: OrientedBox,
  shape: RoofShape,
  baseY: number,
  roofH: number,
  originX: number,
  originZ: number,
): THREE.BufferGeometry {
  const overhang = 0.25
  const a = box.a + overhang
  const b = box.b + overhang
  const ux = box.ux
  const uy = box.uy
  const vx = -uy
  const vy = ux
  const ridgeHalf = shape === 'gabled' ? a : Math.max(0.05, box.a - box.b)

  const P = (u: number, v: number, y: number): [number, number, number] => {
    const x2 = box.cx + u * ux + v * vx
    const y2 = box.cy + u * uy + v * vy
    return [originX + x2, y, originZ - y2]
  }
  const top = baseY + roofH
  const c1 = P(a, b, baseY)
  const c2 = P(-a, b, baseY)
  const c3 = P(-a, -b, baseY)
  const c4 = P(a, -b, baseY)
  const r1 = P(ridgeHalf, 0, top)
  const r2 = P(-ridgeHalf, 0, top)

  const tris: Array<[number, number, number]> = [
    // +v slope
    c1, c2, r2,
    c1, r2, r1,
    // -v slope
    c3, c4, r1,
    c3, r1, r2,
    // +u end
    c4, c1, r1,
    // -u end
    c2, c3, r2,
  ]
  const pos = new Float32Array(tris.length * 3)
  tris.forEach((p, i) => {
    pos[i * 3] = p[0]
    pos[i * 3 + 1] = p[1]
    pos[i * 3 + 2] = p[2]
  })
  const geo = new THREE.BufferGeometry()
  geo.setAttribute('position', new THREE.BufferAttribute(pos, 3))
  geo.computeVertexNormals()
  ensureUv(geo)
  return geo
}

// ---------------------------------------------------------------------------
// Facade texture
// ---------------------------------------------------------------------------

function createFacadeTexture(): THREE.CanvasTexture | null {
  if (typeof document === 'undefined') return null
  const canvas = document.createElement('canvas')
  canvas.width = 64
  canvas.height = 64
  const ctx = canvas.getContext('2d')
  if (!ctx) return null
  ctx.fillStyle = '#ffffff'
  ctx.fillRect(0, 0, 64, 64)
  // window frame + glass (kept dark so it reads through any wall tint)
  ctx.fillStyle = '#d9d9d9'
  ctx.fillRect(15, 17, 34, 29)
  ctx.fillStyle = '#4c5762'
  ctx.fillRect(18, 20, 28, 23)
  ctx.fillStyle = '#6a7783'
  ctx.fillRect(18, 20, 28, 7)
  ctx.fillStyle = '#d9d9d9'
  ctx.fillRect(31, 20, 2, 23)
  const tex = new THREE.CanvasTexture(canvas)
  tex.wrapS = THREE.RepeatWrapping
  tex.wrapT = THREE.RepeatWrapping
  tex.colorSpace = THREE.SRGBColorSpace
  tex.anisotropy = 4
  // Extrude side UVs are in metres: one tile per FACADE_TILE_W × FLOOR_M.
  tex.repeat.set(1 / FACADE_TILE_W, 1 / FLOOR_M)
  // Aligns the first window row ~1.5 m above ground (walls start FOUNDATION_M below ground).
  tex.offset.set(0, 0.157)
  return tex
}

// ---------------------------------------------------------------------------
// Batch
// ---------------------------------------------------------------------------

export class BuildingBatch {
  private windowedWalls: THREE.BufferGeometry[] = []
  private plainWalls: THREE.BufferGeometry[] = []
  private roofs: THREE.BufferGeometry[] = []
  private count = 0

  get size(): number {
    return this.count
  }

  /** Adds one building. Returns false when the footprint is unusable. */
  add(input: BuildingInput): boolean {
    const ring = [...input.ring]
    if (ring.length > 1) {
      const first = ring[0]
      const last = ring[ring.length - 1]
      if (first && last && first[0] === last[0] && first[1] === last[1]) ring.pop()
    }
    if (ring.length < 3) return false
    const clean = { ...input, ring }

    const box = minAreaRect(ring)
    const style = resolveBuildingStyle(clean, box)

    const baseY = input.groundMinY - FOUNDATION_M
    const wallTopY = input.groundMinY + style.wallHeightM
    const depth = wallTopY - baseY
    if (depth <= 0.5) return false

    let extruded: THREE.ExtrudeGeometry
    try {
      const shape = new THREE.Shape(ring.map((p) => new THREE.Vector2(p[0], p[1])))
      extruded = new THREE.ExtrudeGeometry(shape, { depth, bevelEnabled: false })
    } catch {
      return false
    }
    extruded.rotateX(-Math.PI / 2)
    extruded.translate(input.originX, baseY, input.originZ)

    const groups = extruded.groups
    const capGroup = groups.find((g) => g.materialIndex === 0)
    const sideGroup = groups.find((g) => g.materialIndex === 1)
    if (!sideGroup) {
      extruded.dispose()
      return false
    }
    const walls = sliceGeometry(extruded, sideGroup.start, sideGroup.count)
    paint(walls, new THREE.Color(style.wallHex))
    ensureUv(walls)
    if (style.windows) this.windowedWalls.push(walls)
    else this.plainWalls.push(walls)

    if (style.roofShape === 'flat' || !box) {
      if (capGroup) {
        const caps = sliceGeometry(extruded, capGroup.start, capGroup.count)
        paint(caps, new THREE.Color(style.roofHex))
        ensureUv(caps)
        this.roofs.push(caps)
      }
    } else {
      const roof = buildRoofGeometry(box, style.roofShape, wallTopY, style.roofHeightM, input.originX, input.originZ)
      paint(roof, new THREE.Color(style.roofHex))
      this.roofs.push(roof)
    }
    extruded.dispose()
    this.count++
    return true
  }

  /** Merges everything into at most three meshes. The caller owns (and must dispose) the returned group. */
  build(): THREE.Group | null {
    if (this.count === 0) return null
    const group = new THREE.Group()
    group.name = 'procedural-buildings'

    const addMesh = (geoms: THREE.BufferGeometry[], material: THREE.Material): void => {
      if (geoms.length === 0) {
        material.dispose()
        return
      }
      const merged = mergeGeometries(geoms, false)
      for (const g of geoms) g.dispose()
      if (!merged) {
        material.dispose()
        return
      }
      merged.computeBoundingSphere()
      const mesh = new THREE.Mesh(merged, material)
      mesh.castShadow = true
      mesh.receiveShadow = true
      group.add(mesh)
    }

    const facade = createFacadeTexture()
    addMesh(
      this.windowedWalls,
      new THREE.MeshStandardMaterial({
        map: facade,
        vertexColors: true,
        roughness: 0.9,
        metalness: 0,
      }),
    )
    addMesh(
      this.plainWalls,
      new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.92, metalness: 0 }),
    )
    addMesh(
      this.roofs,
      new THREE.MeshStandardMaterial({
        vertexColors: true,
        roughness: 0.85,
        metalness: 0.02,
        side: THREE.DoubleSide,
      }),
    )
    this.windowedWalls = []
    this.plainWalls = []
    this.roofs = []
    this.count = 0
    return group
  }
}
