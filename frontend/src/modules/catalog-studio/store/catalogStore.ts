import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { catalogApi } from '../api/catalogApi'
import type {
  AmmoDef,
  CatalogSummary,
  CommsDef,
  EwDef,
  MapObjectTemplate,
  PackImportReport,
  SaveAmmoPayload,
  SaveCommsPayload,
  SaveEwPayload,
  SaveMapObjectTemplatePayload,
  SaveSensorPayload,
  SaveUnitTemplatePayload,
  SaveWeaponPayload,
  SensorDef,
  UnitTemplate,
  WeaponDef,
} from '../types/catalog'

function upsertInList<T extends { id: string }>(list: T[], item: T): T[] {
  const idx = list.findIndex((x) => x.id === item.id)
  if (idx === -1) {
    return [item, ...list]
  }
  const next = list.slice()
  next[idx] = item
  return next
}

export const useCatalogStore = defineStore('catalog-studio', () => {
  const ammo = ref<AmmoDef[]>([])
  const weapons = ref<WeaponDef[]>([])
  const sensors = ref<SensorDef[]>([])
  const comms = ref<CommsDef[]>([])
  const ew = ref<EwDef[]>([])
  const unitTemplates = ref<UnitTemplate[]>([])
  const mapObjectTemplates = ref<MapObjectTemplate[]>([])

  const loading = ref(false)
  const loaded = ref(false)
  const error = ref<string | null>(null)

  const summary = computed<CatalogSummary>(() => ({
    ammoCount: ammo.value.length,
    weaponCount: weapons.value.length,
    sensorCount: sensors.value.length,
    commsCount: comms.value.length,
    ewCount: ew.value.length,
    unitTemplateCount: unitTemplates.value.length,
    mapObjectTemplateCount: mapObjectTemplates.value.length,
  }))

  const ammoById = computed<Map<string, AmmoDef>>(
    () => new Map(ammo.value.map((item) => [item.id, item])),
  )
  const weaponById = computed<Map<string, WeaponDef>>(
    () => new Map(weapons.value.map((item) => [item.id, item])),
  )
  const sensorById = computed<Map<string, SensorDef>>(
    () => new Map(sensors.value.map((item) => [item.id, item])),
  )
  const commsById = computed<Map<string, CommsDef>>(
    () => new Map(comms.value.map((item) => [item.id, item])),
  )
  const ewById = computed<Map<string, EwDef>>(
    () => new Map(ew.value.map((item) => [item.id, item])),
  )

  async function loadAll(): Promise<void> {
    loading.value = true
    error.value = null
    try {
      const [
        ammoList,
        weaponList,
        sensorList,
        commsList,
        ewList,
        unitList,
        mapObjectList,
      ] = await Promise.all([
        catalogApi.listAmmo(),
        catalogApi.listWeapons(),
        catalogApi.listSensors(),
        catalogApi.listComms(),
        catalogApi.listEw(),
        catalogApi.listUnits(),
        catalogApi.listMapObjects(),
      ])
      ammo.value = ammoList
      weapons.value = weaponList
      sensors.value = sensorList
      comms.value = commsList
      ew.value = ewList
      unitTemplates.value = unitList
      mapObjectTemplates.value = mapObjectList
      loaded.value = true
    } catch (err) {
      error.value = err instanceof Error ? err.message : 'Failed to load catalog'
    } finally {
      loading.value = false
    }
  }

  async function ensureLoaded(): Promise<void> {
    if (!loaded.value && !loading.value) {
      await loadAll()
    }
  }

  // ---- Ammo CRUD ----
  async function createAmmo(payload: SaveAmmoPayload): Promise<AmmoDef> {
    const created = await catalogApi.createAmmo(payload)
    ammo.value = upsertInList(ammo.value, created)
    return created
  }
  async function updateAmmo(id: string, payload: SaveAmmoPayload): Promise<AmmoDef> {
    const updated = await catalogApi.updateAmmo(id, payload)
    ammo.value = upsertInList(ammo.value, updated)
    return updated
  }
  async function deleteAmmo(id: string): Promise<void> {
    await catalogApi.deleteAmmo(id)
    ammo.value = ammo.value.filter((x) => x.id !== id)
  }

  // ---- Weapons CRUD ----
  async function createWeapon(payload: SaveWeaponPayload): Promise<WeaponDef> {
    const created = await catalogApi.createWeapon(payload)
    weapons.value = upsertInList(weapons.value, created)
    return created
  }
  async function updateWeapon(id: string, payload: SaveWeaponPayload): Promise<WeaponDef> {
    const updated = await catalogApi.updateWeapon(id, payload)
    weapons.value = upsertInList(weapons.value, updated)
    return updated
  }
  async function deleteWeapon(id: string): Promise<void> {
    await catalogApi.deleteWeapon(id)
    weapons.value = weapons.value.filter((x) => x.id !== id)
  }

  // ---- Sensors CRUD ----
  async function createSensor(payload: SaveSensorPayload): Promise<SensorDef> {
    const created = await catalogApi.createSensor(payload)
    sensors.value = upsertInList(sensors.value, created)
    return created
  }
  async function updateSensor(id: string, payload: SaveSensorPayload): Promise<SensorDef> {
    const updated = await catalogApi.updateSensor(id, payload)
    sensors.value = upsertInList(sensors.value, updated)
    return updated
  }
  async function deleteSensor(id: string): Promise<void> {
    await catalogApi.deleteSensor(id)
    sensors.value = sensors.value.filter((x) => x.id !== id)
  }

  // ---- Comms CRUD ----
  async function createComms(payload: SaveCommsPayload): Promise<CommsDef> {
    const created = await catalogApi.createComms(payload)
    comms.value = upsertInList(comms.value, created)
    return created
  }
  async function updateComms(id: string, payload: SaveCommsPayload): Promise<CommsDef> {
    const updated = await catalogApi.updateComms(id, payload)
    comms.value = upsertInList(comms.value, updated)
    return updated
  }
  async function deleteComms(id: string): Promise<void> {
    await catalogApi.deleteComms(id)
    comms.value = comms.value.filter((x) => x.id !== id)
  }

  // ---- EW CRUD ----
  async function createEw(payload: SaveEwPayload): Promise<EwDef> {
    const created = await catalogApi.createEw(payload)
    ew.value = upsertInList(ew.value, created)
    return created
  }
  async function updateEw(id: string, payload: SaveEwPayload): Promise<EwDef> {
    const updated = await catalogApi.updateEw(id, payload)
    ew.value = upsertInList(ew.value, updated)
    return updated
  }
  async function deleteEw(id: string): Promise<void> {
    await catalogApi.deleteEw(id)
    ew.value = ew.value.filter((x) => x.id !== id)
  }

  // ---- Unit Templates CRUD ----
  async function createUnitTemplate(payload: SaveUnitTemplatePayload): Promise<UnitTemplate> {
    const created = await catalogApi.createUnit(payload)
    unitTemplates.value = upsertInList(unitTemplates.value, created)
    return created
  }
  async function updateUnitTemplate(
    id: string,
    payload: SaveUnitTemplatePayload,
  ): Promise<UnitTemplate> {
    const updated = await catalogApi.updateUnit(id, payload)
    unitTemplates.value = upsertInList(unitTemplates.value, updated)
    return updated
  }
  async function deleteUnitTemplate(id: string): Promise<void> {
    await catalogApi.deleteUnit(id)
    unitTemplates.value = unitTemplates.value.filter((x) => x.id !== id)
  }

  // ---- Map Object Templates CRUD ----
  async function createMapObjectTemplate(
    payload: SaveMapObjectTemplatePayload,
  ): Promise<MapObjectTemplate> {
    const created = await catalogApi.createMapObject(payload)
    mapObjectTemplates.value = upsertInList(mapObjectTemplates.value, created)
    return created
  }
  async function updateMapObjectTemplate(
    id: string,
    payload: SaveMapObjectTemplatePayload,
  ): Promise<MapObjectTemplate> {
    const updated = await catalogApi.updateMapObject(id, payload)
    mapObjectTemplates.value = upsertInList(mapObjectTemplates.value, updated)
    return updated
  }
  async function deleteMapObjectTemplate(id: string): Promise<void> {
    await catalogApi.deleteMapObject(id)
    mapObjectTemplates.value = mapObjectTemplates.value.filter((x) => x.id !== id)
  }

  // ---- Pack Transfer ----
  async function importPack(file: File): Promise<PackImportReport> {
    const report = await catalogApi.importPack(file)
    await loadAll()
    return report
  }

  async function importJson(payload: unknown): Promise<PackImportReport> {
    const report = await catalogApi.importJson(payload)
    await loadAll()
    return report
  }

  return {
    ammo,
    weapons,
    sensors,
    comms,
    ew,
    unitTemplates,
    mapObjectTemplates,
    summary,
    ammoById,
    weaponById,
    sensorById,
    commsById,
    ewById,
    loading,
    loaded,
    error,
    loadAll,
    ensureLoaded,
    createAmmo,
    updateAmmo,
    deleteAmmo,
    createWeapon,
    updateWeapon,
    deleteWeapon,
    createSensor,
    updateSensor,
    deleteSensor,
    createComms,
    updateComms,
    deleteComms,
    createEw,
    updateEw,
    deleteEw,
    createUnitTemplate,
    updateUnitTemplate,
    deleteUnitTemplate,
    createMapObjectTemplate,
    updateMapObjectTemplate,
    deleteMapObjectTemplate,
    importPack,
    importJson,
  }
})
