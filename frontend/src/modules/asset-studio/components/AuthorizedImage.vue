<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { fetchAuthorizedBlobUrl } from '../api/assetsApi'

const props = defineProps<{
  src: string | null
  cacheKey?: string
  alt?: string
}>()

const objectUrl = ref<string | null>(null)
const failed = ref(false)
let fetchGen = 0

function revokeCurrent(): void {
  if (objectUrl.value) {
    URL.revokeObjectURL(objectUrl.value)
    objectUrl.value = null
  }
}

async function loadImage(): Promise<void> {
  const gen = ++fetchGen
  failed.value = false
  revokeCurrent()

  if (!props.src) return
  try {
    const sep = props.src.includes('?') ? '&' : '?'
    const fullUrl = props.cacheKey
      ? `${props.src}${sep}v=${encodeURIComponent(props.cacheKey)}`
      : props.src
    const url = await fetchAuthorizedBlobUrl(fullUrl)
    if (gen !== fetchGen) {
      URL.revokeObjectURL(url)
      return
    }
    objectUrl.value = url
  } catch {
    if (gen === fetchGen) {
      failed.value = true
    }
  }
}

watch(
  () => [props.src, props.cacheKey],
  () => {
    void loadImage()
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  fetchGen += 1
  revokeCurrent()
})
</script>

<template>
  <img
    v-if="objectUrl && !failed"
    :src="objectUrl"
    :alt="alt ?? ''"
    class="h-full w-full object-cover"
  />
  <slot v-else />
</template>
