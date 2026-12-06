<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  Box,
  Check,
  Compass,
  Copy,
  Crosshair,
  Layers,
  Plus,
  Save,
  Shield,
  Sliders,
  Trash2,
  Users,
  X,
} from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import { assetsApi } from '@/modules/asset-studio/api/assetsApi'
import AuthorizedImage from '@/modules/asset-studio/components/AuthorizedImage.vue'
import { useAssetStudioStore } from '@/modules/asset-studio/store/assetStudioStore'
import type { MaterialPreset, ModelAsset } from '@/modules/asset-studio/types/assets'
import App6PickerModal from '@/modules/symbology/components/App6PickerModal.vue'
import MilSymbolCanvas from '@/modules/symbology/components/MilSymbolCanvas.vue'
import type { SymbolSelectionResult } from '@/modules/symbology/types/symbology'
import { useCatalogStore } from '../store/catalogStore'
import {
  MOBILITY_DOMAIN_LABELS,
  UNIT_CATEGORY_LABELS,
  createEmptyUnitPayload,
  getBilingualLabel,
  type AmmoDef,
  type MobilityDomain,
  type SaveUnitTemplatePayload,
  type UnitCategory,
  type UnitTemplate,
} from '../types/catalog'

const props = defineProps<{
  draftKey: string
  item: UnitTemplate | null
  seedPayload: SaveUnitTemplatePayload | null
  isNew: boolean
  saving: boolean
  canDelete: boolean
}>()

const emit = defineEmits<{
  save: [payload: SaveUnitTemplatePayload]
  clone: []
  delete: []
}>()

type UnitTab = 'visual' | 'armor' | 'mobility' | 'slots' | 'capabilities'

const { locale } = useI18n()
const catalogStore = useCatalogStore()
const assetStore = useAssetStudioStore()

const activeTab = ref<UnitTab>('visual')
const form = ref<SaveUnitTemplatePayload>(createEmptyUnitPayload())
const tagsRaw = ref('')
const newModuleInput = ref('')

// APP-6D Picker state
const pickerOpen = ref(false)

// Dynamic 3D Material Presets for chosen defaultAssetId
const modelPresets = ref<MaterialPreset[]>([])
const loadingPresets = ref(false)
let presetsFetchGen = 0

const UNIT_CATEGORIES = Object.keys(UNIT_CATEGORY_LABELS) as UnitCategory[]
const MOBILITY_DOMAINS = Object.keys(MOBILITY_DOMAIN_LABELS) as MobilityDomain[]
const COMMON_CRITICAL_MODULES = [
  'engine',
  'turret',
  'barrel',
  'tracks',
  'wheels',
  'optics',
  'ammo_rack',
  'fuel',
  'rotor',
  'comms',
  'radar',
] as const

const selectedModel = computed<ModelAsset | null>(
  () => assetStore.models.find((m) => m.id === form.value.defaultAssetId) ?? null,
)

const activeAmplifierEntries = computed<[string, string][]>(() =>
  Object.entries(form.value.defaultAmplifiers).filter(([, v]) => v.trim().length > 0),
)

const canSave = computed<boolean>(
  () =>
    form.value.name.trim().length > 0 &&
    form.value.code.trim().length > 0 &&
    form.value.sidc20.trim().length > 0 &&
    !props.saving,
)

function parseTags(raw: string): string[] {
  return raw
    .split(',')
    .map((s) => s.trim())
    .filter((s) => s.length > 0)
}

async function fetchPresetsForModel(modelId: string | null, preserveMaterialId: boolean): Promise<void> {
  const gen = ++presetsFetchGen
  modelPresets.value = []
  if (!modelId) {
    if (!preserveMaterialId) {
      form.value.defaultMaterialId = null
    }
    return
  }

  loadingPresets.value = true
  try {
    const list = await assetsApi.listPresets(modelId)
    if (gen !== presetsFetchGen) return
    modelPresets.value = list
    if (
      form.value.defaultMaterialId &&
      !list.some((p) => p.id === form.value.defaultMaterialId) &&
      !preserveMaterialId
    ) {
      form.value.defaultMaterialId = null
    }
  } catch {
    if (gen === presetsFetchGen) {
      modelPresets.value = []
    }
  } finally {
    if (gen === presetsFetchGen) {
      loadingPresets.value = false
    }
  }
}

function hydrate(): void {
  const src = props.seedPayload ?? props.item
  if (src) {
    form.value = {
      code: src.code,
      name: src.name,
      description: src.description ?? '',
      category: src.category,
      sidc20: src.sidc20,
      defaultAmplifiers: { ...(src.defaultAmplifiers ?? {}) },
      defaultAssetId: src.defaultAssetId ?? null,
      defaultMaterialId: src.defaultMaterialId ?? null,
      armor: {
        frontKeMm: src.armor.frontKeMm,
        sideKeMm: src.armor.sideKeMm,
        rearKeMm: src.armor.rearKeMm,
        topKeMm: src.armor.topKeMm,
        frontCeMm: src.armor.frontCeMm,
        sideCeMm: src.armor.sideCeMm,
        rearCeMm: src.armor.rearCeMm,
        topCeMm: src.armor.topCeMm,
        hasEra: Boolean(src.armor.hasEra),
        hasAps: Boolean(src.armor.hasAps),
        crewCount: src.armor.crewCount,
        maxHp: src.armor.maxHp,
        criticalModules: [...(src.armor.criticalModules ?? [])],
      },
      mobility: {
        domain: src.mobility.domain,
        maxSpeedRoadKmh: src.mobility.maxSpeedRoadKmh,
        maxSpeedOffroadKmh: src.mobility.maxSpeedOffroadKmh,
        maxSlopeDeg: src.mobility.maxSlopeDeg,
        rangeKm: src.mobility.rangeKm,
        enduranceMin: src.mobility.enduranceMin,
        maxAltitudeM: src.mobility.maxAltitudeM,
        amphibious: Boolean(src.mobility.amphibious),
      },
      equipment: {
        weapons: (src.equipment?.weapons ?? []).map((w) => ({
          weaponId: w.weaponId,
          mountLabel: w.mountLabel,
          ammoLoadout: (w.ammoLoadout ?? []).map((a) => ({
            ammoId: a.ammoId,
            count: a.count,
          })),
        })),
        sensors: (src.equipment?.sensors ?? []).map((s) => ({
          sensorId: s.sensorId,
          mountLabel: s.mountLabel,
        })),
        commsIds: [...(src.equipment?.commsIds ?? [])],
        ewIds: [...(src.equipment?.ewIds ?? [])],
      },
      capabilities: {
        troopCapacity: src.capabilities.troopCapacity,
        cargoAmmoKg: src.capabilities.cargoAmmoKg,
        cargoFuelL: src.capabilities.cargoFuelL,
        medevacSlots: src.capabilities.medevacSlots,
        canLayMines: Boolean(src.capabilities.canLayMines),
        canClearMines: Boolean(src.capabilities.canClearMines),
        canInspectDrg: Boolean(src.capabilities.canInspectDrg),
        canDetain: Boolean(src.capabilities.canDetain),
        canDeploySensors: Boolean(src.capabilities.canDeploySensors),
        canTrackFootprints: Boolean(src.capabilities.canTrackFootprints),
        civilianDisguiseCapable: Boolean(src.capabilities.civilianDisguiseCapable),
      },
      opticalSignature: src.opticalSignature ?? 0.6,
      thermalSignature: src.thermalSignature ?? 0.5,
      radarCrossSectionM2: src.radarCrossSectionM2 ?? 5.0,
      tags: [...(src.tags ?? [])],
    }
    tagsRaw.value = (src.tags ?? []).join(', ')
  } else {
    form.value = createEmptyUnitPayload()
    tagsRaw.value = ''
  }
  newModuleInput.value = ''
  void fetchPresetsForModel(form.value.defaultAssetId, true)
}

watch(() => props.draftKey, hydrate, { immediate: true })

function handleModelSelectionChange(event: Event): void {
  const val = (event.target as HTMLSelectElement).value
  form.value.defaultAssetId = val || null
  form.value.defaultMaterialId = null
  void fetchPresetsForModel(form.value.defaultAssetId, false)
}

function handleMaterialSelectionChange(event: Event): void {
  const val = (event.target as HTMLSelectElement).value
  form.value.defaultMaterialId = val || null
}

function handlePickerSelect(result: SymbolSelectionResult): void {
  form.value.sidc20 = result.sidc20
  form.value.defaultAmplifiers = { ...result.amplifiers }
}

// ---- Critical Modules helpers ----
function toggleCriticalModule(mod: string): void {
  const list = form.value.armor.criticalModules
  const idx = list.indexOf(mod)
  if (idx === -1) {
    list.push(mod)
  } else {
    list.splice(idx, 1)
  }
}

function addCustomCriticalModule(): void {
  const val = newModuleInput.value.trim().toLowerCase()
  if (!val) return
  if (!form.value.armor.criticalModules.includes(val)) {
    form.value.armor.criticalModules.push(val)
  }
  newModuleInput.value = ''
}

// ---- Weapon Slots & Loadout helpers ----
function getAmmoOptionsForWeapon(weaponId: string): { compatible: AmmoDef[]; others: AmmoDef[] } {
  const weapon = catalogStore.weaponById.get(weaponId)
  if (!weapon || weapon.compatibleAmmoIds.length === 0) {
    return { compatible: [], others: catalogStore.ammo }
  }
  const compatSet = new Set(weapon.compatibleAmmoIds)
  const compatible: AmmoDef[] = []
  const others: AmmoDef[] = []
  for (const a of catalogStore.ammo) {
    if (compatSet.has(a.id)) compatible.push(a)
    else others.push(a)
  }
  return { compatible, others }
}

function addWeaponSlot(): void {
  const firstWeapon = catalogStore.weapons[0]
  const weaponId = firstWeapon?.id ?? ''
  const defaultAmmoId = firstWeapon?.compatibleAmmoIds[0] ?? catalogStore.ammo[0]?.id ?? ''
  form.value.equipment.weapons.push({
    weaponId,
    mountLabel:
      form.value.equipment.weapons.length === 0
        ? locale.value === 'uk'
          ? 'Основне озброєння'
          : 'Primary Mount'
        : locale.value === 'uk'
          ? `Слот #${form.value.equipment.weapons.length + 1}`
          : `Mount #${form.value.equipment.weapons.length + 1}`,
    ammoLoadout: defaultAmmoId ? [{ ammoId: defaultAmmoId, count: 40 }] : [],
  })
}

function removeWeaponSlot(index: number): void {
  form.value.equipment.weapons.splice(index, 1)
}

function handleWeaponSlotChange(slotIndex: number): void {
  const slot = form.value.equipment.weapons[slotIndex]
  if (!slot) return
  const weapon = catalogStore.weaponById.get(slot.weaponId)
  if (weapon && weapon.compatibleAmmoIds.length > 0 && slot.ammoLoadout.length === 0) {
    const firstCompat = weapon.compatibleAmmoIds[0]
    if (firstCompat) {
      slot.ammoLoadout.push({ ammoId: firstCompat, count: 40 })
    }
  }
}

function addAmmoLoadoutRow(slotIndex: number): void {
  const slot = form.value.equipment.weapons[slotIndex]
  if (!slot) return
  const { compatible, others } = getAmmoOptionsForWeapon(slot.weaponId)
  const used = new Set(slot.ammoLoadout.map((r) => r.ammoId))
  const candidate =
    compatible.find((a) => !used.has(a.id)) ??
    compatible[0] ??
    others.find((a) => !used.has(a.id)) ??
    others[0]
  slot.ammoLoadout.push({
    ammoId: candidate?.id ?? '',
    count: 20,
  })
}

function removeAmmoLoadoutRow(slotIndex: number, rowIndex: number): void {
  const slot = form.value.equipment.weapons[slotIndex]
  if (!slot) return
  slot.ammoLoadout.splice(rowIndex, 1)
}

// ---- Sensor Slots helpers ----
function addSensorSlot(): void {
  const firstSensor = catalogStore.sensors[0]
  form.value.equipment.sensors.push({
    sensorId: firstSensor?.id ?? '',
    mountLabel:
      form.value.equipment.sensors.length === 0
        ? locale.value === 'uk'
          ? 'Основний приціл / сенсор'
          : 'Primary Sight / Sensor'
        : locale.value === 'uk'
          ? `Сенсор #${form.value.equipment.sensors.length + 1}`
          : `Sensor #${form.value.equipment.sensors.length + 1}`,
  })
}

function removeSensorSlot(index: number): void {
  form.value.equipment.sensors.splice(index, 1)
}

// ---- Comms & EW chip toggles ----
function toggleComms(id: string): void {
  const list = form.value.equipment.commsIds
  const idx = list.indexOf(id)
  if (idx === -1) list.push(id)
  else list.splice(idx, 1)
}

function toggleEw(id: string): void {
  const list = form.value.equipment.ewIds
  const idx = list.indexOf(id)
  if (idx === -1) list.push(id)
  else list.splice(idx, 1)
}

function handleSubmit(): void {
  if (!canSave.value) return
  emit('save', {
    ...form.value,
    code: form.value.code.trim(),
    name: form.value.name.trim(),
    sidc20: form.value.sidc20.trim(),
    description: (form.value.description ?? '').trim() || null,
    tags: parseTags(tagsRaw.value),
    equipment: {
      weapons: form.value.equipment.weapons
        .filter((w) => w.weaponId.length > 0)
        .map((w) => ({
          weaponId: w.weaponId,
          mountLabel: w.mountLabel.trim() || 'Mount',
          ammoLoadout: w.ammoLoadout
            .filter((a) => a.ammoId.length > 0 && a.count > 0)
            .map((a) => ({ ammoId: a.ammoId, count: Math.round(a.count) })),
        })),
      sensors: form.value.equipment.sensors
        .filter((s) => s.sensorId.length > 0)
        .map((s) => ({
          sensorId: s.sensorId,
          mountLabel: s.mountLabel.trim() || 'Sensor',
        })),
      commsIds: [...form.value.equipment.commsIds],
      ewIds: [...form.value.equipment.ewIds],
    },
  })
}
</script>

<template>
  <form class="flex h-full min-h-0 flex-col bg-[#1b1c1f]" @submit.prevent="handleSubmit()">
    <!-- Header Action Bar -->
    <div
      class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#212327] px-4 py-2.5"
    >
      <div class="flex min-w-0 items-center gap-2.5">
        <div
          class="flex h-8 w-8 shrink-0 items-center justify-center overflow-hidden rounded bg-[#cfd4dc] p-0.5"
        >
          <MilSymbolCanvas
            :sidc="form.sidc20"
            :size="18"
            :amplifiers="form.defaultAmplifiers"
          />
        </div>
        <div class="min-w-0">
          <div class="flex items-center gap-2">
            <h2 class="truncate text-sm font-semibold text-[#e2e5ea]">
              {{
                form.name.trim() ||
                (locale === 'uk' ? 'Новий шаблон юніта' : 'New Unit Template')
              }}
            </h2>
            <span
              v-if="isNew"
              class="rounded border border-[#414650] bg-[#272a2f] px-1.5 py-0.5 text-[10px] text-[#c4c9d1]"
            >
              {{ locale === 'uk' ? 'НОВИЙ' : 'NEW' }}
            </span>
            <span
              v-else-if="item?.createdBy === 'system'"
              class="rounded bg-[#2c3037] px-1.5 py-0.5 font-mono text-[10px] text-[#8c93a0]"
            >
              SYS
            </span>
          </div>
          <div class="font-mono text-[10px] text-[#8c93a0]">
            {{ form.code.trim() || '—' }} · {{ getBilingualLabel(UNIT_CATEGORY_LABELS, form.category, locale) }}
          </div>
        </div>
      </div>

      <div class="flex shrink-0 items-center gap-1.5">
        <button
          v-if="!isNew"
          type="button"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#363b43] bg-[#272a2f] px-2.5 text-xs text-[#c4c9d1] hover:bg-[#32363d]"
          @click="emit('clone')"
        >
          <Copy :size="12" />
          <span>{{ locale === 'uk' ? 'Клонувати' : 'Clone' }}</span>
        </button>
        <button
          v-if="!isNew && canDelete"
          type="button"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4f393b] bg-[#2a2123] px-2.5 text-xs text-[#c98b8b] hover:bg-[#382a2c]"
          @click="emit('delete')"
        >
          <Trash2 :size="12" />
          <span>{{ locale === 'uk' ? 'Видалити' : 'Delete' }}</span>
        </button>
        <button
          type="submit"
          :disabled="!canSave"
          class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4a505c] bg-[#32363d] px-3 text-xs font-medium text-[#e2e5ea] hover:bg-[#3c414b] disabled:opacity-45"
        >
          <Save :size="12" />
          <span>
            {{
              saving
                ? locale === 'uk'
                  ? 'Збереження...'
                  : 'Saving...'
                : locale === 'uk'
                  ? 'Зберегти'
                  : 'Save'
            }}
          </span>
        </button>
      </div>
    </div>

    <!-- Section Sub-Tabs -->
    <div
      class="flex shrink-0 items-center gap-1 overflow-x-auto border-b border-[#32363d] bg-[#1f2126] px-4 py-1.5"
    >
      <button
        type="button"
        class="inline-flex shrink-0 items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
        :class="
          activeTab === 'visual'
            ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
            : 'text-[#8c93a0] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
        "
        @click="activeTab = 'visual'"
      >
        <Layers :size="12" />
        <span>{{ locale === 'uk' ? '2D + 3D Візуалізація' : '2D + 3D Visuals' }}</span>
      </button>
      <button
        type="button"
        class="inline-flex shrink-0 items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
        :class="
          activeTab === 'armor'
            ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
            : 'text-[#8c93a0] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
        "
        @click="activeTab = 'armor'"
      >
        <Shield :size="12" />
        <span>{{ locale === 'uk' ? 'Живучість і броня' : 'Survivability & Armor' }}</span>
      </button>
      <button
        type="button"
        class="inline-flex shrink-0 items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
        :class="
          activeTab === 'mobility'
            ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
            : 'text-[#8c93a0] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
        "
        @click="activeTab = 'mobility'"
      >
        <Compass :size="12" />
        <span>{{ locale === 'uk' ? 'Рухливість' : 'Mobility' }}</span>
      </button>
      <button
        type="button"
        class="inline-flex shrink-0 items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
        :class="
          activeTab === 'slots'
            ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
            : 'text-[#8c93a0] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
        "
        @click="activeTab = 'slots'"
      >
        <Crosshair :size="12" />
        <span>{{ locale === 'uk' ? 'Слоти обладнання' : 'Equipment Slots' }}</span>
        <span class="rounded bg-[#1b1c1f] px-1 font-mono text-[10px] text-[#8c93a0]">
          {{
            form.equipment.weapons.length +
            form.equipment.sensors.length +
            form.equipment.commsIds.length +
            form.equipment.ewIds.length
          }}
        </span>
      </button>
      <button
        type="button"
        class="inline-flex shrink-0 items-center gap-1.5 rounded px-2.5 py-1 text-xs transition-colors"
        :class="
          activeTab === 'capabilities'
            ? 'bg-[#2e3238] font-medium text-[#e2e5ea]'
            : 'text-[#8c93a0] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
        "
        @click="activeTab = 'capabilities'"
      >
        <Users :size="12" />
        <span>{{ locale === 'uk' ? 'Десант і прикордонні ролі' : 'Logistics & Border Roles' }}</span>
      </button>
    </div>

    <!-- Scrollable Tab Content -->
    <div class="min-h-0 flex-1 space-y-4 overflow-y-auto p-4">
      <!-- ================================================================== -->
      <!-- TAB 1: 2D + 3D VISUALIZATION & IDENTITY -->
      <!-- ================================================================== -->
      <template v-if="activeTab === 'visual'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Основні дані шаблону' : 'Template Identity' }}
          </div>
          <div class="grid grid-cols-1 gap-3 md:grid-cols-3">
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Назва юніта *' : 'Unit Name *' }}
              </label>
              <input
                v-model="form.name"
                type="text"
                required
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Код шаблону *' : 'Template Code *' }}
              </label>
              <input
                v-model="form.code"
                type="text"
                required
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 font-mono text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
                placeholder="UNIT_T64BV"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Категорія' : 'Category' }}
              </label>
              <select
                v-model="form.category"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="c in UNIT_CATEGORIES" :key="c" :value="c">
                  {{ getBilingualLabel(UNIT_CATEGORY_LABELS, c, locale) }}
                </option>
              </select>
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Теги (через кому)' : 'Tags (comma-separated)' }}
              </label>
              <input
                v-model="tagsRaw"
                type="text"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div class="md:col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Опис / Примітки' : 'Description / Notes' }}
              </label>
              <input
                v-model="form.description"
                type="text"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
          </div>
        </section>

        <div class="grid grid-cols-1 gap-4 xl:grid-cols-2">
          <!-- 2D APP-6D Panel -->
          <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
            <div class="mb-3 flex items-center justify-between gap-2">
              <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
                {{ locale === 'uk' ? '2D Позначка NATO APP-6D' : '2D NATO APP-6D Symbol' }}
              </div>
              <button
                type="button"
                class="inline-flex h-7 items-center gap-1.5 rounded border border-[#4a505c] bg-[#2e3238] px-2.5 text-xs text-[#e2e5ea] hover:bg-[#383d46]"
                @click="pickerOpen = true"
              >
                <Sliders :size="12" />
                <span>{{ locale === 'uk' ? 'Обрати APP-6D' : 'Select APP-6D' }}</span>
              </button>
            </div>

            <div class="flex items-start gap-4">
              <div
                class="flex h-24 w-24 shrink-0 items-center justify-center overflow-hidden rounded border border-[#3d424b] bg-[#cfd4dc] p-2"
              >
                <MilSymbolCanvas
                  :sidc="form.sidc20"
                  :size="42"
                  :amplifiers="form.defaultAmplifiers"
                />
              </div>
              <div class="min-w-0 flex-1 space-y-2.5">
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? '20-значний SIDC' : '20-Digit SIDC' }}
                  </label>
                  <input
                    v-model="form.sidc20"
                    type="text"
                    maxlength="20"
                    class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <div>
                  <div class="mb-1 text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Текстові підсилювачі за замовчуванням' : 'Default Text Amplifiers' }}
                  </div>
                  <div v-if="activeAmplifierEntries.length === 0" class="text-[11px] text-[#707784]">
                    {{ locale === 'uk' ? 'Не задано (налаштуйте у вікні APP-6D)' : 'None (configure in APP-6D picker)' }}
                  </div>
                  <div v-else class="flex flex-wrap gap-1">
                    <span
                      v-for="[k, v] in activeAmplifierEntries"
                      :key="k"
                      class="rounded border border-[#32363d] bg-[#1b1c1f] px-1.5 py-0.5 font-mono text-[10px] text-[#c4c9d1]"
                    >
                      {{ k }}: {{ v }}
                    </span>
                  </div>
                </div>
              </div>
            </div>
          </section>

          <!-- 3D Model & Camo Preset Panel -->
          <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
            <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? '3D Модель (.glb) та Камуфляж' : '3D Model (.glb) & Camouflage' }}
            </div>

            <div class="flex items-start gap-4">
              <div
                class="flex h-24 w-24 shrink-0 items-center justify-center overflow-hidden rounded border border-[#363b43] bg-[#1b1c1f]"
              >
                <AuthorizedImage
                  v-if="selectedModel?.thumbnailUrl"
                  :src="selectedModel.thumbnailUrl"
                  :cache-key="selectedModel.updatedAt"
                  :alt="selectedModel.name"
                >
                  <Box :size="24" class="text-[#555c68]" />
                </AuthorizedImage>
                <Box v-else :size="24" class="text-[#555c68]" />
              </div>

              <div class="min-w-0 flex-1 space-y-2.5">
                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? '3D Модель зі Студії асетів' : '3D Model from Asset Studio' }}
                  </label>
                  <select
                    :value="form.defaultAssetId ?? ''"
                    class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                    @change="handleModelSelectionChange"
                  >
                    <option value="">
                      {{ locale === 'uk' ? '— Без 3D моделі (тільки 2D) —' : '— No 3D model (2D only) —' }}
                    </option>
                    <option v-for="m in assetStore.models" :key="m.id" :value="m.id">
                      {{ m.name }} [{{ m.category }} · {{ m.damageState }}]
                    </option>
                  </select>
                </div>

                <div>
                  <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                    {{ locale === 'uk' ? 'Пресет текстур / камуфляжу' : 'Camo / Material Preset' }}
                  </label>
                  <select
                    :value="form.defaultMaterialId ?? ''"
                    :disabled="!form.defaultAssetId || loadingPresets"
                    class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] disabled:opacity-45 focus:outline-none"
                    @change="handleMaterialSelectionChange"
                  >
                    <option value="">
                      {{
                        loadingPresets
                          ? locale === 'uk'
                            ? 'Завантаження...'
                            : 'Loading...'
                          : locale === 'uk'
                            ? '— Базовий матеріал .glb —'
                            : '— Default .glb material —'
                      }}
                    </option>
                    <option v-for="p in modelPresets" :key="p.id" :value="p.id">
                      {{ p.name }}{{ p.isDefault ? ' ★' : '' }}
                    </option>
                  </select>
                </div>
              </div>
            </div>
          </section>
        </div>

        <!-- Detection Signatures -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{
              locale === 'uk'
                ? 'Демускуючі ознаки / Сигнатури помітності'
                : 'Target Detection Signatures'
            }}
          </div>
          <div class="grid grid-cols-1 gap-4 md:grid-cols-3">
            <div>
              <div class="mb-1 flex items-center justify-between text-[11px]">
                <span class="text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Оптична помітність' : 'Optical Signature' }}
                </span>
                <span class="font-mono text-[#e2e5ea]">
                  {{ Math.round(form.opticalSignature * 100) }}%
                </span>
              </div>
              <input
                v-model.number="form.opticalSignature"
                type="range"
                min="0"
                max="1"
                step="0.05"
                class="w-full accent-[#6384a8]"
              />
            </div>
            <div>
              <div class="mb-1 flex items-center justify-between text-[11px]">
                <span class="text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Теплова сигнатура (FLIR)' : 'Thermal Signature (FLIR)' }}
                </span>
                <span class="font-mono text-[#e2e5ea]">
                  {{ Math.round(form.thermalSignature * 100) }}%
                </span>
              </div>
              <input
                v-model.number="form.thermalSignature"
                type="range"
                min="0"
                max="1"
                step="0.05"
                class="w-full accent-[#6384a8]"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'ЕПР / Радіолокаційна сигнатура (м²)' : 'Radar Cross Section (m²)' }}
              </label>
              <input
                v-model.number="form.radarCrossSectionM2"
                type="number"
                step="0.1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- TAB 2: SURVIVABILITY & ARMOR -->
      <!-- ================================================================== -->
      <template v-else-if="activeTab === 'armor'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{
              locale === 'uk'
                ? 'Ракурсне бронювання (мм еквівалента RHA)'
                : 'Directional Armor Protection (mm RHA equivalent)'
            }}
          </div>
          <div class="overflow-x-auto">
            <table class="w-full border-collapse text-xs">
              <thead>
                <tr class="border-b border-[#32363d] text-[11px] text-[#8c93a0]">
                  <th class="py-1.5 pr-3 text-left font-medium">
                    {{ locale === 'uk' ? 'Тип захисту' : 'Protection Type' }}
                  </th>
                  <th class="px-2 py-1.5 text-left font-medium">
                    {{ locale === 'uk' ? 'Лоб (Front)' : 'Front' }}
                  </th>
                  <th class="px-2 py-1.5 text-left font-medium">
                    {{ locale === 'uk' ? 'Борт (Side)' : 'Side' }}
                  </th>
                  <th class="px-2 py-1.5 text-left font-medium">
                    {{ locale === 'uk' ? 'Корма (Rear)' : 'Rear' }}
                  </th>
                  <th class="px-2 py-1.5 text-left font-medium">
                    {{ locale === 'uk' ? 'Дах (Top)' : 'Top' }}
                  </th>
                </tr>
              </thead>
              <tbody class="divide-y divide-[#2c3037]">
                <tr>
                  <td class="py-2 pr-3 font-medium text-[#d5d9e0]">
                    {{ locale === 'uk' ? 'Кінетичний (KE / БПС)' : 'Kinetic (KE)' }}
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.frontKeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.sideKeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.rearKeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.topKeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                </tr>
                <tr>
                  <td class="py-2 pr-3 font-medium text-[#d5d9e0]">
                    {{ locale === 'uk' ? 'Кумулятивний (CE / HEAT)' : 'Chemical (CE)' }}
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.frontCeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.sideCeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.rearCeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                  <td class="px-2 py-2">
                    <input
                      v-model.number="form.armor.topCeMm"
                      type="number"
                      min="0"
                      class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                    />
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="mt-4 grid grid-cols-2 gap-3 border-t border-[#2c3037] pt-3 md:grid-cols-4">
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Екіпаж (осіб)' : 'Crew Count' }}
              </label>
              <input
                v-model.number="form.armor.crewCount"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Макс. міцність (HP)' : 'Max HP' }}
              </label>
              <input
                v-model.number="form.armor.maxHp"
                type="number"
                min="1"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div class="col-span-2 flex flex-wrap items-end gap-5 pb-1">
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="form.armor.hasEra"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Динамічний захист (ДЗ / ERA)' : 'Reactive Armor (ERA)' }}</span>
              </label>
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="form.armor.hasAps"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Активний захист (КАЗ / APS)' : 'Active Protection (APS)' }}</span>
              </label>
            </div>
          </div>
        </section>

        <!-- Critical Modules -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Критичні модулі пошкоджень' : 'Critical Damage Modules' }}
          </div>
          <div class="mb-2.5 flex flex-wrap gap-1.5">
            <button
              v-for="mod in COMMON_CRITICAL_MODULES"
              :key="mod"
              type="button"
              class="inline-flex items-center gap-1 rounded border px-2 py-0.5 font-mono text-[11px] transition-colors"
              :class="
                form.armor.criticalModules.includes(mod)
                  ? 'border-[#5a6678] bg-[#2c333d] text-[#e2e5ea]'
                  : 'border-[#32363d] bg-[#1b1c1f] text-[#8c93a0] hover:text-[#d5d9e0]'
              "
              @click="toggleCriticalModule(mod)"
            >
              <Check
                v-if="form.armor.criticalModules.includes(mod)"
                :size="10"
                class="text-[#68987b]"
              />
              <span>{{ mod }}</span>
            </button>
          </div>
          <div class="flex flex-wrap items-center gap-2">
            <input
              v-model="newModuleInput"
              type="text"
              class="h-7 w-48 rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] placeholder:text-[#707784] focus:outline-none"
              :placeholder="locale === 'uk' ? 'Власний модуль...' : 'Custom module...'"
              @keydown.enter.prevent="addCustomCriticalModule()"
            />
            <button
              type="button"
              class="inline-flex h-7 items-center gap-1 rounded border border-[#3d424b] bg-[#272a2f] px-2.5 text-[11px] text-[#d5d9e0] hover:bg-[#32363d]"
              @click="addCustomCriticalModule()"
            >
              <Plus :size="11" />
              <span>{{ locale === 'uk' ? 'Додати' : 'Add' }}</span>
            </button>
            <div class="flex flex-wrap gap-1">
              <span
                v-for="m in form.armor.criticalModules.filter((x) => !COMMON_CRITICAL_MODULES.includes(x as typeof COMMON_CRITICAL_MODULES[number]))"
                :key="m"
                class="inline-flex items-center gap-1 rounded border border-[#454b56] bg-[#2c3037] px-2 py-0.5 font-mono text-[11px] text-[#e2e5ea]"
              >
                <span>{{ m }}</span>
                <button
                  type="button"
                  class="text-[#a1a7b3] hover:text-[#e2e5ea]"
                  @click="toggleCriticalModule(m)"
                >
                  <X :size="10" />
                </button>
              </span>
            </div>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- TAB 3: MOBILITY -->
      <!-- ================================================================== -->
      <template v-else-if="activeTab === 'mobility'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Ходові та льотні характеристики' : 'Mobility & Flight Performance' }}
          </div>
          <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div class="col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Середовище / Тип руху' : 'Mobility Domain' }}
              </label>
              <select
                v-model="form.mobility.domain"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="d in MOBILITY_DOMAINS" :key="d" :value="d">
                  {{ getBilingualLabel(MOBILITY_DOMAIN_LABELS, d, locale) }}
                </option>
              </select>
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Швидкість шосе (км/год)' : 'Road Speed (km/h)' }}
              </label>
              <input
                v-model.number="form.mobility.maxSpeedRoadKmh"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Швидкість бездоріжжям (км/год)' : 'Offroad Speed (km/h)' }}
              </label>
              <input
                v-model.number="form.mobility.maxSpeedOffroadKmh"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Макс. підйом (°)' : 'Max Slope (°)' }}
              </label>
              <input
                v-model.number="form.mobility.maxSlopeDeg"
                type="number"
                min="0"
                max="90"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Запас ходу (км)' : 'Range (km)' }}
              </label>
              <input
                v-model.number="form.mobility.rangeKm"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Автономність / політ (хв)' : 'Endurance (min)' }}
              </label>
              <input
                v-model.number="form.mobility.enduranceMin"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Макс. висота (м)' : 'Max Altitude (m)' }}
              </label>
              <input
                v-model.number="form.mobility.maxAltitudeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
          </div>
          <div class="mt-3.5 border-t border-[#2c3037] pt-3">
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="form.mobility.amphibious"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Амфібійний (форсування водних перешкод уплав)' : 'Amphibious (water crossing capable)' }}</span>
            </label>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- TAB 4: COMPOSITE EQUIPMENT SLOTS -->
      <!-- ================================================================== -->
      <template v-else-if="activeTab === 'slots'">
        <!-- Weapons Slots -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 flex items-center justify-between gap-2">
            <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? 'Слоти озброєння та боєкомплект' : 'Weapon Mounts & Ammo Loadout' }}
              <span class="ml-1 font-mono">({{ form.equipment.weapons.length }})</span>
            </div>
            <button
              type="button"
              :disabled="catalogStore.weapons.length === 0"
              class="inline-flex h-6 items-center gap-1 rounded border border-[#414650] bg-[#272a2f] px-2 text-[11px] text-[#e2e5ea] hover:bg-[#32363d] disabled:opacity-45"
              @click="addWeaponSlot()"
            >
              <Plus :size="11" />
              <span>{{ locale === 'uk' ? 'Додати озброєння' : 'Add Weapon' }}</span>
            </button>
          </div>

          <div
            v-if="form.equipment.weapons.length === 0"
            class="rounded border border-dashed border-[#363b43] py-4 text-center text-xs text-[#707784]"
          >
            {{ locale === 'uk' ? 'Немає встановленого озброєння' : 'No weapon slots mounted' }}
          </div>

          <div v-else class="space-y-3">
            <div
              v-for="(slot, wIdx) in form.equipment.weapons"
              :key="wIdx"
              class="rounded border border-[#32363d] bg-[#1b1c1f] p-3"
            >
              <div class="grid grid-cols-1 gap-2 md:grid-cols-[1fr_1fr_auto]">
                <div>
                  <label class="mb-1 block text-[10px] text-[#8c93a0]">
                    {{ locale === 'uk' ? 'Система озброєння' : 'Weapon System' }}
                  </label>
                  <select
                    v-model="slot.weaponId"
                    class="h-8 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                    @change="handleWeaponSlotChange(wIdx)"
                  >
                    <option value="">
                      {{ locale === 'uk' ? '— Оберіть зброю —' : '— Select weapon —' }}
                    </option>
                    <option v-for="w in catalogStore.weapons" :key="w.id" :value="w.id">
                      {{ w.name }} ({{ w.code }})
                    </option>
                  </select>
                </div>
                <div>
                  <label class="mb-1 block text-[10px] text-[#8c93a0]">
                    {{ locale === 'uk' ? 'Точка підвіски / Назва слота' : 'Mount Label' }}
                  </label>
                  <input
                    v-model="slot.mountLabel"
                    type="text"
                    class="h-8 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                  />
                </div>
                <div class="flex items-end">
                  <button
                    type="button"
                    class="flex h-8 w-8 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c]"
                    :title="locale === 'uk' ? 'Прибрати слот' : 'Remove slot'"
                    @click="removeWeaponSlot(wIdx)"
                  >
                    <Trash2 :size="12" />
                  </button>
                </div>
              </div>

              <!-- Ammo Loadout Sub-table -->
              <div class="mt-2.5 border-t border-[#2a2e35] pt-2.5">
                <div class="mb-1.5 flex items-center justify-between">
                  <span class="text-[10px] uppercase tracking-wide text-[#8c93a0]">
                    {{ locale === 'uk' ? 'Боєкомплект (БК)' : 'Ammo Loadout' }}
                  </span>
                  <button
                    type="button"
                    :disabled="catalogStore.ammo.length === 0"
                    class="inline-flex h-6 items-center gap-1 rounded border border-[#363b43] bg-[#212327] px-2 text-[10px] text-[#c4c9d1] hover:bg-[#2c3037] disabled:opacity-45"
                    @click="addAmmoLoadoutRow(wIdx)"
                  >
                    <Plus :size="10" />
                    <span>{{ locale === 'uk' ? 'Додати БК' : 'Add Ammo' }}</span>
                  </button>
                </div>

                <div v-if="slot.ammoLoadout.length === 0" class="text-[11px] text-[#707784]">
                  {{ locale === 'uk' ? 'Боєкомплект не задано' : 'No ammo rounds assigned' }}
                </div>
                <div v-else class="space-y-1.5">
                  <div
                    v-for="(row, rIdx) in slot.ammoLoadout"
                    :key="rIdx"
                    class="grid grid-cols-[1fr_100px_28px] items-center gap-2"
                  >
                    <select
                      v-model="row.ammoId"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                    >
                      <option value="">
                        {{ locale === 'uk' ? '— Оберіть боєприпас —' : '— Select ammo —' }}
                      </option>
                      <optgroup
                        v-if="getAmmoOptionsForWeapon(slot.weaponId).compatible.length > 0"
                        :label="locale === 'uk' ? 'Сумісні для цієї зброї' : 'Compatible with weapon'"
                      >
                        <option
                          v-for="a in getAmmoOptionsForWeapon(slot.weaponId).compatible"
                          :key="a.id"
                          :value="a.id"
                        >
                          {{ a.name }} ({{ a.caliberMm }}mm · {{ a.ammoType }})
                        </option>
                      </optgroup>
                      <optgroup
                        v-if="getAmmoOptionsForWeapon(slot.weaponId).others.length > 0"
                        :label="locale === 'uk' ? 'Інші боєприпаси каталогу' : 'Other catalog ammo'"
                      >
                        <option
                          v-for="a in getAmmoOptionsForWeapon(slot.weaponId).others"
                          :key="a.id"
                          :value="a.id"
                        >
                          {{ a.name }} ({{ a.caliberMm }}mm · {{ a.ammoType }})
                        </option>
                      </optgroup>
                    </select>
                    <input
                      v-model.number="row.count"
                      type="number"
                      min="1"
                      class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                      :placeholder="locale === 'uk' ? 'К-сть' : 'Qty'"
                    />
                    <button
                      type="button"
                      class="flex h-7 w-7 items-center justify-center rounded border border-[#423234] bg-[#271f21] text-[#c98b8b] hover:bg-[#342729]"
                      @click="removeAmmoLoadoutRow(wIdx, rIdx)"
                    >
                      <X :size="11" />
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- Sensors Slots -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 flex items-center justify-between gap-2">
            <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? 'Сенсори та прицільні комплекси' : 'Sensors & Optics' }}
              <span class="ml-1 font-mono">({{ form.equipment.sensors.length }})</span>
            </div>
            <button
              type="button"
              :disabled="catalogStore.sensors.length === 0"
              class="inline-flex h-6 items-center gap-1 rounded border border-[#414650] bg-[#272a2f] px-2 text-[11px] text-[#e2e5ea] hover:bg-[#32363d] disabled:opacity-45"
              @click="addSensorSlot()"
            >
              <Plus :size="11" />
              <span>{{ locale === 'uk' ? 'Додати сенсор' : 'Add Sensor' }}</span>
            </button>
          </div>

          <div
            v-if="form.equipment.sensors.length === 0"
            class="rounded border border-dashed border-[#363b43] py-3 text-center text-xs text-[#707784]"
          >
            {{ locale === 'uk' ? 'Сенсори не призначені' : 'No sensor slots mounted' }}
          </div>
          <div v-else class="space-y-2">
            <div
              v-for="(sSlot, sIdx) in form.equipment.sensors"
              :key="sIdx"
              class="grid grid-cols-1 gap-2 rounded border border-[#32363d] bg-[#1b1c1f] p-2 md:grid-cols-[1fr_1fr_auto]"
            >
              <select
                v-model="sSlot.sensorId"
                class="h-8 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option value="">
                  {{ locale === 'uk' ? '— Оберіть сенсор —' : '— Select sensor —' }}
                </option>
                <option v-for="s in catalogStore.sensors" :key="s.id" :value="s.id">
                  {{ s.name }} ({{ s.sensorType }} · {{ s.detectionRangeM }}m)
                </option>
              </select>
              <input
                v-model="sSlot.mountLabel"
                type="text"
                class="h-8 w-full rounded border border-[#363b43] bg-[#212327] px-2 text-xs text-[#e2e5ea] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Місце встановлення' : 'Mount label'"
              />
              <button
                type="button"
                class="flex h-8 w-8 items-center justify-center rounded border border-[#4f393b] bg-[#2a2123] text-[#c98b8b] hover:bg-[#382a2c]"
                @click="removeSensorSlot(sIdx)"
              >
                <Trash2 :size="12" />
              </button>
            </div>
          </div>
        </section>

        <!-- Comms & EW Multi-Select Chips -->
        <div class="grid grid-cols-1 gap-4 xl:grid-cols-2">
          <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
            <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? 'Засоби звʼязку' : 'Communications' }}
              <span class="ml-1 font-mono">({{ form.equipment.commsIds.length }})</span>
            </div>
            <div v-if="catalogStore.comms.length === 0" class="text-xs text-[#707784]">
              {{ locale === 'uk' ? 'У каталозі немає засобів звʼязку' : 'No comms definitions' }}
            </div>
            <div v-else class="flex flex-wrap gap-1.5">
              <button
                v-for="c in catalogStore.comms"
                :key="c.id"
                type="button"
                class="inline-flex items-center gap-1.5 rounded border px-2 py-1 text-[11px] transition-colors"
                :class="
                  form.equipment.commsIds.includes(c.id)
                    ? 'border-[#5a6678] bg-[#2c333d] text-[#e2e5ea]'
                    : 'border-[#32363d] bg-[#1b1c1f] text-[#9aa1ad] hover:border-[#454b56]'
                "
                @click="toggleComms(c.id)"
              >
                <Check v-if="form.equipment.commsIds.includes(c.id)" :size="11" class="text-[#68987b]" />
                <span>{{ c.name }}</span>
                <span class="font-mono text-[10px] text-[#7c8390]">
                  {{ c.frequencyBand }} · {{ c.maxRangeKm }}km
                </span>
              </button>
            </div>
          </section>

          <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
            <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? 'Комплекси РЕБ' : 'Electronic Warfare (EW)' }}
              <span class="ml-1 font-mono">({{ form.equipment.ewIds.length }})</span>
            </div>
            <div v-if="catalogStore.ew.length === 0" class="text-xs text-[#707784]">
              {{ locale === 'uk' ? 'У каталозі немає засобів РЕБ' : 'No EW definitions' }}
            </div>
            <div v-else class="flex flex-wrap gap-1.5">
              <button
                v-for="e in catalogStore.ew"
                :key="e.id"
                type="button"
                class="inline-flex items-center gap-1.5 rounded border px-2 py-1 text-[11px] transition-colors"
                :class="
                  form.equipment.ewIds.includes(e.id)
                    ? 'border-[#5a6678] bg-[#2c333d] text-[#e2e5ea]'
                    : 'border-[#32363d] bg-[#1b1c1f] text-[#9aa1ad] hover:border-[#454b56]'
                "
                @click="toggleEw(e.id)"
              >
                <Check v-if="form.equipment.ewIds.includes(e.id)" :size="11" class="text-[#68987b]" />
                <span>{{ e.name }}</span>
                <span class="font-mono text-[10px] text-[#7c8390]">
                  {{ e.radiusM }}m · {{ e.pattern }}
                </span>
              </button>
            </div>
          </section>
        </div>
      </template>

      <!-- ================================================================== -->
      <!-- TAB 5: CAPABILITIES, LOGISTICS & BORDER ROLES -->
      <!-- ================================================================== -->
      <template v-else>
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Десант, вантажопідйомність та медевак' : 'Dismounts, Cargo & Medevac' }}
          </div>
          <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Місткість десанту (осіб)' : 'Troop Capacity' }}
              </label>
              <input
                v-model.number="form.capabilities.troopCapacity"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Вантаж БК (кг)' : 'Cargo Ammo (kg)' }}
              </label>
              <input
                v-model.number="form.capabilities.cargoAmmoKg"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Запас пального (л)' : 'Cargo Fuel (L)' }}
              </label>
              <input
                v-model.number="form.capabilities.cargoFuelL"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Місць медеваку' : 'Medevac Slots' }}
              </label>
              <input
                v-model.number="form.capabilities.medevacSlots"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
          </div>
        </section>

        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-3 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{
              locale === 'uk'
                ? 'Інженерні, пошукові та прикордонні спроможності'
                : 'Engineering, Recon & Border Guard Capabilities'
            }}
          </div>
          <div class="grid grid-cols-1 gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.canLayMines" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Встановлення мінних загороджень' : 'Can lay mines' }}</span>
            </label>
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.canClearMines" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Розмінування / інженерна розвідка' : 'Can clear mines' }}</span>
            </label>
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.canInspectDrg" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Огляд на КПП / виявлення ДРГ' : 'Can inspect & detect DRG' }}</span>
            </label>
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.canDetain" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Затримання порушників' : 'Can detain violators' }}</span>
            </label>
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.canDeploySensors" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Встановлення фотопасток / датчиків' : 'Can deploy static sensors' }}</span>
            </label>
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.canTrackFootprints" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Слідопитство на КСС (K9 / наряд)' : 'Can track footprints (KSS/K9)' }}</span>
            </label>
            <label class="flex cursor-pointer items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] px-3 py-2 text-xs text-[#d5d9e0]">
              <input v-model="form.capabilities.civilianDisguiseCapable" type="checkbox" class="h-3.5 w-3.5 accent-[#6384a8]" />
              <span>{{ locale === 'uk' ? 'Маскування під цивільних (ДРГ)' : 'Civilian disguise capable' }}</span>
            </label>
          </div>
        </section>
      </template>
    </div>

    <!-- Reusable APP-6D Picker Modal -->
    <App6PickerModal
      v-model="pickerOpen"
      :initial-sidc="form.sidc20"
      :initial-amplifiers="form.defaultAmplifiers"
      @select="handlePickerSelect"
    />
  </form>
</template>
