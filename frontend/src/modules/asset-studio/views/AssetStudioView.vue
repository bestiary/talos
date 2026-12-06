<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  Box,
  Camera,
  Check,
  Crosshair,
  Eye,
  Flame,
  Link2,
  Palette,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Save,
  Search,
  Sliders,
  Square,
  Star,
  Trash2,
  Upload,
  X,
} from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import AuthorizedImage from '../components/AuthorizedImage.vue'
import ModelViewport3D from '../components/ModelViewport3D.vue'
import { useAssetStudioStore } from '../store/assetStudioStore'
import {
  ASSET_CATEGORIES,
  DAMAGE_STATES,
  TEXTURE_CATEGORIES,
  type AssetCategory,
  type DamageState,
  type HitboxSpec,
  type MaterialPreset,
  type ModelAsset,
  type ModelInspectionMetadata,
  type NodeMapping,
  type SlotMaterialOverride,
  type TextureCategory,
  type TextureMapSlot,
  type TexturePack,
  type ViewportRenderMode,
} from '../types/assets'

const { locale } = useI18n()
const store = useAssetStudioStore()

type LeftTab = 'models' | 'textures'
type InspectorTab = 'transform' | 'nodes' | 'presets'

const leftTab = ref<LeftTab>('models')
const inspectorTab = ref<InspectorTab>('transform')
const feedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

// Viewport state & ref
const viewportRef = ref<InstanceType<typeof ModelViewport3D> | null>(null)
const renderMode = ref<ViewportRenderMode>('EO')
const showHitbox = ref(true)
const showNodeMarkers = ref(false)
const turretYawDeg = ref(0)
const barrelPitchDeg = ref(0)
const spinRotors = ref(false)
const capturingThumb = ref(false)

// Live inspected metadata from Three.js
const inspectedMeta = ref<ModelInspectionMetadata | null>(null)

// Model list filters & upload/import drawers
const modelSearch = ref('')
const modelCategoryFilter = ref<AssetCategory | ''>('')
const modelDamageFilter = ref<DamageState | ''>('')
const showUploadModal = ref<'file' | 'url' | null>(null)
const uploadFile = ref<File | null>(null)
const uploadUrl = ref('')
const uploadName = ref('')
const uploadCategory = ref<AssetCategory>('VEHICLE')
const uploadDamageState = ref<DamageState>('INTACT')
const uploading = ref(false)

// Model inspector form state
const formName = ref('')
const formCategory = ref<AssetCategory>('VEHICLE')
const formDamageState = ref<DamageState>('INTACT')
const formTagsRaw = ref('')
const formScale = ref(1)
const formRotationDeg = ref(0)
const formPivotY = ref(0)
const formHitbox = ref<HitboxSpec>({ width: 2, length: 4, height: 2, centerY: 1 })
const formNodeMapping = ref<NodeMapping>({
  turretNode: null,
  barrelNode: null,
  rotorNodes: [],
  muzzlePoint: null,
  opticsPoint: null,
})
const formIntactId = ref<string>('')
const formDamagedId = ref<string>('')
const formDestroyedId = ref<string>('')
const savingModel = ref(false)

// Texture Packs UI state
const textureSearch = ref('')
const textureCategoryFilter = ref<TextureCategory | ''>('')
const showCreatePack = ref(false)
const newPackName = ref('')
const newPackDesc = ref('')
const newPackCategory = ref<TextureCategory>('CAMO')
const newPackColor = ref('#5b6456')
const newPackRoughness = ref(0.75)
const newPackMetalness = ref(0.15)
const newPackHeat = ref(0.32)

const selectedPackId = ref<string | null>(null)
const previewTexturePackId = ref<string | null>(null)
const editPackName = ref('')
const editPackDesc = ref('')
const editPackCategory = ref<TextureCategory>('CAMO')
const editPackColor = ref('#5b6456')
const editPackRoughness = ref(0.75)
const editPackMetalness = ref(0.15)
const editPackHeat = ref(0.32)
const savingPack = ref(false)
const uploadingMapSlot = ref<TextureMapSlot | null>(null)

// Material Presets editor state
const showPresetForm = ref(false)
const editingPresetId = ref<string | null>(null)
const presetName = ref('')
const presetIsDefault = ref(false)
const presetSlotMap = ref<Record<string, SlotMaterialOverride>>({})
const savingPreset = ref(false)

const selectedModel = computed(() => store.selectedModel)

const filteredModels = computed<ModelAsset[]>(() => {
  const q = modelSearch.value.trim().toLowerCase()
  return store.models.filter((m) => {
    if (modelCategoryFilter.value && m.category !== modelCategoryFilter.value) return false
    if (modelDamageFilter.value && m.damageState !== modelDamageFilter.value) return false
    if (!q) return true
    const hay = `${m.name} ${m.originalFilename} ${m.tags.join(' ')}`.toLowerCase()
    return hay.includes(q)
  })
})

const filteredTexturePacks = computed<TexturePack[]>(() => {
  const q = textureSearch.value.trim().toLowerCase()
  return store.texturePacks.filter((p) => {
    if (textureCategoryFilter.value && p.category !== textureCategoryFilter.value) return false
    if (!q) return true
    const hay = `${p.name} ${p.description ?? ''}`.toLowerCase()
    return hay.includes(q)
  })
})

const selectedTexturePack = computed<TexturePack | null>(
  () => store.texturePacks.find((p) => p.id === selectedPackId.value) ?? null,
)

const previewTexturePack = computed<TexturePack | null>(() => {
  if (!previewTexturePackId.value) return null
  const found = store.texturePacks.find((p) => p.id === previewTexturePackId.value)
  if (!found) return null
  // When user is actively editing this pack's sliders, feed live slider values straight into 3D viewport!
  if (selectedPackId.value === found.id) {
    return {
      ...found,
      baseColorHex: editPackColor.value,
      roughnessFactor: editPackRoughness.value,
      metalnessFactor: editPackMetalness.value,
      thermalHeatLevel: editPackHeat.value,
    }
  }
  return found
})

const discoveredNodeNames = computed<string[]>(() => {
  const set = new Set<string>()
  for (const n of selectedModel.value?.nodeNames ?? []) set.add(n)
  for (const n of inspectedMeta.value?.nodeNames ?? []) set.add(n)
  return Array.from(set)
})

const discoveredMaterialSlots = computed<string[]>(() => {
  const set = new Set<string>()
  for (const s of selectedModel.value?.materialSlots ?? []) set.add(s)
  for (const s of inspectedMeta.value?.materialSlots ?? []) set.add(s)
  return Array.from(set)
})

const effectivePolygonCount = computed<number>(
  () => inspectedMeta.value?.polygonCount ?? selectedModel.value?.polygonCount ?? 0,
)

const effectiveMeshCount = computed<number>(
  () => inspectedMeta.value?.meshCount ?? selectedModel.value?.meshCount ?? 0,
)

const presetEditableSlots = computed<string[]>(() => {
  const list = ['*']
  for (const slot of discoveredMaterialSlots.value) {
    if (!list.includes(slot)) list.push(slot)
  }
  return list
})

const liveActivePreset = computed<MaterialPreset | null>(() => {
  if (showPresetForm.value && selectedModel.value) {
    const cleanOverrides: Record<string, SlotMaterialOverride> = {}
    for (const [slot, ov] of Object.entries(presetSlotMap.value)) {
      if (ov.texturePackId || ov.colorHex) {
        cleanOverrides[slot] = ov
      }
    }
    return {
      id: editingPresetId.value ?? '__draft',
      modelId: selectedModel.value.id,
      name: presetName.value || 'Draft',
      slotOverrides: cleanOverrides,
      isDefault: presetIsDefault.value,
      createdAt: '',
      updatedAt: '',
    }
  }
  return store.activePreset
})

function notify(type: 'ok' | 'err', text: string): void {
  feedback.value = { type, text }
  window.setTimeout(() => {
    if (feedback.value?.text === text) {
      feedback.value = null
    }
  }, 4200)
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function syncModelForm(model: ModelAsset | null): void {
  inspectedMeta.value = null
  turretYawDeg.value = 0
  barrelPitchDeg.value = 0
  spinRotors.value = false
  showPresetForm.value = false
  editingPresetId.value = null

  if (!model) return
  formName.value = model.name
  formCategory.value = model.category
  formDamageState.value = model.damageState
  formTagsRaw.value = model.tags.join(', ')
  formScale.value = model.scale
  formRotationDeg.value = model.rotationOffsetDeg
  formPivotY.value = model.pivotY
  formHitbox.value = {
    width: model.hitbox.width,
    length: model.hitbox.length,
    height: model.hitbox.height,
    centerY: model.hitbox.centerY,
  }
  formNodeMapping.value = {
    turretNode: model.nodeMapping.turretNode,
    barrelNode: model.nodeMapping.barrelNode,
    rotorNodes: [...model.nodeMapping.rotorNodes],
    muzzlePoint: model.nodeMapping.muzzlePoint,
    opticsPoint: model.nodeMapping.opticsPoint,
  }
  formIntactId.value = model.intactAssetId ?? ''
  formDamagedId.value = model.damagedAssetId ?? ''
  formDestroyedId.value = model.destroyedAssetId ?? ''
}

watch(selectedModel, (m) => {
  syncModelForm(m)
})

watch(selectedTexturePack, (pack) => {
  if (!pack) return
  editPackName.value = pack.name
  editPackDesc.value = pack.description ?? ''
  editPackCategory.value = pack.category
  editPackColor.value = pack.baseColorHex
  editPackRoughness.value = pack.roughnessFactor
  editPackMetalness.value = pack.metalnessFactor
  editPackHeat.value = pack.thermalHeatLevel
})

function handleInspected(meta: ModelInspectionMetadata): void {
  inspectedMeta.value = meta
}

async function handleSelectModel(model: ModelAsset): Promise<void> {
  previewTexturePackId.value = null
  await store.selectModel(model.id)
}

function handleFileInputChange(ev: Event): void {
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  uploadFile.value = file
  if (file && !uploadName.value.trim()) {
    uploadName.value = file.name.replace(/\.(glb|gltf)$/i, '')
  }
}

async function submitUploadModel(): Promise<void> {
  if (!uploadFile.value) return
  uploading.value = true
  try {
    const created = await store.uploadModel(
      uploadFile.value,
      uploadName.value,
      uploadCategory.value,
      uploadDamageState.value,
    )
    showUploadModal.value = null
    uploadFile.value = null
    uploadName.value = ''
    notify('ok', locale.value === 'uk' ? `Модель завантажено: ${created.name}` : `Uploaded: ${created.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Upload failed')
  } finally {
    uploading.value = false
  }
}

async function submitImportUrl(): Promise<void> {
  if (!uploadUrl.value.trim()) return
  uploading.value = true
  try {
    const created = await store.importModelByUrl(
      uploadUrl.value,
      uploadName.value,
      uploadCategory.value,
      uploadDamageState.value,
    )
    showUploadModal.value = null
    uploadUrl.value = ''
    uploadName.value = ''
    notify('ok', locale.value === 'uk' ? `Імпортовано: ${created.name}` : `Imported: ${created.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'URL import failed')
  } finally {
    uploading.value = false
  }
}

async function handleSaveModel(): Promise<void> {
  const model = selectedModel.value
  if (!model) return
  savingModel.value = true
  try {
    const tags = formTagsRaw.value
      .split(',')
      .map((t) => t.trim())
      .filter((t) => t.length > 0)

    await store.updateModel(model.id, {
      name: formName.value.trim() || model.name,
      category: formCategory.value,
      damageState: formDamageState.value,
      scale: Number(formScale.value) || 1,
      rotationOffsetDeg: Number(formRotationDeg.value) || 0,
      pivotY: Number(formPivotY.value) || 0,
      hitbox: {
        width: Number(formHitbox.value.width) || 1,
        length: Number(formHitbox.value.length) || 1,
        height: Number(formHitbox.value.height) || 1,
        centerY: Number(formHitbox.value.centerY) || 0,
      },
      nodeMapping: {
        turretNode: formNodeMapping.value.turretNode || null,
        barrelNode: formNodeMapping.value.barrelNode || null,
        rotorNodes: [...formNodeMapping.value.rotorNodes],
        muzzlePoint: formNodeMapping.value.muzzlePoint || null,
        opticsPoint: formNodeMapping.value.opticsPoint || null,
      },
      intactAssetId: formIntactId.value || null,
      clearIntactAssetId: !formIntactId.value,
      damagedAssetId: formDamagedId.value || null,
      clearDamagedAssetId: !formDamagedId.value,
      destroyedAssetId: formDestroyedId.value || null,
      clearDestroyedAssetId: !formDestroyedId.value,
      tags,
    })
    notify('ok', locale.value === 'uk' ? 'Параметри моделі збережено' : 'Model metadata saved')
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Save failed')
  } finally {
    savingModel.value = false
  }
}

async function handleDeleteModel(model: ModelAsset): Promise<void> {
  try {
    await store.deleteModel(model.id)
    notify('ok', locale.value === 'uk' ? `Видалено: ${model.name}` : `Deleted: ${model.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete failed')
  }
}

async function handleCaptureThumbnail(): Promise<void> {
  const model = selectedModel.value
  if (!model || !viewportRef.value) return
  capturingThumb.value = true
  try {
    const blob = await viewportRef.value.captureThumbnail()
    if (!blob) {
      notify('err', locale.value === 'uk' ? 'Не вдалося зняти кадр' : 'Failed to capture frame')
      return
    }
    await store.uploadThumbnail(model.id, blob)
    notify('ok', locale.value === 'uk' ? '2D-превʼю моделі збережено' : '2D thumbnail saved')
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Thumbnail upload failed')
  } finally {
    capturingThumb.value = false
  }
}

function toggleRotorNode(nodeName: string): void {
  const list = formNodeMapping.value.rotorNodes
  if (list.includes(nodeName)) {
    formNodeMapping.value.rotorNodes = list.filter((n) => n !== nodeName)
  } else {
    formNodeMapping.value.rotorNodes = [...list, nodeName]
  }
}

function resetTestPose(): void {
  turretYawDeg.value = 0
  barrelPitchDeg.value = 0
  spinRotors.value = false
}

// ---- Texture Packs actions ----
async function handleCreatePack(): Promise<void> {
  if (!newPackName.value.trim()) return
  savingPack.value = true
  try {
    const created = await store.createTexturePack({
      name: newPackName.value.trim(),
      description: newPackDesc.value.trim() || null,
      category: newPackCategory.value,
      baseColorHex: newPackColor.value,
      roughnessFactor: newPackRoughness.value,
      metalnessFactor: newPackMetalness.value,
      thermalHeatLevel: newPackHeat.value,
    })
    newPackName.value = ''
    newPackDesc.value = ''
    showCreatePack.value = false
    selectedPackId.value = created.id
    notify('ok', locale.value === 'uk' ? `Створено текстурний пакет: ${created.name}` : `Created pack: ${created.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Create texture pack failed')
  } finally {
    savingPack.value = false
  }
}

async function handleSavePack(): Promise<void> {
  const pack = selectedTexturePack.value
  if (!pack) return
  savingPack.value = true
  try {
    await store.updateTexturePack(pack.id, {
      name: editPackName.value.trim() || pack.name,
      description: editPackDesc.value.trim() || null,
      category: editPackCategory.value,
      baseColorHex: editPackColor.value,
      roughnessFactor: editPackRoughness.value,
      metalnessFactor: editPackMetalness.value,
      thermalHeatLevel: editPackHeat.value,
    })
    notify('ok', locale.value === 'uk' ? 'Текстурний пакет оновлено' : 'Texture pack saved')
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Update failed')
  } finally {
    savingPack.value = false
  }
}

async function handleUploadTextureMap(slot: TextureMapSlot, ev: Event): Promise<void> {
  const pack = selectedTexturePack.value
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!pack || !file) return
  uploadingMapSlot.value = slot
  try {
    await store.uploadTextureMap(pack.id, slot, file)
    notify('ok', locale.value === 'uk' ? `Карту ${slot} завантажено` : `Uploaded ${slot} map`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Map upload failed')
  } finally {
    uploadingMapSlot.value = null
  }
}

async function handleDeletePack(pack: TexturePack): Promise<void> {
  try {
    await store.deleteTexturePack(pack.id)
    if (selectedPackId.value === pack.id) selectedPackId.value = null
    if (previewTexturePackId.value === pack.id) previewTexturePackId.value = null
    notify('ok', locale.value === 'uk' ? `Видалено пакет: ${pack.name}` : `Deleted pack: ${pack.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete failed')
  }
}

function togglePreviewPack(packId: string): void {
  previewTexturePackId.value = previewTexturePackId.value === packId ? null : packId
}

// ---- Material Presets actions ----
function openCreatePreset(): void {
  editingPresetId.value = null
  presetName.value = ''
  presetIsDefault.value = store.presets.length === 0
  const map: Record<string, SlotMaterialOverride> = {}
  for (const slot of presetEditableSlots.value) {
    map[slot] = {
      texturePackId: null,
      colorHex: null,
      roughness: null,
      metalness: null,
      thermalHeat: null,
    }
  }
  presetSlotMap.value = map
  previewTexturePackId.value = null
  showPresetForm.value = true
}

function openEditPreset(preset: MaterialPreset): void {
  editingPresetId.value = preset.id
  presetName.value = preset.name
  presetIsDefault.value = preset.isDefault
  const map: Record<string, SlotMaterialOverride> = {}
  for (const slot of presetEditableSlots.value) {
    const existing = preset.slotOverrides[slot]
    map[slot] = existing
      ? { ...existing }
      : {
          texturePackId: null,
          colorHex: null,
          roughness: null,
          metalness: null,
          thermalHeat: null,
        }
  }
  presetSlotMap.value = map
  previewTexturePackId.value = null
  showPresetForm.value = true
}

function setPresetSlotPack(slot: string, packId: string): void {
  const cur = presetSlotMap.value[slot] ?? {
    texturePackId: null,
    colorHex: null,
    roughness: null,
    metalness: null,
    thermalHeat: null,
  }
  presetSlotMap.value = {
    ...presetSlotMap.value,
    [slot]: {
      ...cur,
      texturePackId: packId || null,
    },
  }
}

async function handleSavePreset(): Promise<void> {
  const model = selectedModel.value
  if (!model || !presetName.value.trim()) return

  const cleanOverrides: Record<string, SlotMaterialOverride> = {}
  for (const [slot, ov] of Object.entries(presetSlotMap.value)) {
    if (ov.texturePackId || ov.colorHex) {
      cleanOverrides[slot] = {
        texturePackId: ov.texturePackId,
        colorHex: ov.colorHex,
        roughness: ov.roughness,
        metalness: ov.metalness,
        thermalHeat: ov.thermalHeat,
      }
    }
  }

  savingPreset.value = true
  try {
    if (editingPresetId.value) {
      await store.updatePreset(model.id, editingPresetId.value, {
        name: presetName.value.trim(),
        slotOverrides: cleanOverrides,
        isDefault: presetIsDefault.value,
      })
      notify('ok', locale.value === 'uk' ? 'Пресет матеріалів оновлено' : 'Material preset updated')
    } else {
      await store.createPreset(model.id, {
        name: presetName.value.trim(),
        slotOverrides: cleanOverrides,
        isDefault: presetIsDefault.value,
      })
      notify('ok', locale.value === 'uk' ? 'Пресет матеріалів створено' : 'Material preset created')
    }
    showPresetForm.value = false
    editingPresetId.value = null
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Save preset failed')
  } finally {
    savingPreset.value = false
  }
}

async function handleSetDefaultPreset(preset: MaterialPreset): Promise<void> {
  const model = selectedModel.value
  if (!model) return
  try {
    await store.updatePreset(model.id, preset.id, {
      name: preset.name,
      slotOverrides: preset.slotOverrides,
      isDefault: true,
    })
    notify('ok', locale.value === 'uk' ? `За замовчуванням: ${preset.name}` : `Default preset: ${preset.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Failed to set default')
  }
}

async function handleDeletePreset(preset: MaterialPreset): Promise<void> {
  const model = selectedModel.value
  if (!model) return
  try {
    await store.deletePreset(model.id, preset.id)
    notify('ok', locale.value === 'uk' ? `Видалено пресет: ${preset.name}` : `Deleted preset: ${preset.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete preset failed')
  }
}

function getPackMapUrl(pack: TexturePack, slot: TextureMapSlot): string | null {
  switch (slot) {
    case 'albedo':
      return pack.albedoUrl
    case 'normal':
      return pack.normalUrl
    case 'roughness_metalness':
      return pack.roughnessMetalnessUrl
    case 'thermal':
      return pack.thermalUrl
  }
}

const TEXTURE_MAP_SLOTS: readonly { slot: TextureMapSlot; labelUk: string; labelEn: string }[] = [
  { slot: 'albedo', labelUk: 'Albedo (Колір / Камуфляж)', labelEn: 'Albedo (Color / Camo)' },
  { slot: 'normal', labelUk: 'Normal Map (Рельєф)', labelEn: 'Normal Map' },
  { slot: 'roughness_metalness', labelUk: 'Roughness / Metalness', labelEn: 'Roughness / Metalness' },
  { slot: 'thermal', labelUk: 'Thermal Mask (FLIR)', labelEn: 'Thermal Mask (FLIR)' },
]

onMounted(() => {
  void store.loadAll()
})
</script>

<template>
  <div class="flex h-full min-h-0 flex-col bg-[#1b1c1f] text-[#e2e5ea]">
    <!-- Feedback Banner -->
    <div
      v-if="feedback"
      class="shrink-0 border-b px-3 py-1.5 text-xs"
      :class="
        feedback.type === 'ok'
          ? 'border-[#33463a] bg-[#212b25] text-[#9fc5ae]'
          : 'border-[#5c3d3f] bg-[#2c2224] text-[#d6a2a2]'
      "
    >
      {{ feedback.text }}
    </div>

    <!-- 3-Column Workstation Layout -->
    <div class="flex min-h-0 flex-1 overflow-hidden">
      <!-- LEFT COLUMN: MODELS & TEXTURE PACKS LIBRARY -->
      <aside class="flex w-72 shrink-0 flex-col border-r border-[#32363d] bg-[#212327] xl:w-80">
        <!-- Switch: Models / Textures -->
        <div class="flex shrink-0 items-center justify-between border-b border-[#32363d] p-2">
          <div class="inline-flex rounded border border-[#32363d] bg-[#1b1c1f] p-0.5">
            <button
              type="button"
              class="inline-flex items-center gap-1 rounded px-2.5 py-1 text-[11px] font-medium transition-colors"
              :class="
                leftTab === 'models'
                  ? 'bg-[#2e3238] text-[#e2e5ea]'
                  : 'text-[#8c93a0] hover:text-[#d5d9e0]'
              "
              @click="leftTab = 'models'"
            >
              <Box :size="12" />
              <span>{{ locale === 'uk' ? 'Моделі' : 'Models' }} ({{ store.models.length }})</span>
            </button>
            <button
              type="button"
              class="inline-flex items-center gap-1 rounded px-2.5 py-1 text-[11px] font-medium transition-colors"
              :class="
                leftTab === 'textures'
                  ? 'bg-[#2e3238] text-[#e2e5ea]'
                  : 'text-[#8c93a0] hover:text-[#d5d9e0]'
              "
              @click="leftTab = 'textures'"
            >
              <Palette :size="12" />
              <span>{{ locale === 'uk' ? 'Текстури' : 'Textures' }} ({{ store.texturePacks.length }})</span>
            </button>
          </div>

          <button
            type="button"
            class="flex h-7 w-7 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            :title="locale === 'uk' ? 'Оновити' : 'Refresh'"
            @click="store.loadAll()"
          >
            <RefreshCw :size="11" :class="{ 'animate-spin': store.loading }" />
          </button>
        </div>

        <!-- MODELS LIBRARY TAB -->
        <template v-if="leftTab === 'models'">
          <div class="shrink-0 space-y-2 border-b border-[#32363d] p-2.5">
            <div class="flex gap-1.5">
              <button
                type="button"
                class="inline-flex h-7 flex-1 items-center justify-center gap-1 rounded border border-[#414650] bg-[#2c3037] px-2 text-[11px] font-medium text-[#e2e5ea] hover:bg-[#353a43]"
                @click="showUploadModal = showUploadModal === 'file' ? null : 'file'"
              >
                <Upload :size="11" />
                <span>{{ locale === 'uk' ? 'Завантажити .glb' : 'Upload .glb' }}</span>
              </button>
              <button
                type="button"
                class="inline-flex h-7 items-center justify-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#c4c9d1] hover:bg-[#32363d]"
                @click="showUploadModal = showUploadModal === 'url' ? null : 'url'"
              >
                <Link2 :size="11" />
                <span>URL</span>
              </button>
            </div>

            <!-- Inline Upload .glb Drawer -->
            <form
              v-if="showUploadModal === 'file'"
              class="space-y-2 rounded border border-[#3e434d] bg-[#1b1c1f] p-2.5 text-xs"
              @submit.prevent="submitUploadModel()"
            >
              <div class="flex items-center justify-between text-[11px] font-medium text-[#d5d9e0]">
                <span>{{ locale === 'uk' ? 'Завантаження .glb / .gltf' : 'Upload .glb / .gltf' }}</span>
                <button type="button" class="text-[#8c93a0] hover:text-[#e2e5ea]" @click="showUploadModal = null">
                  <X :size="12" />
                </button>
              </div>
              <input
                type="file"
                accept=".glb,.gltf"
                required
                class="w-full text-[11px] text-[#a1a7b3] file:mr-2 file:rounded file:border file:border-[#3e434d] file:bg-[#272a2f] file:px-2 file:py-1 file:text-[11px] file:text-[#e2e5ea]"
                @change="handleFileInputChange"
              />
              <input
                v-model="uploadName"
                type="text"
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Назва моделі' : 'Model name'"
              />
              <div class="grid grid-cols-2 gap-1.5">
                <select
                  v-model="uploadCategory"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-1.5 text-[11px] text-[#e2e5ea]"
                >
                  <option v-for="c in ASSET_CATEGORIES" :key="c.code" :value="c.code">
                    {{ locale === 'uk' ? c.labelUk : c.labelEn }}
                  </option>
                </select>
                <select
                  v-model="uploadDamageState"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-1.5 text-[11px] text-[#e2e5ea]"
                >
                  <option v-for="d in DAMAGE_STATES" :key="d.code" :value="d.code">
                    {{ d.code }}
                  </option>
                </select>
              </div>
              <button
                type="submit"
                :disabled="uploading || !uploadFile"
                class="h-7 w-full rounded border border-[#454b56] bg-[#30343c] text-xs font-medium text-[#e2e5ea] hover:bg-[#3a3f49] disabled:opacity-45"
              >
                {{ uploading ? (locale === 'uk' ? 'Завантаження...' : 'Uploading...') : locale === 'uk' ? 'Завантажити' : 'Upload' }}
              </button>
            </form>

            <!-- Inline Import by URL Drawer -->
            <form
              v-if="showUploadModal === 'url'"
              class="space-y-2 rounded border border-[#3e434d] bg-[#1b1c1f] p-2.5 text-xs"
              @submit.prevent="submitImportUrl()"
            >
              <div class="flex items-center justify-between text-[11px] font-medium text-[#d5d9e0]">
                <span>{{ locale === 'uk' ? 'Імпорт .glb за URL' : 'Import .glb by URL' }}</span>
                <button type="button" class="text-[#8c93a0] hover:text-[#e2e5ea]" @click="showUploadModal = null">
                  <X :size="12" />
                </button>
              </div>
              <input
                v-model="uploadUrl"
                type="url"
                required
                placeholder="https://.../model.glb"
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              />
              <input
                v-model="uploadName"
                type="text"
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Назва моделі' : 'Model name'"
              />
              <div class="grid grid-cols-2 gap-1.5">
                <select
                  v-model="uploadCategory"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-1.5 text-[11px] text-[#e2e5ea]"
                >
                  <option v-for="c in ASSET_CATEGORIES" :key="c.code" :value="c.code">
                    {{ locale === 'uk' ? c.labelUk : c.labelEn }}
                  </option>
                </select>
                <select
                  v-model="uploadDamageState"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-1.5 text-[11px] text-[#e2e5ea]"
                >
                  <option v-for="d in DAMAGE_STATES" :key="d.code" :value="d.code">
                    {{ d.code }}
                  </option>
                </select>
              </div>
              <button
                type="submit"
                :disabled="uploading"
                class="h-7 w-full rounded border border-[#454b56] bg-[#30343c] text-xs font-medium text-[#e2e5ea] hover:bg-[#3a3f49] disabled:opacity-45"
              >
                {{ uploading ? (locale === 'uk' ? 'Імпорт...' : 'Importing...') : locale === 'uk' ? 'Імпортувати' : 'Import' }}
              </button>
            </form>

            <!-- Filters -->
            <div class="relative">
              <Search
                :size="12"
                class="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-[#707784]"
              />
              <input
                v-model="modelSearch"
                type="text"
                class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-7 pr-2 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Пошук моделей...' : 'Search models...'"
              />
            </div>
            <div class="grid grid-cols-2 gap-1.5">
              <select
                v-model="modelCategoryFilter"
                class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 text-[11px] text-[#d5d9e0]"
              >
                <option value="">{{ locale === 'uk' ? 'Усі категорії' : 'All categories' }}</option>
                <option v-for="c in ASSET_CATEGORIES" :key="c.code" :value="c.code">
                  {{ locale === 'uk' ? c.labelUk : c.labelEn }}
                </option>
              </select>
              <select
                v-model="modelDamageFilter"
                class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 text-[11px] text-[#d5d9e0]"
              >
                <option value="">{{ locale === 'uk' ? 'Усі стани' : 'All states' }}</option>
                <option v-for="d in DAMAGE_STATES" :key="d.code" :value="d.code">
                  {{ d.code }}
                </option>
              </select>
            </div>
          </div>

          <!-- Model List -->
          <div class="min-h-0 flex-1 space-y-1.5 overflow-y-auto p-2">
            <div v-if="filteredModels.length === 0" class="py-8 text-center text-xs text-[#7c8390]">
              {{ locale === 'uk' ? 'Моделей не знайдено' : 'No models found' }}
            </div>

            <div
              v-for="model in filteredModels"
              :key="model.id"
              class="group flex cursor-pointer items-center gap-2.5 rounded border p-2 transition-colors"
              :class="
                store.selectedModelId === model.id
                  ? 'border-[#555c68] bg-[#2c3037]'
                  : 'border-[#2d3138] bg-[#1d1f23] hover:border-[#3e434d] hover:bg-[#25282e]'
              "
              @click="handleSelectModel(model)"
            >
              <div
                class="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded border border-[#32363d] bg-[#181a1e]"
              >
                <AuthorizedImage
                  :src="model.thumbnailUrl"
                  :cache-key="model.updatedAt"
                  :alt="model.name"
                >
                  <Box :size="18" class="text-[#666d7a]" />
                </AuthorizedImage>
              </div>

              <div class="min-w-0 flex-1">
                <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ model.name }}</div>
                <div class="mt-0.5 flex items-center gap-1.5 font-mono text-[10px] text-[#8c93a0]">
                  <span>{{ model.category }}</span>
                  <span>·</span>
                  <span>{{ model.damageState }}</span>
                </div>
                <div class="mt-0.5 font-mono text-[10px] text-[#6d7482]">
                  {{ model.polygonCount.toLocaleString() }} tris · {{ formatFileSize(model.fileSizeBytes) }}
                </div>
              </div>

              <button
                type="button"
                class="flex h-6 w-6 shrink-0 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] opacity-0 transition-opacity hover:bg-[#382a2c] group-hover:opacity-100"
                :title="locale === 'uk' ? 'Видалити модель' : 'Delete model'"
                @click.stop="handleDeleteModel(model)"
              >
                <Trash2 :size="11" />
              </button>
            </div>
          </div>
        </template>

        <!-- TEXTURE PACKS LIBRARY TAB -->
        <template v-else>
          <div class="shrink-0 space-y-2 border-b border-[#32363d] p-2.5">
            <button
              type="button"
              class="inline-flex h-7 w-full items-center justify-center gap-1 rounded border border-[#414650] bg-[#2c3037] px-2 text-[11px] font-medium text-[#e2e5ea] hover:bg-[#353a43]"
              @click="showCreatePack = !showCreatePack"
            >
              <Plus :size="12" />
              <span>{{ locale === 'uk' ? 'Новий пакет текстур' : 'New Texture Pack' }}</span>
            </button>

            <form
              v-if="showCreatePack"
              class="space-y-2 rounded border border-[#3e434d] bg-[#1b1c1f] p-2.5 text-xs"
              @submit.prevent="handleCreatePack()"
            >
              <input
                v-model="newPackName"
                required
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Назва (напр. ЗСУ Піксель ММ-14)' : 'Pack name'"
              />
              <select
                v-model="newPackCategory"
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-[11px] text-[#e2e5ea]"
              >
                <option v-for="c in TEXTURE_CATEGORIES" :key="c.code" :value="c.code">
                  {{ locale === 'uk' ? c.labelUk : c.labelEn }}
                </option>
              </select>
              <div class="flex items-center gap-2">
                <input
                  v-model="newPackColor"
                  type="color"
                  class="h-7 w-9 cursor-pointer rounded border border-[#363b43] bg-[#212327] p-0.5"
                />
                <input
                  v-model="newPackColor"
                  type="text"
                  class="h-7 flex-1 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea]"
                />
              </div>
              <button
                type="submit"
                :disabled="savingPack"
                class="h-7 w-full rounded border border-[#454b56] bg-[#30343c] text-xs font-medium text-[#e2e5ea] hover:bg-[#3a3f49]"
              >
                {{ locale === 'uk' ? 'Створити пакет' : 'Create Pack' }}
              </button>
            </form>

            <div class="flex gap-1.5">
              <input
                v-model="textureSearch"
                type="text"
                class="h-7 flex-1 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Пошук...' : 'Search...'"
              />
              <select
                v-model="textureCategoryFilter"
                class="h-7 w-28 rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 text-[11px] text-[#d5d9e0]"
              >
                <option value="">{{ locale === 'uk' ? 'Усі' : 'All' }}</option>
                <option v-for="c in TEXTURE_CATEGORIES" :key="c.code" :value="c.code">
                  {{ c.code }}
                </option>
              </select>
            </div>
          </div>

          <!-- Texture Pack List + Editor -->
          <div class="min-h-0 flex-1 space-y-2 overflow-y-auto p-2">
            <div
              v-for="pack in filteredTexturePacks"
              :key="pack.id"
              class="rounded border transition-colors"
              :class="
                selectedPackId === pack.id
                  ? 'border-[#555c68] bg-[#2a2e35]'
                  : 'border-[#2d3138] bg-[#1d1f23] hover:border-[#3e434d]'
              "
            >
              <div
                class="flex cursor-pointer items-center gap-2 p-2"
                @click="selectedPackId = selectedPackId === pack.id ? null : pack.id"
              >
                <div
                  class="h-8 w-8 shrink-0 overflow-hidden rounded border border-[#3e434d]"
                  :style="{ backgroundColor: pack.baseColorHex }"
                >
                  <AuthorizedImage
                    :src="pack.albedoUrl"
                    :cache-key="pack.updatedAt"
                    :alt="pack.name"
                  />
                </div>
                <div class="min-w-0 flex-1">
                  <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ pack.name }}</div>
                  <div class="font-mono text-[10px] text-[#8c93a0]">
                    {{ pack.category }} · FLIR {{ Math.round(pack.thermalHeatLevel * 100) }}%
                  </div>
                </div>
                <button
                  type="button"
                  class="flex h-6 items-center gap-1 rounded border px-1.5 text-[10px]"
                  :class="
                    previewTexturePackId === pack.id
                      ? 'border-[#5c7868] bg-[#24322a] text-[#a7ccb6]'
                      : 'border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:text-[#e2e5ea]'
                  "
                  :title="locale === 'uk' ? 'Приміряти на 3D-модель' : 'Preview on 3D model'"
                  @click.stop="togglePreviewPack(pack.id)"
                >
                  <Eye :size="10" />
                </button>
              </div>

              <!-- Expanded Texture Pack Editor -->
              <div
                v-if="selectedPackId === pack.id"
                class="space-y-2.5 border-t border-[#363b43] bg-[#1b1c1f] p-2.5 text-[11px]"
              >
                <input
                  v-model="editPackName"
                  type="text"
                  class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea]"
                />
                <div class="flex items-center gap-2">
                  <input
                    v-model="editPackColor"
                    type="color"
                    class="h-7 w-9 cursor-pointer rounded border border-[#363b43] bg-[#212327] p-0.5"
                  />
                  <input
                    v-model="editPackColor"
                    type="text"
                    class="h-7 flex-1 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea]"
                  />
                </div>

                <!-- PBR & FLIR sliders -->
                <div class="space-y-1.5">
                  <label class="block">
                    <div class="flex justify-between text-[#9ca3af]">
                      <span>Roughness</span>
                      <span class="font-mono">{{ editPackRoughness.toFixed(2) }}</span>
                    </div>
                    <input
                      v-model.number="editPackRoughness"
                      type="range"
                      min="0"
                      max="1"
                      step="0.02"
                      class="w-full accent-[#7c8798]"
                    />
                  </label>
                  <label class="block">
                    <div class="flex justify-between text-[#9ca3af]">
                      <span>Metalness</span>
                      <span class="font-mono">{{ editPackMetalness.toFixed(2) }}</span>
                    </div>
                    <input
                      v-model.number="editPackMetalness"
                      type="range"
                      min="0"
                      max="1"
                      step="0.02"
                      class="w-full accent-[#7c8798]"
                    />
                  </label>
                  <label class="block">
                    <div class="flex justify-between text-[#9ca3af]">
                      <span>FLIR Heat Level</span>
                      <span class="font-mono">{{ editPackHeat.toFixed(2) }}</span>
                    </div>
                    <input
                      v-model.number="editPackHeat"
                      type="range"
                      min="0"
                      max="1"
                      step="0.02"
                      class="w-full accent-[#b09362]"
                    />
                  </label>
                </div>

                <!-- 4 Texture Map Upload Slots -->
                <div class="space-y-1.5 pt-1">
                  <div
                    v-for="item in TEXTURE_MAP_SLOTS"
                    :key="item.slot"
                    class="flex items-center justify-between gap-2 rounded border border-[#2d3138] bg-[#212327] p-1.5"
                  >
                    <div class="flex min-w-0 items-center gap-2">
                      <div
                        class="flex h-7 w-7 shrink-0 items-center justify-center overflow-hidden rounded border border-[#363b43] bg-[#181a1e]"
                      >
                        <AuthorizedImage
                          :src="getPackMapUrl(pack, item.slot)"
                          :cache-key="pack.updatedAt"
                          :alt="item.slot"
                        >
                          <span class="font-mono text-[8px] text-[#666d7a]">—</span>
                        </AuthorizedImage>
                      </div>
                      <span class="truncate text-[10px] text-[#c4c9d1]">
                        {{ locale === 'uk' ? item.labelUk : item.labelEn }}
                      </span>
                    </div>
                    <label
                      class="shrink-0 cursor-pointer rounded border border-[#3e434d] bg-[#2a2e35] px-2 py-0.5 text-[10px] text-[#e2e5ea] hover:bg-[#353a43]"
                    >
                      {{ uploadingMapSlot === item.slot ? '...' : 'PNG' }}
                      <input
                        type="file"
                        accept="image/png,image/jpeg,image/webp"
                        class="hidden"
                        @change="handleUploadTextureMap(item.slot, $event)"
                      />
                    </label>
                  </div>
                </div>

                <div class="flex items-center justify-between gap-1.5 pt-1">
                  <button
                    type="button"
                    :disabled="savingPack"
                    class="inline-flex h-7 flex-1 items-center justify-center gap-1 rounded border border-[#454b56] bg-[#30343c] text-[11px] font-medium text-[#e2e5ea] hover:bg-[#3a3f49]"
                    @click="handleSavePack()"
                  >
                    <Save :size="11" />
                    <span>{{ locale === 'uk' ? 'Зберегти' : 'Save' }}</span>
                  </button>
                  <button
                    type="button"
                    class="flex h-7 w-7 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c]"
                    @click="handleDeletePack(pack)"
                  >
                    <Trash2 :size="11" />
                  </button>
                </div>
              </div>
            </div>
          </div>
        </template>
      </aside>

      <!-- CENTER COLUMN: THREE.JS 3D INSPECTOR VIEWPORT -->
      <main class="relative flex min-w-0 flex-1 flex-col bg-[#181a1e]">
        <!-- Minimal Top Overlay Toolbar -->
        <div
          class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#212327] px-3 py-1.5"
        >
          <!-- EO / FLIR WHOT / FLIR BHOT + Overlays -->
          <div class="flex flex-wrap items-center gap-1.5">
            <div class="inline-flex rounded border border-[#363b43] bg-[#1b1c1f] p-0.5">
              <button
                type="button"
                class="rounded px-2 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  renderMode === 'EO'
                    ? 'bg-[#32363d] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="renderMode = 'EO'"
              >
                EO
              </button>
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  renderMode === 'FLIR_WHOT'
                    ? 'bg-[#32363d] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="renderMode = 'FLIR_WHOT'"
              >
                <Flame :size="10" />
                <span>FLIR WHOT</span>
              </button>
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded px-2 py-0.5 text-[11px] font-medium transition-colors"
                :class="
                  renderMode === 'FLIR_BHOT'
                    ? 'bg-[#32363d] text-[#e2e5ea]'
                    : 'text-[#8c93a0] hover:text-[#d5d9e0]'
                "
                @click="renderMode = 'FLIR_BHOT'"
              >
                <Flame :size="10" />
                <span>FLIR BHOT</span>
              </button>
            </div>

            <button
              type="button"
              class="inline-flex h-7 items-center gap-1 rounded border px-2 text-[11px] transition-colors"
              :class="
                showHitbox
                  ? 'border-[#505866] bg-[#2e333c] text-[#e2e5ea]'
                  : 'border-[#363b43] bg-[#272a2f] text-[#9ca3af] hover:text-[#e2e5ea]'
              "
              @click="showHitbox = !showHitbox"
            >
              <Box :size="11" />
              <span>{{ locale === 'uk' ? 'Хітбокс' : 'Hitbox' }}</span>
            </button>

            <button
              type="button"
              class="inline-flex h-7 items-center gap-1 rounded border px-2 text-[11px] transition-colors"
              :class="
                showNodeMarkers
                  ? 'border-[#505866] bg-[#2e333c] text-[#e2e5ea]'
                  : 'border-[#363b43] bg-[#272a2f] text-[#9ca3af] hover:text-[#e2e5ea]'
              "
              @click="showNodeMarkers = !showNodeMarkers"
            >
              <Crosshair :size="11" />
              <span>{{ locale === 'uk' ? 'Вузли' : 'Markers' }}</span>
            </button>

            <button
              type="button"
              class="inline-flex h-7 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
              :title="locale === 'uk' ? 'Скинути камеру' : 'Reset camera'"
              @click="viewportRef?.resetCamera()"
            >
              <RotateCcw :size="11" />
            </button>
          </div>

          <!-- Quick Preset Dropdown + Capture Thumbnail -->
          <div class="flex flex-wrap items-center gap-1.5">
            <div v-if="previewTexturePack" class="flex items-center gap-1 rounded border border-[#4a5c50] bg-[#212b25] px-2 py-0.5 text-[11px] text-[#9fc5ae]">
              <span>{{ locale === 'uk' ? 'Примірка:' : 'Preview:' }} {{ previewTexturePack.name }}</span>
              <button type="button" @click="previewTexturePackId = null">
                <X :size="11" />
              </button>
            </div>

            <select
              v-if="selectedModel"
              :value="store.activePresetId ?? ''"
              class="h-7 max-w-[190px] rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-[11px] text-[#e2e5ea] focus:outline-none"
              @change="
                previewTexturePackId = null;
                store.activePresetId = ($event.target as HTMLSelectElement).value || null
              "
            >
              <option value="">
                {{ locale === 'uk' ? 'Оригінальні матеріали .glb' : 'Original .glb materials' }}
              </option>
              <option v-for="preset in store.presets" :key="preset.id" :value="preset.id">
                {{ preset.name }}{{ preset.isDefault ? ' ★' : '' }}
              </option>
            </select>

            <button
              v-if="selectedModel"
              type="button"
              :disabled="capturingThumb"
              class="inline-flex h-7 items-center gap-1 rounded border border-[#3e434d] bg-[#2a2e35] px-2.5 text-[11px] text-[#e2e5ea] hover:bg-[#343942] disabled:opacity-45"
              @click="handleCaptureThumbnail()"
            >
              <Camera :size="11" />
              <span>{{ locale === 'uk' ? '2D превʼю' : 'Capture 2D' }}</span>
            </button>
          </div>
        </div>

        <!-- Three.js Canvas -->
        <div class="min-h-0 flex-1">
          <ModelViewport3D
            ref="viewportRef"
            :model-url="selectedModel?.fileUrl ?? null"
            :scale="formScale"
            :rotation-offset-deg="formRotationDeg"
            :pivot-y="formPivotY"
            :hitbox="formHitbox"
            :node-mapping="formNodeMapping"
            :show-hitbox="showHitbox"
            :show-node-markers="showNodeMarkers"
            :render-mode="renderMode"
            :turret-yaw-deg="turretYawDeg"
            :barrel-pitch-deg="barrelPitchDeg"
            :spin-rotors="spinRotors"
            :active-preset="liveActivePreset"
            :preview-texture-pack="previewTexturePack"
            :texture-packs="store.texturePacks"
            @inspected="handleInspected"
          />
        </div>
      </main>

      <!-- RIGHT COLUMN: MODEL INSPECTOR (3 TABS) -->
      <aside class="flex w-80 shrink-0 flex-col border-l border-[#32363d] bg-[#212327] xl:w-96">
        <!-- Inspector Tabs -->
        <div class="flex shrink-0 items-center gap-1 border-b border-[#32363d] px-2 py-1.5">
          <button
            type="button"
            class="flex-1 rounded px-2 py-1 text-[11px] font-medium transition-colors"
            :class="
              inspectorTab === 'transform'
                ? 'bg-[#2e3238] text-[#e2e5ea]'
                : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
            "
            @click="inspectorTab = 'transform'"
          >
            {{ locale === 'uk' ? 'Трансформація' : 'Transform' }}
          </button>
          <button
            type="button"
            class="flex-1 rounded px-2 py-1 text-[11px] font-medium transition-colors"
            :class="
              inspectorTab === 'nodes'
                ? 'bg-[#2e3238] text-[#e2e5ea]'
                : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
            "
            @click="inspectorTab = 'nodes'"
          >
            {{ locale === 'uk' ? 'Вузли і стани' : 'Nodes & States' }}
          </button>
          <button
            type="button"
            class="flex-1 rounded px-2 py-1 text-[11px] font-medium transition-colors"
            :class="
              inspectorTab === 'presets'
                ? 'bg-[#2e3238] text-[#e2e5ea]'
                : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
            "
            @click="inspectorTab = 'presets'"
          >
            {{ locale === 'uk' ? 'Камуфляжі' : 'Camos' }} ({{ store.presets.length }})
          </button>
        </div>

        <div
          v-if="!selectedModel"
          class="flex flex-1 items-center justify-center p-6 text-center text-xs text-[#7c8390]"
        >
          {{ locale === 'uk' ? 'Оберіть модель для налаштування' : 'Select a model to inspect' }}
        </div>

        <div v-else class="min-h-0 flex-1 overflow-y-auto p-3">
          <!-- TAB 1: TRANSFORM & HITBOX -->
          <form
            v-if="inspectorTab === 'transform'"
            class="space-y-3"
            @submit.prevent="handleSaveModel()"
          >
            <!-- Geometry Telemetry Summary -->
            <div class="grid grid-cols-2 gap-1.5 rounded border border-[#2f333b] bg-[#1b1c1f] p-2 font-mono text-[10px] text-[#9ca3af]">
              <div>
                <span class="text-[#6d7482]">POLYGONS:</span>
                <span class="ml-1 text-[#e2e5ea]">{{ effectivePolygonCount.toLocaleString() }}</span>
              </div>
              <div>
                <span class="text-[#6d7482]">MESHES:</span>
                <span class="ml-1 text-[#e2e5ea]">{{ effectiveMeshCount }}</span>
              </div>
              <div>
                <span class="text-[#6d7482]">NODES:</span>
                <span class="ml-1 text-[#e2e5ea]">{{ discoveredNodeNames.length }}</span>
              </div>
              <div>
                <span class="text-[#6d7482]">SLOTS:</span>
                <span class="ml-1 text-[#e2e5ea]">{{ discoveredMaterialSlots.length }}</span>
              </div>
            </div>

            <!-- Basic Info -->
            <div class="space-y-2">
              <label class="flex flex-col gap-1">
                <span class="text-[11px] text-[#9ca3af]">{{ locale === 'uk' ? 'Назва' : 'Name' }}</span>
                <input
                  v-model="formName"
                  type="text"
                  required
                  class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                />
              </label>

              <div class="grid grid-cols-2 gap-2">
                <label class="flex flex-col gap-1">
                  <span class="text-[11px] text-[#9ca3af]">{{ locale === 'uk' ? 'Категорія' : 'Category' }}</span>
                  <select
                    v-model="formCategory"
                    class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea]"
                  >
                    <option v-for="c in ASSET_CATEGORIES" :key="c.code" :value="c.code">
                      {{ locale === 'uk' ? c.labelUk : c.labelEn }}
                    </option>
                  </select>
                </label>

                <label class="flex flex-col gap-1">
                  <span class="text-[11px] text-[#9ca3af]">{{ locale === 'uk' ? 'Стан' : 'Damage State' }}</span>
                  <select
                    v-model="formDamageState"
                    class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea]"
                  >
                    <option v-for="d in DAMAGE_STATES" :key="d.code" :value="d.code">
                      {{ d.code }}
                    </option>
                  </select>
                </label>
              </div>

              <label class="flex flex-col gap-1">
                <span class="text-[11px] text-[#9ca3af]">{{ locale === 'uk' ? 'Теги (через кому)' : 'Tags' }}</span>
                <input
                  v-model="formTagsRaw"
                  type="text"
                  class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                />
              </label>
            </div>

            <!-- Live Transform Alignment -->
            <div class="space-y-2 rounded border border-[#2f333b] bg-[#1b1c1f] p-2.5">
              <div class="flex items-center gap-1.5 text-[11px] font-medium text-[#d5d9e0]">
                <Sliders :size="12" />
                <span>{{ locale === 'uk' ? 'Вирівнювання моделі (y = 0)' : 'Model Alignment (y = 0)' }}</span>
              </div>

              <label class="flex flex-col gap-1">
                <div class="flex justify-between text-[11px] text-[#9ca3af]">
                  <span>{{ locale === 'uk' ? 'Масштаб (scale)' : 'Scale' }}</span>
                  <span class="font-mono text-[#d5d9e0]">{{ formScale.toFixed(2) }}×</span>
                </div>
                <div class="flex items-center gap-2">
                  <input
                    v-model.number="formScale"
                    type="range"
                    min="0.05"
                    max="5"
                    step="0.05"
                    class="flex-1 accent-[#7c8798]"
                  />
                  <input
                    v-model.number="formScale"
                    type="number"
                    step="0.05"
                    min="0.01"
                    class="h-7 w-16 rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea]"
                  />
                </div>
              </label>

              <label class="flex flex-col gap-1">
                <div class="flex justify-between text-[11px] text-[#9ca3af]">
                  <span>{{ locale === 'uk' ? 'Поворот по Y (°)' : 'Yaw Offset (°)' }}</span>
                  <span class="font-mono text-[#d5d9e0]">{{ formRotationDeg }}°</span>
                </div>
                <div class="flex items-center gap-2">
                  <input
                    v-model.number="formRotationDeg"
                    type="range"
                    min="-180"
                    max="180"
                    step="5"
                    class="flex-1 accent-[#7c8798]"
                  />
                  <input
                    v-model.number="formRotationDeg"
                    type="number"
                    step="1"
                    class="h-7 w-16 rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea]"
                  />
                </div>
              </label>

              <label class="flex flex-col gap-1">
                <div class="flex justify-between text-[11px] text-[#9ca3af]">
                  <span>{{ locale === 'uk' ? 'Зміщення опори (pivotY, м)' : 'Pivot Y Offset (m)' }}</span>
                  <span class="font-mono text-[#d5d9e0]">{{ formPivotY.toFixed(2) }} m</span>
                </div>
                <div class="flex items-center gap-2">
                  <input
                    v-model.number="formPivotY"
                    type="range"
                    min="-3"
                    max="3"
                    step="0.05"
                    class="flex-1 accent-[#7c8798]"
                  />
                  <input
                    v-model.number="formPivotY"
                    type="number"
                    step="0.05"
                    class="h-7 w-16 rounded border border-[#363b43] bg-[#212327] px-1.5 font-mono text-[11px] text-[#e2e5ea]"
                  />
                </div>
              </label>
            </div>

            <!-- 3D Hitbox Spec -->
            <div class="space-y-2 rounded border border-[#2f333b] bg-[#1b1c1f] p-2.5">
              <div class="text-[11px] font-medium text-[#d5d9e0]">
                {{ locale === 'uk' ? '3D Хітбокс колізії / балістики (м)' : '3D Collision & Ballistic Hitbox (m)' }}
              </div>
              <div class="grid grid-cols-2 gap-2">
                <label class="flex flex-col gap-0.5">
                  <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Ширина (X)' : 'Width (X)' }}</span>
                  <input
                    v-model.number="formHitbox.width"
                    type="number"
                    step="0.1"
                    min="0.1"
                    class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea]"
                  />
                </label>
                <label class="flex flex-col gap-0.5">
                  <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Довжина (Z)' : 'Length (Z)' }}</span>
                  <input
                    v-model.number="formHitbox.length"
                    type="number"
                    step="0.1"
                    min="0.1"
                    class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea]"
                  />
                </label>
                <label class="flex flex-col gap-0.5">
                  <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Висота (Y)' : 'Height (Y)' }}</span>
                  <input
                    v-model.number="formHitbox.height"
                    type="number"
                    step="0.1"
                    min="0.1"
                    class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea]"
                  />
                </label>
                <label class="flex flex-col gap-0.5">
                  <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Центр по Y' : 'Center Y' }}</span>
                  <input
                    v-model.number="formHitbox.centerY"
                    type="number"
                    step="0.1"
                    class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea]"
                  />
                </label>
              </div>
            </div>

            <button
              type="submit"
              :disabled="savingModel"
              class="inline-flex h-8 w-full items-center justify-center gap-1.5 rounded border border-[#454b56] bg-[#30343c] text-xs font-medium text-[#e2e5ea] hover:bg-[#3a3f49] disabled:opacity-50"
            >
              <Save :size="13" />
              <span>{{ savingModel ? (locale === 'uk' ? 'Збереження...' : 'Saving...') : locale === 'uk' ? 'Зберегти трансформацію' : 'Save Transform' }}</span>
            </button>
          </form>

          <!-- TAB 2: NODES, LIVE ANIMATION TESTER & DAMAGE STATES -->
          <form
            v-else-if="inspectorTab === 'nodes'"
            class="space-y-3"
            @submit.prevent="handleSaveModel()"
          >
            <!-- Node Rig Mapping -->
            <div class="space-y-2 rounded border border-[#2f333b] bg-[#1b1c1f] p-2.5">
              <div class="text-[11px] font-medium text-[#d5d9e0]">
                {{ locale === 'uk' ? 'Привʼязка вузлів 3D-сцени (.glb)' : '3D Scene Graph Node Mapping' }}
              </div>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Башта (turretNode)' : 'Turret Node' }}</span>
                <select
                  :value="formNodeMapping.turretNode ?? ''"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea]"
                  @change="formNodeMapping.turretNode = ($event.target as HTMLSelectElement).value || null"
                >
                  <option value="">—</option>
                  <option v-for="n in discoveredNodeNames" :key="n" :value="n">{{ n }}</option>
                </select>
              </label>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Ствол / Гармата (barrelNode)' : 'Barrel Node' }}</span>
                <select
                  :value="formNodeMapping.barrelNode ?? ''"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea]"
                  @change="formNodeMapping.barrelNode = ($event.target as HTMLSelectElement).value || null"
                >
                  <option value="">—</option>
                  <option v-for="n in discoveredNodeNames" :key="n" :value="n">{{ n }}</option>
                </select>
              </label>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Дульний зріз (muzzlePoint)' : 'Muzzle Point' }}</span>
                <select
                  :value="formNodeMapping.muzzlePoint ?? ''"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea]"
                  @change="formNodeMapping.muzzlePoint = ($event.target as HTMLSelectElement).value || null"
                >
                  <option value="">—</option>
                  <option v-for="n in discoveredNodeNames" :key="n" :value="n">{{ n }}</option>
                </select>
              </label>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">{{ locale === 'uk' ? 'Оптика / Камера (opticsPoint)' : 'Optics Point' }}</span>
                <select
                  :value="formNodeMapping.opticsPoint ?? ''"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-[11px] text-[#e2e5ea]"
                  @change="formNodeMapping.opticsPoint = ($event.target as HTMLSelectElement).value || null"
                >
                  <option value="">—</option>
                  <option v-for="n in discoveredNodeNames" :key="n" :value="n">{{ n }}</option>
                </select>
              </label>

              <div class="space-y-1">
                <span class="text-[10px] text-[#9ca3af]">
                  {{ locale === 'uk' ? 'Ротори / Гвинти (rotorNodes)' : 'Rotor Nodes' }}
                </span>
                <div
                  v-if="discoveredNodeNames.length === 0"
                  class="text-[10px] text-[#6d7482]"
                >
                  {{ locale === 'uk' ? 'Немає іменованих вузлів' : 'No named nodes found' }}
                </div>
                <div v-else class="flex max-h-24 flex-wrap gap-1 overflow-y-auto pt-0.5">
                  <button
                    v-for="n in discoveredNodeNames"
                    :key="n"
                    type="button"
                    class="rounded border px-1.5 py-0.5 font-mono text-[10px] transition-colors"
                    :class="
                      formNodeMapping.rotorNodes.includes(n)
                        ? 'border-[#5a6678] bg-[#2e3540] text-[#e2e5ea]'
                        : 'border-[#32363d] bg-[#212327] text-[#8c93a0] hover:text-[#d5d9e0]'
                    "
                    @click="toggleRotorNode(n)"
                  >
                    {{ n }}
                  </button>
                </div>
              </div>
            </div>

            <!-- Live Animation Tester -->
            <div class="space-y-2 rounded border border-[#2f333b] bg-[#1b1c1f] p-2.5">
              <div class="flex items-center justify-between">
                <span class="text-[11px] font-medium text-[#d5d9e0]">
                  {{ locale === 'uk' ? 'Тест анімації вузлів' : 'Live Node Animation Test' }}
                </span>
                <button
                  type="button"
                  class="text-[10px] text-[#8c93a0] hover:text-[#e2e5ea]"
                  @click="resetTestPose()"
                >
                  {{ locale === 'uk' ? 'Скинути' : 'Reset' }}
                </button>
              </div>

              <label class="block">
                <div class="flex justify-between text-[10px] text-[#9ca3af]">
                  <span>{{ locale === 'uk' ? 'Поворот башти (Yaw)' : 'Turret Yaw' }}</span>
                  <span class="font-mono text-[#e2e5ea]">{{ turretYawDeg }}°</span>
                </div>
                <input
                  v-model.number="turretYawDeg"
                  type="range"
                  min="-180"
                  max="180"
                  step="1"
                  :disabled="!formNodeMapping.turretNode"
                  class="w-full accent-[#7c8798] disabled:opacity-35"
                />
              </label>

              <label class="block">
                <div class="flex justify-between text-[10px] text-[#9ca3af]">
                  <span>{{ locale === 'uk' ? 'Кут ствола (Pitch)' : 'Barrel Pitch' }}</span>
                  <span class="font-mono text-[#e2e5ea]">{{ barrelPitchDeg }}°</span>
                </div>
                <input
                  v-model.number="barrelPitchDeg"
                  type="range"
                  min="-10"
                  max="45"
                  step="1"
                  :disabled="!formNodeMapping.barrelNode"
                  class="w-full accent-[#7c8798] disabled:opacity-35"
                />
              </label>

              <button
                type="button"
                :disabled="formNodeMapping.rotorNodes.length === 0"
                class="inline-flex h-7 w-full items-center justify-center gap-1.5 rounded border text-[11px] transition-colors disabled:opacity-35"
                :class="
                  spinRotors
                    ? 'border-[#4a6354] bg-[#223027] text-[#a7ccb6]'
                    : 'border-[#363b43] bg-[#272a2f] text-[#c4c9d1] hover:bg-[#32363d]'
                "
                @click="spinRotors = !spinRotors"
              >
                <Square v-if="spinRotors" :size="11" />
                <Play v-else :size="11" />
                <span>
                  {{
                    spinRotors
                      ? locale === 'uk'
                        ? 'Зупинити обертання роторів'
                        : 'Stop Rotor Spin'
                      : locale === 'uk'
                        ? 'Запустити обертання роторів'
                        : 'Spin Rotors'
                  }}
                </span>
              </button>
            </div>

            <!-- Damage State Links -->
            <div class="space-y-2 rounded border border-[#2f333b] bg-[#1b1c1f] p-2.5">
              <div class="text-[11px] font-medium text-[#d5d9e0]">
                {{ locale === 'uk' ? 'Звʼязки станів пошкоджень' : 'Damage State Model Links' }}
              </div>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">INTACT</span>
                <select
                  v-model="formIntactId"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 text-[11px] text-[#e2e5ea]"
                >
                  <option value="">—</option>
                  <option v-for="m in store.models" :key="m.id" :value="m.id">
                    {{ m.name }} ({{ m.damageState }})
                  </option>
                </select>
              </label>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">DAMAGED</span>
                <select
                  v-model="formDamagedId"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 text-[11px] text-[#e2e5ea]"
                >
                  <option value="">—</option>
                  <option v-for="m in store.models" :key="m.id" :value="m.id">
                    {{ m.name }} ({{ m.damageState }})
                  </option>
                </select>
              </label>

              <label class="flex flex-col gap-1">
                <span class="text-[10px] text-[#9ca3af]">DESTROYED</span>
                <select
                  v-model="formDestroyedId"
                  class="h-7 rounded border border-[#363b43] bg-[#212327] px-2 text-[11px] text-[#e2e5ea]"
                >
                  <option value="">—</option>
                  <option v-for="m in store.models" :key="m.id" :value="m.id">
                    {{ m.name }} ({{ m.damageState }})
                  </option>
                </select>
              </label>
            </div>

            <button
              type="submit"
              :disabled="savingModel"
              class="inline-flex h-8 w-full items-center justify-center gap-1.5 rounded border border-[#454b56] bg-[#30343c] text-xs font-medium text-[#e2e5ea] hover:bg-[#3a3f49] disabled:opacity-50"
            >
              <Save :size="13" />
              <span>{{ locale === 'uk' ? 'Зберегти вузли та стани' : 'Save Nodes & Links' }}</span>
            </button>
          </form>

          <!-- TAB 3: MATERIAL PRESETS & CAMO SWAPPING -->
          <div v-else class="space-y-3">
            <div class="flex items-center justify-between">
              <span class="text-[11px] font-medium text-[#d5d9e0]">
                {{ locale === 'uk' ? 'Пресети камуфляжу моделі' : 'Model Material Presets' }}
              </span>
              <button
                type="button"
                class="inline-flex h-7 items-center gap-1 rounded border border-[#414650] bg-[#2c3037] px-2 text-[11px] text-[#e2e5ea] hover:bg-[#353a43]"
                @click="openCreatePreset()"
              >
                <Plus :size="11" />
                <span>{{ locale === 'uk' ? 'Новий пресет' : 'New Preset' }}</span>
              </button>
            </div>

            <!-- Preset Form -->
            <form
              v-if="showPresetForm"
              class="space-y-2.5 rounded border border-[#414650] bg-[#1b1c1f] p-2.5 text-xs"
              @submit.prevent="handleSavePreset()"
            >
              <div class="flex items-center justify-between text-[11px] font-medium text-[#e2e5ea]">
                <span>
                  {{
                    editingPresetId
                      ? locale === 'uk'
                        ? 'Редагування пресету'
                        : 'Edit Preset'
                      : locale === 'uk'
                        ? 'Новий пресет камуфляжу'
                        : 'New Material Preset'
                  }}
                </span>
                <button
                  type="button"
                  class="text-[#8c93a0] hover:text-[#e2e5ea]"
                  @click="showPresetForm = false; editingPresetId = null"
                >
                  <X :size="12" />
                </button>
              </div>

              <input
                v-model="presetName"
                type="text"
                required
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea]"
                :placeholder="locale === 'uk' ? 'Напр. Зимовий білий / ЗСУ ММ-14' : 'e.g. Winter Camo'"
              />

              <label class="flex cursor-pointer items-center gap-2 text-[11px] text-[#a1a7b3]">
                <input v-model="presetIsDefault" type="checkbox" class="accent-[#68987b]" />
                <span>{{ locale === 'uk' ? 'Використовувати за замовчуванням' : 'Set as default preset' }}</span>
              </label>

              <!-- Per-slot texture pack assignments -->
              <div class="space-y-1.5">
                <div class="text-[10px] uppercase tracking-wide text-[#7c8390]">
                  {{ locale === 'uk' ? 'Призначення пакетів текстур по слотах' : 'Per-Slot Texture Pack Assignment' }}
                </div>

                <div
                  v-for="slot in presetEditableSlots"
                  :key="slot"
                  class="space-y-1 rounded border border-[#2d3138] bg-[#212327] p-2"
                >
                  <div class="flex items-center justify-between">
                    <span class="font-mono text-[10px] text-[#d5d9e0]">
                      {{ slot === '*' ? (locale === 'uk' ? '* (Усі матеріали)' : '* (All slots)') : slot }}
                    </span>
                  </div>
                  <select
                    :value="presetSlotMap[slot]?.texturePackId ?? ''"
                    class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-1.5 text-[11px] text-[#e2e5ea]"
                    @change="setPresetSlotPack(slot, ($event.target as HTMLSelectElement).value)"
                  >
                    <option value="">{{ locale === 'uk' ? '— без заміни —' : '— no override —' }}</option>
                    <option v-for="pack in store.texturePacks" :key="pack.id" :value="pack.id">
                      {{ pack.name }} ({{ pack.category }})
                    </option>
                  </select>
                </div>
              </div>

              <div class="flex justify-end gap-1.5 pt-1">
                <button
                  type="button"
                  class="h-7 rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-[11px] text-[#a1a7b3]"
                  @click="showPresetForm = false; editingPresetId = null"
                >
                  {{ locale === 'uk' ? 'Скасувати' : 'Cancel' }}
                </button>
                <button
                  type="submit"
                  :disabled="savingPreset"
                  class="inline-flex h-7 items-center gap-1 rounded border border-[#454b56] bg-[#30343c] px-3 text-[11px] font-medium text-[#e2e5ea] hover:bg-[#3a3f49]"
                >
                  <Check :size="11" />
                  <span>{{ locale === 'uk' ? 'Зберегти' : 'Save' }}</span>
                </button>
              </div>
            </form>

            <!-- Original .glb Option -->
            <button
              type="button"
              class="flex w-full items-center justify-between rounded border px-2.5 py-2 text-left text-xs transition-colors"
              :class="
                !store.activePresetId && !previewTexturePack
                  ? 'border-[#555c68] bg-[#2c3037] text-[#e2e5ea]'
                  : 'border-[#2d3138] bg-[#1b1c1f] text-[#a1a7b3] hover:bg-[#25282e]'
              "
              @click="previewTexturePackId = null; store.activePresetId = null; showPresetForm = false"
            >
              <span>{{ locale === 'uk' ? 'Оригінальні матеріали .glb' : 'Original .glb Materials' }}</span>
              <span class="font-mono text-[10px] text-[#7c8390]">BASE</span>
            </button>

            <!-- Presets List -->
            <div class="space-y-1.5">
              <div
                v-for="preset in store.presets"
                :key="preset.id"
                class="flex cursor-pointer items-center justify-between gap-2 rounded border px-2.5 py-2 transition-colors"
                :class="
                  store.activePresetId === preset.id && !previewTexturePack
                    ? 'border-[#555c68] bg-[#2c3037]'
                    : 'border-[#2d3138] bg-[#1b1c1f] hover:border-[#3e434d] hover:bg-[#25282e]'
                "
                @click="previewTexturePackId = null; store.activePresetId = preset.id; showPresetForm = false"
              >
                <div class="min-w-0 flex-1">
                  <div class="flex items-center gap-1.5">
                    <span class="truncate text-xs font-medium text-[#e2e5ea]">{{ preset.name }}</span>
                    <span
                      v-if="preset.isDefault"
                      class="rounded bg-[#2b362f] px-1 py-0.2 font-mono text-[9px] text-[#9fc5ae]"
                    >
                      DEF
                    </span>
                  </div>
                  <div class="mt-0.5 font-mono text-[10px] text-[#7c8390]">
                    {{ Object.keys(preset.slotOverrides).length }}
                    {{ locale === 'uk' ? 'слот(ів)' : 'slot(s)' }}
                  </div>
                </div>

                <div class="flex shrink-0 items-center gap-1" @click.stop>
                  <button
                    v-if="!preset.isDefault"
                    type="button"
                    class="flex h-6 w-6 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#9ca3af] hover:text-[#e2e5ea]"
                    :title="locale === 'uk' ? 'Зробити за замовчуванням' : 'Set as default'"
                    @click="handleSetDefaultPreset(preset)"
                  >
                    <Star :size="11" />
                  </button>
                  <button
                    type="button"
                    class="flex h-6 items-center rounded border border-[#363b43] bg-[#272a2f] px-1.5 text-[10px] text-[#c4c9d1] hover:bg-[#32363d]"
                    @click="openEditPreset(preset)"
                  >
                    {{ locale === 'uk' ? 'Ред.' : 'Edit' }}
                  </button>
                  <button
                    type="button"
                    class="flex h-6 w-6 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c]"
                    @click="handleDeletePreset(preset)"
                  >
                    <Trash2 :size="11" />
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>
