<script setup lang="ts">
import { computed } from 'vue'
import ms, { type MilSymbolOptions } from 'milsymbol'
import { escapeHtml, sanitizeSidc20 } from '../utils/sidcCodec'

const props = withDefaults(
  defineProps<{
    sidc: string
    size?: number
    simpleStatusModifier?: boolean
    amplifiers?: Record<string, string>
    outlineWidth?: number
    outlineColor?: string
  }>(),
  {
    size: 36,
    simpleStatusModifier: false,
    amplifiers: undefined,
    outlineWidth: 0,
    outlineColor: '#1b1c1f',
  },
)

const escapedAmplifiers = computed<Record<string, string>>(() => {
  const result: Record<string, string> = {}
  if (!props.amplifiers) return result
  for (const [key, val] of Object.entries(props.amplifiers)) {
    if (typeof val === 'string' && val.trim().length > 0) {
      result[key] = escapeHtml(val.trim())
    }
  }
  return result
})

const symbolInstance = computed(() => {
  const safeSidc = sanitizeSidc20(props.sidc)
  const opts: MilSymbolOptions = {
    size: props.size,
    simpleStatusModifier: props.simpleStatusModifier,
  }
  if (props.outlineWidth > 0) {
    opts.outlineWidth = props.outlineWidth
    opts.outlineColor = props.outlineColor
  }
  return new ms.Symbol(safeSidc, opts, escapedAmplifiers.value)
})

const svgMarkup = computed<string>(() => {
  try {
    return symbolInstance.value.asSVG()
  } catch {
    return ''
  }
})

function getSvgString(): string {
  return svgMarkup.value
}

function getCanvas(ratio = 2): HTMLCanvasElement {
  return symbolInstance.value.asCanvas(ratio)
}

defineExpose({
  getSvgString,
  getCanvas,
})
</script>

<template>
  <span
    class="inline-flex max-h-full max-w-full shrink-0 select-none items-center justify-center leading-none [&>svg]:h-auto [&>svg]:w-auto [&>svg]:max-h-full [&>svg]:max-w-full"
    v-html="svgMarkup"
  />
</template>
