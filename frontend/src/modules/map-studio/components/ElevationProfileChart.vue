<script setup lang="ts">
import { computed, ref } from 'vue'
import { AlertTriangle, Check, Eye, Radio, X } from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import {
  formatDistance,
  type LosProfileSample,
  type LosResult,
  type RadioHorizonResult,
} from '../types/gis'

const props = withDefaults(
  defineProps<{
    losResult: LosResult
    radioResult?: RadioHorizonResult | null
  }>(),
  {
    radioResult: null,
  },
)

const emit = defineEmits<{
  close: []
}>()

const { locale } = useI18n()

const VIEW_W = 800
const VIEW_H = 152
const PAD_LEFT = 48
const PAD_RIGHT = 16
const PAD_TOP = 14
const PAD_BOTTOM = 24
const PLOT_W = VIEW_W - PAD_LEFT - PAD_RIGHT
const PLOT_H = VIEW_H - PAD_TOP - PAD_BOTTOM

const hoverIdx = ref<number | null>(null)

const samples = computed<LosProfileSample[]>(() => props.losResult.profile ?? [])

const bounds = computed(() => {
  const list = samples.value
  if (list.length === 0) {
    return { maxDist: 1, minY: 0, maxY: 100 }
  }
  let minY = Number.POSITIVE_INFINITY
  let maxY = Number.NEGATIVE_INFINITY
  let maxDist = 1
  for (const s of list) {
    if (s.distanceM > maxDist) maxDist = s.distanceM
    const lo = Math.min(s.terrainM, s.rayHeightM)
    const hi = Math.max(s.terrainM, s.obstacleTopM, s.rayHeightM)
    if (lo < minY) minY = lo
    if (hi > maxY) maxY = hi
  }
  const span = Math.max(10, maxY - minY)
  const pad = span * 0.12
  return {
    maxDist: Math.max(maxDist, props.losResult.distanceM, 1),
    minY: minY - pad,
    maxY: maxY + pad,
  }
})

function xForDist(distM: number): number {
  const ratio = Math.max(0, Math.min(1, distM / bounds.value.maxDist))
  return PAD_LEFT + ratio * PLOT_W
}

function yForElev(elevM: number): number {
  const span = Math.max(1, bounds.value.maxY - bounds.value.minY)
  const ratio = (elevM - bounds.value.minY) / span
  return PAD_TOP + (1 - ratio) * PLOT_H
}

const terrainAreaPath = computed<string>(() => {
  const list = samples.value
  if (list.length < 2) return ''
  const parts: string[] = []
  const first = list[0]
  const last = list[list.length - 1]
  if (!first || !last) return ''
  parts.push(`M ${xForDist(first.distanceM).toFixed(1)} ${(PAD_TOP + PLOT_H).toFixed(1)}`)
  for (const s of list) {
    parts.push(`L ${xForDist(s.distanceM).toFixed(1)} ${yForElev(s.terrainM).toFixed(1)}`)
  }
  parts.push(`L ${xForDist(last.distanceM).toFixed(1)} ${(PAD_TOP + PLOT_H).toFixed(1)} Z`)
  return parts.join(' ')
})

const terrainLinePoints = computed<string>(() =>
  samples.value
    .map((s) => `${xForDist(s.distanceM).toFixed(1)},${yForElev(s.terrainM).toFixed(1)}`)
    .join(' '),
)

const rayLinePoints = computed<string>(() =>
  samples.value
    .map((s) => `${xForDist(s.distanceM).toFixed(1)},${yForElev(s.rayHeightM).toFixed(1)}`)
    .join(' '),
)

interface ObstacleBar {
  x: number
  y: number
  width: number
  height: number
}

const obstacleBars = computed<ObstacleBar[]>(() => {
  const list = samples.value
  if (list.length < 2) return []
  const barW = Math.max(2.5, (PLOT_W / list.length) * 0.9)
  const result: ObstacleBar[] = []
  for (const s of list) {
    if (s.obstacleTopM > s.terrainM + 0.25) {
      const topY = yForElev(s.obstacleTopM)
      const baseY = yForElev(s.terrainM)
      const h = Math.max(1.5, baseY - topY)
      result.push({
        x: xForDist(s.distanceM) - barW / 2,
        y: topY,
        width: barW,
        height: h,
      })
    }
  }
  return result
})

const blockingMarker = computed<{ x: number; y: number; distanceM: number } | null>(() => {
  const bp = props.losResult.blockingPoint
  if (!bp || samples.value.length === 0) return null
  let closestIdx = 0
  let bestDiff = Number.POSITIVE_INFINITY
  for (let i = 0; i < samples.value.length; i += 1) {
    const s = samples.value[i]
    if (!s) continue
    const diff = Math.hypot(s.lon - bp.lon, s.lat - bp.lat)
    if (diff < bestDiff) {
      bestDiff = diff
      closestIdx = i
    }
  }
  const matched = samples.value[closestIdx]
  if (!matched) return null
  return {
    x: xForDist(matched.distanceM),
    y: yForElev(Math.max(bp.elevationM, matched.obstacleTopM)),
    distanceM: matched.distanceM,
  }
})

const yTicks = computed<{ y: number; label: string }[]>(() => {
  const { minY, maxY } = bounds.value
  const midY = (minY + maxY) / 2
  return [
    { y: yForElev(maxY), label: `${Math.round(maxY)}m` },
    { y: yForElev(midY), label: `${Math.round(midY)}m` },
    { y: yForElev(minY), label: `${Math.round(minY)}m` },
  ]
})

const hoveredSample = computed<LosProfileSample | null>(() => {
  if (hoverIdx.value === null) return null
  return samples.value[hoverIdx.value] ?? null
})

function handleMouseMove(ev: MouseEvent): void {
  const svg = ev.currentTarget as SVGSVGElement | null
  if (!svg || samples.value.length === 0) return
  const rect = svg.getBoundingClientRect()
  if (rect.width <= 0) return
  const svgX = ((ev.clientX - rect.left) / rect.width) * VIEW_W
  const clamped = Math.max(PAD_LEFT, Math.min(PAD_LEFT + PLOT_W, svgX))
  const ratio = (clamped - PAD_LEFT) / PLOT_W
  const idx = Math.round(ratio * (samples.value.length - 1))
  hoverIdx.value = Math.max(0, Math.min(samples.value.length - 1, idx))
}

function handleMouseLeave(): void {
  hoverIdx.value = null
}
</script>

<template>
  <div class="border-t border-[#32363d] bg-[#1e2024] text-[#e2e5ea]">
    <!-- Profile Header Bar -->
    <div
      class="flex flex-wrap items-center justify-between gap-2 border-b border-[#2c3037] bg-[#212327] px-3 py-1.5"
    >
      <div class="flex flex-wrap items-center gap-2.5 text-[11px]">
        <span
          class="inline-flex items-center gap-1 rounded border px-1.5 py-0.5 font-medium"
          :class="
            losResult.visible
              ? 'border-[#3d5748] bg-[#212d26] text-[#88ba9d]'
              : 'border-[#5a3b3b] bg-[#2e2020] text-[#d18a8a]'
          "
        >
          <Check v-if="losResult.visible" :size="11" />
          <AlertTriangle v-else :size="11" />
          <span>
            {{
              losResult.visible
                ? locale === 'uk'
                  ? '3D LOS: Видимість є'
                  : '3D LOS: Clear'
                : locale === 'uk'
                  ? '3D LOS: Перекрито'
                  : '3D LOS: Blocked'
            }}
          </span>
        </span>

        <span class="inline-flex items-center gap-1 text-[#a1a7b3]">
          <Eye :size="11" class="text-[#7c8492]" />
          <span class="font-mono text-[#e2e5ea]">
            {{ formatDistance(losResult.distanceM, locale) }}
          </span>
        </span>

        <span class="text-[#8c93a0]">
          {{ locale === 'uk' ? 'Кривизна Землі:' : 'Curvature drop:' }}
          <span class="font-mono text-[#c4c9d1]">
            {{ losResult.earthCurvatureDropMaxM.toFixed(2) }}m
          </span>
        </span>

        <span v-if="!losResult.visible && losResult.blockingReason" class="text-[#c99595]">
          {{ losResult.blockingReason }}
          <template v-if="losResult.blockingObjectName">
            ({{ losResult.blockingObjectName }})
          </template>
        </span>

        <template v-if="radioResult">
          <span class="text-[#414650]">|</span>
          <span
            class="inline-flex items-center gap-1 rounded border px-1.5 py-0.5 font-mono text-[10px]"
            :class="
              radioResult.linkClear
                ? 'border-[#3a4d5f] bg-[#1f262e] text-[#8fb0d4]'
                : 'border-[#5c4f37] bg-[#2c271d] text-[#cbb07b]'
            "
          >
            <Radio :size="10" />
            <span>
              {{
                radioResult.linkClear
                  ? locale === 'uk'
                    ? 'Радіоканал OK'
                    : 'RF Link OK'
                  : locale === 'uk'
                    ? 'Зона Френеля перекрита'
                    : 'Fresnel Obstructed'
              }}
            </span>
          </span>
          <span class="text-[#8c93a0]">
            {{ locale === 'uk' ? 'Радіогоризонт:' : 'RF Horizon:' }}
            <span class="font-mono text-[#c4c9d1]">
              {{ formatDistance(radioResult.radioHorizonM, locale) }}
            </span>
          </span>
          <span class="text-[#8c93a0]">
            Fresnel:
            <span class="font-mono text-[#c4c9d1]">
              {{ Math.round(radioResult.worstFresnelClearanceRatio * 100) }}%
            </span>
          </span>
        </template>
      </div>

      <div class="flex items-center gap-3">
        <div
          v-if="hoveredSample"
          class="hidden items-center gap-2 font-mono text-[10px] text-[#a1a7b3] lg:flex"
        >
          <span>d={{ Math.round(hoveredSample.distanceM) }}m</span>
          <span>dem={{ hoveredSample.terrainM.toFixed(1) }}m</span>
          <span v-if="hoveredSample.obstacleTopM > hoveredSample.terrainM + 0.2">
            obs={{ hoveredSample.obstacleTopM.toFixed(1) }}m
          </span>
          <span>ray={{ hoveredSample.rayHeightM.toFixed(1) }}m</span>
          <span class="text-[#7c8492]">{{ hoveredSample.surfaceType }}</span>
        </div>

        <button
          type="button"
          class="flex h-5 w-5 items-center justify-center rounded text-[#8c93a0] hover:bg-[#32363d] hover:text-[#e2e5ea]"
          :title="locale === 'uk' ? 'Сховати профіль' : 'Hide profile'"
          @click="emit('close')"
        >
          <X :size="12" />
        </button>
      </div>
    </div>

    <!-- SVG Elevation Chart -->
    <div class="px-2 py-1">
      <svg
        :viewBox="`0 0 ${VIEW_W} ${VIEW_H}`"
        class="h-32 w-full select-none"
        preserveAspectRatio="none"
        @mousemove="handleMouseMove"
        @mouseleave="handleMouseLeave"
      >
        <!-- Horizontal grid lines -->
        <g v-for="tick in yTicks" :key="tick.label">
          <line
            :x1="PAD_LEFT"
            :x2="VIEW_W - PAD_RIGHT"
            :y1="tick.y"
            :y2="tick.y"
            stroke="#2c3037"
            stroke-width="1"
          />
          <text
            :x="PAD_LEFT - 6"
            :y="tick.y + 3"
            text-anchor="end"
            fill="#7c8492"
            font-size="9"
            font-family="monospace"
          >
            {{ tick.label }}
          </text>
        </g>

        <!-- Obstacle columns (buildings / trees / towers) -->
        <rect
          v-for="(bar, idx) in obstacleBars"
          :key="idx"
          :x="bar.x"
          :y="bar.y"
          :width="bar.width"
          :height="bar.height"
          fill="#635c50"
          stroke="#8a8171"
          stroke-width="0.6"
        />

        <!-- Terrain silhouette -->
        <path v-if="terrainAreaPath" :d="terrainAreaPath" fill="#2e343d" opacity="0.88" />
        <polyline
          v-if="terrainLinePoints"
          :points="terrainLinePoints"
          fill="none"
          stroke="#8b94a3"
          stroke-width="1.5"
        />

        <!-- Sightline ray (with Earth curvature) -->
        <polyline
          v-if="rayLinePoints"
          :points="rayLinePoints"
          fill="none"
          :stroke="losResult.visible ? '#68987b' : '#b86b6b'"
          stroke-width="1.8"
          stroke-dasharray="5 3"
        />

        <!-- Blocking point marker -->
        <g v-if="blockingMarker">
          <line
            :x1="blockingMarker.x"
            :x2="blockingMarker.x"
            :y1="PAD_TOP"
            :y2="PAD_TOP + PLOT_H"
            stroke="#a86565"
            stroke-width="1"
            stroke-dasharray="2 2"
          />
          <circle
            :cx="blockingMarker.x"
            :cy="blockingMarker.y"
            r="4"
            fill="#b86b6b"
            stroke="#1b1c1f"
            stroke-width="1.2"
          />
        </g>

        <!-- Hover vertical cursor -->
        <g v-if="hoveredSample">
          <line
            :x1="xForDist(hoveredSample.distanceM)"
            :x2="xForDist(hoveredSample.distanceM)"
            :y1="PAD_TOP"
            :y2="PAD_TOP + PLOT_H"
            stroke="#6384a8"
            stroke-width="1"
          />
          <circle
            :cx="xForDist(hoveredSample.distanceM)"
            :cy="yForElev(hoveredSample.terrainM)"
            r="3"
            fill="#c4c9d1"
          />
          <circle
            :cx="xForDist(hoveredSample.distanceM)"
            :cy="yForElev(hoveredSample.rayHeightM)"
            r="3"
            :fill="losResult.visible ? '#68987b' : '#b86b6b'"
          />
        </g>

        <!-- X-axis baseline & distance labels -->
        <line
          :x1="PAD_LEFT"
          :x2="VIEW_W - PAD_RIGHT"
          :y1="PAD_TOP + PLOT_H"
          :y2="PAD_TOP + PLOT_H"
          stroke="#3a3f48"
          stroke-width="1"
        />
        <text
          :x="PAD_LEFT"
          :y="VIEW_H - 6"
          text-anchor="start"
          fill="#7c8492"
          font-size="9"
          font-family="monospace"
        >
          0m (A)
        </text>
        <text
          :x="PAD_LEFT + PLOT_W / 2"
          :y="VIEW_H - 6"
          text-anchor="middle"
          fill="#7c8492"
          font-size="9"
          font-family="monospace"
        >
          {{ formatDistance(bounds.maxDist / 2, locale) }}
        </text>
        <text
          :x="VIEW_W - PAD_RIGHT"
          :y="VIEW_H - 6"
          text-anchor="end"
          fill="#7c8492"
          font-size="9"
          font-family="monospace"
        >
          {{ formatDistance(bounds.maxDist, locale) }} (B)
        </text>
      </svg>
    </div>
  </div>
</template>
