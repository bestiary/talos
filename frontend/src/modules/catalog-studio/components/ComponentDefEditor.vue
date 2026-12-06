<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  ArrowUpDown,
  Check,
  Copy,
  Plus,
  Save,
  Search,
  Trash2,
} from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import { useCatalogStore } from '../store/catalogStore'
import {
  AMMO_TYPE_LABELS,
  EW_PATTERN_LABELS,
  GUIDANCE_TYPE_LABELS,
  SENSOR_TYPE_LABELS,
  WEAPON_CATEGORY_LABELS,
  createEmptyAmmoPayload,
  createEmptyCommsPayload,
  createEmptyEwPayload,
  createEmptySensorPayload,
  createEmptyWeaponPayload,
  getBilingualLabel,
  type AmmoDef,
  type AmmoType,
  type CommsDef,
  type ComponentDefUnion,
  type ComponentSection,
  type EwDef,
  type EwPattern,
  type GuidanceType,
  type SaveAmmoPayload,
  type SaveCommsPayload,
  type SaveComponentPayloadUnion,
  type SaveEwPayload,
  type SaveSensorPayload,
  type SaveWeaponPayload,
  type SensorDef,
  type SensorType,
  type WeaponCategory,
  type WeaponDef,
} from '../types/catalog'

const props = defineProps<{
  section: ComponentSection
  draftKey: string
  item: ComponentDefUnion | null
  seedPayload: SaveComponentPayloadUnion | null
  isNew: boolean
  saving: boolean
  canDelete: boolean
}>()

const emit = defineEmits<{
  save: [payload: SaveComponentPayloadUnion]
  clone: []
  delete: []
}>()

const { locale } = useI18n()
const catalogStore = useCatalogStore()

const ammoForm = ref<SaveAmmoPayload>(createEmptyAmmoPayload())
const weaponForm = ref<SaveWeaponPayload>(createEmptyWeaponPayload())
const sensorForm = ref<SaveSensorPayload>(createEmptySensorPayload())
const commsForm = ref<SaveCommsPayload>(createEmptyCommsPayload())
const ewForm = ref<SaveEwPayload>(createEmptyEwPayload())

const tagsRaw = ref('')
const ammoChipSearch = ref('')

const AMMO_TYPES = Object.keys(AMMO_TYPE_LABELS) as AmmoType[]
const WEAPON_CATEGORIES = Object.keys(WEAPON_CATEGORY_LABELS) as WeaponCategory[]
const GUIDANCE_TYPES = Object.keys(GUIDANCE_TYPE_LABELS) as GuidanceType[]
const SENSOR_TYPES = Object.keys(SENSOR_TYPE_LABELS) as SensorType[]
const EW_PATTERNS = Object.keys(EW_PATTERN_LABELS) as EwPattern[]

function parseTags(raw: string): string[] {
  return raw
    .split(',')
    .map((s) => s.trim())
    .filter((s) => s.length > 0)
}

function hydrate(): void {
  ammoChipSearch.value = ''

  if (props.section === 'ammo') {
    const src = (props.seedPayload as SaveAmmoPayload | null) ?? (props.item as AmmoDef | null)
    if (src) {
      ammoForm.value = {
        code: src.code,
        name: src.name,
        description: src.description ?? '',
        caliberMm: src.caliberMm,
        ammoType: src.ammoType,
        muzzleVelocityMs: src.muzzleVelocityMs,
        weightKg: src.weightKg,
        penetrationCurve: (src.penetrationCurve ?? []).map((p) => ({
          distanceM: p.distanceM,
          rhaMm: p.rhaMm,
        })),
        blastRadiusM: src.blastRadiusM,
        fragRadiusM: src.fragRadiusM,
        smokeDurationSec: src.smokeDurationSec,
        smokeRadiusM: src.smokeRadiusM,
        damageHp: src.damageHp,
        nonLethal: Boolean(src.nonLethal),
        tags: [...(src.tags ?? [])],
      }
      tagsRaw.value = (src.tags ?? []).join(', ')
    } else {
      ammoForm.value = createEmptyAmmoPayload()
      tagsRaw.value = ''
    }
    return
  }

  if (props.section === 'weapons') {
    const src = (props.seedPayload as SaveWeaponPayload | null) ?? (props.item as WeaponDef | null)
    if (src) {
      weaponForm.value = {
        code: src.code,
        name: src.name,
        description: src.description ?? '',
        category: src.category,
        guidanceType: src.guidanceType,
        compatibleAmmoIds: [...(src.compatibleAmmoIds ?? [])],
        minRangeM: src.minRangeM,
        effectiveRangeM: src.effectiveRangeM,
        maxRangeM: src.maxRangeM,
        rateOfFireRpm: src.rateOfFireRpm,
        burstSize: src.burstSize,
        reloadTimeSec: src.reloadTimeSec,
        cepM: src.cepM,
        stabilized: Boolean(src.stabilized),
        indirectFire: Boolean(src.indirectFire),
        projectileFlightSpeedMs: src.projectileFlightSpeedMs,
        tags: [...(src.tags ?? [])],
      }
      tagsRaw.value = (src.tags ?? []).join(', ')
    } else {
      weaponForm.value = createEmptyWeaponPayload()
      tagsRaw.value = ''
    }
    return
  }

  if (props.section === 'sensors') {
    const src = (props.seedPayload as SaveSensorPayload | null) ?? (props.item as SensorDef | null)
    if (src) {
      sensorForm.value = {
        code: src.code,
        name: src.name,
        description: src.description ?? '',
        sensorType: src.sensorType,
        detectionRangeM: src.detectionRangeM,
        recognitionRangeM: src.recognitionRangeM,
        identificationRangeM: src.identificationRangeM,
        fovDeg: src.fovDeg,
        nightEffectiveness: src.nightEffectiveness,
        foliagePenetration: src.foliagePenetration,
        smokeWeatherPenetration: src.smokeWeatherPenetration,
        detectsFootprints: Boolean(src.detectsFootprints),
        passive: Boolean(src.passive),
        requiresLos: Boolean(src.requiresLos),
        tags: [...(src.tags ?? [])],
      }
      tagsRaw.value = (src.tags ?? []).join(', ')
    } else {
      sensorForm.value = createEmptySensorPayload()
      tagsRaw.value = ''
    }
    return
  }

  if (props.section === 'comms') {
    const src = (props.seedPayload as SaveCommsPayload | null) ?? (props.item as CommsDef | null)
    if (src) {
      commsForm.value = {
        code: src.code,
        name: src.name,
        description: src.description ?? '',
        frequencyBand: String(src.frequencyBand ?? ''),
        powerWatts: src.powerWatts,
        maxRangeKm: src.maxRangeKm,
        ewResistance: src.ewResistance,
        encrypted: Boolean(src.encrypted),
        canRelay: Boolean(src.canRelay),
        uavRelayCapable: Boolean(src.uavRelayCapable),
        tags: [...(src.tags ?? [])],
      }
      tagsRaw.value = (src.tags ?? []).join(', ')
    } else {
      commsForm.value = createEmptyCommsPayload()
      tagsRaw.value = ''
    }
    return
  }

  const src = (props.seedPayload as SaveEwPayload | null) ?? (props.item as EwDef | null)
  if (src) {
    ewForm.value = {
      code: src.code,
      name: src.name,
      description: src.description ?? '',
      pattern: src.pattern,
      radiusM: src.radiusM,
      sectorAngleDeg: src.sectorAngleDeg,
      jammingPower: src.jammingPower,
      suppressesUav: Boolean(src.suppressesUav),
      suppressesFpv: Boolean(src.suppressesFpv),
      suppressesGnss: Boolean(src.suppressesGnss),
      suppressesVhfUhf: Boolean(src.suppressesVhfUhf),
      tags: [...(src.tags ?? [])],
    }
    tagsRaw.value = (src.tags ?? []).join(', ')
  } else {
    ewForm.value = createEmptyEwPayload()
    tagsRaw.value = ''
  }
}

watch(() => props.draftKey, hydrate, { immediate: true })

const currentName = computed({
  get(): string {
    switch (props.section) {
      case 'ammo':
        return ammoForm.value.name
      case 'weapons':
        return weaponForm.value.name
      case 'sensors':
        return sensorForm.value.name
      case 'comms':
        return commsForm.value.name
      case 'ew':
        return ewForm.value.name
    }
  },
  set(v: string) {
    switch (props.section) {
      case 'ammo':
        ammoForm.value.name = v
        break
      case 'weapons':
        weaponForm.value.name = v
        break
      case 'sensors':
        sensorForm.value.name = v
        break
      case 'comms':
        commsForm.value.name = v
        break
      case 'ew':
        ewForm.value.name = v
        break
    }
  },
})

const currentCode = computed({
  get(): string {
    switch (props.section) {
      case 'ammo':
        return ammoForm.value.code
      case 'weapons':
        return weaponForm.value.code
      case 'sensors':
        return sensorForm.value.code
      case 'comms':
        return commsForm.value.code
      case 'ew':
        return ewForm.value.code
    }
  },
  set(v: string) {
    switch (props.section) {
      case 'ammo':
        ammoForm.value.code = v
        break
      case 'weapons':
        weaponForm.value.code = v
        break
      case 'sensors':
        sensorForm.value.code = v
        break
      case 'comms':
        commsForm.value.code = v
        break
      case 'ew':
        ewForm.value.code = v
        break
    }
  },
})

const currentDescription = computed({
  get(): string {
    switch (props.section) {
      case 'ammo':
        return ammoForm.value.description ?? ''
      case 'weapons':
        return weaponForm.value.description ?? ''
      case 'sensors':
        return sensorForm.value.description ?? ''
      case 'comms':
        return commsForm.value.description ?? ''
      case 'ew':
        return ewForm.value.description ?? ''
    }
  },
  set(v: string) {
    switch (props.section) {
      case 'ammo':
        ammoForm.value.description = v
        break
      case 'weapons':
        weaponForm.value.description = v
        break
      case 'sensors':
        sensorForm.value.description = v
        break
      case 'comms':
        commsForm.value.description = v
        break
      case 'ew':
        ewForm.value.description = v
        break
    }
  },
})

const canSave = computed<boolean>(
  () => currentName.value.trim().length > 0 && currentCode.value.trim().length > 0 && !props.saving,
)

const maxCurveRha = computed<number>(() => {
  let max = 1
  for (const pt of ammoForm.value.penetrationCurve) {
    if (pt.rhaMm > max) max = pt.rhaMm
  }
  return max
})

const filteredAmmoChips = computed<AmmoDef[]>(() => {
  const q = ammoChipSearch.value.trim().toLowerCase()
  if (!q) return catalogStore.ammo
  return catalogStore.ammo.filter((a) =>
    `${a.name} ${a.code} ${a.caliberMm} ${a.ammoType}`.toLowerCase().includes(q),
  )
})

function addPenetrationPoint(): void {
  const curve = ammoForm.value.penetrationCurve
  const last = curve[curve.length - 1]
  const nextDist = last ? last.distanceM + 500 : 100
  const nextRha = last ? Math.max(0, Math.round(last.rhaMm * 0.85)) : 100
  curve.push({ distanceM: nextDist, rhaMm: nextRha })
}

function removePenetrationPoint(index: number): void {
  ammoForm.value.penetrationCurve.splice(index, 1)
}

function sortPenetrationCurve(): void {
  ammoForm.value.penetrationCurve.sort((a, b) => a.distanceM - b.distanceM)
}

function toggleCompatibleAmmo(ammoId: string): void {
  const ids = weaponForm.value.compatibleAmmoIds
  const idx = ids.indexOf(ammoId)
  if (idx === -1) {
    ids.push(ammoId)
  } else {
    ids.splice(idx, 1)
  }
}

function handleSubmit(): void {
  if (!canSave.value) return
  const tags = parseTags(tagsRaw.value)
  const description = currentDescription.value.trim() || null

  if (props.section === 'ammo') {
    const sortedCurve = ammoForm.value.penetrationCurve
      .map((p) => ({
        distanceM: Math.max(0, Number(p.distanceM) || 0),
        rhaMm: Math.max(0, Number(p.rhaMm) || 0),
      }))
      .sort((a, b) => a.distanceM - b.distanceM)

    emit('save', {
      ...ammoForm.value,
      code: ammoForm.value.code.trim(),
      name: ammoForm.value.name.trim(),
      penetrationCurve: sortedCurve,
      description,
      tags,
    })
    return
  }

  if (props.section === 'weapons') {
    emit('save', {
      ...weaponForm.value,
      code: weaponForm.value.code.trim(),
      name: weaponForm.value.name.trim(),
      compatibleAmmoIds: [...weaponForm.value.compatibleAmmoIds],
      description,
      tags,
    })
    return
  }

  if (props.section === 'sensors') {
    emit('save', {
      ...sensorForm.value,
      code: sensorForm.value.code.trim(),
      name: sensorForm.value.name.trim(),
      description,
      tags,
    })
    return
  }

  if (props.section === 'comms') {
    emit('save', {
      ...commsForm.value,
      code: commsForm.value.code.trim(),
      name: commsForm.value.name.trim(),
      frequencyBand: commsForm.value.frequencyBand.trim(),
      description,
      tags,
    })
    return
  }

  emit('save', {
    ...ewForm.value,
    code: ewForm.value.code.trim(),
    name: ewForm.value.name.trim(),
    sectorAngleDeg: ewForm.value.pattern === 'DOME' ? 360 : ewForm.value.sectorAngleDeg,
    description,
    tags,
  })
}
</script>

<template>
  <form class="flex h-full min-h-0 flex-col bg-[#1b1c1f]" @submit.prevent="handleSubmit()">
    <!-- Editor Header / Action Bar -->
    <div
      class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b border-[#32363d] bg-[#212327] px-4 py-2.5"
    >
      <div class="flex min-w-0 items-center gap-2">
        <h2 class="truncate text-sm font-semibold text-[#e2e5ea]">
          {{
            currentName.trim() ||
            (locale === 'uk' ? 'Новий компонент' : 'New Component')
          }}
        </h2>
        <span
          v-if="currentCode.trim()"
          class="rounded bg-[#272a2f] px-1.5 py-0.5 font-mono text-[10px] text-[#a1a7b3]"
        >
          {{ currentCode.trim() }}
        </span>
        <span
          v-if="isNew"
          class="rounded border border-[#414650] bg-[#272a2f] px-1.5 py-0.5 text-[10px] text-[#c4c9d1]"
        >
          {{ locale === 'uk' ? 'НОВИЙ' : 'NEW' }}
        </span>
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

    <!-- Scrollable Form Body -->
    <div class="min-h-0 flex-1 space-y-4 overflow-y-auto p-4">
      <!-- Common Identity Card -->
      <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
        <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
          {{ locale === 'uk' ? 'Ідентифікація та метадані' : 'Identification & Metadata' }}
        </div>
        <div class="grid grid-cols-1 gap-3 md:grid-cols-2">
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Назва *' : 'Name *' }}
            </label>
            <input
              v-model="currentName"
              type="text"
              required
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Унікальний код *' : 'Unique Code *' }}
            </label>
            <input
              v-model="currentCode"
              type="text"
              required
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 font-mono text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              placeholder="CODE_UPPER_SNAKE"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Теги (через кому)' : 'Tags (comma-separated)' }}
            </label>
            <input
              v-model="tagsRaw"
              type="text"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
              placeholder="nato, 125mm, tank"
            />
          </div>
          <div>
            <label class="mb-1 block text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Опис / Примітки' : 'Description / Notes' }}
            </label>
            <input
              v-model="currentDescription"
              type="text"
              class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            />
          </div>
        </div>
      </section>

      <!-- ================================================================== -->
      <!-- AMMO SECTION -->
      <!-- ================================================================== -->
      <template v-if="section === 'ammo'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Балістика та ураження' : 'Ballistics & Warhead' }}
          </div>
          <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div class="col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Тип боєприпасу' : 'Ammo Type' }}
              </label>
              <select
                v-model="ammoForm.ammoType"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="t in AMMO_TYPES" :key="t" :value="t">
                  {{ getBilingualLabel(AMMO_TYPE_LABELS, t, locale) }}
                </option>
              </select>
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Калібр (мм)' : 'Caliber (mm)' }}
              </label>
              <input
                v-model.number="ammoForm.caliberMm"
                type="number"
                step="0.01"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Поч. швидкість (м/с)' : 'Muzzle Velocity (m/s)' }}
              </label>
              <input
                v-model.number="ammoForm.muzzleVelocityMs"
                type="number"
                step="1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Маса (кг)' : 'Weight (kg)' }}
              </label>
              <input
                v-model.number="ammoForm.weightKg"
                type="number"
                step="0.001"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Шкода (HP)' : 'Damage (HP)' }}
              </label>
              <input
                v-model.number="ammoForm.damageHp"
                type="number"
                step="1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Радіус фугасу (м)' : 'Blast Radius (m)' }}
              </label>
              <input
                v-model.number="ammoForm.blastRadiusM"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Радіус осколків (м)' : 'Frag Radius (m)' }}
              </label>
              <input
                v-model.number="ammoForm.fragRadiusM"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Час дим. завіси (с)' : 'Smoke Duration (sec)' }}
              </label>
              <input
                v-model.number="ammoForm.smokeDurationSec"
                type="number"
                step="1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Радіус диму (м)' : 'Smoke Radius (m)' }}
              </label>
              <input
                v-model.number="ammoForm.smokeRadiusM"
                type="number"
                step="1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div class="col-span-2 flex items-end pb-1">
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="ammoForm.nonLethal"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Нелетальна дія (прикордонна служба)' : 'Non-lethal munition' }}</span>
              </label>
            </div>
          </div>
        </section>

        <!-- Penetration Curve -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 flex items-center justify-between gap-2">
            <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{
                locale === 'uk'
                  ? 'Крива бронепробиття від дистанції (RHA)'
                  : 'Penetration vs Distance Curve (RHA)'
              }}
            </div>
            <div class="flex items-center gap-1.5">
              <button
                type="button"
                class="inline-flex h-6 items-center gap-1 rounded border border-[#363b43] bg-[#272a2f] px-2 text-[11px] text-[#a1a7b3] hover:bg-[#32363d] hover:text-[#e2e5ea]"
                @click="sortPenetrationCurve()"
              >
                <ArrowUpDown :size="11" />
                <span>{{ locale === 'uk' ? 'Сортувати' : 'Sort' }}</span>
              </button>
              <button
                type="button"
                class="inline-flex h-6 items-center gap-1 rounded border border-[#414650] bg-[#272a2f] px-2 text-[11px] text-[#e2e5ea] hover:bg-[#32363d]"
                @click="addPenetrationPoint()"
              >
                <Plus :size="11" />
                <span>{{ locale === 'uk' ? 'Додати точку' : 'Add Point' }}</span>
              </button>
            </div>
          </div>

          <div
            v-if="ammoForm.penetrationCurve.length === 0"
            class="rounded border border-dashed border-[#363b43] py-5 text-center text-xs text-[#707784]"
          >
            {{
              locale === 'uk'
                ? 'Точок пробиття немає (для небронебійних боєприпасів це нормально)'
                : 'No penetration points defined'
            }}
          </div>

          <div v-else class="space-y-1.5">
            <div
              class="grid grid-cols-[120px_120px_1fr_32px] items-center gap-2 px-1 text-[10px] uppercase text-[#707784]"
            >
              <span>{{ locale === 'uk' ? 'Дистанція (м)' : 'Distance (m)' }}</span>
              <span>{{ locale === 'uk' ? 'Пробиття (мм RHA)' : 'Penetration (mm RHA)' }}</span>
              <span>{{ locale === 'uk' ? 'Профіль' : 'Profile' }}</span>
              <span />
            </div>
            <div
              v-for="(pt, idx) in ammoForm.penetrationCurve"
              :key="idx"
              class="grid grid-cols-[120px_120px_1fr_32px] items-center gap-2 rounded border border-[#2c3037] bg-[#1b1c1f] p-1.5"
            >
              <input
                v-model.number="pt.distanceM"
                type="number"
                min="0"
                step="any"
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
              <input
                v-model.number="pt.rhaMm"
                type="number"
                min="0"
                step="any"
                class="h-7 w-full rounded border border-[#363b43] bg-[#212327] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
              <div class="flex items-center gap-2 px-1">
                <div class="h-2 flex-1 overflow-hidden rounded-sm bg-[#272a2f]">
                  <div
                    class="h-full bg-[#687282] transition-all"
                    :style="{ width: `${Math.min(100, Math.round((pt.rhaMm / maxCurveRha) * 100))}%` }"
                  />
                </div>
                <span class="w-14 text-right font-mono text-[10px] text-[#8c93a0]">
                  {{ pt.rhaMm }} mm
                </span>
              </div>
              <button
                type="button"
                class="flex h-7 w-7 items-center justify-center rounded border border-[#423234] bg-[#271f21] text-[#c98b8b] hover:bg-[#342729]"
                :title="locale === 'uk' ? 'Видалити точку' : 'Remove point'"
                @click="removePenetrationPoint(idx)"
              >
                <Trash2 :size="11" />
              </button>
            </div>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- WEAPONS SECTION -->
      <!-- ================================================================== -->
      <template v-else-if="section === 'weapons'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'ТТХ системи озброєння' : 'Weapon System Parameters' }}
          </div>
          <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div class="col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Категорія' : 'Category' }}
              </label>
              <select
                v-model="weaponForm.category"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="c in WEAPON_CATEGORIES" :key="c" :value="c">
                  {{ getBilingualLabel(WEAPON_CATEGORY_LABELS, c, locale) }}
                </option>
              </select>
            </div>
            <div class="col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Тип наведення' : 'Guidance Type' }}
              </label>
              <select
                v-model="weaponForm.guidanceType"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="g in GUIDANCE_TYPES" :key="g" :value="g">
                  {{ getBilingualLabel(GUIDANCE_TYPE_LABELS, g, locale) }}
                </option>
              </select>
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Мін. дальність (м)' : 'Min Range (m)' }}
              </label>
              <input
                v-model.number="weaponForm.minRangeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Ефект. дальність (м)' : 'Effective Range (m)' }}
              </label>
              <input
                v-model.number="weaponForm.effectiveRangeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Макс. дальність (м)' : 'Max Range (m)' }}
              </label>
              <input
                v-model.number="weaponForm.maxRangeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Швидкість польоту (м/с)' : 'Flight Speed (m/s)' }}
              </label>
              <input
                v-model.number="weaponForm.projectileFlightSpeedMs"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Темп стрільби (п/хв)' : 'Rate of Fire (rpm)' }}
              </label>
              <input
                v-model.number="weaponForm.rateOfFireRpm"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Черга (пострілів)' : 'Burst Size' }}
              </label>
              <input
                v-model.number="weaponForm.burstSize"
                type="number"
                min="1"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Перезарядка (с)' : 'Reload Time (sec)' }}
              </label>
              <input
                v-model.number="weaponForm.reloadTimeSec"
                type="number"
                step="0.1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'КІВ / CEP (м)' : 'CEP (m)' }}
              </label>
              <input
                v-model.number="weaponForm.cepM"
                type="number"
                step="0.1"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
          </div>

          <div class="mt-3.5 flex flex-wrap gap-5 border-t border-[#2c3037] pt-3">
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="weaponForm.stabilized"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Стабілізація на ходу' : 'Stabilized on move' }}</span>
            </label>
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="weaponForm.indirectFire"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Вогонь із закритих позицій' : 'Indirect fire capable' }}</span>
            </label>
          </div>
        </section>

        <!-- Compatible Ammo Chips -->
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 flex flex-wrap items-center justify-between gap-2">
            <div class="text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
              {{ locale === 'uk' ? 'Сумісні боєприпаси' : 'Compatible Ammunition' }}
              <span class="ml-1 font-mono text-[#a1a7b3]">
                ({{ weaponForm.compatibleAmmoIds.length }})
              </span>
            </div>
            <div class="relative w-56">
              <Search
                :size="11"
                class="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-[#707784]"
              />
              <input
                v-model="ammoChipSearch"
                type="text"
                class="h-7 w-full rounded border border-[#363b43] bg-[#1b1c1f] pl-6 pr-2 text-[11px] text-[#e2e5ea] placeholder:text-[#707784] focus:outline-none"
                :placeholder="locale === 'uk' ? 'Фільтр БК...' : 'Filter ammo...'"
              />
            </div>
          </div>

          <div
            v-if="catalogStore.ammo.length === 0"
            class="rounded border border-dashed border-[#363b43] py-4 text-center text-xs text-[#707784]"
          >
            {{
              locale === 'uk'
                ? 'У каталозі ще немає боєприпасів'
                : 'No ammunition definitions in catalog yet'
            }}
          </div>
          <div v-else class="flex flex-wrap gap-1.5">
            <button
              v-for="a in filteredAmmoChips"
              :key="a.id"
              type="button"
              class="inline-flex items-center gap-1.5 rounded border px-2 py-1 text-[11px] transition-colors"
              :class="
                weaponForm.compatibleAmmoIds.includes(a.id)
                  ? 'border-[#5a6678] bg-[#2c333d] text-[#e2e5ea]'
                  : 'border-[#32363d] bg-[#1b1c1f] text-[#9aa1ad] hover:border-[#454b56] hover:text-[#d5d9e0]'
              "
              @click="toggleCompatibleAmmo(a.id)"
            >
              <Check
                v-if="weaponForm.compatibleAmmoIds.includes(a.id)"
                :size="11"
                class="text-[#68987b]"
              />
              <span class="font-medium">{{ a.name }}</span>
              <span class="font-mono text-[10px] text-[#7c8390]">
                {{ a.caliberMm }}mm · {{ a.ammoType }}
              </span>
            </button>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- SENSORS SECTION -->
      <!-- ================================================================== -->
      <template v-else-if="section === 'sensors'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{
              locale === 'uk'
                ? 'Параметри сенсора (критерій Джонсона)'
                : 'Sensor Parameters (Johnson Criteria)'
            }}
          </div>
          <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div class="col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Тип сенсора' : 'Sensor Type' }}
              </label>
              <select
                v-model="sensorForm.sensorType"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="s in SENSOR_TYPES" :key="s" :value="s">
                  {{ getBilingualLabel(SENSOR_TYPE_LABELS, s, locale) }}
                </option>
              </select>
            </div>
            <div class="col-span-2">
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Кут огляду / FOV (°)' : 'Field of View (°)' }}
              </label>
              <input
                v-model.number="sensorForm.fovDeg"
                type="number"
                min="1"
                max="360"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>

            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Виявлення (м)' : 'Detection Range (m)' }}
              </label>
              <input
                v-model.number="sensorForm.detectionRangeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Розпізнавання (м)' : 'Recognition Range (m)' }}
              </label>
              <input
                v-model.number="sensorForm.recognitionRangeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Ідентифікація (м)' : 'Identification Range (m)' }}
              </label>
              <input
                v-model.number="sensorForm.identificationRangeM"
                type="number"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div class="flex flex-col justify-end gap-1.5">
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="sensorForm.passive"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Пасивний' : 'Passive sensor' }}</span>
              </label>
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="sensorForm.requiresLos"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Потребує прямий LOS' : 'Requires LOS' }}</span>
              </label>
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="sensorForm.detectsFootprints"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Виявляє сліди (КСС / K9)' : 'Detects footprints' }}</span>
              </label>
            </div>
          </div>

          <!-- Environmental Penetration Sliders -->
          <div class="mt-4 grid grid-cols-1 gap-3 border-t border-[#2c3037] pt-3 md:grid-cols-3">
            <div>
              <div class="mb-1 flex items-center justify-between text-[11px]">
                <span class="text-[#a1a7b3]">
                  {{ locale === 'uk' ? 'Пробиття листя' : 'Foliage Penetration' }}
                </span>
                <span class="font-mono text-[#e2e5ea]">
                  {{ Math.round(sensorForm.foliagePenetration * 100) }}%
                </span>
              </div>
              <input
                v-model.number="sensorForm.foliagePenetration"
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
                  {{ locale === 'uk' ? 'Пробиття диму / погоди' : 'Smoke / Weather Penetration' }}
                </span>
                <span class="font-mono text-[#e2e5ea]">
                  {{ Math.round(sensorForm.smokeWeatherPenetration * 100) }}%
                </span>
              </div>
              <input
                v-model.number="sensorForm.smokeWeatherPenetration"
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
                  {{ locale === 'uk' ? 'Ефективність уночі' : 'Night Effectiveness' }}
                </span>
                <span class="font-mono text-[#e2e5ea]">
                  {{ Math.round(sensorForm.nightEffectiveness * 100) }}%
                </span>
              </div>
              <input
                v-model.number="sensorForm.nightEffectiveness"
                type="range"
                min="0"
                max="1"
                step="0.05"
                class="w-full accent-[#6384a8]"
              />
            </div>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- COMMS SECTION -->
      <!-- ================================================================== -->
      <template v-else-if="section === 'comms'">
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Параметри засобу звʼязку' : 'Radio & Comms Parameters' }}
          </div>
          <div class="grid grid-cols-1 gap-3 md:grid-cols-3">
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Діапазон частот' : 'Frequency Band' }}
              </label>
              <input
                v-model="commsForm.frequencyBand"
                type="text"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 font-mono text-xs text-[#e2e5ea] focus:outline-none"
                placeholder="VHF 30-88 MHz"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Потужність (Вт)' : 'Tx Power (W)' }}
              </label>
              <input
                v-model.number="commsForm.powerWatts"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Макс. дальність (км)' : 'Max Range (km)' }}
              </label>
              <input
                v-model.number="commsForm.maxRangeKm"
                type="number"
                step="0.5"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
          </div>

          <div class="mt-3.5 border-t border-[#2c3037] pt-3">
            <div class="mb-1 flex items-center justify-between text-[11px]">
              <span class="text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Стійкість до РЕБ (ППРЧ / завадозахист)' : 'EW Resistance' }}
              </span>
              <span class="font-mono text-[#e2e5ea]">
                {{ Math.round(commsForm.ewResistance * 100) }}%
              </span>
            </div>
            <input
              v-model.number="commsForm.ewResistance"
              type="range"
              min="0"
              max="1"
              step="0.05"
              class="w-full max-w-md accent-[#6384a8]"
            />
          </div>

          <div class="mt-3.5 flex flex-wrap gap-5 border-t border-[#2c3037] pt-3">
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="commsForm.encrypted"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Шифрований канал' : 'Encrypted' }}</span>
            </label>
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="commsForm.canRelay"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Ретрансляція (Наземна)' : 'Relay capable' }}</span>
            </label>
            <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
              <input
                v-model="commsForm.uavRelayCapable"
                type="checkbox"
                class="h-3.5 w-3.5 accent-[#6384a8]"
              />
              <span>{{ locale === 'uk' ? 'Ретранслятор БПЛА' : 'UAV relay capable' }}</span>
            </label>
          </div>
        </section>
      </template>

      <!-- ================================================================== -->
      <!-- EW SECTION -->
      <!-- ================================================================== -->
      <template v-else>
        <section class="rounded border border-[#32363d] bg-[#212327] p-3.5">
          <div class="mb-2.5 text-[11px] font-semibold uppercase tracking-wide text-[#8c93a0]">
            {{ locale === 'uk' ? 'Параметри комплексу РЕБ' : 'Electronic Warfare System Parameters' }}
          </div>
          <div class="grid grid-cols-1 gap-3 md:grid-cols-3">
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Діаграма спрямованості' : 'Radiation Pattern' }}
              </label>
              <select
                v-model="ewForm.pattern"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:outline-none"
              >
                <option v-for="p in EW_PATTERNS" :key="p" :value="p">
                  {{ getBilingualLabel(EW_PATTERN_LABELS, p, locale) }}
                </option>
              </select>
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Ефективний радіус (м)' : 'Effective Radius (m)' }}
              </label>
              <input
                v-model.number="ewForm.radiusM"
                type="number"
                step="50"
                min="0"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] focus:outline-none"
              />
            </div>
            <div>
              <label class="mb-1 block text-[11px] text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Кут сектора (°)' : 'Sector Angle (°)' }}
              </label>
              <input
                v-model.number="ewForm.sectorAngleDeg"
                type="number"
                min="5"
                max="360"
                :disabled="ewForm.pattern === 'DOME'"
                class="h-8 w-full rounded border border-[#363b43] bg-[#1b1c1f] px-2 font-mono text-xs text-[#e2e5ea] disabled:opacity-45 focus:outline-none"
              />
            </div>
          </div>

          <div class="mt-3.5 border-t border-[#2c3037] pt-3">
            <div class="mb-1 flex items-center justify-between text-[11px]">
              <span class="text-[#a1a7b3]">
                {{ locale === 'uk' ? 'Потужність придушення' : 'Jamming Power' }}
              </span>
              <span class="font-mono text-[#e2e5ea]">
                {{ Math.round(ewForm.jammingPower * 100) }}%
              </span>
            </div>
            <input
              v-model.number="ewForm.jammingPower"
              type="range"
              min="0"
              max="1"
              step="0.05"
              class="w-full max-w-md accent-[#6384a8]"
            />
          </div>

          <div class="mt-3.5 border-t border-[#2c3037] pt-3">
            <div class="mb-2 text-[11px] text-[#a1a7b3]">
              {{ locale === 'uk' ? 'Обʼєкти придушення' : 'Jamming Targets' }}
            </div>
            <div class="flex flex-wrap gap-5">
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="ewForm.suppressesUav"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'Канали БПЛА (C2 / телеметрія)' : 'UAV C2 Links' }}</span>
              </label>
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="ewForm.suppressesFpv"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'FPV-дрони (управління/відео)' : 'FPV Control / Video' }}</span>
              </label>
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="ewForm.suppressesGnss"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'GNSS / GPS / супутникова навігація' : 'GNSS / GPS' }}</span>
              </label>
              <label class="inline-flex cursor-pointer items-center gap-2 text-xs text-[#d5d9e0]">
                <input
                  v-model="ewForm.suppressesVhfUhf"
                  type="checkbox"
                  class="h-3.5 w-3.5 accent-[#6384a8]"
                />
                <span>{{ locale === 'uk' ? 'УКХ / VHF / UHF радіозвʼязок' : 'VHF / UHF Radio' }}</span>
              </label>
            </div>
          </div>
        </section>
      </template>
    </div>
  </form>
</template>
