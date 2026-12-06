<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft } from 'lucide-vue-next'
import { useAuthStore } from '@/modules/iam/store/authStore'
import type { ServiceId } from '../types/desktop'
import { getServiceById } from '../store/serviceRegistry'
import ServiceWindow from '../components/ServiceWindow.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const service = computed(() => {
  const raw = String(route.params.serviceId ?? '') as ServiceId
  const def = getServiceById(raw)
  if (!def || !auth.activeRole || !def.allowedRoles.includes(auth.activeRole)) {
    return null
  }
  return def
})
</script>

<template>
  <div class="flex h-screen w-screen flex-col overflow-hidden bg-[#1b1c1f]">
    <ServiceWindow v-if="service" :service="service" standalone />
    <div v-else class="flex h-full flex-col items-center justify-center gap-3 text-xs text-[#9ca3af]">
      <span>Service unavailable for current role</span>
      <button
        type="button"
        class="flex items-center gap-1.5 rounded border border-[#3a3f47] bg-[#25282e] px-3 py-1.5 text-[#e2e5ea] hover:bg-[#2e3238]"
        @click="router.push('/')"
      >
        <ArrowLeft :size="13" />
        <span>TALOS Desktop</span>
      </button>
    </div>
  </div>
</template>
