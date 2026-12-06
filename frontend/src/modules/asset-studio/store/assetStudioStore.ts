import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import {
  assetsApi,
  type CreateTexturePackPayload,
  type SaveMaterialPresetPayload,
  type UpdateModelPayload,
  type UpdateTexturePackPayload,
} from '../api/assetsApi'
import type {
  AssetCategory,
  DamageState,
  MaterialPreset,
  ModelAsset,
  TextureMapSlot,
  TexturePack,
} from '../types/assets'

export const useAssetStudioStore = defineStore('asset-studio', () => {
  const models = ref<ModelAsset[]>([])
  const texturePacks = ref<TexturePack[]>([])
  const selectedModelId = ref<string | null>(null)
  const presets = ref<MaterialPreset[]>([])
  const activePresetId = ref<string | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  const selectedModel = computed<ModelAsset | null>(
    () => models.value.find((m) => m.id === selectedModelId.value) ?? null,
  )

  const activePreset = computed<MaterialPreset | null>(
    () => presets.value.find((p) => p.id === activePresetId.value) ?? null,
  )

  async function loadAll(): Promise<void> {
    loading.value = true
    error.value = null
    try {
      const [modelList, packList] = await Promise.all([
        assetsApi.listModels(),
        assetsApi.listTextures(),
      ])
      models.value = modelList
      texturePacks.value = packList

      if (selectedModelId.value && !modelList.some((m) => m.id === selectedModelId.value)) {
        selectedModelId.value = null
        presets.value = []
        activePresetId.value = null
      }
      if (!selectedModelId.value && modelList[0]) {
        await selectModel(modelList[0].id)
      } else if (selectedModelId.value) {
        await loadPresetsForModel(selectedModelId.value)
      }
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Failed to load 3D assets'
    } finally {
      loading.value = false
    }
  }

  async function selectModel(modelId: string | null): Promise<void> {
    selectedModelId.value = modelId
    activePresetId.value = null
    presets.value = []
    if (!modelId) return
    await loadPresetsForModel(modelId)
  }

  async function loadPresetsForModel(modelId: string): Promise<void> {
    try {
      const list = await assetsApi.listPresets(modelId)
      if (selectedModelId.value !== modelId) return
      presets.value = list
      const def = list.find((p) => p.isDefault)
      if (def) {
        activePresetId.value = def.id
      } else if (
        activePresetId.value &&
        !list.some((p) => p.id === activePresetId.value)
      ) {
        activePresetId.value = null
      }
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Failed to load material presets'
    }
  }

  async function uploadModel(
    file: File,
    name: string,
    category: AssetCategory,
    damageState: DamageState,
  ): Promise<ModelAsset> {
    const created = await assetsApi.uploadModel(file, name, category, damageState)
    models.value = [created, ...models.value]
    await selectModel(created.id)
    return created
  }

  async function importModelByUrl(
    url: string,
    name: string,
    category: AssetCategory,
    damageState: DamageState,
  ): Promise<ModelAsset> {
    const created = await assetsApi.importModelByUrl(url, name, category, damageState)
    models.value = [created, ...models.value]
    await selectModel(created.id)
    return created
  }

  async function updateModel(id: string, payload: UpdateModelPayload): Promise<ModelAsset> {
    const updated = await assetsApi.updateModel(id, payload)
    replaceModel(updated)
    return updated
  }

  async function uploadThumbnail(modelId: string, blob: Blob): Promise<ModelAsset> {
    const updated = await assetsApi.uploadThumbnail(modelId, blob)
    replaceModel(updated)
    return updated
  }

  async function deleteModel(id: string): Promise<void> {
    await assetsApi.deleteModel(id)
    models.value = models.value.filter((m) => m.id !== id)
    if (selectedModelId.value === id) {
      const next = models.value[0]
      await selectModel(next ? next.id : null)
    }
  }

  async function createTexturePack(payload: CreateTexturePackPayload): Promise<TexturePack> {
    const created = await assetsApi.createTexture(payload)
    texturePacks.value = [created, ...texturePacks.value]
    return created
  }

  async function updateTexturePack(
    id: string,
    payload: UpdateTexturePackPayload,
  ): Promise<TexturePack> {
    const updated = await assetsApi.updateTexture(id, payload)
    replaceTexturePack(updated)
    return updated
  }

  async function uploadTextureMap(
    packId: string,
    slot: TextureMapSlot,
    file: File,
  ): Promise<TexturePack> {
    const updated = await assetsApi.uploadTextureMap(packId, slot, file)
    replaceTexturePack(updated)
    return updated
  }

  async function deleteTexturePack(id: string): Promise<void> {
    await assetsApi.deleteTexture(id)
    texturePacks.value = texturePacks.value.filter((p) => p.id !== id)
  }

  async function createPreset(
    modelId: string,
    payload: SaveMaterialPresetPayload,
  ): Promise<MaterialPreset> {
    const created = await assetsApi.createPreset(modelId, payload)
    await loadPresetsForModel(modelId)
    activePresetId.value = created.id
    return created
  }

  async function updatePreset(
    modelId: string,
    presetId: string,
    payload: SaveMaterialPresetPayload,
  ): Promise<MaterialPreset> {
    const updated = await assetsApi.updatePreset(presetId, payload)
    await loadPresetsForModel(modelId)
    activePresetId.value = updated.id
    return updated
  }

  async function deletePreset(modelId: string, presetId: string): Promise<void> {
    await assetsApi.deletePreset(presetId)
    if (activePresetId.value === presetId) {
      activePresetId.value = null
    }
    await loadPresetsForModel(modelId)
  }

  function replaceModel(updated: ModelAsset): void {
    const idx = models.value.findIndex((m) => m.id === updated.id)
    if (idx !== -1) {
      models.value[idx] = updated
    }
  }

  function replaceTexturePack(updated: TexturePack): void {
    const idx = texturePacks.value.findIndex((p) => p.id === updated.id)
    if (idx !== -1) {
      texturePacks.value[idx] = updated
    }
  }

  return {
    models,
    texturePacks,
    selectedModelId,
    selectedModel,
    presets,
    activePresetId,
    activePreset,
    loading,
    error,
    loadAll,
    selectModel,
    loadPresetsForModel,
    uploadModel,
    importModelByUrl,
    updateModel,
    uploadThumbnail,
    deleteModel,
    createTexturePack,
    updateTexturePack,
    uploadTextureMap,
    deleteTexturePack,
    createPreset,
    updatePreset,
    deletePreset,
  }
})
