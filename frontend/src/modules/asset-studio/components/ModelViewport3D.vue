<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { GLTFLoader, type GLTF } from 'three/examples/jsm/loaders/GLTFLoader.js'
import { DRACOLoader } from 'three/examples/jsm/loaders/DRACOLoader.js'
import { useI18n } from '@/app/i18n'
import {
  fetchAuthorizedArrayBuffer,
  fetchAuthorizedBlobUrl,
} from '../api/assetsApi'
import type {
  HitboxSpec,
  MaterialPreset,
  ModelInspectionMetadata,
  NodeMapping,
  SlotMaterialOverride,
  TexturePack,
  ViewportRenderMode,
} from '../types/assets'

const props = withDefaults(
  defineProps<{
    modelUrl?: string | null
    scale?: number
    rotationOffsetDeg?: number
    pivotY?: number
    hitbox: HitboxSpec
    nodeMapping: NodeMapping
    showHitbox?: boolean
    showNodeMarkers?: boolean
    renderMode?: ViewportRenderMode
    turretYawDeg?: number
    barrelPitchDeg?: number
    spinRotors?: boolean
    activePreset?: MaterialPreset | null
    previewTexturePack?: TexturePack | null
    texturePacks?: TexturePack[]
  }>(),
  {
    modelUrl: null,
    scale: 1,
    rotationOffsetDeg: 0,
    pivotY: 0,
    showHitbox: true,
    showNodeMarkers: false,
    renderMode: 'EO',
    turretYawDeg: 0,
    barrelPitchDeg: 0,
    spinRotors: false,
    activePreset: null,
    previewTexturePack: null,
    texturePacks: () => [],
  },
)

const emit = defineEmits<{
  inspected: [metadata: ModelInspectionMetadata]
  loadError: [message: string | null]
}>()

const { locale } = useI18n()

const containerRef = ref<HTMLDivElement | null>(null)
const isLoadingModel = ref(false)
const loadErrorText = ref<string | null>(null)

interface MeshRecord {
  mesh: THREE.Mesh
  originalMaterials: THREE.Material[]
  isArrayMaterial: boolean
  slotNames: string[]
  isHotNode: boolean
}

const FLIR_VERTEX_SHADER = `
varying vec2 vUv;
varying vec3 vNormalWorld;
varying vec3 vViewDir;

void main() {
  vUv = uv;
  vec4 worldPos = modelMatrix * vec4(position, 1.0);
  vNormalWorld = normalize(mat3(modelMatrix) * normal);
  vViewDir = normalize(cameraPosition - worldPos.xyz);
  gl_Position = projectionMatrix * viewMatrix * worldPos;
}
`

const FLIR_FRAGMENT_SHADER = `
uniform sampler2D uThermalMap;
uniform float uHasThermalMap;
uniform float uHeatLevel;
uniform float uBlackHot;

varying vec2 vUv;
varying vec3 vNormalWorld;
varying vec3 vViewDir;

void main() {
  float ndotv = abs(dot(normalize(vNormalWorld), normalize(vViewDir)));
  float rim = 1.0 - ndotv;
  float baseHeat = clamp(uHeatLevel, 0.06, 1.0);
  if (uHasThermalMap > 0.5) {
    vec3 texSample = texture2D(uThermalMap, vUv).rgb;
    float texLuma = dot(texSample, vec3(0.299, 0.587, 0.114));
    baseHeat = clamp(mix(baseHeat * 0.4, texLuma, 0.78) + baseHeat * 0.22, 0.05, 1.0);
  }
  float heat = clamp(baseHeat * (0.72 + 0.28 * ndotv) - rim * 0.08, 0.04, 0.98);
  heat = smoothstep(0.03, 0.97, heat);
  float mono = uBlackHot > 0.5 ? (1.0 - heat) : heat;
  gl_FragColor = vec4(vec3(mono), 1.0);
}
`

const HOT_NODE_REGEX = /(engine|exhaust|barrel|gun|muzzle|rotor|motor|turbine|radiator|prop)/i

// Imperative Three.js objects (never placed in Vue reactive proxies!)
let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let controls: OrbitControls | null = null
let resizeObserver: ResizeObserver | null = null
let rafId: number | null = null
let lastFrameTime = 0

let gridHelper: THREE.GridHelper | null = null
let groundPlane: THREE.Mesh | null = null
let modelGroup: THREE.Group | null = null
let loadedSceneRoot: THREE.Object3D | null = null
let hitboxLine: THREE.LineSegments | null = null
let muzzleMarker: THREE.Mesh | null = null
let opticsMarker: THREE.Mesh | null = null
let dracoLoader: DRACOLoader | null = null
let dummyThermalTexture: THREE.DataTexture | null = null

let meshRecords: MeshRecord[] = []
const namedNodes = new Map<string, THREE.Object3D>()
const restRotations = new Map<string, THREE.Euler>()
let dynamicMaterials: THREE.Material[] = []
const textureCache = new Map<string, THREE.Texture>()
const trackedObjectUrls = new Set<string>()

let modelLoadGeneration = 0
let materialApplyGeneration = 0
const tmpWorldPos = new THREE.Vector3()

function createDummyTexture(): THREE.DataTexture {
  const data = new Uint8Array([128, 128, 128, 255])
  const tex = new THREE.DataTexture(data, 1, 1, THREE.RGBAFormat)
  tex.needsUpdate = true
  return tex
}

function initThreeScene(): void {
  const host = containerRef.value
  if (!host) return

  scene = new THREE.Scene()
  scene.background = new THREE.Color('#181a1e')

  const width = Math.max(host.clientWidth, 1)
  const height = Math.max(host.clientHeight, 1)
  camera = new THREE.PerspectiveCamera(45, width / height, 0.05, 500)
  camera.position.set(6, 4.2, 6.5)

  renderer = new THREE.WebGLRenderer({
    antialias: true,
    preserveDrawingBuffer: true,
    powerPreference: 'high-performance',
  })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
  renderer.setSize(width, height)
  renderer.outputColorSpace = THREE.SRGBColorSpace
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  renderer.toneMappingExposure = 1.08
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = THREE.PCFSoftShadowMap
  host.appendChild(renderer.domElement)

  controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true
  controls.dampingFactor = 0.08
  controls.minDistance = 0.4
  controls.maxDistance = 180
  controls.maxPolarAngle = Math.PI * 0.495
  controls.target.set(0, 1.0, 0)
  controls.update()

  // Studio neutral lighting
  const hemiLight = new THREE.HemisphereLight(0xdce2ec, 0x2b2e35, 0.95)
  scene.add(hemiLight)

  const keyLight = new THREE.DirectionalLight(0xf6f7fa, 1.6)
  keyLight.position.set(10, 16, 10)
  keyLight.castShadow = true
  keyLight.shadow.mapSize.set(1024, 1024)
  keyLight.shadow.camera.near = 1
  keyLight.shadow.camera.far = 60
  const d = 14
  keyLight.shadow.camera.left = -d
  keyLight.shadow.camera.right = d
  keyLight.shadow.camera.top = d
  keyLight.shadow.camera.bottom = -d
  keyLight.shadow.bias = -0.0005
  scene.add(keyLight)

  const fillLight = new THREE.DirectionalLight(0xaab4c4, 0.55)
  fillLight.position.set(-9, 7, -8)
  scene.add(fillLight)

  // Ground plane receiving subtle shadow
  const groundGeo = new THREE.PlaneGeometry(80, 80)
  const groundMat = new THREE.MeshStandardMaterial({
    color: 0x1d2025,
    roughness: 0.95,
    metalness: 0.0,
  })
  groundPlane = new THREE.Mesh(groundGeo, groundMat)
  groundPlane.rotation.x = -Math.PI / 2
  groundPlane.position.y = -0.002
  groundPlane.receiveShadow = true
  scene.add(groundPlane)

  // Matte-gray tactical metric grid (20m x 20m, 1m cells)
  gridHelper = new THREE.GridHelper(24, 24, 0x454b56, 0x2a2e35)
  scene.add(gridHelper)

  modelGroup = new THREE.Group()
  modelGroup.name = '__talos_model_root'
  scene.add(modelGroup)

  // Node anchor markers (muzzlePoint + opticsPoint)
  const markerGeo = new THREE.SphereGeometry(0.11, 16, 12)
  const muzzleMat = new THREE.MeshBasicMaterial({ color: 0xc8a56a, depthTest: false })
  muzzleMarker = new THREE.Mesh(markerGeo, muzzleMat)
  muzzleMarker.visible = false
  muzzleMarker.renderOrder = 20
  scene.add(muzzleMarker)

  const opticsMat = new THREE.MeshBasicMaterial({ color: 0x7b9ec4, depthTest: false })
  opticsMarker = new THREE.Mesh(markerGeo.clone(), opticsMat)
  opticsMarker.visible = false
  opticsMarker.renderOrder = 20
  scene.add(opticsMarker)

  dummyThermalTexture = createDummyTexture()
  dracoLoader = new DRACOLoader()
  dracoLoader.setDecoderPath('/draco/')

  rebuildHitboxOverlay()
  updateViewportBackdrop()

  resizeObserver = new ResizeObserver(() => {
    handleResize()
  })
  resizeObserver.observe(host)

  lastFrameTime = performance.now()
  animate(lastFrameTime)
}

function handleResize(): void {
  if (!containerRef.value || !renderer || !camera) return
  const width = Math.max(containerRef.value.clientWidth, 1)
  const height = Math.max(containerRef.value.clientHeight, 1)
  camera.aspect = width / height
  camera.updateProjectionMatrix()
  renderer.setSize(width, height)
}

function animate(now: number): void {
  rafId = window.requestAnimationFrame(animate)
  const dt = Math.min((now - lastFrameTime) / 1000, 0.1)
  lastFrameTime = now

  // Continuous rotor spin animation when toggled on
  if (props.spinRotors && props.nodeMapping.rotorNodes.length > 0) {
    for (const nodeName of props.nodeMapping.rotorNodes) {
      const node = namedNodes.get(nodeName)
      if (node) {
        node.rotation.y += dt * 18.0
      }
    }
  }

  updateNodeMarkerPositions()

  if (controls) {
    controls.update()
  }
  if (renderer && scene && camera) {
    renderer.render(scene, camera)
  }
}

function disposeDynamicMaterials(): void {
  for (const mat of dynamicMaterials) {
    mat.dispose()
  }
  dynamicMaterials = []
}

function disposeLoadedModel(): void {
  disposeDynamicMaterials()
  if (loadedSceneRoot && modelGroup) {
    modelGroup.remove(loadedSceneRoot)
    loadedSceneRoot.traverse((obj: THREE.Object3D) => {
      if (obj instanceof THREE.Mesh) {
        obj.geometry.dispose()
      }
    })
    for (const rec of meshRecords) {
      for (const origMat of rec.originalMaterials) {
        disposeMaterialWithTextures(origMat)
      }
    }
  }
  loadedSceneRoot = null
  meshRecords = []
  namedNodes.clear()
  restRotations.clear()
}

function disposeMaterialWithTextures(mat: THREE.Material): void {
  const std = mat as THREE.MeshStandardMaterial
  std.map?.dispose()
  std.normalMap?.dispose()
  std.roughnessMap?.dispose()
  std.metalnessMap?.dispose()
  std.emissiveMap?.dispose()
  std.aoMap?.dispose()
  mat.dispose()
}

function isNodeHotByName(obj: THREE.Object3D): boolean {
  let cur: THREE.Object3D | null = obj
  while (cur && cur !== modelGroup) {
    if (cur.name && HOT_NODE_REGEX.test(cur.name)) return true
    if (props.nodeMapping.barrelNode && cur.name === props.nodeMapping.barrelNode) return true
    if (cur.name && props.nodeMapping.rotorNodes.includes(cur.name)) return true
    cur = cur.parent
  }
  return false
}

function getSlotName(mesh: THREE.Mesh, mat: THREE.Material): string {
  if (mat.name && mat.name.trim().length > 0) return mat.name.trim()
  if (mesh.name && mesh.name.trim().length > 0) return mesh.name.trim()
  return 'default'
}

async function loadModelFromUrl(url: string | null): Promise<void> {
  const gen = ++modelLoadGeneration
  loadErrorText.value = null
  emit('loadError', null)

  if (!url) {
    disposeLoadedModel()
    isLoadingModel.value = false
    return
  }

  isLoadingModel.value = true
  try {
    const buffer = await fetchAuthorizedArrayBuffer(url)
    if (gen !== modelLoadGeneration) return

    const loader = new GLTFLoader()
    if (dracoLoader) {
      loader.setDRACOLoader(dracoLoader)
    }

    const gltf = await new Promise<GLTF>((resolve, reject) => {
      loader.parse(
        buffer,
        '',
        (parsed: GLTF) => resolve(parsed),
        (err: unknown) =>
          reject(
            err instanceof Error
              ? err
              : err instanceof ErrorEvent
                ? new Error(err.message || 'GLTF parse error')
                : new Error(String(err)),
          ),
      )
    })

    if (gen !== modelLoadGeneration) {
      gltf.scene.traverse((obj: THREE.Object3D) => {
        if (obj instanceof THREE.Mesh) {
          obj.geometry.dispose()
        }
      })
      return
    }

    disposeLoadedModel()

    loadedSceneRoot = gltf.scene
    const nodeNameSet = new Set<string>()
    const materialSlotSet = new Set<string>()
    let polygonCount = 0
    let meshCount = 0

    loadedSceneRoot.traverse((obj: THREE.Object3D) => {
      if (obj.name && obj.name.trim().length > 0) {
        const cleanName = obj.name.trim()
        nodeNameSet.add(cleanName)
        if (!namedNodes.has(cleanName)) {
          namedNodes.set(cleanName, obj)
          restRotations.set(cleanName, obj.rotation.clone())
        }
      }

      if (obj instanceof THREE.Mesh) {
        obj.castShadow = true
        obj.receiveShadow = true
        meshCount += 1

        const geo = obj.geometry
        if (geo.index) {
          polygonCount += Math.floor(geo.index.count / 3)
        } else {
          const posAttr = geo.attributes.position
          if (posAttr) {
            polygonCount += Math.floor(posAttr.count / 3)
          }
        }

        const isArr = Array.isArray(obj.material)
        const mats: THREE.Material[] = isArr
          ? [...(obj.material as THREE.Material[])]
          : [obj.material as THREE.Material]
        const slotNames = mats.map((m) => {
          const s = getSlotName(obj, m)
          materialSlotSet.add(s)
          return s
        })

        meshRecords.push({
          mesh: obj,
          originalMaterials: mats,
          isArrayMaterial: isArr,
          slotNames,
          isHotNode: isNodeHotByName(obj),
        })
      }
    })

    modelGroup?.add(loadedSceneRoot)
    applyModelTransform()
    applyNodeRotations()
    await applyMaterialsAndRenderMode()
    frameCameraOnModel()

    emit('inspected', {
      polygonCount,
      meshCount,
      nodeNames: Array.from(nodeNameSet),
      materialSlots: Array.from(materialSlotSet),
    })
  } catch (err) {
    if (gen !== modelLoadGeneration) return
    const message = err instanceof Error ? err.message : 'Failed to parse 3D model'
    loadErrorText.value = message
    emit('loadError', message)
  } finally {
    if (gen === modelLoadGeneration) {
      isLoadingModel.value = false
    }
  }
}

function applyModelTransform(): void {
  if (!modelGroup) return
  const safeScale = Number.isFinite(props.scale) && props.scale > 0 ? props.scale : 1
  modelGroup.scale.setScalar(safeScale)
  modelGroup.rotation.y = THREE.MathUtils.degToRad(props.rotationOffsetDeg || 0)
  modelGroup.position.y = Number.isFinite(props.pivotY) ? props.pivotY : 0
}

function applyNodeRotations(): void {
  // Restore rest poses for all nodes first (unless actively spinning rotors)
  for (const [name, rest] of restRotations.entries()) {
    const node = namedNodes.get(name)
    if (!node) continue
    if (props.spinRotors && props.nodeMapping.rotorNodes.includes(name)) continue
    node.rotation.copy(rest)
  }

  if (props.nodeMapping.turretNode) {
    const turret = namedNodes.get(props.nodeMapping.turretNode)
    const rest = restRotations.get(props.nodeMapping.turretNode)
    if (turret && rest) {
      turret.rotation.y = rest.y + THREE.MathUtils.degToRad(props.turretYawDeg)
    }
  }

  if (props.nodeMapping.barrelNode) {
    const barrel = namedNodes.get(props.nodeMapping.barrelNode)
    const rest = restRotations.get(props.nodeMapping.barrelNode)
    if (barrel && rest) {
      barrel.rotation.x = rest.x - THREE.MathUtils.degToRad(props.barrelPitchDeg)
    }
  }
}

function updateNodeMarkerPositions(): void {
  if (!muzzleMarker || !opticsMarker) return

  if (!props.showNodeMarkers) {
    muzzleMarker.visible = false
    opticsMarker.visible = false
    return
  }

  const refDim = Math.max(
    Number(props.hitbox.width) || 1,
    Number(props.hitbox.length) || 1,
    Number(props.hitbox.height) || 1,
    0.4,
  )
  const markerScale = Math.max(0.22, Math.min(1.4, (refDim * 0.025) / 0.11))

  const muzzleNode = props.nodeMapping.muzzlePoint
    ? namedNodes.get(props.nodeMapping.muzzlePoint)
    : undefined
  if (muzzleNode) {
    muzzleNode.getWorldPosition(tmpWorldPos)
    muzzleMarker.position.copy(tmpWorldPos)
    muzzleMarker.scale.setScalar(markerScale)
    muzzleMarker.visible = true
  } else {
    muzzleMarker.visible = false
  }

  const opticsNode = props.nodeMapping.opticsPoint
    ? namedNodes.get(props.nodeMapping.opticsPoint)
    : undefined
  if (opticsNode) {
    opticsNode.getWorldPosition(tmpWorldPos)
    opticsMarker.position.copy(tmpWorldPos)
    opticsMarker.scale.setScalar(markerScale)
    opticsMarker.visible = true
  } else {
    opticsMarker.visible = false
  }
}

function rebuildHitboxOverlay(): void {
  if (!scene) return
  if (hitboxLine) {
    scene.remove(hitboxLine)
    hitboxLine.geometry.dispose()
    ;(hitboxLine.material as THREE.Material).dispose()
    hitboxLine = null
  }

  const w = Math.max(0.1, Number(props.hitbox.width) || 1)
  const h = Math.max(0.1, Number(props.hitbox.height) || 1)
  const l = Math.max(0.1, Number(props.hitbox.length) || 1)
  const cy = Number.isFinite(props.hitbox.centerY) ? props.hitbox.centerY : h * 0.5

  const boxGeo = new THREE.BoxGeometry(w, h, l)
  const edgesGeo = new THREE.EdgesGeometry(boxGeo)
  boxGeo.dispose()

  const lineMat = new THREE.LineBasicMaterial({
    color: 0x8ea4be,
    transparent: true,
    opacity: 0.85,
  })
  hitboxLine = new THREE.LineSegments(edgesGeo, lineMat)
  hitboxLine.position.set(0, cy, 0)
  hitboxLine.visible = props.showHitbox
  scene.add(hitboxLine)
}

function updateViewportBackdrop(): void {
  if (!scene || !groundPlane) return
  const groundMat = groundPlane.material as THREE.MeshStandardMaterial
  if (props.renderMode === 'FLIR_WHOT') {
    scene.background = new THREE.Color('#0f1114')
    groundMat.color.set('#14161a')
  } else if (props.renderMode === 'FLIR_BHOT') {
    scene.background = new THREE.Color('#cfd3da')
    groundMat.color.set('#bec3cb')
  } else {
    scene.background = new THREE.Color('#181a1e')
    groundMat.color.set('#1d2025')
  }
}

async function loadCachedTexture(url: string, isSrgb: boolean): Promise<THREE.Texture | null> {
  const cacheKey = `${isSrgb ? 'srgb' : 'lin'}:${url}`
  const existing = textureCache.get(cacheKey)
  if (existing) return existing

  try {
    const blobUrl = await fetchAuthorizedBlobUrl(url)
    trackedObjectUrls.add(blobUrl)
    const loader = new THREE.TextureLoader()
    const tex = await loader.loadAsync(blobUrl)
    tex.wrapS = THREE.RepeatWrapping
    tex.wrapT = THREE.RepeatWrapping
    tex.flipY = false
    tex.colorSpace = isSrgb ? THREE.SRGBColorSpace : THREE.NoColorSpace
    tex.needsUpdate = true
    textureCache.set(cacheKey, tex)
    return tex
  } catch {
    return null
  }
}

function findPackById(packId: string | null | undefined): TexturePack | null {
  if (!packId) return null
  return props.texturePacks.find((p) => p.id === packId) ?? null
}

function resolveOverrideForSlot(slotName: string): {
  override: SlotMaterialOverride | null
  pack: TexturePack | null
} {
  if (props.previewTexturePack) {
    return {
      override: {
        texturePackId: props.previewTexturePack.id,
        colorHex: props.previewTexturePack.baseColorHex,
        roughness: props.previewTexturePack.roughnessFactor,
        metalness: props.previewTexturePack.metalnessFactor,
        thermalHeat: props.previewTexturePack.thermalHeatLevel,
      },
      pack: props.previewTexturePack,
    }
  }

  if (!props.activePreset) {
    return { override: null, pack: null }
  }

  const overrides = props.activePreset.slotOverrides
  const direct = overrides[slotName] ?? overrides['*'] ?? null
  if (!direct) {
    return { override: null, pack: null }
  }
  return {
    override: direct,
    pack: findPackById(direct.texturePackId),
  }
}

async function applyMaterialsAndRenderMode(): Promise<void> {
  const gen = ++materialApplyGeneration
  updateViewportBackdrop()
  if (meshRecords.length === 0) return

  // Pre-collect needed texture URLs so loading runs concurrently
  const textureRequests = new Map<string, Promise<THREE.Texture | null>>()
  const requestTex = (url: string | null | undefined, isSrgb: boolean): void => {
    if (!url) return
    const key = `${isSrgb ? 'srgb' : 'lin'}:${url}`
    if (!textureRequests.has(key)) {
      textureRequests.set(key, loadCachedTexture(url, isSrgb))
    }
  }

  const versionedUrl = (url: string | null | undefined, updatedAt: string): string | null => {
    if (!url) return null
    const sep = url.includes('?') ? '&' : '?'
    return `${url}${sep}v=${encodeURIComponent(updatedAt)}`
  }

  for (const rec of meshRecords) {
    for (const slotName of rec.slotNames) {
      const { pack } = resolveOverrideForSlot(slotName)
      if (!pack) continue
      if (props.renderMode === 'EO') {
        requestTex(versionedUrl(pack.albedoUrl, pack.updatedAt), true)
        requestTex(versionedUrl(pack.normalUrl, pack.updatedAt), false)
        requestTex(versionedUrl(pack.roughnessMetalnessUrl, pack.updatedAt), false)
      } else {
        requestTex(versionedUrl(pack.thermalUrl, pack.updatedAt), false)
      }
    }
  }

  const loadedTextures = new Map<string, THREE.Texture | null>()
  const entries = Array.from(textureRequests.entries())
  const resolved = await Promise.all(entries.map(([, p]) => p))
  if (gen !== materialApplyGeneration) return

  entries.forEach(([key], idx) => {
    loadedTextures.set(key, resolved[idx] ?? null)
  })

  disposeDynamicMaterials()

  const isFlir = props.renderMode !== 'EO'
  const isBlackHot = props.renderMode === 'FLIR_BHOT'

  for (const rec of meshRecords) {
    rec.isHotNode = isNodeHotByName(rec.mesh)
    const nextMats: THREE.Material[] = []

    for (let i = 0; i < rec.originalMaterials.length; i += 1) {
      const origMat = rec.originalMaterials[i]
      const slotName = rec.slotNames[i] ?? 'default'
      if (!origMat) continue

      const { override, pack } = resolveOverrideForSlot(slotName)

      if (isFlir) {
        const thermalUrl = pack ? versionedUrl(pack.thermalUrl, pack.updatedAt) : null
        const thermalTex = thermalUrl
          ? loadedTextures.get(`lin:${thermalUrl}`) ?? null
          : null
        const baseHeat =
          override?.thermalHeat ?? pack?.thermalHeatLevel ?? 0.34
        const boostedHeat = Math.min(1.0, baseHeat + (rec.isHotNode ? 0.42 : 0.0))

        const flirMat = new THREE.ShaderMaterial({
          vertexShader: FLIR_VERTEX_SHADER,
          fragmentShader: FLIR_FRAGMENT_SHADER,
          uniforms: {
            uThermalMap: { value: thermalTex ?? dummyThermalTexture },
            uHasThermalMap: { value: thermalTex ? 1.0 : 0.0 },
            uHeatLevel: { value: boostedHeat },
            uBlackHot: { value: isBlackHot ? 1.0 : 0.0 },
          },
          side: origMat.side,
        })
        dynamicMaterials.push(flirMat)
        nextMats.push(flirMat)
      } else if (override || pack) {
        const cloned =
          origMat instanceof THREE.MeshStandardMaterial
            ? origMat.clone()
            : new THREE.MeshStandardMaterial()

        const albedoV = pack ? versionedUrl(pack.albedoUrl, pack.updatedAt) : null
        const normalV = pack ? versionedUrl(pack.normalUrl, pack.updatedAt) : null
        const rmV = pack ? versionedUrl(pack.roughnessMetalnessUrl, pack.updatedAt) : null

        const albedoTex = albedoV ? loadedTextures.get(`srgb:${albedoV}`) ?? null : null
        const normalTex = normalV ? loadedTextures.get(`lin:${normalV}`) ?? null : null
        const rmTex = rmV ? loadedTextures.get(`lin:${rmV}`) ?? null : null

        if (albedoTex) {
          cloned.map = albedoTex
          cloned.color.set(override?.colorHex ?? '#ffffff')
        } else if (override?.colorHex || pack?.baseColorHex) {
          cloned.map = null
          cloned.color.set(override?.colorHex ?? pack?.baseColorHex ?? '#ffffff')
        }

        if (normalTex) {
          cloned.normalMap = normalTex
        }
        if (rmTex) {
          cloned.roughnessMap = rmTex
          cloned.metalnessMap = rmTex
        }

        if (override?.roughness !== null && override?.roughness !== undefined) {
          cloned.roughness = override.roughness
        } else if (pack) {
          cloned.roughness = pack.roughnessFactor
        }

        if (override?.metalness !== null && override?.metalness !== undefined) {
          cloned.metalness = override.metalness
        } else if (pack) {
          cloned.metalness = pack.metalnessFactor
        }

        cloned.needsUpdate = true
        dynamicMaterials.push(cloned)
        nextMats.push(cloned)
      } else {
        nextMats.push(origMat)
      }
    }

    if (rec.isArrayMaterial) {
      rec.mesh.material = nextMats
    } else if (nextMats[0]) {
      rec.mesh.material = nextMats[0]
    }
  }
}

function frameCameraOnModel(): void {
  if (!camera || !controls || !modelGroup) return
  if (!loadedSceneRoot) {
    camera.position.set(6, 4.2, 6.5)
    controls.target.set(0, 1, 0)
    controls.update()
    return
  }

  const box = new THREE.Box3().setFromObject(modelGroup)
  if (box.isEmpty()) return

  const size = new THREE.Vector3()
  const center = new THREE.Vector3()
  box.getSize(size)
  box.getCenter(center)

  const maxDim = Math.max(size.x, size.y, size.z, 0.8)
  const dist = maxDim * 1.9
  controls.target.copy(center)
  camera.position.set(center.x + dist * 0.78, center.y + dist * 0.52, center.z + dist * 0.82)
  controls.update()
}

function resetCamera(): void {
  frameCameraOnModel()
}

async function captureThumbnail(): Promise<Blob | null> {
  if (!renderer || !scene || !camera) return null
  renderer.render(scene, camera)
  return new Promise<Blob | null>((resolve) => {
    if (!renderer) {
      resolve(null)
      return
    }
    renderer.domElement.toBlob((blob: Blob | null) => resolve(blob), 'image/png')
  })
}

watch(
  () => props.modelUrl,
  (url) => {
    void loadModelFromUrl(url)
  },
)

watch(
  () => [props.scale, props.rotationOffsetDeg, props.pivotY],
  () => {
    applyModelTransform()
  },
)

watch(
  () => [
    props.hitbox.width,
    props.hitbox.length,
    props.hitbox.height,
    props.hitbox.centerY,
    props.showHitbox,
  ],
  () => {
    rebuildHitboxOverlay()
  },
)

watch(
  () => [
    props.turretYawDeg,
    props.barrelPitchDeg,
    props.spinRotors,
    props.nodeMapping.turretNode,
    props.nodeMapping.barrelNode,
    props.nodeMapping.rotorNodes.join(','),
  ],
  () => {
    applyNodeRotations()
    if (props.renderMode !== 'EO') {
      void applyMaterialsAndRenderMode()
    }
  },
)

watch(
  () => [
    props.renderMode,
    props.activePreset,
    props.previewTexturePack,
    props.texturePacks,
  ],
  () => {
    void applyMaterialsAndRenderMode()
  },
  { deep: true },
)

onMounted(() => {
  initThreeScene()
  if (props.modelUrl) {
    void loadModelFromUrl(props.modelUrl)
  }
})

onBeforeUnmount(() => {
  modelLoadGeneration += 1
  materialApplyGeneration += 1

  if (rafId !== null) {
    window.cancelAnimationFrame(rafId)
    rafId = null
  }
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }

  disposeLoadedModel()

  for (const tex of textureCache.values()) {
    tex.dispose()
  }
  textureCache.clear()

  for (const blobUrl of trackedObjectUrls) {
    URL.revokeObjectURL(blobUrl)
  }
  trackedObjectUrls.clear()

  dummyThermalTexture?.dispose()
  dummyThermalTexture = null

  dracoLoader?.dispose()
  dracoLoader = null

  if (hitboxLine) {
    hitboxLine.geometry.dispose()
    ;(hitboxLine.material as THREE.Material).dispose()
    hitboxLine = null
  }
  if (muzzleMarker) {
    muzzleMarker.geometry.dispose()
    ;(muzzleMarker.material as THREE.Material).dispose()
    muzzleMarker = null
  }
  if (opticsMarker) {
    opticsMarker.geometry.dispose()
    ;(opticsMarker.material as THREE.Material).dispose()
    opticsMarker = null
  }
  if (groundPlane) {
    groundPlane.geometry.dispose()
    ;(groundPlane.material as THREE.Material).dispose()
    groundPlane = null
  }
  if (gridHelper) {
    gridHelper.geometry.dispose()
    if (Array.isArray(gridHelper.material)) {
      gridHelper.material.forEach((m: THREE.Material) => m.dispose())
    } else {
      gridHelper.material.dispose()
    }
    gridHelper = null
  }

  controls?.dispose()
  controls = null

  if (renderer) {
    renderer.dispose()
    renderer.domElement.remove()
    renderer = null
  }
  scene = null
  camera = null
})

defineExpose({
  captureThumbnail,
  resetCamera,
})
</script>

<template>
  <div class="relative h-full w-full overflow-hidden bg-[#181a1e]">
    <div ref="containerRef" class="h-full w-full" />

    <!-- Empty State -->
    <div
      v-if="!modelUrl && !isLoadingModel"
      class="pointer-events-none absolute inset-0 flex flex-col items-center justify-center gap-1 text-center text-xs text-[#7c8390]"
    >
      <span>
        {{
          locale === 'uk'
            ? 'Оберіть 3D-модель у бібліотеці ліворуч або завантажте .glb / .gltf'
            : 'Select a 3D model from the library or upload a .glb / .gltf file'
        }}
      </span>
    </div>

    <!-- Loading Overlay -->
    <div
      v-if="isLoadingModel"
      class="pointer-events-none absolute inset-0 flex items-center justify-center bg-[#181a1e]/70 text-xs text-[#c4c9d1]"
    >
      {{ locale === 'uk' ? 'Завантаження 3D-сцени...' : 'Loading 3D scene...' }}
    </div>

    <!-- Error Overlay -->
    <div
      v-if="loadErrorText"
      class="absolute bottom-3 left-3 right-3 rounded border border-[#5c3d3f] bg-[#2c2224]/95 px-3 py-2 text-xs text-[#d6a2a2]"
    >
      {{ loadErrorText }}
    </div>

    <!-- Subtle FLIR Mode Indicator -->
    <div
      v-if="renderMode !== 'EO'"
      class="pointer-events-none absolute bottom-3 right-3 rounded border border-[#414650] bg-[#1b1c1f]/85 px-2 py-0.5 font-mono text-[10px] tracking-wider text-[#d5d9e0]"
    >
      {{ renderMode === 'FLIR_WHOT' ? 'FLIR · WHOT' : 'FLIR · BHOT' }}
    </div>
  </div>
</template>
