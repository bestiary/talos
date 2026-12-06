<script setup lang="ts">
import { useI18n } from '@/app/i18n'
import type { DesktopServiceDef } from '../types/desktop'
import ServiceIcon from './ServiceIcon.vue'

defineProps<{
  service: DesktopServiceDef
}>()

const { locale, t } = useI18n()
</script>

<template>
  <div class="flex h-full w-full items-center justify-center p-6">
    <div class="w-full max-w-lg rounded border border-[#32363d] bg-[#23262b] p-6">
      <div class="mb-4 flex items-center gap-3">
        <div
          class="flex h-10 w-10 items-center justify-center rounded border border-[#3a3f47] bg-[#2a2d33] text-[#c4c9d1]"
        >
          <ServiceIcon :name="service.iconName" :size="20" />
        </div>
        <div>
          <div class="text-sm font-medium text-[#e2e5ea]">
            {{ locale === 'uk' ? service.titleUk : service.titleEn }}
          </div>
          <div class="mt-0.5 font-mono text-[11px] text-[#8c93a0]">
            {{ t('placeholder.roadmapBadge') }} · {{ t('desktop.phasePlanned') }} {{ service.phase }}
          </div>
        </div>
      </div>

      <p class="mb-5 text-xs leading-relaxed text-[#a1a7b3]">
        {{ locale === 'uk' ? service.descriptionUk : service.descriptionEn }}
      </p>

      <div class="space-y-2 rounded border border-[#2f333a] bg-[#1e2024] p-3 font-mono text-[11px]">
        <div class="flex justify-between gap-2">
          <span class="text-[#7c8390]">{{ t('placeholder.backendModule') }}</span>
          <span class="text-[#c4c9d1]">{{ service.backendModule }}</span>
        </div>
        <div class="flex justify-between gap-2">
          <span class="text-[#7c8390]">{{ t('placeholder.dbSchema') }}</span>
          <span class="text-[#c4c9d1]">{{ service.dbSchema }}</span>
        </div>
        <div class="flex justify-between gap-2">
          <span class="text-[#7c8390]">{{ t('placeholder.frontendModule') }}</span>
          <span class="text-[#c4c9d1]">frontend/src/modules/{{ service.frontendModule }}</span>
        </div>
      </div>

      <p class="mt-4 text-[11px] text-[#707784]">
        {{ t('placeholder.description') }}
      </p>
    </div>
  </div>
</template>
