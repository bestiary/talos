<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  Box,
  Building2,
  Crosshair,
  Eye,
  Flame,
  Package,
  Plus,
  Radio,
  RefreshCw,
  Search,
  Shield,
  WifiOff,
} from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { useAssetStudioStore } from '@/modules/asset-studio/store/assetStudioStore'
import { useAuthStore } from '@/modules/iam/store/authStore'
import MilSymbolCanvas from '@/modules/symbology/components/MilSymbolCanvas.vue'
import { useSymbologyStore } from '@/modules/symbology/store/symbologyStore'
import ComponentDefEditor from '../components/ComponentDefEditor.vue'
import MapObjectEditor from '../components/MapObjectEditor.vue'
import PackTransferModal from '../components/PackTransferModal.vue'
import UnitTemplateEditor from '../components/UnitTemplateEditor.vue'
import { useCatalogStore } from '../store/catalogStore'
import {
  AMMO_TYPE_LABELS,
  MAP_OBJECT_CATEGORY_LABELS,
  SENSOR_TYPE_LABELS,
  UNIT_CATEGORY_LABELS,
  WEAPON_CATEGORY_LABELS,
  getBilingualLabel,
  type AmmoDef,
  type AmmoType,
  type CatalogSection,
  type CommsDef,
  type ComponentDefUnion,
  type ComponentSection,
  type EwDef,
  type MapObjectCategory,
  type MapObjectTemplate,
  type PackImportReport,
  type SaveAmmoPayload,
  type SaveCommsPayload,
  type SaveComponentPayloadUnion,
  type SaveEwPayload,
  type SaveMapObjectTemplatePayload,
  type SaveSensorPayload,
  type SaveUnitTemplatePayload,
  type SaveWeaponPayload,
  type SensorDef,
  type SensorType,
  type UnitCategory,
  type UnitTemplate,
  type WeaponCategory,
  type WeaponDef,
} from '../types/catalog'

const { locale } = useI18n()
const auth = useAuthStore()
const catalogStore = useCatalogStore()
const assetStore = useAssetStudioStore()
const symbologyStore = useSymbologyStore()

const activeSection = ref<CatalogSection>('units')
const searchQuery = ref('')
const categoryFilter = ref('')

const selectedId = ref<string | null>(null)
const isCreatingNew = ref(false)
const draftSeq = ref(1)

const unitCloneSeed = ref<SaveUnitTemplatePayload | null>(null)
const mapObjCloneSeed = ref<SaveMapObjectTemplatePayload | null>(null)
const componentCloneSeed = ref<SaveComponentPayloadUnion | null>(null)

const saving = ref(false)
const packModalOpen = ref(false)
const feedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

function notify(type: 'ok' | 'err', text: string): void {
  feedback.value = { type, text }
  window.setTimeout(() => {
    if (feedback.value?.text === text) {
      feedback.value = null
    }
  }, 4200)
}

interface NavSectionDef {
  id: CatalogSection
  group: 'templates' | 'subsystems'
  labelUk: string
  labelEn: string
  count: () => number
}

const NAV_SECTIONS: readonly NavSectionDef[] = [
  {
    id: 'units',
    group: 'templates',
    labelUk: 'Шаблони юнітів',
    labelEn: 'Unit Templates',
    count: () => catalogStore.unitTemplates.length,
  },
  {
    id: 'mapObjects',
    group: 'templates',
    labelUk: 'Обʼєкти карти',
    labelEn: 'Map Objects',
    count: () => catalogStore.mapObjectTemplates.length,
  },
  {
    id: 'weapons',
    group: 'subsystems',
    labelUk: 'Озброєння',
    labelEn: 'Weapons',
    count: () => catalogStore.weapons.length,
  },
  {
    id: 'ammo',
    group: 'subsystems',
    labelUk: 'Боєприпаси',
    labelEn: 'Ammunition',
    count: () => catalogStore.ammo.length,
  },
  {
    id: 'sensors',
    group: 'subsystems',
    labelUk: 'Сенсори',
    labelEn: 'Sensors',
    count: () => catalogStore.sensors.length,
  },
  {
    id: 'comms',
    group: 'subsystems',
    labelUk: 'Звʼязок',
    labelEn: 'Comms',
    count: () => catalogStore.comms.length,
  },
  {
    id: 'ew',
    group: 'subsystems',
    labelUk: 'Комплекси РЕБ',
    labelEn: 'EW Systems',
    count: () => catalogStore.ew.length,
  },
]

const templateSections = NAV_SECTIONS.filter((s) => s.group === 'templates')
const subsystemSections = NAV_SECTIONS.filter((s) => s.group === 'subsystems')

const activeSectionMeta = computed<NavSectionDef>(
  () => NAV_SECTIONS.find((s) => s.id === activeSection.value) ?? NAV_SECTIONS[0]!,
)

const isComponentSection = computed<boolean>(
  () => activeSection.value !== 'units' && activeSection.value !== 'mapObjects',
)

const canManageCatalog = computed<boolean>(
  () => auth.activeRole === 'ADMIN' || auth.activeRole === 'EXCON',
)

const categoryFilterOptions = computed<{ code: string; label: string }[]>(() => {
  if (activeSection.value === 'units') {
    return (Object.keys(UNIT_CATEGORY_LABELS) as UnitCategory[]).map((code) => ({
      code,
      label: getBilingualLabel(UNIT_CATEGORY_LABELS, code, locale.value),
    }))
  }
  if (activeSection.value === 'mapObjects') {
    return (Object.keys(MAP_OBJECT_CATEGORY_LABELS) as MapObjectCategory[]).map((code) => ({
      code,
      label: getBilingualLabel(MAP_OBJECT_CATEGORY_LABELS, code, locale.value),
    }))
  }
  if (activeSection.value === 'weapons') {
    return (Object.keys(WEAPON_CATEGORY_LABELS) as WeaponCategory[]).map((code) => ({
      code,
      label: getBilingualLabel(WEAPON_CATEGORY_LABELS, code, locale.value),
    }))
  }
  if (activeSection.value === 'ammo') {
    return (Object.keys(AMMO_TYPE_LABELS) as AmmoType[]).map((code) => ({
      code,
      label: getBilingualLabel(AMMO_TYPE_LABELS, code, locale.value),
    }))
  }
  if (activeSection.value === 'sensors') {
    return (Object.keys(SENSOR_TYPE_LABELS) as SensorType[]).map((code) => ({
      code,
      label: getBilingualLabel(SENSOR_TYPE_LABELS, code, locale.value),
    }))
  }
  return []
})

// ---- Filtered lists ----
const filteredUnits = computed<UnitTemplate[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const cat = categoryFilter.value
  return catalogStore.unitTemplates.filter((u) => {
    if (cat && u.category !== cat) return false
    if (!q) return true
    return `${u.name} ${u.code} ${u.sidc20} ${u.tags.join(' ')}`.toLowerCase().includes(q)
  })
})

const filteredMapObjects = computed<MapObjectTemplate[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const cat = categoryFilter.value
  return catalogStore.mapObjectTemplates.filter((m) => {
    if (cat && m.category !== cat) return false
    if (!q) return true
    return `${m.name} ${m.code} ${m.tags.join(' ')} ${m.physics.osmMatchTags.join(' ')}`
      .toLowerCase()
      .includes(q)
  })
})

const filteredWeapons = computed<WeaponDef[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const cat = categoryFilter.value
  return catalogStore.weapons.filter((w) => {
    if (cat && w.category !== cat) return false
    if (!q) return true
    return `${w.name} ${w.code} ${w.category} ${w.tags.join(' ')}`.toLowerCase().includes(q)
  })
})

const filteredAmmo = computed<AmmoDef[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const cat = categoryFilter.value
  return catalogStore.ammo.filter((a) => {
    if (cat && a.ammoType !== cat) return false
    if (!q) return true
    return `${a.name} ${a.code} ${a.caliberMm} ${a.ammoType} ${a.tags.join(' ')}`
      .toLowerCase()
      .includes(q)
  })
})

const filteredSensors = computed<SensorDef[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const cat = categoryFilter.value
  return catalogStore.sensors.filter((s) => {
    if (cat && s.sensorType !== cat) return false
    if (!q) return true
    return `${s.name} ${s.code} ${s.sensorType} ${s.tags.join(' ')}`.toLowerCase().includes(q)
  })
})

const filteredComms = computed<CommsDef[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  return catalogStore.comms.filter((c) => {
    if (!q) return true
    return `${c.name} ${c.code} ${c.frequencyBand} ${c.tags.join(' ')}`
      .toLowerCase()
      .includes(q)
  })
})

const filteredEw = computed<EwDef[]>(() => {
  const q = searchQuery.value.trim().toLowerCase()
  return catalogStore.ew.filter((e) => {
    if (!q) return true
    return `${e.name} ${e.code} ${e.pattern} ${e.tags.join(' ')}`.toLowerCase().includes(q)
  })
})

// ---- Selected item resolvers ----
const selectedUnit = computed<UnitTemplate | null>(() => {
  if (activeSection.value !== 'units' || isCreatingNew.value || !selectedId.value) return null
  return catalogStore.unitTemplates.find((u) => u.id === selectedId.value) ?? null
})

const selectedMapObject = computed<MapObjectTemplate | null>(() => {
  if (activeSection.value !== 'mapObjects' || isCreatingNew.value || !selectedId.value) return null
  return catalogStore.mapObjectTemplates.find((m) => m.id === selectedId.value) ?? null
})

const selectedComponent = computed<ComponentDefUnion | null>(() => {
  if (!isComponentSection.value || isCreatingNew.value || !selectedId.value) return null
  switch (activeSection.value) {
    case 'ammo':
      return catalogStore.ammo.find((x) => x.id === selectedId.value) ?? null
    case 'weapons':
      return catalogStore.weapons.find((x) => x.id === selectedId.value) ?? null
    case 'sensors':
      return catalogStore.sensors.find((x) => x.id === selectedId.value) ?? null
    case 'comms':
      return catalogStore.comms.find((x) => x.id === selectedId.value) ?? null
    case 'ew':
      return catalogStore.ew.find((x) => x.id === selectedId.value) ?? null
    default:
      return null
  }
})

const activeDraftKey = computed<string>(() => {
  if (isCreatingNew.value) {
    return `${activeSection.value}:new:${draftSeq.value}`
  }
  return `${activeSection.value}:${selectedId.value ?? 'none'}`
})

const hasActiveEditor = computed<boolean>(() => {
  if (isCreatingNew.value) return true
  if (activeSection.value === 'units') return selectedUnit.value !== null
  if (activeSection.value === 'mapObjects') return selectedMapObject.value !== null
  return selectedComponent.value !== null
})

// ---- Navigation & selection actions ----
function clearCloneSeeds(): void {
  unitCloneSeed.value = null
  mapObjCloneSeed.value = null
  componentCloneSeed.value = null
}

function selectFirstInSection(section: CatalogSection): void {
  let firstId: string | null = null
  switch (section) {
    case 'units':
      firstId = catalogStore.unitTemplates[0]?.id ?? null
      break
    case 'mapObjects':
      firstId = catalogStore.mapObjectTemplates[0]?.id ?? null
      break
    case 'weapons':
      firstId = catalogStore.weapons[0]?.id ?? null
      break
    case 'ammo':
      firstId = catalogStore.ammo[0]?.id ?? null
      break
    case 'sensors':
      firstId = catalogStore.sensors[0]?.id ?? null
      break
    case 'comms':
      firstId = catalogStore.comms[0]?.id ?? null
      break
    case 'ew':
      firstId = catalogStore.ew[0]?.id ?? null
      break
  }
  selectedId.value = firstId
  isCreatingNew.value = false
  clearCloneSeeds()
}

function switchSection(section: CatalogSection): void {
  if (activeSection.value === section) return
  activeSection.value = section
  searchQuery.value = ''
  categoryFilter.value = ''
  selectFirstInSection(section)
}

function selectItem(id: string): void {
  selectedId.value = id
  isCreatingNew.value = false
  clearCloneSeeds()
}

function startNewItem(): void {
  clearCloneSeeds()
  selectedId.value = null
  isCreatingNew.value = true
  draftSeq.value += 1
}

function cloneSuffix(code: string): string {
  return `${code}_COPY_${Math.floor(Math.random() * 90 + 10)}`
}

function cloneName(name: string): string {
  return locale.value === 'uk' ? `${name} (Копія)` : `${name} (Copy)`
}

// ---- Unit CRUD ----
async function handleSaveUnit(payload: SaveUnitTemplatePayload): Promise<void> {
  saving.value = true
  try {
    const saved =
      isCreatingNew.value || !selectedUnit.value
        ? await catalogStore.createUnitTemplate(payload)
        : await catalogStore.updateUnitTemplate(selectedUnit.value.id, payload)
    clearCloneSeeds()
    isCreatingNew.value = false
    selectedId.value = saved.id
    notify(
      'ok',
      locale.value === 'uk' ? `Збережено шаблон: ${saved.name}` : `Saved template: ${saved.name}`,
    )
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Save failed')
  } finally {
    saving.value = false
  }
}

function handleCloneUnit(): void {
  const u = selectedUnit.value
  if (!u) return
  unitCloneSeed.value = {
    code: cloneSuffix(u.code),
    name: cloneName(u.name),
    description: u.description,
    category: u.category,
    sidc20: u.sidc20,
    defaultAmplifiers: { ...u.defaultAmplifiers },
    defaultAssetId: u.defaultAssetId,
    defaultMaterialId: u.defaultMaterialId,
    armor: { ...u.armor, criticalModules: [...u.armor.criticalModules] },
    mobility: { ...u.mobility },
    equipment: {
      weapons: u.equipment.weapons.map((w) => ({
        weaponId: w.weaponId,
        mountLabel: w.mountLabel,
        ammoLoadout: w.ammoLoadout.map((a) => ({ ...a })),
      })),
      sensors: u.equipment.sensors.map((s) => ({ ...s })),
      commsIds: [...u.equipment.commsIds],
      ewIds: [...u.equipment.ewIds],
    },
    capabilities: { ...u.capabilities },
    opticalSignature: u.opticalSignature,
    thermalSignature: u.thermalSignature,
    radarCrossSectionM2: u.radarCrossSectionM2,
    tags: [...u.tags],
  }
  isCreatingNew.value = true
  selectedId.value = null
  draftSeq.value += 1
}

async function handleDeleteUnit(): Promise<void> {
  const u = selectedUnit.value
  if (!u) return
  const msg =
    locale.value === 'uk'
      ? `Видалити шаблон юніта «${u.name}»?`
      : `Delete unit template "${u.name}"?`
  if (!window.confirm(msg)) return

  try {
    await catalogStore.deleteUnitTemplate(u.id)
    notify('ok', locale.value === 'uk' ? `Видалено: ${u.name}` : `Deleted: ${u.name}`)
    selectFirstInSection('units')
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete failed')
  }
}

// ---- Map Object CRUD ----
async function handleSaveMapObject(payload: SaveMapObjectTemplatePayload): Promise<void> {
  saving.value = true
  try {
    const saved =
      isCreatingNew.value || !selectedMapObject.value
        ? await catalogStore.createMapObjectTemplate(payload)
        : await catalogStore.updateMapObjectTemplate(selectedMapObject.value.id, payload)
    clearCloneSeeds()
    isCreatingNew.value = false
    selectedId.value = saved.id
    notify(
      'ok',
      locale.value === 'uk' ? `Збережено обʼєкт: ${saved.name}` : `Saved map object: ${saved.name}`,
    )
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Save failed')
  } finally {
    saving.value = false
  }
}

function handleCloneMapObject(): void {
  const m = selectedMapObject.value
  if (!m) return
  mapObjCloneSeed.value = {
    code: cloneSuffix(m.code),
    name: cloneName(m.name),
    description: m.description,
    category: m.category,
    sidc20: m.sidc20,
    vectorStyle: { ...m.vectorStyle },
    defaultAssetId: m.defaultAssetId,
    defaultMaterialId: m.defaultMaterialId,
    physics: { ...m.physics, osmMatchTags: [...m.physics.osmMatchTags] },
    tags: [...m.tags],
  }
  isCreatingNew.value = true
  selectedId.value = null
  draftSeq.value += 1
}

async function handleDeleteMapObject(): Promise<void> {
  const m = selectedMapObject.value
  if (!m) return
  const msg =
    locale.value === 'uk'
      ? `Видалити обʼєкт карти «${m.name}»?`
      : `Delete map object template "${m.name}"?`
  if (!window.confirm(msg)) return

  try {
    await catalogStore.deleteMapObjectTemplate(m.id)
    notify('ok', locale.value === 'uk' ? `Видалено: ${m.name}` : `Deleted: ${m.name}`)
    selectFirstInSection('mapObjects')
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete failed')
  }
}

// ---- Component Def CRUD (ammo / weapons / sensors / comms / ew) ----
async function handleSaveComponent(payload: SaveComponentPayloadUnion): Promise<void> {
  const section = activeSection.value as ComponentSection
  const existing = selectedComponent.value
  saving.value = true
  try {
    let saved: ComponentDefUnion
    if (section === 'ammo') {
      const p = payload as SaveAmmoPayload
      saved =
        isCreatingNew.value || !existing
          ? await catalogStore.createAmmo(p)
          : await catalogStore.updateAmmo(existing.id, p)
    } else if (section === 'weapons') {
      const p = payload as SaveWeaponPayload
      saved =
        isCreatingNew.value || !existing
          ? await catalogStore.createWeapon(p)
          : await catalogStore.updateWeapon(existing.id, p)
    } else if (section === 'sensors') {
      const p = payload as SaveSensorPayload
      saved =
        isCreatingNew.value || !existing
          ? await catalogStore.createSensor(p)
          : await catalogStore.updateSensor(existing.id, p)
    } else if (section === 'comms') {
      const p = payload as SaveCommsPayload
      saved =
        isCreatingNew.value || !existing
          ? await catalogStore.createComms(p)
          : await catalogStore.updateComms(existing.id, p)
    } else {
      const p = payload as SaveEwPayload
      saved =
        isCreatingNew.value || !existing
          ? await catalogStore.createEw(p)
          : await catalogStore.updateEw(existing.id, p)
    }

    clearCloneSeeds()
    isCreatingNew.value = false
    selectedId.value = saved.id
    notify('ok', locale.value === 'uk' ? `Збережено: ${saved.name}` : `Saved: ${saved.name}`)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Save failed')
  } finally {
    saving.value = false
  }
}

function handleCloneComponent(): void {
  const item = selectedComponent.value
  if (!item) return
  const section = activeSection.value as ComponentSection
  if (section === 'ammo') {
    const a = item as AmmoDef
    componentCloneSeed.value = {
      code: cloneSuffix(a.code),
      name: cloneName(a.name),
      description: a.description,
      caliberMm: a.caliberMm,
      ammoType: a.ammoType,
      muzzleVelocityMs: a.muzzleVelocityMs,
      weightKg: a.weightKg,
      penetrationCurve: a.penetrationCurve.map((p) => ({ ...p })),
      blastRadiusM: a.blastRadiusM,
      fragRadiusM: a.fragRadiusM,
      smokeDurationSec: a.smokeDurationSec,
      smokeRadiusM: a.smokeRadiusM,
      damageHp: a.damageHp,
      nonLethal: a.nonLethal,
      tags: [...a.tags],
    }
  } else if (section === 'weapons') {
    const w = item as WeaponDef
    componentCloneSeed.value = {
      code: cloneSuffix(w.code),
      name: cloneName(w.name),
      description: w.description,
      category: w.category,
      guidanceType: w.guidanceType,
      compatibleAmmoIds: [...w.compatibleAmmoIds],
      minRangeM: w.minRangeM,
      effectiveRangeM: w.effectiveRangeM,
      maxRangeM: w.maxRangeM,
      rateOfFireRpm: w.rateOfFireRpm,
      burstSize: w.burstSize,
      reloadTimeSec: w.reloadTimeSec,
      cepM: w.cepM,
      stabilized: w.stabilized,
      indirectFire: w.indirectFire,
      projectileFlightSpeedMs: w.projectileFlightSpeedMs,
      tags: [...w.tags],
    }
  } else if (section === 'sensors') {
    const s = item as SensorDef
    componentCloneSeed.value = {
      code: cloneSuffix(s.code),
      name: cloneName(s.name),
      description: s.description,
      sensorType: s.sensorType,
      detectionRangeM: s.detectionRangeM,
      recognitionRangeM: s.recognitionRangeM,
      identificationRangeM: s.identificationRangeM,
      fovDeg: s.fovDeg,
      nightEffectiveness: s.nightEffectiveness,
      foliagePenetration: s.foliagePenetration,
      smokeWeatherPenetration: s.smokeWeatherPenetration,
      detectsFootprints: s.detectsFootprints,
      passive: s.passive,
      requiresLos: s.requiresLos,
      tags: [...s.tags],
    }
  } else if (section === 'comms') {
    const c = item as CommsDef
    componentCloneSeed.value = {
      code: cloneSuffix(c.code),
      name: cloneName(c.name),
      description: c.description,
      frequencyBand: c.frequencyBand,
      powerWatts: c.powerWatts,
      maxRangeKm: c.maxRangeKm,
      ewResistance: c.ewResistance,
      encrypted: c.encrypted,
      canRelay: c.canRelay,
      uavRelayCapable: c.uavRelayCapable,
      tags: [...c.tags],
    }
  } else {
    const e = item as EwDef
    componentCloneSeed.value = {
      code: cloneSuffix(e.code),
      name: cloneName(e.name),
      description: e.description,
      pattern: e.pattern,
      radiusM: e.radiusM,
      sectorAngleDeg: e.sectorAngleDeg,
      jammingPower: e.jammingPower,
      suppressesUav: e.suppressesUav,
      suppressesFpv: e.suppressesFpv,
      suppressesGnss: e.suppressesGnss,
      suppressesVhfUhf: e.suppressesVhfUhf,
      tags: [...e.tags],
    }
  }
  isCreatingNew.value = true
  selectedId.value = null
  draftSeq.value += 1
}

async function handleDeleteComponent(): Promise<void> {
  const item = selectedComponent.value
  if (!item) return
  const section = activeSection.value as ComponentSection
  const msg =
    locale.value === 'uk'
      ? `Видалити компонент «${item.name}»?`
      : `Delete component "${item.name}"?`
  if (!window.confirm(msg)) return

  try {
    if (section === 'ammo') await catalogStore.deleteAmmo(item.id)
    else if (section === 'weapons') await catalogStore.deleteWeapon(item.id)
    else if (section === 'sensors') await catalogStore.deleteSensor(item.id)
    else if (section === 'comms') await catalogStore.deleteComms(item.id)
    else await catalogStore.deleteEw(item.id)

    notify('ok', locale.value === 'uk' ? `Видалено: ${item.name}` : `Deleted: ${item.name}`)
    selectFirstInSection(section)
  } catch (err) {
    notify('err', err instanceof ApiClientError ? err.message : 'Delete failed')
  }
}

async function refreshAll(): Promise<void> {
  await Promise.all([catalogStore.loadAll(), assetStore.loadAll()])
  if (!isCreatingNew.value && !hasActiveEditor.value) {
    selectFirstInSection(activeSection.value)
  }
}

function handlePackImported(_report: PackImportReport): void {
  notify(
    'ok',
    locale.value === 'uk'
      ? 'Каталог оновлено після імпорту пакета'
      : 'Catalog refreshed after package import',
  )
}

onMounted(async () => {
  await Promise.all([
    catalogStore.ensureLoaded(),
    assetStore.models.length === 0 ? assetStore.loadAll() : Promise.resolve(),
    symbologyStore.ensureLoaded(),
  ])
  if (!selectedId.value && !isCreatingNew.value) {
    selectFirstInSection(activeSection.value)
  }
})
</script>

<template>
  <div class="flex h-full min-h-0 flex-col bg-[#1b1c1f] text-[#e2e5ea]">
    <!-- Feedback Banner -->
    <div
      v-if="feedback"
      class="shrink-0 border-b px-3.5 py-1.5 text-xs"
      :class="
        feedback.type === 'ok'
          ? 'border-[#33463a] bg-[#212b25] text-[#9fc5ae]'
          : 'border-[#5c3d3f] bg-[#2c2224] text-[#d6a2a2]'
      "
    >
      {{ feedback.text }}
    </div>

    <!-- Error Banner from Store -->
    <div
      v-else-if="catalogStore.error"
      class="shrink-0 border-b border-[#5c3d3f] bg-[#2c2224] px-3.5 py-1.5 text-xs text-[#d6a2a2]"
    >
      {{ catalogStore.error }}
    </div>

    <!-- 3-Panel Studio Workspace -->
    <div class="flex min-h-0 flex-1 overflow-hidden">
      <!-- PANEL 1: Left Navigation Rail -->
      <aside class="flex w-52 shrink-0 flex-col border-r border-[#32363d] bg-[#212327]">
        <div class="flex h-10 shrink-0 items-center justify-between border-b border-[#32363d] px-3">
          <span class="text-xs font-semibold text-[#e2e5ea]">
            {{ locale === 'uk' ? 'Каталог ТТХ' : 'TTX Catalog' }}
          </span>
          <button
            type="button"
            class="flex h-6 w-6 items-center justify-center rounded border border-[#363b43] bg-[#272a2f] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
            :title="locale === 'uk' ? 'Оновити каталог' : 'Refresh catalog'"
            @click="refreshAll()"
          >
            <RefreshCw :size="11" :class="{ 'animate-spin': catalogStore.loading }" />
          </button>
        </div>

        <nav class="min-h-0 flex-1 space-y-4 overflow-y-auto p-2">
          <!-- Composite Templates -->
          <div>
            <div class="mb-1 px-2 text-[10px] font-semibold uppercase tracking-wider text-[#707784]">
              {{ locale === 'uk' ? 'Шаблони' : 'Templates' }}
            </div>
            <div class="space-y-0.5">
              <button
                v-for="sec in templateSections"
                :key="sec.id"
                type="button"
                class="flex w-full items-center justify-between gap-2 rounded px-2 py-1.5 text-left text-xs transition-colors"
                :class="
                  activeSection === sec.id
                    ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
                    : 'text-[#a1a7b3] hover:bg-[#272a2f] hover:text-[#e2e5ea]'
                "
                @click="switchSection(sec.id)"
              >
                <span class="flex min-w-0 items-center gap-2">
                  <Shield v-if="sec.id === 'units'" :size="13" class="shrink-0 text-[#8c93a0]" />
                  <Building2 v-else :size="13" class="shrink-0 text-[#8c93a0]" />
                  <span class="truncate">{{ locale === 'uk' ? sec.labelUk : sec.labelEn }}</span>
                </span>
                <span class="rounded bg-[#1b1c1f] px-1.5 py-0.5 font-mono text-[10px] text-[#8c93a0]">
                  {{ sec.count() }}
                </span>
              </button>
            </div>
          </div>

          <!-- Subsystem Components -->
          <div>
            <div class="mb-1 px-2 text-[10px] font-semibold uppercase tracking-wider text-[#707784]">
              {{ locale === 'uk' ? 'Підсистеми' : 'Subsystems' }}
            </div>
            <div class="space-y-0.5">
              <button
                v-for="sec in subsystemSections"
                :key="sec.id"
                type="button"
                class="flex w-full items-center justify-between gap-2 rounded px-2 py-1.5 text-left text-xs transition-colors"
                :class="
                  activeSection === sec.id
                    ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
                    : 'text-[#a1a7b3] hover:bg-[#272a2f] hover:text-[#e2e5ea]'
                "
                @click="switchSection(sec.id)"
              >
                <span class="flex min-w-0 items-center gap-2">
                  <Crosshair v-if="sec.id === 'weapons'" :size="13" class="shrink-0 text-[#8c93a0]" />
                  <Flame v-else-if="sec.id === 'ammo'" :size="13" class="shrink-0 text-[#8c93a0]" />
                  <Eye v-else-if="sec.id === 'sensors'" :size="13" class="shrink-0 text-[#8c93a0]" />
                  <Radio v-else-if="sec.id === 'comms'" :size="13" class="shrink-0 text-[#8c93a0]" />
                  <WifiOff v-else :size="13" class="shrink-0 text-[#8c93a0]" />
                  <span class="truncate">{{ locale === 'uk' ? sec.labelUk : sec.labelEn }}</span>
                </span>
                <span class="rounded bg-[#1b1c1f] px-1.5 py-0.5 font-mono text-[10px] text-[#8c93a0]">
                  {{ sec.count() }}
                </span>
              </button>
            </div>
          </div>
        </nav>

        <!-- Bottom Pack Export/Import Button -->
        <div class="shrink-0 border-t border-[#32363d] p-2">
          <button
            type="button"
            class="flex h-8 w-full items-center justify-center gap-1.5 rounded border border-[#3d424b] bg-[#272a2f] px-2.5 text-xs text-[#d5d9e0] hover:bg-[#32363d]"
            @click="packModalOpen = true"
          >
            <Package :size="13" />
            <span class="font-mono text-[11px]">.talos-pack.zip</span>
          </button>
        </div>
      </aside>

      <!-- PANEL 2: Middle Searchable / Filterable Item List -->
      <aside class="flex w-72 shrink-0 flex-col border-r border-[#32363d] bg-[#1e2024]">
        <div class="flex h-10 shrink-0 items-center justify-between gap-2 border-b border-[#32363d] px-3">
          <span class="truncate text-xs font-semibold text-[#e2e5ea]">
            {{ locale === 'uk' ? activeSectionMeta.labelUk : activeSectionMeta.labelEn }}
          </span>
          <button
            type="button"
            class="inline-flex h-6 shrink-0 items-center gap-1 rounded border border-[#454b56] bg-[#2e3238] px-2 text-[11px] font-medium text-[#e2e5ea] hover:bg-[#383d46]"
            @click="startNewItem()"
          >
            <Plus :size="11" />
            <span>{{ locale === 'uk' ? 'Новий' : 'New' }}</span>
          </button>
        </div>

        <!-- Search & Category Filter -->
        <div class="shrink-0 space-y-1.5 border-b border-[#32363d] p-2.5">
          <div class="relative">
            <Search
              :size="12"
              class="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-[#707784]"
            />
            <input
              v-model="searchQuery"
              type="text"
              class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-7 pr-2 text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:border-[#555c68] focus:outline-none"
              :placeholder="locale === 'uk' ? 'Пошук за назвою або кодом...' : 'Search by name or code...'"
            />
          </div>
          <select
            v-if="categoryFilterOptions.length > 0"
            v-model="categoryFilter"
            class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
          >
            <option value="">{{ locale === 'uk' ? 'Усі категорії' : 'All categories' }}</option>
            <option v-for="opt in categoryFilterOptions" :key="opt.code" :value="opt.code">
              {{ opt.label }}
            </option>
          </select>
        </div>

        <!-- Scrollable Items -->
        <div class="min-h-0 flex-1 space-y-1 overflow-y-auto p-2">
          <!-- UNITS LIST -->
          <template v-if="activeSection === 'units'">
            <div v-if="filteredUnits.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Шаблонів юнітів не знайдено' : 'No unit templates found' }}
            </div>
            <button
              v-for="u in filteredUnits"
              :key="u.id"
              type="button"
              class="flex w-full items-center gap-2.5 rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === u.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(u.id)"
            >
              <div
                class="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded bg-[#cfd4dc] p-1"
              >
                <MilSymbolCanvas
                  :sidc="u.sidc20"
                  :size="18"
                  :amplifiers="u.defaultAmplifiers"
                />
              </div>
              <div class="min-w-0 flex-1">
                <div class="flex items-center justify-between gap-1">
                  <span class="truncate text-xs font-medium text-[#e2e5ea]">{{ u.name }}</span>
                  <div class="flex shrink-0 items-center gap-1">
                    <span
                      v-if="u.defaultAssetId"
                      class="inline-flex items-center gap-0.5 rounded bg-[#273038] px-1 py-0.2 font-mono text-[9px] text-[#90adc7]"
                      :title="locale === 'uk' ? 'Привʼязано 3D модель' : '3D Model bound'"
                    >
                      <Box :size="9" />
                      3D
                    </span>
                    <span
                      v-if="u.createdBy === 'system'"
                      class="rounded bg-[#2c3037] px-1 py-0.2 font-mono text-[9px] text-[#8c93a0]"
                    >
                      SYS
                    </span>
                  </div>
                </div>
                <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">
                  {{ u.code }}
                </div>
                <div class="mt-0.5 truncate text-[10px] text-[#8c93a0]">
                  {{ getBilingualLabel(UNIT_CATEGORY_LABELS, u.category, locale) }}
                </div>
              </div>
            </button>
          </template>

          <!-- MAP OBJECTS LIST -->
          <template v-else-if="activeSection === 'mapObjects'">
            <div v-if="filteredMapObjects.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Обʼєктів карти не знайдено' : 'No map objects found' }}
            </div>
            <button
              v-for="m in filteredMapObjects"
              :key="m.id"
              type="button"
              class="flex w-full items-center gap-2.5 rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === m.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(m.id)"
            >
              <div
                v-if="m.sidc20"
                class="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded bg-[#cfd4dc] p-1"
              >
                <MilSymbolCanvas :sidc="m.sidc20" :size="18" />
              </div>
              <div
                v-else
                class="flex h-10 w-10 shrink-0 items-center justify-center rounded border border-[#363b43] bg-[#1b1c1f]"
              >
                <span
                  class="h-5 w-6 rounded-sm border-2"
                  :style="{
                    backgroundColor: m.vectorStyle.fillColor,
                    borderColor: m.vectorStyle.strokeColor,
                    opacity: Math.max(0.3, m.vectorStyle.opacity),
                  }"
                />
              </div>

              <div class="min-w-0 flex-1">
                <div class="flex items-center justify-between gap-1">
                  <span class="truncate text-xs font-medium text-[#e2e5ea]">{{ m.name }}</span>
                  <div class="flex shrink-0 items-center gap-1">
                    <span
                      v-if="m.defaultAssetId"
                      class="inline-flex items-center gap-0.5 rounded bg-[#273038] px-1 py-0.2 font-mono text-[9px] text-[#90adc7]"
                    >
                      <Box :size="9" />
                      3D
                    </span>
                    <span
                      v-if="m.createdBy === 'system'"
                      class="rounded bg-[#2c3037] px-1 py-0.2 font-mono text-[9px] text-[#8c93a0]"
                    >
                      SYS
                    </span>
                  </div>
                </div>
                <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">
                  {{ m.code }}
                </div>
                <div class="mt-0.5 truncate text-[10px] text-[#8c93a0]">
                  {{ getBilingualLabel(MAP_OBJECT_CATEGORY_LABELS, m.category, locale) }} · H {{ m.physics.heightM }}m
                </div>
              </div>
            </button>
          </template>

          <!-- WEAPONS LIST -->
          <template v-else-if="activeSection === 'weapons'">
            <div v-if="filteredWeapons.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Озброєння не знайдено' : 'No weapons found' }}
            </div>
            <button
              v-for="w in filteredWeapons"
              :key="w.id"
              type="button"
              class="w-full rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === w.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(w.id)"
            >
              <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ w.name }}</div>
              <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">{{ w.code }}</div>
              <div class="mt-1 flex items-center justify-between text-[10px] text-[#8c93a0]">
                <span class="truncate">
                  {{ getBilingualLabel(WEAPON_CATEGORY_LABELS, w.category, locale) }}
                </span>
                <span class="shrink-0 font-mono">{{ w.maxRangeM }}m</span>
              </div>
            </button>
          </template>

          <!-- AMMO LIST -->
          <template v-else-if="activeSection === 'ammo'">
            <div v-if="filteredAmmo.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Боєприпасів не знайдено' : 'No ammo found' }}
            </div>
            <button
              v-for="a in filteredAmmo"
              :key="a.id"
              type="button"
              class="w-full rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === a.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(a.id)"
            >
              <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ a.name }}</div>
              <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">{{ a.code }}</div>
              <div class="mt-1 flex items-center justify-between text-[10px] text-[#8c93a0]">
                <span>{{ getBilingualLabel(AMMO_TYPE_LABELS, a.ammoType, locale) }}</span>
                <span class="font-mono">{{ a.caliberMm }} mm</span>
              </div>
            </button>
          </template>

          <!-- SENSORS LIST -->
          <template v-else-if="activeSection === 'sensors'">
            <div v-if="filteredSensors.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Сенсорів не знайдено' : 'No sensors found' }}
            </div>
            <button
              v-for="s in filteredSensors"
              :key="s.id"
              type="button"
              class="w-full rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === s.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(s.id)"
            >
              <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ s.name }}</div>
              <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">{{ s.code }}</div>
              <div class="mt-1 flex items-center justify-between text-[10px] text-[#8c93a0]">
                <span class="truncate">
                  {{ getBilingualLabel(SENSOR_TYPE_LABELS, s.sensorType, locale) }}
                </span>
                <span class="shrink-0 font-mono">{{ s.detectionRangeM }}m</span>
              </div>
            </button>
          </template>

          <!-- COMMS LIST -->
          <template v-else-if="activeSection === 'comms'">
            <div v-if="filteredComms.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Засобів звʼязку не знайдено' : 'No comms found' }}
            </div>
            <button
              v-for="c in filteredComms"
              :key="c.id"
              type="button"
              class="w-full rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === c.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(c.id)"
            >
              <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ c.name }}</div>
              <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">{{ c.code }}</div>
              <div class="mt-1 flex items-center justify-between font-mono text-[10px] text-[#8c93a0]">
                <span>{{ c.frequencyBand }}</span>
                <span>{{ c.maxRangeKm }} km</span>
              </div>
            </button>
          </template>

          <!-- EW LIST -->
          <template v-else>
            <div v-if="filteredEw.length === 0" class="py-8 text-center text-xs text-[#707784]">
              {{ locale === 'uk' ? 'Комплексів РЕБ не знайдено' : 'No EW systems found' }}
            </div>
            <button
              v-for="e in filteredEw"
              :key="e.id"
              type="button"
              class="w-full rounded border p-2 text-left transition-colors"
              :class="
                !isCreatingNew && selectedId === e.id
                  ? 'border-[#555c68] bg-[#2b2f36]'
                  : 'border-[#2c3037] bg-[#212327] hover:border-[#3c414b] hover:bg-[#26292f]'
              "
              @click="selectItem(e.id)"
            >
              <div class="truncate text-xs font-medium text-[#e2e5ea]">{{ e.name }}</div>
              <div class="mt-0.5 truncate font-mono text-[10px] text-[#7c8390]">{{ e.code }}</div>
              <div class="mt-1 flex items-center justify-between font-mono text-[10px] text-[#8c93a0]">
                <span>{{ e.pattern }}</span>
                <span>{{ e.radiusM }} m</span>
              </div>
            </button>
          </template>
        </div>
      </aside>

      <!-- PANEL 3: Main Editor Pane -->
      <main class="min-h-0 min-w-0 flex-1 overflow-hidden">
        <UnitTemplateEditor
          v-if="activeSection === 'units' && hasActiveEditor"
          :draft-key="activeDraftKey"
          :item="selectedUnit"
          :seed-payload="unitCloneSeed"
          :is-new="isCreatingNew"
          :saving="saving"
          :can-delete="canManageCatalog"
          @save="handleSaveUnit"
          @clone="handleCloneUnit"
          @delete="handleDeleteUnit"
        />

        <MapObjectEditor
          v-else-if="activeSection === 'mapObjects' && hasActiveEditor"
          :draft-key="activeDraftKey"
          :item="selectedMapObject"
          :seed-payload="mapObjCloneSeed"
          :is-new="isCreatingNew"
          :saving="saving"
          :can-delete="canManageCatalog"
          @save="handleSaveMapObject"
          @clone="handleCloneMapObject"
          @delete="handleDeleteMapObject"
        />

        <ComponentDefEditor
          v-else-if="isComponentSection && hasActiveEditor"
          :section="(activeSection as ComponentSection)"
          :draft-key="activeDraftKey"
          :item="selectedComponent"
          :seed-payload="componentCloneSeed"
          :is-new="isCreatingNew"
          :saving="saving"
          :can-delete="canManageCatalog"
          @save="handleSaveComponent"
          @clone="handleCloneComponent"
          @delete="handleDeleteComponent"
        />

        <!-- Empty Placeholder -->
        <div
          v-else
          class="flex h-full flex-col items-center justify-center gap-3 p-6 text-center"
        >
          <p class="text-xs text-[#8c93a0]">
            {{
              locale === 'uk'
                ? 'Оберіть запис зі списку ліворуч або створіть новий елемент каталогу'
                : 'Select an item from the list or create a new catalog entry'
            }}
          </p>
          <button
            type="button"
            class="inline-flex h-8 items-center gap-1.5 rounded border border-[#454b56] bg-[#2e3238] px-3.5 text-xs font-medium text-[#e2e5ea] hover:bg-[#383d46]"
            @click="startNewItem()"
          >
            <Plus :size="13" />
            <span>{{ locale === 'uk' ? 'Створити новий' : 'Create New' }}</span>
          </button>
        </div>
      </main>
    </div>

    <!-- Pack Export/Import Modal -->
    <PackTransferModal v-model="packModalOpen" @imported="handlePackImported" />
  </div>
</template>
