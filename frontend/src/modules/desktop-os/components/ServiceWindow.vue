<script setup lang="ts">
import { computed, defineAsyncComponent } from 'vue'
import { ExternalLink, Minus, X } from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import type { DesktopServiceDef } from '../types/desktop'
import ServiceIcon from './ServiceIcon.vue'

const props = defineProps<{
  service: DesktopServiceDef
  standalone?: boolean
}>()

const emit = defineEmits<{
  minimize: []
  close: []
}>()

const { locale, t } = useI18n()

const AsyncView = computed(() => defineAsyncComponent(props.service.component))

function openInNewTab(): void {
  window.open(`/window/${props.service.id}`, '_blank', 'noopener')
}
</script>

<template>
  <section class="flex h-full w-full flex-col bg-[#1e2024]">
    <!-- Minimal Window Header -->
    <div
      class="flex h-9 shrink-0 select-none items-center justify-between border-b border-[#32363d] bg-[#23262b] px-3"
    >
      <div class="flex min-w-0 items-center gap-2">
        <ServiceIcon :name="service.iconName" :size="15" class="shrink-0 text-[#a1a7b3]" />
        <h2 class="truncate text-xs font-medium text-[#e2e5ea]">
          {{ locale === 'uk' ? service.titleUk : service.titleEn }}
        </h2>
        <span class="hidden font-mono text-[10px] text-[#6d7482] sm:inline">
          /{{ service.frontendModule }}
        </span>
      </div>

      <div class="flex items-center gap-1">
        <button
          v-if="!standalone"
          type="button"
          class="flex h-6 w-6 items-center justify-center rounded text-[#8c93a0] transition-colors hover:bg-[#31353d] hover:text-[#e2e5ea]"
          :title="t('window.popout')"
          @click="openInNewTab()"
        >
          <ExternalLink :size="12" />
        </button>
        <button
          v-if="!standalone"
          type="button"
          class="flex h-6 w-6 items-center justify-center rounded text-[#8c93a0] transition-colors hover:bg-[#31353d] hover:text-[#e2e5ea]"
          :title="t('window.minimize')"
          @click="emit('minimize')"
        >
          <Minus :size="13" />
        </button>
        <button
          v-if="!standalone"
          type="button"
          class="flex h-6 w-6 items-center justify-center rounded text-[#8c93a0] transition-colors hover:bg-[#3b2f31] hover:text-[#e2e5ea]"
          :title="t('window.close')"
          @click="emit('close')"
        >
          <X :size="13" />
        </button>
      </div>
    </div>

    <!-- Window Body -->
    <div class="min-h-0 flex-1 overflow-auto">
      <component :is="AsyncView" :service="service" />
    </div>
  </section>
</template>
