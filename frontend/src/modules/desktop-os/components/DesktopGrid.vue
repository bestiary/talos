<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from '@/app/i18n'
import { useAuthStore } from '@/modules/iam/store/authStore'
import { useDesktopStore } from '../store/desktopStore'
import { getServicesForRole } from '../store/serviceRegistry'
import ServiceIcon from './ServiceIcon.vue'

const { locale, t } = useI18n()
const auth = useAuthStore()
const desktop = useDesktopStore()

const services = computed(() => getServicesForRole(auth.activeRole))
</script>

<template>
  <main class="relative flex h-full w-full flex-col overflow-y-auto bg-[#1b1c1f] p-6">
    <!-- Subtle Workstation Header -->
    <div class="mb-6 flex flex-wrap items-center justify-between gap-2 border-b border-[#2b2e35] pb-3">
      <div>
        <h1 class="text-sm font-medium tracking-wide text-[#d5d9e0]">
          TALOS · {{ t('desktop.header') }}
        </h1>
        <p class="mt-0.5 text-xs text-[#7c8390]">
          {{ auth.actor?.displayName }}
          <span class="mx-1.5 text-[#454b56]">·</span>
          <span class="font-mono">
            {{ auth.actor?.seatCode ?? t('desktop.unassignedSeat') }}
          </span>
          <template v-if="auth.actor?.seatLabel">
            — {{ auth.actor.seatLabel }}
          </template>
        </p>
      </div>
      <div
        v-if="auth.health"
        class="flex items-center gap-3 font-mono text-[11px] text-[#707784]"
      >
        <span>PostgreSQL {{ auth.health.postgresVersion }}</span>
        <span class="text-[#3a3f48]">|</span>
        <span>PostGIS {{ auth.health.postgisVersion }}</span>
      </div>
    </div>

    <!-- Clean Desktop Icon Grid -->
    <div class="grid max-w-5xl grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
      <button
        v-for="service in services"
        :key="service.id"
        type="button"
        class="group flex flex-col items-center rounded-md border border-transparent px-3 py-4 text-center transition-colors hover:border-[#32363d] hover:bg-[#23262b] focus:border-[#414650] focus:bg-[#25282e] focus:outline-none"
        @click="desktop.openService(service.id)"
      >
        <div
          class="relative mb-2.5 flex h-12 w-12 items-center justify-center rounded-md border border-[#32363d] bg-[#24272c] text-[#c4c9d1] transition-colors group-hover:border-[#414650] group-hover:bg-[#2b2f36] group-hover:text-[#eceff4]"
        >
          <ServiceIcon :name="service.iconName" :size="22" />
          <span
            v-if="service.implemented"
            class="absolute -right-1 -top-1 h-2 w-2 rounded-full bg-[#68987b]"
          />
        </div>
        <span class="line-clamp-2 text-xs font-medium leading-snug text-[#d5d9e0]">
          {{ locale === 'uk' ? service.titleUk : service.titleEn }}
        </span>
        <span class="mt-1 font-mono text-[10px] text-[#6d7482]">
          {{
            service.implemented
              ? t('desktop.phaseReady')
              : `${t('desktop.phasePlanned')} ${service.phase}`
          }}
        </span>
      </button>
    </div>
  </main>
</template>
