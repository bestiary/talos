<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { GLTFLoader, type GLTF } from 'three/examples/jsm/loaders/GLTFLoader.js'
import { DRACOLoader } from 'three/examples/jsm/loaders/DRACOLoader.js'
import { Eye, Layers, Map as MapIcon, Navigation, RotateCcw } from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import { assetsApi, fetchAuthorizedArrayBuffer } from '@/modules/asset-studio/api/assetsApi'
import type { MaterialPreset, ModelAsset } from '@/modules/asset-studio/types/assets'
import type { MapObjectCategory, MapObjectTemplate } from '@/modules/catalog-studio/types/catalog'
import { gisApi } from '../api/gisApi'
import { BuildingBatch, minAreaRect, type OrientedBox } from '../lib/buildingModel'
import { bakeTerrainSurfaceTexture, type TerrainBakeMode } from '../lib/terrainOverlayBaker'
import { buildVegetation3DGroup } from '../lib/vegetationBuilder'
import {
  NO_BASEMAP_CODE,
  type GeoJsonGeometry,
  type GeoJsonObject,
  type HeightmapGrid,
  type LosResult,
  type MapObject,
  type MapSurfacePatch,
  type PathResult,
  type TerrainMap,
} from '../types/gis'

const props = defineProps<{
  terrainMap: TerrainMap | null
  heightmap: HeightmapGrid | null
  basemapCode: string
  mapObjects: MapObject[]
  surfacePatches: MapSurfacePatch[]
  templatesById: Map<string, MapObjectTemplate>
  modelsById: Map<string, ModelAsset>
  selectedObjectId: string | null
  losResult: LosResult | null
  pathResult: PathResult | null
}>()

const { locale } = useI18n()

const containerRef = ref<HTMLDivElement | null>(null)
const verticalExaggeration = ref<number>(1.5)
const showWireframe = ref<boolean>(false)
const terrainShading = ref<'TEXTURE' | 'SOLID' | 'HYPSOMETRIC'>('TEXTURE')
const cameraMode = ref<'ORBIT' | 'SOLDIER'>('ORBIT')
const soldierZoom = ref<number>(1)

const SOLDIER_EYE_HEIGHT_M = 1.75
const SOLDIER_BASE_FOV = 58
const ORBIT_BASE_FOV = 44

let savedOrbitVerticalExag = 1.5
let soldierYaw = 0
let soldierPitch = -0.02
let isSoldierDragging = false
let lastPointerX = 0
let lastPointerY = 0

let activeBasemapImage: HTMLImageElement | null = null
let activeBasemapBlobUrl: string | null = null
let activeBasemapKey: string | null = null
let bakedTerrainTexture: THREE.CanvasTexture | null = null
let detailTerrainTexture: THREE.CanvasTexture | null = null
let lastDetailCenterX = Number.NaN
let lastDetailCenterZ = Number.NaN
let lastDetailWindowM = 0
let lastDetailCheckMs = 0
let basemapLoadGen = 0

// Shared uniforms for the dynamic local high-resolution detail clipmap inside terrainMesh shader
const detailUniforms = {
  uDetailMap: { value: null as THREE.Texture | null },
  uHasDetail: { value: 0.0 },
  uDetailUv: { value: new THREE.Vector4(0, 0, 1, 1) },
}

// Keyboard navigation state
const pressedKeys = new Set<string>()
let lastFrameTimeMs = 0
const tmpForward = new THREE.Vector3()
const tmpRight = new THREE.Vector3()
const tmpMove = new THREE.Vector3()

// Imperative Three.js objects (never reactive)
let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let controls: OrbitControls | null = null
let resizeObserver: ResizeObserver | null = null
let rafId: number | null = null
let dracoLoader: DRACOLoader | null = null
let sunLight: THREE.DirectionalLight | null = null

let terrainMesh: THREE.Mesh | null = null
let terrainWireMesh: THREE.Mesh | null = null
let baseGridHelper: THREE.GridHelper | null = null
let patchesGroup: THREE.Group | null = null
let objectsGroup: THREE.Group | null = null
let analysisGroup: THREE.Group | null = null

// Per-assetId parsed GLB scene cache & preset cache (disposed on unmount)
const glbCache = new Map<string, THREE.Group>()
const glbInFlight = new Map<string, Promise<THREE.Group | null>>()
const presetsCache = new Map<string, MaterialPreset[]>()

let objectsRebuildGen = 0
let lastFramedMapId: string | null = null
let isDisposed = false

// ---------------------------------------------------------------------------
// Geo <-> 3D Local Coordinate Correlation
// ---------------------------------------------------------------------------

function geoToLocalXZ(grid: HeightmapGrid, lon: number, lat: number): { x: number; z: number } {
  const lonSpan = Math.max(1e-7, grid.maxLon - grid.minLon)
  const latSpan = Math.max(1e-7, grid.maxLat - grid.minLat)
  const u = (lon - grid.minLon) / lonSpan
  const vNorth = (grid.maxLat - lat) / latSpan
  return {
    x: (u - 0.5) * grid.widthM,
    z: (vNorth - 0.5) * grid.heightM,
  }
}

function localXZToGeo(grid: HeightmapGrid, x: number, z: number): { lon: number; lat: number } {
  const lonSpan = Math.max(1e-7, grid.maxLon - grid.minLon)
  const latSpan = Math.max(1e-7, grid.maxLat - grid.minLat)
  const u = Math.min(1, Math.max(0, x / Math.max(50, grid.widthM) + 0.5))
  const vNorth = Math.min(1, Math.max(0, z / Math.max(50, grid.heightM) + 0.5))
  return {
    lon: grid.minLon + u * lonSpan,
    lat: grid.maxLat - vNorth * latSpan,
  }
}

function sampleLocalYAtXZ(grid: HeightmapGrid, x: number, z: number): number {
  const { lon, lat } = localXZToGeo(grid, x, z)
  return sampleLocalY(grid, lon, lat)
}

function elevationToLocalY(grid: HeightmapGrid, elevM: number): number {
  return (elevM - grid.minElevationM) * verticalExaggeration.value
}

/**
 * Exact barycentric elevation matching THREE.PlaneGeometry quad diagonal split
 * (triangles (00)-(01)-(10) for tx+ty<=1 and (10)-(01)-(11) for tx+ty>1),
 * guaranteeing every 3D tree, building, and bridge sits flush on the rendered terrain mesh.
 */
function sampleTerrainTriangleElevM(grid: HeightmapGrid, lon: number, lat: number): number | null {
  if (grid.cols < 2 || grid.rows < 2 || grid.elevations.length < grid.cols * grid.rows) {
    return null
  }
  const lonSpan = grid.maxLon - grid.minLon
  const latSpan = grid.maxLat - grid.minLat
  if (lonSpan <= 0 || latSpan <= 0) return null

  const u = Math.min(1, Math.max(0, (lon - grid.minLon) / lonSpan))
  const vNorth = Math.min(1, Math.max(0, (grid.maxLat - lat) / latSpan))

  const fx = u * (grid.cols - 1)
  const fy = vNorth * (grid.rows - 1)
  const x0 = Math.min(grid.cols - 2, Math.max(0, Math.floor(fx)))
  const y0 = Math.min(grid.rows - 2, Math.max(0, Math.floor(fy)))
  const tx = fx - x0
  const ty = fy - y0

  const idx00 = y0 * grid.cols + x0
  const idx10 = y0 * grid.cols + (x0 + 1)
  const idx01 = (y0 + 1) * grid.cols + x0
  const idx11 = (y0 + 1) * grid.cols + (x0 + 1)

  const e00 = grid.elevations[idx00] ?? grid.minElevationM
  const e10 = grid.elevations[idx10] ?? grid.minElevationM
  const e01 = grid.elevations[idx01] ?? grid.minElevationM
  const e11 = grid.elevations[idx11] ?? grid.minElevationM

  if (tx + ty <= 1.0) {
    return e00 + tx * (e10 - e00) + ty * (e01 - e00)
  }
  return e11 + (1 - tx) * (e01 - e11) + (1 - ty) * (e10 - e11)
}

function sampleLocalY(grid: HeightmapGrid, lon: number, lat: number, fallbackElevM?: number): number {
  const sampled = sampleTerrainTriangleElevM(grid, lon, lat)
  const elev = sampled ?? fallbackElevM ?? grid.minElevationM
  return elevationToLocalY(grid, elev)
}

// ---------------------------------------------------------------------------
// Disposal Helpers
// ---------------------------------------------------------------------------

function disposeMaterialClean(mat: THREE.Material): void {
  const std = mat as THREE.MeshStandardMaterial
  std.map?.dispose()
  std.normalMap?.dispose()
  std.roughnessMap?.dispose()
  std.metalnessMap?.dispose()
  std.emissiveMap?.dispose()
  std.aoMap?.dispose()
  mat.dispose()
}

function disposeGroupChildren(group: THREE.Group | null, skipSharedGlb = false): void {
  if (!group) return
  while (group.children.length > 0) {
    const child = group.children[0]
    if (!child) break
    group.remove(child)
    child.traverse((obj: THREE.Object3D) => {
      const isSharedGlb = skipSharedGlb && obj.userData?.isClonedGlb === true
      if (obj instanceof THREE.Mesh || obj instanceof THREE.Line || obj instanceof THREE.LineSegments) {
        if (!isSharedGlb) {
          obj.geometry.dispose()
        }
        const mats = Array.isArray(obj.material) ? obj.material : [obj.material]
        for (const m of mats) {
          if (!m) continue
          if (!isSharedGlb || obj.userData?.ownedMaterial === true) {
            disposeMaterialClean(m)
          }
        }
      }
    })
  }
}

function disposeTerrainMeshes(): void {
  if (terrainMesh && scene) {
    scene.remove(terrainMesh)
    terrainMesh.geometry.dispose()
    ;(terrainMesh.material as THREE.Material).dispose()
    terrainMesh = null
  }
  if (terrainWireMesh && scene) {
    scene.remove(terrainWireMesh)
    terrainWireMesh.geometry.dispose()
    ;(terrainWireMesh.material as THREE.Material).dispose()
    terrainWireMesh = null
  }
  if (baseGridHelper && scene) {
    scene.remove(baseGridHelper)
    baseGridHelper.geometry.dispose()
    const m = baseGridHelper.material
    if (Array.isArray(m)) m.forEach((mat) => mat.dispose())
    else m.dispose()
    baseGridHelper = null
  }
}

// ---------------------------------------------------------------------------
// Hypsometric Matte Tactical Palette
// ---------------------------------------------------------------------------

const COLOR_LOW = new THREE.Color('#343c3a')
const COLOR_MID = new THREE.Color('#475049')
const COLOR_HIGH = new THREE.Color('#5f635b')
const COLOR_PEAK = new THREE.Color('#7c7e79')
const tmpColor = new THREE.Color()

function computeHypsometricColor(elev: number, minE: number, maxE: number, contourStep: number): THREE.Color {
  const span = Math.max(1, maxE - minE)
  const t = Math.max(0, Math.min(1, (elev - minE) / span))
  if (t < 0.35) {
    tmpColor.lerpColors(COLOR_LOW, COLOR_MID, t / 0.35)
  } else if (t < 0.72) {
    tmpColor.lerpColors(COLOR_MID, COLOR_HIGH, (t - 0.35) / 0.37)
  } else {
    tmpColor.lerpColors(COLOR_HIGH, COLOR_PEAK, (t - 0.72) / 0.28)
  }

  // Subtle topographic elevation contour band darkening
  if (contourStep > 0) {
    const mod = ((elev % contourStep) + contourStep) % contourStep
    const distToBand = Math.min(mod, contourStep - mod) / contourStep
    if (distToBand < 0.045) {
      tmpColor.multiplyScalar(0.86)
    }
  }
  return tmpColor
}

function chooseContourStep(spanM: number): number {
  if (spanM < 12) return 2
  if (spanM < 45) return 5
  if (spanM < 140) return 10
  if (spanM < 350) return 25
  return 50
}

// ---------------------------------------------------------------------------
// Rebuild Terrain Mesh
// ---------------------------------------------------------------------------

function rebuildTerrain(): void {
  if (!scene) return
  disposeTerrainMeshes()

  const grid = props.heightmap
  if (!grid || grid.cols < 2 || grid.rows < 2 || grid.elevations.length < grid.cols * grid.rows) {
    baseGridHelper = new THREE.GridHelper(400, 20, 0x3b404a, 0x262930)
    scene.add(baseGridHelper)
    return
  }

  const widthM = Math.max(50, grid.widthM)
  const heightM = Math.max(50, grid.heightM)
  const maxExtent = Math.max(widthM, heightM)

  const geo = new THREE.PlaneGeometry(widthM, heightM, grid.cols - 1, grid.rows - 1)
  geo.rotateX(-Math.PI / 2)

  const posAttr = geo.attributes.position
  if (!posAttr) return
  const vertCount = posAttr.count
  const colors = new Float32Array(vertCount * 3)
  const elevSpan = Math.max(1, grid.maxElevationM - grid.minElevationM)
  const contourStep = chooseContourStep(elevSpan)

  for (let i = 0; i < vertCount; i += 1) {
    const elev = grid.elevations[i] ?? grid.minElevationM
    const y = elevationToLocalY(grid, elev)
    posAttr.setY(i, y)

    const c = computeHypsometricColor(elev, grid.minElevationM, grid.maxElevationM, contourStep)
    colors[i * 3] = c.r
    colors[i * 3 + 1] = c.g
    colors[i * 3 + 2] = c.b
  }

  geo.setAttribute('color', new THREE.BufferAttribute(colors, 3))
  geo.computeVertexNormals()

  const mat = new THREE.MeshStandardMaterial({
    vertexColors: false,
    map: bakedTerrainTexture,
    color: new THREE.Color('#ffffff'),
    roughness: 0.94,
    metalness: 0.02,
    side: THREE.DoubleSide,
  })
  mat.customProgramCacheKey = () => 'talos-terrain-detail-clipmap-v1'
  mat.onBeforeCompile = (shader) => {
    shader.uniforms.uDetailMap = detailUniforms.uDetailMap
    shader.uniforms.uHasDetail = detailUniforms.uHasDetail
    shader.uniforms.uDetailUv = detailUniforms.uDetailUv
    shader.fragmentShader = shader.fragmentShader
      .replace(
        '#include <map_pars_fragment>',
        `#include <map_pars_fragment>
        uniform sampler2D uDetailMap;
        uniform float uHasDetail;
        uniform vec4 uDetailUv;`,
      )
      .replace(
        '#include <map_fragment>',
        `#ifdef USE_MAP
          vec4 sampledDiffuseColor = texture2D( map, vMapUv );
          if ( uHasDetail > 0.5 &&
               vMapUv.x >= uDetailUv.x && vMapUv.x <= uDetailUv.z &&
               vMapUv.y >= uDetailUv.y && vMapUv.y <= uDetailUv.w ) {
            vec2 duv = vec2(
              (vMapUv.x - uDetailUv.x) / max(1e-5, uDetailUv.z - uDetailUv.x),
              (vMapUv.y - uDetailUv.y) / max(1e-5, uDetailUv.w - uDetailUv.y)
            );
            sampledDiffuseColor = texture2D( uDetailMap, duv );
          }
          diffuseColor *= sampledDiffuseColor;
        #endif`,
      )
  }

  terrainMesh = new THREE.Mesh(geo, mat)
  terrainMesh.receiveShadow = true
  scene.add(terrainMesh)

  if (showWireframe.value) {
    const wireGeo = geo.clone()
    const wireMat = new THREE.MeshBasicMaterial({
      color: 0x8a92a1,
      wireframe: true,
      transparent: true,
      opacity: 0.16,
    })
    terrainWireMesh = new THREE.Mesh(wireGeo, wireMat)
    terrainWireMesh.position.y = Math.max(0.25, maxExtent * 0.00025)
    scene.add(terrainWireMesh)
  }

  // Update lighting & fog dynamically for current map scale
  scene.fog = new THREE.FogExp2('#16181c', Math.min(0.0005, 0.28 / Math.max(500, maxExtent)))
  if (sunLight) {
    sunLight.position.set(maxExtent * 0.55, maxExtent * 0.85, maxExtent * 0.4)
    const d = maxExtent * 0.65
    sunLight.shadow.camera.left = -d
    sunLight.shadow.camera.right = d
    sunLight.shadow.camera.top = d
    sunLight.shadow.camera.bottom = -d
    sunLight.shadow.camera.near = 1
    sunLight.shadow.camera.far = maxExtent * 3.2
    sunLight.shadow.camera.updateProjectionMatrix()
  }

  if (camera && controls) {
    camera.near = Math.max(0.5, maxExtent * 0.0005)
    camera.far = Math.max(8000, maxExtent * 9)
    camera.updateProjectionMatrix()
    controls.minDistance = Math.max(8, maxExtent * 0.012)
    controls.maxDistance = Math.max(3000, maxExtent * 2.6)
  }

  if (grid.mapId !== lastFramedMapId) {
    lastFramedMapId = grid.mapId
    frameTerrainCamera()
  }
}

// ---------------------------------------------------------------------------
// Rebuild 3D Surface Patches (Polygons & Terrain-Hugging Lines)
// ---------------------------------------------------------------------------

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

function disposeActiveBasemapTexture(): void {
  activeBasemapImage = null
  if (activeBasemapBlobUrl) {
    URL.revokeObjectURL(activeBasemapBlobUrl)
    activeBasemapBlobUrl = null
  }
  activeBasemapKey = null
}

function disposeBakedTerrainTexture(): void {
  if (bakedTerrainTexture) {
    bakedTerrainTexture.dispose()
    bakedTerrainTexture = null
  }
}

function disposeDetailTerrainTexture(): void {
  if (detailTerrainTexture) {
    detailTerrainTexture.dispose()
    detailTerrainTexture = null
  }
  detailUniforms.uDetailMap.value = null
  detailUniforms.uHasDetail.value = 0.0
  lastDetailCenterX = Number.NaN
  lastDetailCenterZ = Number.NaN
  lastDetailWindowM = 0
}

function resolveEffectiveBakeMode(): TerrainBakeMode {
  if (terrainShading.value === 'HYPSOMETRIC') return 'HYPSOMETRIC'
  if (terrainShading.value === 'SOLID' || props.basemapCode === NO_BASEMAP_CODE) return 'SOLID'
  return activeBasemapImage ? 'TEXTURE' : 'SOLID'
}

function rebakeTerrainSurfaceTexture(): void {
  if (!terrainMesh || !props.heightmap) return
  const mode = resolveEffectiveBakeMode()
  const maxTexSize = renderer ? renderer.capabilities.maxTextureSize : 4096
  const anisotropy = renderer ? renderer.capabilities.getMaxAnisotropy() : 4

  const nextTex = bakeTerrainSurfaceTexture({
    grid: props.heightmap,
    patches: props.surfacePatches,
    mode,
    basemapImage: mode === 'TEXTURE' ? activeBasemapImage : null,
    maxTextureSize: maxTexSize,
    anisotropy,
  })

  disposeBakedTerrainTexture()
  disposeDetailTerrainTexture()
  bakedTerrainTexture = nextTex

  const mat = terrainMesh.material as THREE.MeshStandardMaterial
  mat.map = bakedTerrainTexture
  mat.vertexColors = mode === 'HYPSOMETRIC'
  mat.color.set('#ffffff')
  mat.roughness = mode === 'TEXTURE' ? 0.96 : 0.93
  mat.needsUpdate = true
}

/**
 * Dynamically re-bakes a razor-sharp 2048×2048 local detail clipmap around the camera target
 * whenever the user zooms in close, eliminating pixelation on roads, railways, and shorelines.
 */
function maybeUpdateDetailClipmap(nowMs: number): void {
  if (nowMs - lastDetailCheckMs < 220) return
  lastDetailCheckMs = nowMs

  const grid = props.heightmap
  if (!grid || !camera || !controls || !terrainMesh) return

  const maxExtent = Math.max(grid.widthM, grid.heightM, 200)
  const isSoldier = cameraMode.value === 'SOLDIER'
  const camDist = isSoldier ? 130 : camera.position.distanceTo(controls.target)

  // Only needed when zoomed in closer than ~45% of the map extent (always active in soldier eye-level mode)
  if (!isSoldier && camDist > maxExtent * 0.48) {
    if (detailUniforms.uHasDetail.value > 0.5) {
      disposeDetailTerrainTexture()
    }
    return
  }

  const windowM = isSoldier ? 360 : THREE.MathUtils.clamp(camDist * 2.8, 320, maxExtent * 0.65)
  const focusX = isSoldier ? camera.position.x + Math.sin(soldierYaw) * 90 : controls.target.x
  const focusZ = isSoldier ? camera.position.z + Math.cos(soldierYaw) * 90 : controls.target.z
  const cx = THREE.MathUtils.clamp(focusX, -grid.widthM * 0.5, grid.widthM * 0.5)
  const cz = THREE.MathUtils.clamp(focusZ, -grid.heightM * 0.5, grid.heightM * 0.5)

  const moved =
    Number.isNaN(lastDetailCenterX) ||
    Math.hypot(cx - lastDetailCenterX, cz - lastDetailCenterZ) > lastDetailWindowM * 0.18
  const zoomed =
    lastDetailWindowM <= 0 ||
    windowM / lastDetailWindowM > 1.45 ||
    lastDetailWindowM / windowM > 1.45

  if (!moved && !zoomed) return

  const halfW = Math.min(grid.widthM * 0.5, windowM * 0.5)
  const halfH = Math.min(grid.heightM * 0.5, windowM * 0.5)
  const minX = Math.max(-grid.widthM * 0.5, cx - halfW)
  const maxX = Math.min(grid.widthM * 0.5, cx + halfW)
  const minZ = Math.max(-grid.heightM * 0.5, cz - halfH)
  const maxZ = Math.min(grid.heightM * 0.5, cz + halfH)

  if (maxX - minX < 40 || maxZ - minZ < 40) return

  const minU = minX / grid.widthM + 0.5
  const maxU = maxX / grid.widthM + 0.5
  // UV v=1 is North (z = -heightM/2, maxLat), v=0 is South (z = +heightM/2, minLat)
  const minV = 0.5 - maxZ / grid.heightM
  const maxV = 0.5 - minZ / grid.heightM

  const lonSpan = grid.maxLon - grid.minLon
  const latSpan = grid.maxLat - grid.minLat
  const subBounds = {
    minLon: grid.minLon + minU * lonSpan,
    maxLon: grid.minLon + maxU * lonSpan,
    minLat: grid.minLat + minV * latSpan,
    maxLat: grid.minLat + maxV * latSpan,
  }

  const mode = resolveEffectiveBakeMode()
  const maxTexSize = renderer ? renderer.capabilities.maxTextureSize : 4096
  const anisotropy = renderer ? renderer.capabilities.getMaxAnisotropy() : 4

  const nextDetail = bakeTerrainSurfaceTexture({
    grid,
    patches: props.surfacePatches,
    mode,
    basemapImage: mode === 'TEXTURE' ? activeBasemapImage : null,
    maxTextureSize: maxTexSize,
    anisotropy,
    subBounds,
    targetSize: 2048,
  })
  if (!nextDetail) return

  if (detailTerrainTexture) {
    detailTerrainTexture.dispose()
  }
  detailTerrainTexture = nextDetail
  detailUniforms.uDetailMap.value = detailTerrainTexture
  detailUniforms.uDetailUv.value.set(minU, minV, maxU, maxV)
  detailUniforms.uHasDetail.value = 1.0
  lastDetailCenterX = cx
  lastDetailCenterZ = cz
  lastDetailWindowM = windowM
}

async function ensureBasemapTexture(): Promise<void> {
  const mapId = props.terrainMap?.id
  const sourceCode = props.basemapCode || 'esri-satellite'
  if (!mapId || sourceCode === NO_BASEMAP_CODE || terrainShading.value !== 'TEXTURE') {
    rebakeTerrainSurfaceTexture()
    return
  }
  const key = `${mapId}:${sourceCode}`
  if (activeBasemapKey === key && activeBasemapImage) {
    rebakeTerrainSurfaceTexture()
    return
  }

  const gen = ++basemapLoadGen
  try {
    const blobUrl = await gisApi.fetchBasemapTextureBlobUrl(mapId, sourceCode)
    if (isDisposed || gen !== basemapLoadGen) {
      URL.revokeObjectURL(blobUrl)
      return
    }
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image()
      el.onload = () => resolve(el)
      el.onerror = () => reject(new Error('Failed to decode basemap image'))
      el.src = blobUrl
    })
    if (isDisposed || gen !== basemapLoadGen) {
      URL.revokeObjectURL(blobUrl)
      return
    }

    disposeActiveBasemapTexture()
    activeBasemapImage = img
    activeBasemapBlobUrl = blobUrl
    activeBasemapKey = key
    rebakeTerrainSurfaceTexture()
  } catch {
    rebakeTerrainSurfaceTexture()
  }
}

function addPowerLine3D(
  target: THREE.Group,
  grid: HeightmapGrid,
  coords: number[][],
  heightM: number,
): void {
  if (coords.length < 2) return
  const wirePts: THREE.Vector3[] = []
  const postMat = new THREE.MeshStandardMaterial({ color: 0x6f7682, roughness: 0.8, metalness: 0.3 })
  const postGeo = new THREE.CylinderGeometry(0.35, 0.7, heightM, 5)

  for (let i = 0; i < coords.length; i += 1) {
    const pt = coords[i]
    if (!pt || typeof pt[0] !== 'number' || typeof pt[1] !== 'number') continue
    const { x, z } = geoToLocalXZ(grid, pt[0], pt[1])
    const groundY = sampleLocalY(grid, pt[0], pt[1])
    wirePts.push(new THREE.Vector3(x, groundY + heightM, z))

    if (i === 0 || i === coords.length - 1 || i % 3 === 0) {
      const post = new THREE.Mesh(postGeo, postMat)
      post.position.set(x, groundY + heightM / 2 - 0.8, z)
      target.add(post)
    }
  }
  if (wirePts.length >= 2) {
    const geo = new THREE.BufferGeometry().setFromPoints(wirePts)
    const mat = new THREE.LineBasicMaterial({ color: 0xaab2c0, transparent: true, opacity: 0.72 })
    target.add(new THREE.Line(geo, mat))
  }
}

function rebuildSurfacePatches(): void {
  // 1. Bake all flat surface polygons, water bodies, smooth roads, and railways directly onto terrainMesh UV texture
  rebakeTerrainSurfaceTexture()

  if (!patchesGroup) return
  disposeGroupChildren(patchesGroup, false)

  const grid = props.heightmap
  if (!grid) return

  // 2. Build dense, density-driven 3D vegetation (forests, windbreak treelines, orchards, scrub)
  const vegGroup = buildVegetation3DGroup(
    grid,
    props.surfacePatches,
    {
      geoToLocalXZ: (lon, lat) => geoToLocalXZ(grid, lon, lat),
      sampleLocalY: (lon, lat) => sampleLocalY(grid, lon, lat),
    },
    verticalExaggeration.value,
  )
  if (vegGroup) {
    patchesGroup.add(vegGroup)
  }

  // 3. Build true 3D overhead power lines (elevated wires + pylons)
  const pylonHeight = 14 * Math.max(1.0, Math.min(1.4, verticalExaggeration.value))
  for (const patch of props.surfacePatches) {
    if (patch.surfaceType !== 'POWER_LINE') continue
    const geoms = extractGeometries(patch.geojson)
    for (const geom of geoms) {
      if (geom.type === 'LineString') {
        addPowerLine3D(patchesGroup, grid, geom.coordinates, pylonHeight)
      } else if (geom.type === 'MultiLineString') {
        for (const line of geom.coordinates) {
          addPowerLine3D(patchesGroup, grid, line, pylonHeight)
        }
      }
    }
  }
}

// ---------------------------------------------------------------------------
// Rebuild 3D Map Objects (Cached .glb Models + Matte Procedural Geometry)
// ---------------------------------------------------------------------------

async function loadCachedGlb(asset: ModelAsset): Promise<THREE.Group | null> {
  const cached = glbCache.get(asset.id)
  if (cached) return cached

  const existingPromise = glbInFlight.get(asset.id)
  if (existingPromise) return existingPromise

  const promise = (async (): Promise<THREE.Group | null> => {
    try {
      const buffer = await fetchAuthorizedArrayBuffer(asset.fileUrl)
      if (isDisposed) return null
      const loader = new GLTFLoader()
      if (dracoLoader) loader.setDRACOLoader(dracoLoader)
      const gltf = await new Promise<GLTF>((resolve, reject) => {
        loader.parse(
          buffer,
          '',
          (parsed: GLTF) => resolve(parsed),
          (err: unknown) => reject(err instanceof Error ? err : new Error(String(err))),
        )
      })
      if (isDisposed) {
        gltf.scene.traverse((obj: THREE.Object3D) => {
          if (obj instanceof THREE.Mesh) obj.geometry.dispose()
        })
        return null
      }
      const root = new THREE.Group()
      root.add(gltf.scene)
      root.scale.setScalar(asset.scale || 1)
      root.rotation.y = THREE.MathUtils.degToRad(asset.rotationOffsetDeg || 0)
      root.position.y = asset.pivotY || 0
      glbCache.set(asset.id, root)
      return root
    } catch {
      return null
    } finally {
      glbInFlight.delete(asset.id)
    }
  })()

  glbInFlight.set(asset.id, promise)
  return promise
}

async function resolvePresetTintHex(
  assetId: string,
  materialPresetId: string | null,
): Promise<string | null> {
  if (!materialPresetId) return null
  let list = presetsCache.get(assetId)
  if (!list) {
    try {
      list = await assetsApi.listPresets(assetId)
      presetsCache.set(assetId, list)
    } catch {
      return null
    }
  }
  const preset = list.find((p) => p.id === materialPresetId)
  if (!preset) return null
  for (const ov of Object.values(preset.slotOverrides)) {
    if (ov?.colorHex) return ov.colorHex
  }
  return null
}

function buildProceduralObjectMesh(
  category: MapObjectCategory | undefined,
  w: number,
  h: number,
  l: number,
  fillHex: string,
): THREE.Group {
  const group = new THREE.Group()
  const baseColor = new THREE.Color(fillHex || '#5a606b')
  const mainMat = new THREE.MeshStandardMaterial({
    color: baseColor,
    roughness: 0.85,
    metalness: 0.08,
  })

  if (category === 'OBSERVATION_TOWER' || category === 'POWER_LINE') {
    const legH = Math.max(4, h * 0.78)
    const shaftGeo = new THREE.CylinderGeometry(Math.max(0.6, w * 0.14), Math.max(1.1, w * 0.28), legH, 6)
    const shaft = new THREE.Mesh(shaftGeo, mainMat)
    shaft.position.y = legH / 2
    shaft.castShadow = true
    group.add(shaft)

    const cabH = Math.max(2, h * 0.24)
    const cabGeo = new THREE.BoxGeometry(Math.max(2.5, w * 0.65), cabH, Math.max(2.5, l * 0.65))
    const cabMat = new THREE.MeshStandardMaterial({
      color: baseColor.clone().offsetHSL(0, 0, 0.08),
      roughness: 0.78,
      metalness: 0.12,
    })
    const cab = new THREE.Mesh(cabGeo, cabMat)
    cab.position.y = legH + cabH / 2
    cab.castShadow = true
    group.add(cab)
    return group
  }

  if (category === 'TREE_FOREST') {
    const trunkH = Math.max(1.5, h * 0.3)
    const trunkGeo = new THREE.CylinderGeometry(0.35, 0.5, trunkH, 6)
    const trunkMat = new THREE.MeshStandardMaterial({ color: 0x4f4338, roughness: 0.95 })
    const trunk = new THREE.Mesh(trunkGeo, trunkMat)
    trunk.position.y = trunkH / 2
    group.add(trunk)

    const crownH = Math.max(3, h * 0.75)
    const crownGeo = new THREE.ConeGeometry(Math.max(2, Math.min(w, l) * 0.52), crownH, 7)
    const crownMat = new THREE.MeshStandardMaterial({ color: 0x3f5442, roughness: 0.92 })
    const crown = new THREE.Mesh(crownGeo, crownMat)
    crown.position.y = trunkH + crownH * 0.45
    crown.castShadow = true
    group.add(crown)
    return group
  }

  if (category === 'BRIDGE') {
    const deckH = Math.max(1.2, Math.min(3, h * 0.4))
    const deckGeo = new THREE.BoxGeometry(w, deckH, l)
    const deck = new THREE.Mesh(deckGeo, mainMat)
    deck.position.y = Math.max(deckH / 2, h * 0.5)
    deck.castShadow = true
    deck.receiveShadow = true
    group.add(deck)
    return group
  }

  if (category === 'FORTIFICATION') {
    const bunkerGeo = new THREE.CylinderGeometry(
      Math.max(1.8, w * 0.38),
      Math.max(2.4, w * 0.55),
      Math.max(1.6, h),
      6,
    )
    const bunker = new THREE.Mesh(bunkerGeo, mainMat)
    bunker.position.y = Math.max(1.6, h) / 2
    bunker.castShadow = true
    group.add(bunker)
    return group
  }

  if (category === 'CHECKPOINT') {
    const boothGeo = new THREE.BoxGeometry(Math.max(3, w * 0.45), Math.max(2.8, h), Math.max(3, l * 0.45))
    const booth = new THREE.Mesh(boothGeo, mainMat)
    booth.position.set(-w * 0.2, Math.max(2.8, h) / 2, 0)
    booth.castShadow = true
    group.add(booth)

    const barGeo = new THREE.BoxGeometry(Math.max(4, w * 0.65), 0.35, 0.35)
    const barMat = new THREE.MeshStandardMaterial({ color: 0xa6895a, roughness: 0.8 })
    const bar = new THREE.Mesh(barGeo, barMat)
    bar.position.set(w * 0.2, 1.3, 0)
    group.add(bar)
    return group
  }

  // Default architectural block (BUILDING, PROP, OTHER)
  const boxGeo = new THREE.BoxGeometry(w, h, l)
  const mesh = new THREE.Mesh(boxGeo, mainMat)
  mesh.position.y = h / 2
  mesh.castShadow = true
  mesh.receiveShadow = true
  group.add(mesh)
  return group
}

function buildExtrudedFootprintMesh(
  grid: HeightmapGrid,
  obj: MapObject,
  heightM: number,
  fillHex: string,
): THREE.Mesh | null {
  if (!obj.footprintGeojson) return null
  const geoms = extractGeometries(obj.footprintGeojson)
  const polyGeom = geoms.find((g) => g.type === 'Polygon')
  if (!polyGeom || polyGeom.type !== 'Polygon') return null
  const ring = polyGeom.coordinates[0]
  if (!ring || ring.length < 3) return null

  const origin = geoToLocalXZ(grid, obj.lon, obj.lat)
  const pts: THREE.Vector2[] = []
  for (const pt of ring) {
    const lon = pt[0]
    const lat = pt[1]
    if (typeof lon !== 'number' || typeof lat !== 'number') continue
    const local = geoToLocalXZ(grid, lon, lat)
    pts.push(new THREE.Vector2(local.x - origin.x, -(local.z - origin.z)))
  }
  if (pts.length < 3) return null

  try {
    const shape = new THREE.Shape(pts)
    const extrudeGeo = new THREE.ExtrudeGeometry(shape, {
      depth: heightM,
      bevelEnabled: false,
    })
    extrudeGeo.rotateX(-Math.PI / 2)
    const mat = new THREE.MeshStandardMaterial({
      color: new THREE.Color(fillHex || '#9aa2b0'),
      roughness: 0.82,
      metalness: 0.08,
    })
    const mesh = new THREE.Mesh(extrudeGeo, mat)
    mesh.castShadow = true
    mesh.receiveShadow = true
    return mesh
  } catch {
    return null
  }
}

interface FootprintRing {
  ring: Array<[number, number]>
  originX: number
  originZ: number
  groundMinY: number
  groundMaxY: number
}

/** Footprint polygon in local metres (x = east, y = north) relative to the object origin + terrain range under it. */
function buildFootprintRing(grid: HeightmapGrid, obj: MapObject): FootprintRing | null {
  if (!obj.footprintGeojson) return null
  const polyGeom = extractGeometries(obj.footprintGeojson).find((g) => g.type === 'Polygon')
  if (!polyGeom || polyGeom.type !== 'Polygon') return null
  const raw = polyGeom.coordinates[0]
  if (!raw || raw.length < 4) return null

  const origin = geoToLocalXZ(grid, obj.lon, obj.lat)
  const ring: Array<[number, number]> = []
  let minY = Infinity
  let maxY = -Infinity
  const sampleStep = Math.max(1, Math.floor(raw.length / 12))
  raw.forEach((pt, idx) => {
    const lon = pt[0]
    const lat = pt[1]
    if (typeof lon !== 'number' || typeof lat !== 'number') return
    const local = geoToLocalXZ(grid, lon, lat)
    ring.push([local.x - origin.x, -(local.z - origin.z)])
    if (idx % sampleStep === 0) {
      const y = sampleLocalY(grid, lon, lat, obj.elevationM)
      if (y < minY) minY = y
      if (y > maxY) maxY = y
    }
  })
  if (ring.length < 4 || !Number.isFinite(minY)) return null
  return { ring, originX: origin.x, originZ: origin.z, groundMinY: minY, groundMaxY: maxY }
}

/** Scales a library .glb to the oriented footprint rectangle of an OSM building. */
function fitGlbToFootprint(
  model: THREE.Object3D,
  box: OrientedBox,
  totalHeightM: number | null,
): THREE.Object3D | null {
  const bounds = new THREE.Box3().setFromObject(model)
  const size = bounds.getSize(new THREE.Vector3())
  if (size.x < 1e-3 || size.y < 1e-3 || size.z < 1e-3) return null
  const center = bounds.getCenter(new THREE.Vector3())
  const longIsX = size.x >= size.z
  const sx = (longIsX ? 2 * box.a : 2 * box.b) / size.x
  const sz = (longIsX ? 2 * box.b : 2 * box.a) / size.z
  const sy =
    totalHeightM !== null
      ? totalHeightM / size.y
      : THREE.MathUtils.clamp((sx + sz) / 2, 0.7, 1.5)
  model.position.set(-center.x, -bounds.min.y, -center.z)
  const scaler = new THREE.Group()
  scaler.add(model)
  scaler.scale.set(sx, sy, sz)
  const pivot = new THREE.Group()
  pivot.add(scaler)
  pivot.rotation.y = longIsX ? box.theta : box.theta + Math.PI / 2
  pivot.position.set(box.cx, 0, -box.cy)
  return pivot
}

/**
 * Full 3D bridge along its real OSM LineString span (deck + girder + side parapets + support piers).
 */
function buildBridge3DMesh(
  grid: HeightmapGrid,
  obj: MapObject,
  widthM: number,
  fallbackLengthM: number,
): THREE.Group {
  const group = new THREE.Group()
  const origin = geoToLocalXZ(grid, obj.lon, obj.lat)
  const originY = sampleLocalY(grid, obj.lon, obj.lat, obj.elevationM)

  const lineCoords: Array<{ x: number; z: number; groundY: number }> = []
  if (obj.footprintGeojson) {
    const lineGeom = extractGeometries(obj.footprintGeojson).find(
      (g) => g.type === 'LineString' || g.type === 'MultiLineString',
    )
    const rawPts =
      lineGeom?.type === 'LineString'
        ? lineGeom.coordinates
        : lineGeom?.type === 'MultiLineString'
          ? (lineGeom.coordinates[0] ?? [])
          : []
    for (const pt of rawPts) {
      if (typeof pt[0] === 'number' && typeof pt[1] === 'number') {
        const local = geoToLocalXZ(grid, pt[0], pt[1])
        const gy = sampleLocalY(grid, pt[0], pt[1], obj.elevationM) - originY
        lineCoords.push({ x: local.x - origin.x, z: local.z - origin.z, groundY: gy })
      }
    }
  }

  if (lineCoords.length < 2) {
    const half = Math.max(8, fallbackLengthM) / 2
    const rad = THREE.MathUtils.degToRad(obj.rotationDeg || 0)
    const dx = Math.sin(rad) * half
    const dz = -Math.cos(rad) * half
    lineCoords.push({ x: -dx, z: -dz, groundY: 0 }, { x: dx, z: dz, groundY: 0 })
  }

  const bridgeType =
    typeof obj.overrideProps.bridgeType === 'string'
      ? obj.overrideProps.bridgeType
      : typeof obj.overrideProps.railway === 'string'
        ? 'RAILWAY'
        : 'ROAD'

  const effectiveW = Math.max(2.6, widthM)
  const deckThickness = 1.0
  const parapetH = 0.95
  const clearanceM = 3.0

  const startY = lineCoords[0]?.groundY ?? 0
  const endY = lineCoords[lineCoords.length - 1]?.groundY ?? 0
  let minGround = Math.min(startY, endY)
  for (const p of lineCoords) {
    if (p.groundY < minGround) minGround = p.groundY
  }
  const deckBaseY = Math.max(Math.max(startY, endY) + 0.9, minGround + clearanceM)

  const deckMat = new THREE.MeshStandardMaterial({
    color: new THREE.Color(
      bridgeType === 'RAILWAY' ? '#3d4149' : bridgeType === 'FOOT' ? '#857761' : '#6c737f',
    ),
    roughness: 0.85,
    metalness: 0.08,
  })
  const parapetMat = new THREE.MeshStandardMaterial({
    color: new THREE.Color('#b4bbc6'),
    roughness: 0.72,
    metalness: 0.18,
  })
  const pierMat = new THREE.MeshStandardMaterial({
    color: new THREE.Color('#5a5f68'),
    roughness: 0.9,
    metalness: 0.05,
  })

  for (let i = 0; i < lineCoords.length - 1; i += 1) {
    const a = lineCoords[i]
    const b = lineCoords[i + 1]
    if (!a || !b) continue
    const dx = b.x - a.x
    const dz = b.z - a.z
    const segLen = Math.hypot(dx, dz)
    if (segLen < 0.5) continue

    const mx = (a.x + b.x) / 2
    const mz = (a.z + b.z) / 2
    const yaw = -Math.atan2(dz, dx)

    const spanGroup = new THREE.Group()
    spanGroup.position.set(mx, deckBaseY, mz)
    spanGroup.rotation.y = yaw

    const deckGeo = new THREE.BoxGeometry(segLen + 0.8, deckThickness, effectiveW)
    const deckMesh = new THREE.Mesh(deckGeo, deckMat)
    deckMesh.castShadow = true
    deckMesh.receiveShadow = true
    spanGroup.add(deckMesh)

    // Side concrete/steel parapets
    const parapetW = Math.max(0.45, effectiveW * 0.08)
    for (const side of [-1, 1]) {
      const pGeo = new THREE.BoxGeometry(segLen + 0.8, parapetH, parapetW)
      const pMesh = new THREE.Mesh(pGeo, parapetMat)
      pMesh.position.set(0, deckThickness / 2 + parapetH / 2, side * (effectiveW / 2 - parapetW / 2))
      pMesh.castShadow = true
      spanGroup.add(pMesh)
    }

    // Dual steel rails on railway bridges
    if (bridgeType === 'RAILWAY') {
      const railMat = new THREE.MeshStandardMaterial({ color: 0xcfd5de, roughness: 0.45, metalness: 0.65 })
      for (const side of [-1, 1]) {
        const rGeo = new THREE.BoxGeometry(segLen + 0.8, 0.35, 0.28)
        const rMesh = new THREE.Mesh(rGeo, railMat)
        rMesh.position.set(0, deckThickness / 2 + 0.2, side * (effectiveW * 0.2))
        spanGroup.add(rMesh)
      }
    }

    group.add(spanGroup)

    // Support piers extending down to the riverbed/terrain
    const pierCount = Math.max(2, Math.min(6, Math.ceil(segLen / 28) + 1))
    for (let p = 0; p < pierCount; p += 1) {
      const t = pierCount === 1 ? 0.5 : p / (pierCount - 1)
      const px = a.x + dx * t
      const pz = a.z + dz * t
      const gy = a.groundY + (b.groundY - a.groundY) * t - 2.0
      const pierH = Math.max(2.5, deckBaseY - deckThickness / 2 - gy)
      const pierGeo = new THREE.BoxGeometry(Math.max(1.4, effectiveW * 0.18), pierH, effectiveW * 0.78)
      const pierMesh = new THREE.Mesh(pierGeo, pierMat)
      pierMesh.position.set(px, gy + pierH / 2, pz)
      pierMesh.rotation.y = yaw
      pierMesh.castShadow = true
      group.add(pierMesh)
    }
  }

  return group
}

async function rebuildMapObjects(): Promise<void> {
  if (!objectsGroup) return
  const gen = ++objectsRebuildGen
  disposeGroupChildren(objectsGroup, true)

  const grid = props.heightmap
  if (!grid) return

  const maxExtent = Math.max(grid.widthM, grid.heightM, 200)
  const minVisualScale = 1.0
  const heightBoost = 1.0
  const buildingBatch = new BuildingBatch()

  // Resolve required GLBs in parallel (deduplicated via glbCache/glbInFlight)
  const assetIdsToLoad = new Set<string>()
  for (const obj of props.mapObjects) {
    const tpl = obj.templateId ? props.templatesById.get(obj.templateId) : undefined
    const assetId = obj.overrideAssetId ?? tpl?.defaultAssetId ?? null
    if (assetId && props.modelsById.has(assetId)) {
      assetIdsToLoad.add(assetId)
    }
  }

  await Promise.all(
    Array.from(assetIdsToLoad).map((id) => {
      const asset = props.modelsById.get(id)
      return asset ? loadCachedGlb(asset) : Promise.resolve(null)
    }),
  )

  if (gen !== objectsRebuildGen || isDisposed || !objectsGroup) return

  for (const obj of props.mapObjects) {
    const tpl = obj.templateId ? props.templatesById.get(obj.templateId) : undefined
    const { x, z } = geoToLocalXZ(grid, obj.lon, obj.lat)
    const y = sampleLocalY(grid, obj.lon, obj.lat, obj.elevationM)

    const holder = new THREE.Group()
    holder.position.set(x, y, z)
    holder.rotation.y = -THREE.MathUtils.degToRad(obj.rotationDeg || 0)

    const instScale = Math.max(0.25, obj.scale || 1) * minVisualScale
    const w =
      typeof obj.overrideProps.widthM === 'number'
        ? obj.overrideProps.widthM
        : (tpl?.physics.widthM ?? 8)
    const l =
      typeof obj.overrideProps.lengthM === 'number'
        ? obj.overrideProps.lengthM
        : (tpl?.physics.lengthM ?? 10)
    const h =
      typeof obj.overrideProps.heightM === 'number'
        ? obj.overrideProps.heightM
        : (tpl?.physics.heightM ?? 7)

    const effectiveAssetId = obj.overrideAssetId ?? tpl?.defaultAssetId ?? null
    const cachedGlb = effectiveAssetId ? glbCache.get(effectiveAssetId) : undefined
    const isBuilding = tpl?.category === 'BUILDING'
    const footprintRing = isBuilding ? buildFootprintRing(grid, obj) : null

    if (cachedGlb && effectiveAssetId) {
      const cloned = cachedGlb.clone(true)
      const effectiveMatId = obj.overrideMaterialId ?? tpl?.defaultMaterialId ?? null
      const tintHex = await resolvePresetTintHex(effectiveAssetId, effectiveMatId)
      if (gen !== objectsRebuildGen || isDisposed || !objectsGroup) return

      cloned.traverse((child: THREE.Object3D) => {
        child.userData = { ...child.userData, isClonedGlb: true }
        if (child instanceof THREE.Mesh) {
          child.castShadow = true
          child.receiveShadow = true
          if (tintHex && !Array.isArray(child.material)) {
            const tinted = child.material.clone()
            if ('color' in tinted && tinted.color instanceof THREE.Color) {
              tinted.color.set(tintHex)
            }
            child.material = tinted
            child.userData = { ...child.userData, isClonedGlb: true, ownedMaterial: true }
          }
        }
      })
      const footprintBox = footprintRing ? minAreaRect(footprintRing.ring) : null
      const fitted =
        footprintRing && footprintBox && footprintBox.b >= 1.0
          ? fitGlbToFootprint(
              cloned,
              footprintBox,
              typeof obj.overrideProps.heightM === 'number' ? obj.overrideProps.heightM * heightBoost : null,
            )
          : null
      if (fitted && footprintRing) {
        // Library model stretched to the real OSM footprint, sitting on the lowest terrain point under it
        fitted.position.y = footprintRing.groundMinY - y - 0.3
        holder.add(fitted)
      } else {
        cloned.scale.multiplyScalar(instScale)
        holder.add(cloned)
      }
    } else if (
      footprintRing &&
      buildingBatch.add({
        ring: footprintRing.ring,
        originX: footprintRing.originX,
        originZ: footprintRing.originZ,
        groundMinY: footprintRing.groundMinY,
        groundMaxY: footprintRing.groundMaxY,
        seedKey: obj.osmId ?? obj.id,
        props: obj.overrideProps,
        templateCode: tpl?.code ?? null,
        heightBoost,
      })
    ) {
      // Procedural building (walls + facade windows + pitched roof) merged into shared meshes
    } else if (tpl?.category === 'BRIDGE') {
      // Full 3D bridge along its real LineString span (without extra holder Y-rotation since LineString is world-oriented)
      holder.rotation.y = 0
      const bridgeMesh = buildBridge3DMesh(grid, obj, w, l)
      holder.add(bridgeMesh)
    } else {
      const footprintMesh = buildExtrudedFootprintMesh(
        grid,
        obj,
        Math.max(2.8, h * (maxExtent > 15_000 ? 1.6 : 1.0)),
        tpl?.vectorStyle.fillColor ?? '#9ca3af',
      )
      if (footprintMesh) {
        holder.add(footprintMesh)
      } else {
        const procedural = buildProceduralObjectMesh(
          tpl?.category,
          Math.max(2, w * instScale),
          Math.max(1.5, h * instScale),
          Math.max(2, l * instScale),
          tpl?.vectorStyle.fillColor ?? '#8b93a1',
        )
        holder.add(procedural)
      }
    }

    // Subtle matte steel-blue selection ring for selected object
    if (obj.id === props.selectedObjectId) {
      const ringRadius = Math.max(w, l, 8) * instScale * 0.72
      const ringGeo = new THREE.RingGeometry(ringRadius * 0.85, ringRadius, 32)
      ringGeo.rotateX(-Math.PI / 2)
      const ringMat = new THREE.MeshBasicMaterial({
        color: 0x8fb4db,
        side: THREE.DoubleSide,
      })
      const ring = new THREE.Mesh(ringGeo, ringMat)
      ring.position.y = Math.max(0.6, maxExtent * 0.0008)
      holder.add(ring)
    }

    if (holder.children.length > 0) {
      objectsGroup.add(holder)
    }
  }

  const buildingsGroup = buildingBatch.build()
  if (buildingsGroup && gen === objectsRebuildGen && !isDisposed && objectsGroup) {
    objectsGroup.add(buildingsGroup)
  } else if (buildingsGroup) {
    disposeGroupChildren(buildingsGroup, false)
  }
}

// ---------------------------------------------------------------------------
// Rebuild 3D Analysis Overlays (LOS Ray + Blocking Pin + A* Path Ribbon)
// ---------------------------------------------------------------------------

function rebuildAnalysisOverlays(): void {
  if (!analysisGroup) return
  disposeGroupChildren(analysisGroup, false)

  const grid = props.heightmap
  if (!grid) return
  const maxExtent = Math.max(grid.widthM, grid.heightM, 200)
  const markerRadius = Math.max(4, maxExtent * 0.0045)

  // 3D LOS Ray
  const los = props.losResult
  if (los && los.profile.length >= 2) {
    const rayPts: THREE.Vector3[] = []
    for (const s of los.profile) {
      const { x, z } = geoToLocalXZ(grid, s.lon, s.lat)
      const y = elevationToLocalY(grid, s.rayHeightM) + 0.5
      rayPts.push(new THREE.Vector3(x, y, z))
    }
    const rayGeo = new THREE.BufferGeometry().setFromPoints(rayPts)
    const rayMat = new THREE.LineBasicMaterial({
      color: los.visible ? 0x6ea884 : 0xc26e6e,
    })
    analysisGroup.add(new THREE.Line(rayGeo, rayMat))

    // Start & end spheres
    const first = rayPts[0]
    const last = rayPts[rayPts.length - 1]
    for (const ep of [first, last]) {
      if (!ep) continue
      const spGeo = new THREE.SphereGeometry(markerRadius * 0.85, 14, 10)
      const spMat = new THREE.MeshBasicMaterial({ color: 0xe2e5ea })
      const sp = new THREE.Mesh(spGeo, spMat)
      sp.position.copy(ep)
      analysisGroup.add(sp)
    }

    // Blocking pin if blocked
    if (!los.visible && los.blockingPoint) {
      const bp = los.blockingPoint
      const { x, z } = geoToLocalXZ(grid, bp.lon, bp.lat)
      const y = elevationToLocalY(grid, bp.elevationM) + markerRadius
      const pinGeo = new THREE.SphereGeometry(markerRadius * 1.15, 16, 12)
      const pinMat = new THREE.MeshBasicMaterial({ color: 0xc26e6e })
      const pin = new THREE.Mesh(pinGeo, pinMat)
      pin.position.set(x, y, z)
      analysisGroup.add(pin)
    }
  }

  // 3D A* Path Line (follows exact terrain surface triangles smoothly)
  const path = props.pathResult
  if (path && path.waypoints.length >= 2) {
    const pts: THREE.Vector3[] = []
    for (const w of path.waypoints) {
      const { x, z } = geoToLocalXZ(grid, w.lon, w.lat)
      const y = sampleLocalY(grid, w.lon, w.lat, w.elevationM) + 2.2
      pts.push(new THREE.Vector3(x, y, z))
    }
    if (pts.length >= 2) {
      const curve = new THREE.CatmullRomCurve3(pts)
      const tubeRadius = Math.max(1.8, Math.min(6, maxExtent * 0.0005))
      const tubeGeo = new THREE.TubeGeometry(curve, Math.min(240, pts.length * 4), tubeRadius, 6, false)
      const tubeMat = new THREE.MeshBasicMaterial({ color: 0x7aa2cc, transparent: true, opacity: 0.9 })
      analysisGroup.add(new THREE.Mesh(tubeGeo, tubeMat))
    }
  }
}

// ---------------------------------------------------------------------------
// Camera Controls & Framing
// ---------------------------------------------------------------------------

function frameTerrainCamera(): void {
  if (cameraMode.value === 'SOLDIER') {
    setCameraMode('ORBIT')
  }
  if (!camera || !controls) return
  const grid = props.heightmap
  if (!grid) {
    controls.target.set(0, 0, 0)
    camera.position.set(220, 160, 220)
    controls.update()
    return
  }
  const maxExtent = Math.max(grid.widthM, grid.heightM, 200)
  const midElevY = elevationToLocalY(grid, (grid.minElevationM + grid.maxElevationM) / 2)
  controls.target.set(0, midElevY, 0)
  camera.position.set(maxExtent * 0.52, midElevY + maxExtent * 0.44, maxExtent * 0.62)
  controls.update()
}

function focusObjectIn3D(obj: MapObject): void {
  if (!camera || !controls || !props.heightmap) return
  const { x, z } = geoToLocalXZ(props.heightmap, obj.lon, obj.lat)
  const y = sampleLocalY(props.heightmap, obj.lon, obj.lat, obj.elevationM)
  const maxExtent = Math.max(props.heightmap.widthM, props.heightmap.heightM, 200)
  const dist = Math.max(45, Math.min(350, maxExtent * 0.08))
  controls.target.set(x, y + 6, z)
  camera.position.set(x + dist * 0.7, y + dist * 0.55, z + dist * 0.75)
  controls.update()
}

defineExpose({
  frameTerrainCamera,
  focusObjectIn3D,
})

// ---------------------------------------------------------------------------
// Three.js Init & Animation Loop
// ---------------------------------------------------------------------------

function handleResize(): void {
  const host = containerRef.value
  if (!host || !renderer || !camera) return
  const w = Math.max(1, host.clientWidth)
  const h = Math.max(1, host.clientHeight)
  camera.aspect = w / h
  camera.updateProjectionMatrix()
  renderer.setSize(w, h)
}

function applySoldierLookDirection(): void {
  if (!camera || !controls) return
  const cosP = Math.cos(soldierPitch)
  const dirX = Math.sin(soldierYaw) * cosP
  const dirY = Math.sin(soldierPitch)
  const dirZ = Math.cos(soldierYaw) * cosP
  controls.target.set(
    camera.position.x + dirX * 40,
    camera.position.y + dirY * 40,
    camera.position.z + dirZ * 40,
  )
  camera.lookAt(controls.target)
}

function setCameraMode(nextMode: 'ORBIT' | 'SOLDIER'): void {
  if (cameraMode.value === nextMode) return
  cameraMode.value = nextMode
  if (!camera || !controls || !scene) return

  const grid = props.heightmap
  if (nextMode === 'SOLDIER') {
    savedOrbitVerticalExag = verticalExaggeration.value
    if (verticalExaggeration.value !== 1) {
      verticalExaggeration.value = 1
    }

    // Place soldier at current orbit look-at target on the ground, facing current camera heading
    camera.getWorldDirection(tmpForward)
    soldierYaw = Math.atan2(tmpForward.x, tmpForward.z)
    soldierPitch = -0.02
    soldierZoom.value = 1

    const sx = grid
      ? THREE.MathUtils.clamp(controls.target.x, -grid.widthM * 0.49, grid.widthM * 0.49)
      : controls.target.x
    const sz = grid
      ? THREE.MathUtils.clamp(controls.target.z, -grid.heightM * 0.49, grid.heightM * 0.49)
      : controls.target.z
    const sy = (grid ? sampleLocalYAtXZ(grid, sx, sz) : 0) + SOLDIER_EYE_HEIGHT_M

    controls.enabled = false
    camera.near = 0.25
    camera.fov = SOLDIER_BASE_FOV
    camera.updateProjectionMatrix()
    camera.position.set(sx, sy, sz)
    applySoldierLookDirection()

    scene.background = new THREE.Color('#252c35')
    scene.fog = new THREE.FogExp2('#252c35', 0.00018)
    lastDetailWindowM = 0
  } else {
    // Return to orbit camera slightly behind & above soldier's current spot
    const sx = camera.position.x
    const sz = camera.position.z
    if (verticalExaggeration.value !== savedOrbitVerticalExag) {
      verticalExaggeration.value = savedOrbitVerticalExag
    }
    const groundY = grid ? sampleLocalYAtXZ(grid, sx, sz) : 0
    controls.enabled = true
    camera.near = 1
    camera.fov = ORBIT_BASE_FOV
    camera.updateProjectionMatrix()
    soldierZoom.value = 1

    controls.target.set(sx, groundY + 4, sz)
    camera.position.set(
      sx - Math.sin(soldierYaw) * 180,
      groundY + 120,
      sz - Math.cos(soldierYaw) * 180,
    )
    controls.update()

    scene.background = new THREE.Color('#16181c')
    scene.fog = null
    lastDetailWindowM = 0
  }
}

function onCanvasPointerDown(ev: PointerEvent): void {
  if (cameraMode.value !== 'SOLDIER') return
  if (ev.button !== 0 && ev.button !== 2) return
  isSoldierDragging = true
  lastPointerX = ev.clientX
  lastPointerY = ev.clientY
}

function onCanvasPointerMove(ev: PointerEvent): void {
  if (!isSoldierDragging || cameraMode.value !== 'SOLDIER') return
  const dx = ev.clientX - lastPointerX
  const dy = ev.clientY - lastPointerY
  lastPointerX = ev.clientX
  lastPointerY = ev.clientY

  const sens = 0.0038 / Math.max(1, soldierZoom.value)
  soldierYaw -= dx * sens
  soldierPitch = THREE.MathUtils.clamp(soldierPitch - dy * sens, -1.15, 1.15)
  applySoldierLookDirection()
}

function onCanvasPointerUp(): void {
  isSoldierDragging = false
}

function onCanvasWheel(ev: WheelEvent): void {
  if (cameraMode.value !== 'SOLDIER' || !camera) return
  ev.preventDefault()
  const dir = ev.deltaY < 0 ? 1 : -1
  const next = THREE.MathUtils.clamp(
    Math.round((soldierZoom.value + dir * 0.5) * 2) / 2,
    1,
    8,
  )
  soldierZoom.value = next
  camera.fov = THREE.MathUtils.clamp(SOLDIER_BASE_FOV / next, 7.5, SOLDIER_BASE_FOV)
  camera.updateProjectionMatrix()
}

function isTextInputFocused(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false
  const tag = target.tagName
  return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || target.isContentEditable
}

function onKeyDown(ev: KeyboardEvent): void {
  if (isTextInputFocused(ev.target)) return
  if (ev.code === 'Escape' && cameraMode.value === 'SOLDIER') {
    setCameraMode('ORBIT')
    return
  }
  const code = ev.code
  if (
    code === 'ArrowUp' ||
    code === 'ArrowDown' ||
    code === 'ArrowLeft' ||
    code === 'ArrowRight' ||
    code === 'KeyW' ||
    code === 'KeyS' ||
    code === 'KeyA' ||
    code === 'KeyD' ||
    code === 'KeyQ' ||
    code === 'KeyE' ||
    code === 'PageUp' ||
    code === 'PageDown' ||
    code === 'ShiftLeft' ||
    code === 'ShiftRight' ||
    code === 'AltLeft' ||
    code === 'AltRight'
  ) {
    if (
      code === 'ArrowUp' ||
      code === 'ArrowDown' ||
      code === 'ArrowLeft' ||
      code === 'ArrowRight' ||
      code === 'PageUp' ||
      code === 'PageDown'
    ) {
      ev.preventDefault()
    }
    pressedKeys.add(code)
  }
}

function onKeyUp(ev: KeyboardEvent): void {
  pressedKeys.delete(ev.code)
}

function onWindowBlur(): void {
  pressedKeys.clear()
  isSoldierDragging = false
}

function applyKeyboardNavigation(dtSec: number): void {
  if (!camera || !controls) return
  const grid = props.heightmap

  if (cameraMode.value === 'SOLDIER') {
    // Keep eye pinned exactly at 1.75m above terrain even when standing still after terrain rebuild
    const forwardInput =
      (pressedKeys.has('ArrowUp') || pressedKeys.has('KeyW') ? 1 : 0) -
      (pressedKeys.has('ArrowDown') || pressedKeys.has('KeyS') ? 1 : 0)
    const rightInput =
      (pressedKeys.has('ArrowRight') || pressedKeys.has('KeyD') ? 1 : 0) -
      (pressedKeys.has('ArrowLeft') || pressedKeys.has('KeyA') ? 1 : 0)
    const turnInput =
      (pressedKeys.has('KeyQ') ? 1 : 0) - (pressedKeys.has('KeyE') ? 1 : 0)

    if (turnInput !== 0) {
      soldierYaw += turnInput * (1.35 / Math.max(1, soldierZoom.value * 0.6)) * dtSec
    }

    if (forwardInput !== 0 || rightInput !== 0) {
      // True scale speed: ~5.5 m/s brisk walk/jog, Shift ~28 m/s vehicle, Alt ~1.6 m/s slow walk
      const speed =
        pressedKeys.has('ShiftLeft') || pressedKeys.has('ShiftRight')
          ? 28.0
          : pressedKeys.has('AltLeft') || pressedKeys.has('AltRight')
            ? 1.6
            : 5.5

      tmpForward.set(Math.sin(soldierYaw), 0, Math.cos(soldierYaw)).normalize()
      tmpRight.set(-Math.cos(soldierYaw), 0, Math.sin(soldierYaw)).normalize()

      tmpMove.set(0, 0, 0)
      tmpMove.addScaledVector(tmpForward, forwardInput)
      tmpMove.addScaledVector(tmpRight, rightInput)
      if (tmpMove.lengthSq() > 1) tmpMove.normalize()
      tmpMove.multiplyScalar(speed * dtSec)

      camera.position.x += tmpMove.x
      camera.position.z += tmpMove.z

      if (grid) {
        const halfW = grid.widthM * 0.495
        const halfH = grid.heightM * 0.495
        camera.position.x = THREE.MathUtils.clamp(camera.position.x, -halfW, halfW)
        camera.position.z = THREE.MathUtils.clamp(camera.position.z, -halfH, halfH)
      }
    }

    const groundY = grid ? sampleLocalYAtXZ(grid, camera.position.x, camera.position.z) : 0
    camera.position.y = groundY + SOLDIER_EYE_HEIGHT_M
    applySoldierLookDirection()
    return
  }

  if (pressedKeys.size === 0) return

  const forwardInput =
    (pressedKeys.has('ArrowUp') || pressedKeys.has('KeyW') ? 1 : 0) -
    (pressedKeys.has('ArrowDown') || pressedKeys.has('KeyS') ? 1 : 0)
  const rightInput =
    (pressedKeys.has('ArrowRight') || pressedKeys.has('KeyD') ? 1 : 0) -
    (pressedKeys.has('ArrowLeft') || pressedKeys.has('KeyA') ? 1 : 0)
  const vertInput =
    (pressedKeys.has('KeyE') || pressedKeys.has('PageUp') ? 1 : 0) -
    (pressedKeys.has('KeyQ') || pressedKeys.has('PageDown') ? 1 : 0)

  if (forwardInput === 0 && rightInput === 0 && vertInput === 0) return

  const groundAtCam = grid ? sampleLocalYAtXZ(grid, camera.position.x, camera.position.z) : 0
  const agl = Math.max(8, camera.position.y - groundAtCam)
  const speedBoost =
    pressedKeys.has('ShiftLeft') || pressedKeys.has('ShiftRight')
      ? 3.0
      : pressedKeys.has('AltLeft') || pressedKeys.has('AltRight')
        ? 0.3
        : 1.0
  const moveSpeed = THREE.MathUtils.clamp(agl * 1.15, 22, 2400) * speedBoost

  camera.getWorldDirection(tmpForward)
  tmpForward.y = 0
  if (tmpForward.lengthSq() < 1e-6) {
    tmpForward.set(0, 0, -1)
  } else {
    tmpForward.normalize()
  }
  tmpRight.crossVectors(tmpForward, camera.up).normalize()

  tmpMove.set(0, 0, 0)
  tmpMove.addScaledVector(tmpForward, forwardInput)
  tmpMove.addScaledVector(tmpRight, rightInput)
  if (tmpMove.lengthSq() > 1) tmpMove.normalize()
  tmpMove.multiplyScalar(moveSpeed * dtSec)

  const prevTargetGround = grid ? sampleLocalYAtXZ(grid, controls.target.x, controls.target.z) : 0

  camera.position.x += tmpMove.x
  camera.position.z += tmpMove.z
  controls.target.x += tmpMove.x
  controls.target.z += tmpMove.z

  if (grid) {
    const padX = grid.widthM * 0.55
    const padZ = grid.heightM * 0.55
    const clampedTargetX = THREE.MathUtils.clamp(controls.target.x, -padX, padX)
    const clampedTargetZ = THREE.MathUtils.clamp(controls.target.z, -padZ, padZ)
    const corrX = clampedTargetX - controls.target.x
    const corrZ = clampedTargetZ - controls.target.z
    controls.target.x += corrX
    controls.target.z += corrZ
    camera.position.x += corrX
    camera.position.z += corrZ

    const nextTargetGround = sampleLocalYAtXZ(grid, controls.target.x, controls.target.z)
    const deltaGround = nextTargetGround - prevTargetGround
    camera.position.y += deltaGround
    controls.target.y += deltaGround
  }

  if (vertInput !== 0) {
    const dy = vertInput * moveSpeed * 0.7 * dtSec
    camera.position.y += dy
  }

  if (grid) {
    const minCamY = sampleLocalYAtXZ(grid, camera.position.x, camera.position.z) + 4.5
    if (camera.position.y < minCamY) {
      camera.position.y = minCamY
    }
    const minTargetY = sampleLocalYAtXZ(grid, controls.target.x, controls.target.z)
    if (controls.target.y < minTargetY) {
      controls.target.y = minTargetY
    }
  }
}

function animate(nowMs = performance.now()): void {
  rafId = window.requestAnimationFrame(animate)
  const dtSec = lastFrameTimeMs > 0 ? Math.min(0.1, (nowMs - lastFrameTimeMs) / 1000) : 0.016
  lastFrameTimeMs = nowMs

  applyKeyboardNavigation(dtSec)
  if (cameraMode.value === 'ORBIT') {
    controls?.update()
  }
  maybeUpdateDetailClipmap(nowMs)

  if (renderer && scene && camera) {
    renderer.render(scene, camera)
  }
}

function initScene(): void {
  const host = containerRef.value
  if (!host) return

  scene = new THREE.Scene()
  scene.background = new THREE.Color('#16181c')

  const w = Math.max(1, host.clientWidth)
  const h = Math.max(1, host.clientHeight)
  camera = new THREE.PerspectiveCamera(44, w / h, 1, 80_000)
  camera.position.set(800, 600, 800)

  renderer = new THREE.WebGLRenderer({
    antialias: true,
    powerPreference: 'high-performance',
  })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
  renderer.setSize(w, h)
  renderer.outputColorSpace = THREE.SRGBColorSpace
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  renderer.toneMappingExposure = 1.05
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = THREE.PCFSoftShadowMap
  host.appendChild(renderer.domElement)
  renderer.domElement.addEventListener('pointerdown', onCanvasPointerDown)
  renderer.domElement.addEventListener('wheel', onCanvasWheel, { passive: false })
  window.addEventListener('pointermove', onCanvasPointerMove)
  window.addEventListener('pointerup', onCanvasPointerUp)

  controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true
  controls.dampingFactor = 0.08
  controls.maxPolarAngle = Math.PI * 0.485

  const hemi = new THREE.HemisphereLight(0xd2d8e2, 0x262930, 0.9)
  scene.add(hemi)

  sunLight = new THREE.DirectionalLight(0xf2f4f8, 1.45)
  sunLight.position.set(1200, 1800, 900)
  sunLight.castShadow = true
  sunLight.shadow.mapSize.set(1024, 1024)
  sunLight.shadow.bias = -0.0006
  scene.add(sunLight)

  const fill = new THREE.DirectionalLight(0x95a1b3, 0.45)
  fill.position.set(-900, 700, -1000)
  scene.add(fill)

  patchesGroup = new THREE.Group()
  objectsGroup = new THREE.Group()
  analysisGroup = new THREE.Group()
  scene.add(patchesGroup)
  scene.add(objectsGroup)
  scene.add(analysisGroup)

  dracoLoader = new DRACOLoader()
  dracoLoader.setDecoderPath('/draco/')

  rebuildTerrain()
  rebuildSurfacePatches()
  void rebuildMapObjects()
  rebuildAnalysisOverlays()

  resizeObserver = new ResizeObserver(() => handleResize())
  resizeObserver.observe(host)

  animate()
}

// Reactive watchers
watch(
  () => [props.heightmap, verticalExaggeration.value, showWireframe.value] as const,
  () => {
    rebuildTerrain()
    void ensureBasemapTexture()
    rebuildSurfacePatches()
    void rebuildMapObjects()
    rebuildAnalysisOverlays()
  },
)

watch(
  () => [props.terrainMap?.id, props.basemapCode, terrainShading.value] as const,
  () => {
    void ensureBasemapTexture()
    rebuildSurfacePatches()
  },
)

watch(
  () => props.surfacePatches,
  () => {
    rebuildSurfacePatches()
  },
  { deep: true },
)

watch(
  () => [props.mapObjects, props.selectedObjectId, props.templatesById, props.modelsById] as const,
  () => {
    void rebuildMapObjects()
  },
  { deep: true },
)

watch(
  () => [props.losResult, props.pathResult] as const,
  () => {
    rebuildAnalysisOverlays()
  },
)

onMounted(() => {
  initScene()
  void ensureBasemapTexture()
  window.addEventListener('keydown', onKeyDown)
  window.addEventListener('keyup', onKeyUp)
  window.addEventListener('blur', onWindowBlur)
})

onBeforeUnmount(() => {
  isDisposed = true
  objectsRebuildGen += 1
  basemapLoadGen += 1
  window.removeEventListener('keydown', onKeyDown)
  window.removeEventListener('keyup', onKeyUp)
  window.removeEventListener('blur', onWindowBlur)
  window.removeEventListener('pointermove', onCanvasPointerMove)
  window.removeEventListener('pointerup', onCanvasPointerUp)
  renderer?.domElement.removeEventListener('pointerdown', onCanvasPointerDown)
  renderer?.domElement.removeEventListener('wheel', onCanvasWheel)
  pressedKeys.clear()

  if (rafId !== null) {
    window.cancelAnimationFrame(rafId)
    rafId = null
  }
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }

  disposeTerrainMeshes()
  disposeActiveBasemapTexture()
  disposeBakedTerrainTexture()
  disposeDetailTerrainTexture()
  disposeGroupChildren(patchesGroup, false)
  disposeGroupChildren(objectsGroup, true)
  disposeGroupChildren(analysisGroup, false)

  // Dispose cached shared GLB scenes now that no instances remain
  for (const cached of glbCache.values()) {
    cached.traverse((obj: THREE.Object3D) => {
      if (obj instanceof THREE.Mesh) {
        obj.geometry.dispose()
        const mats = Array.isArray(obj.material) ? obj.material : [obj.material]
        for (const m of mats) {
          if (m) disposeMaterialClean(m)
        }
      }
    })
  }
  glbCache.clear()
  glbInFlight.clear()
  presetsCache.clear()

  dracoLoader?.dispose()
  dracoLoader = null

  controls?.dispose()
  controls = null

  if (renderer) {
    renderer.dispose()
    renderer.domElement.remove()
    renderer = null
  }

  scene = null
  camera = null
  sunLight = null
  patchesGroup = null
  objectsGroup = null
  analysisGroup = null
})
</script>

<template>
  <div class="relative h-full w-full overflow-hidden bg-[#16181c]">
    <div ref="containerRef" class="h-full w-full" />

    <!-- Top-Left 3D Controls -->
    <div class="pointer-events-auto absolute left-2.5 top-2.5 z-10 flex flex-wrap items-center gap-1.5">
      <span
        class="rounded border border-[#363b43] bg-[#212327]/90 px-2 py-0.5 font-mono text-[10px] font-medium text-[#c4c9d1]"
      >
        3D RELIEF
      </span>

      <div class="inline-flex rounded border border-[#363b43] bg-[#212327]/90 p-0.5">
        <button
          v-for="scale in [1, 1.5, 2.5]"
          :key="scale"
          type="button"
          class="rounded px-1.5 py-0.5 font-mono text-[10px] transition-colors"
          :class="
            verticalExaggeration === scale
              ? 'bg-[#32363d] text-[#e2e5ea]'
              : 'text-[#8c93a0] hover:text-[#e2e5ea]'
          "
          :title="locale === 'uk' ? 'Масштаб рельєфу по висоті' : 'Vertical relief exaggeration'"
          @click="verticalExaggeration = scale"
        >
          {{ scale }}×
        </button>
      </div>

      <div class="inline-flex rounded border border-[#363b43] bg-[#212327]/90 p-0.5">
        <button
          v-for="mode in (['TEXTURE', 'SOLID', 'HYPSOMETRIC'] as const)"
          :key="mode"
          type="button"
          class="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] transition-colors"
          :class="
            terrainShading === mode
              ? 'bg-[#32363d] text-[#e2e5ea]'
              : 'text-[#8c93a0] hover:text-[#e2e5ea]'
          "
          :title="
            mode === 'TEXTURE'
              ? locale === 'uk'
                ? 'Текстура підкладки'
                : 'Draped basemap imagery'
              : mode === 'SOLID'
                ? locale === 'uk'
                  ? 'Однотонний фон без підкладки'
                  : 'Solid neutral canvas (no basemap)'
                : locale === 'uk'
                  ? 'Гіпсометричні висоти'
                  : 'Hypsometric elevation colors'
          "
          @click="terrainShading = mode"
        >
          <MapIcon v-if="mode === 'TEXTURE'" :size="10" />
          <span>
            {{
              mode === 'TEXTURE'
                ? locale === 'uk'
                  ? 'Текстура'
                  : 'Imagery'
                : mode === 'SOLID'
                  ? locale === 'uk'
                    ? 'Фон'
                    : 'Solid'
                  : locale === 'uk'
                    ? 'Висоти'
                    : 'Hypso'
            }}
          </span>
        </button>
      </div>

      <div class="inline-flex rounded border border-[#363b43] bg-[#212327]/90 p-0.5">
        <button
          type="button"
          class="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] transition-colors"
          :class="
            cameraMode === 'ORBIT'
              ? 'bg-[#32363d] text-[#e2e5ea]'
              : 'text-[#8c93a0] hover:text-[#e2e5ea]'
          "
          :title="locale === 'uk' ? 'Орбітальний огляд карти зверху' : 'Aerial orbit camera'"
          @click="setCameraMode('ORBIT')"
        >
          <Navigation :size="10" />
          <span>{{ locale === 'uk' ? 'Огляд' : 'Orbit' }}</span>
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] transition-colors"
          :class="
            cameraMode === 'SOLDIER'
              ? 'bg-[#32363d] text-[#e2e5ea]'
              : 'text-[#8c93a0] hover:text-[#e2e5ea]'
          "
          :title="
            locale === 'uk'
              ? 'Погляд від першої особи з рівня очей солдата (1.75м, масштаб 1:1)'
              : 'First-person soldier eye-level view (1.75m AGL, 1:1 scale)'
          "
          @click="setCameraMode('SOLDIER')"
        >
          <Eye :size="10" />
          <span>{{ locale === 'uk' ? 'Солдат 1.75м' : 'Eye 1.75m' }}</span>
        </button>
      </div>

      <button
        type="button"
        class="inline-flex h-6 items-center gap-1 rounded border px-2 text-[10px] transition-colors"
        :class="
          showWireframe
            ? 'border-[#546072] bg-[#2e3238] text-[#e2e5ea]'
            : 'border-[#363b43] bg-[#212327]/90 text-[#8c93a0] hover:text-[#e2e5ea]'
        "
        @click="showWireframe = !showWireframe"
      >
        <Layers :size="11" />
        <span>{{ locale === 'uk' ? 'Сітка' : 'Mesh' }}</span>
      </button>

      <button
        type="button"
        class="inline-flex h-6 items-center gap-1 rounded border border-[#363b43] bg-[#212327]/90 px-2 text-[10px] text-[#a1a7b3] hover:bg-[#2d3138] hover:text-[#e2e5ea]"
        :title="locale === 'uk' ? 'Скинути камеру' : 'Reset 3D camera'"
        @click="frameTerrainCamera()"
      >
        <RotateCcw :size="11" />
      </button>
    </div>

    <!-- Bottom-Left Keyboard Navigation Hint -->
    <div
      v-if="heightmap"
      class="pointer-events-none absolute bottom-2.5 left-2.5 z-10 rounded border border-[#32363d] bg-[#1b1c1f]/85 px-2 py-1 font-mono text-[10px] text-[#9ea4b0]"
    >
      <template v-if="cameraMode === 'SOLDIER'">
        {{
          locale === 'uk'
            ? `1.75м · Оптика ${soldierZoom}× · ↑↓←→/WASD крок · Shift біг/авто · ЛКМ огляд · Колесо зум · Esc вихід`
            : `1.75m AGL · Optics ${soldierZoom}× · ↑↓←→/WASD walk · Shift fast · Drag look · Wheel zoom · Esc exit`
        }}
      </template>
      <template v-else>
        {{
          locale === 'uk'
            ? '↑↓←→ / WASD рух по поверхні · Q/E висота · Shift ×3'
            : '↑↓←→ / WASD terrain move · Q/E alt · Shift ×3'
        }}
      </template>
    </div>

    <!-- Bottom-Right Heightmap Info -->
    <div
      v-if="heightmap"
      class="pointer-events-none absolute bottom-2.5 right-2.5 z-10 rounded border border-[#32363d] bg-[#1b1c1f]/85 px-2 py-1 font-mono text-[10px] text-[#9ea4b0]"
    >
      {{ heightmap.cols }}×{{ heightmap.rows }} · {{ Math.round(heightmap.minElevationM) }}..{{
        Math.round(heightmap.maxElevationM)
      }}m · {{ mapObjects.length }} obj
    </div>

    <!-- Empty state when heightmap not loaded -->
    <div
      v-if="!heightmap"
      class="pointer-events-none absolute inset-0 flex items-center justify-center"
    >
      <div
        class="rounded border border-[#32363d] bg-[#212327]/90 px-3.5 py-2 text-xs text-[#8c93a0]"
      >
        {{
          terrainMap?.status === 'EXTRACTING'
            ? locale === 'uk'
              ? 'Очікування завантаження DEM...'
              : 'Waiting for DEM extraction...'
            : locale === 'uk'
              ? 'Оберіть або створіть карту для 3D-перегляду рельєфу'
              : 'Select or extract a map for 3D terrain preview'
        }}
      </div>
    </div>
  </div>
</template>
