<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ChevronDown,
  LayoutGrid,
  LogOut,
  Monitor,
  Pause,
  Play,
  X,
} from 'lucide-vue-next'
import { useI18n } from '@/app/i18n'
import { useAuthStore } from '@/modules/iam/store/authStore'
import type { RoleCode } from '@/modules/iam/types/iam'
import { useDesktopStore } from '../store/desktopStore'
import { getServiceById, getServicesForRole } from '../store/serviceRegistry'
import ServiceIcon from './ServiceIcon.vue'

const router = useRouter()
const { locale, toggleLocale, t } = useI18n()
const auth = useAuthStore()
const desktop = useDesktopStore()

const roleMenuOpen = ref(false)
const clockText = ref(formatClock(new Date()))
let clockInterval: number | null = null

const availableServices = computed(() => getServicesForRole(auth.activeRole))

const previewRoles = computed<RoleCode[]>(() => {
  if (auth.baseRole === 'ADMIN') {
    return ['ADMIN', 'EXCON', 'BLUE_COMMANDER', 'RED_COMMANDER', 'SUB_UNIT_OPERATOR', 'OBSERVER']
  }
  if (auth.baseRole === 'EXCON') {
    return ['EXCON', 'BLUE_COMMANDER', 'RED_COMMANDER', 'SUB_UNIT_OPERATOR', 'OBSERVER']
  }
  return []
})

const simClockFormatted = computed(() => {
  const total = Math.floor(desktop.simElapsedSeconds)
  const h = String(Math.floor(total / 3600)).padStart(2, '0')
  const m = String(Math.floor((total % 3600) / 60)).padStart(2, '0')
  const s = String(total % 60).padStart(2, '0')
  return `${h}:${m}:${s}`
})

function formatClock(date: Date): string {
  return date.toLocaleTimeString('uk-UA', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  })
}

function roleDotColor(role: RoleCode | null): string {
  switch (role) {
    case 'ADMIN':
      return '#a1a7b3'
    case 'EXCON':
      return '#b09362'
    case 'BLUE_COMMANDER':
      return '#6384a8'
    case 'RED_COMMANDER':
      return '#a86565'
    case 'SUB_UNIT_OPERATOR':
      return '#68987b'
    default:
      return '#858c96'
  }
}

function roleLabel(role: RoleCode | null): string {
  if (!role) return '—'
  return t(`role.${role}`)
}

async function handleSwitchRole(target: RoleCode): Promise<void> {
  roleMenuOpen.value = false
  if (target === auth.activeRole) return
  try {
    await auth.switchRole(target)
    // Close windows that are no longer allowed under previewed role
    const allowedIds = new Set(getServicesForRole(target).map((s) => s.id))
    for (const win of [...desktop.openWindows]) {
      if (!allowedIds.has(win.serviceId)) {
        desktop.closeService(win.serviceId)
      }
    }
  } catch {
    // Error handled silently; state remains unchanged
  }
}

async function handleLogout(): Promise<void> {
  roleMenuOpen.value = false
  desktop.resetWindows()
  await auth.logout()
  await router.push('/login')
}

function handleDocumentClick(event: MouseEvent): void {
  const target = event.target as HTMLElement | null
  if (!target?.closest('[data-taskbar-launcher]')) {
    desktop.closeLauncher()
  }
  if (!target?.closest('[data-taskbar-role]')) {
    roleMenuOpen.value = false
  }
}

onMounted(() => {
  clockInterval = window.setInterval(() => {
    clockText.value = formatClock(new Date())
  }, 1000)
  document.addEventListener('click', handleDocumentClick)
})

onUnmounted(() => {
  if (clockInterval !== null) {
    window.clearInterval(clockInterval)
  }
  document.removeEventListener('click', handleDocumentClick)
})
</script>

<template>
  <header
    class="relative z-40 flex h-10 w-full shrink-0 select-none items-center justify-between border-b border-[#32363d] bg-[#212327] px-2 text-[#e2e5ea]"
  >
    <!-- Left: TALOS launcher + Desktop button -->
    <div class="flex items-center gap-1">
      <div class="relative" data-taskbar-launcher>
        <button
          type="button"
          class="flex h-7 items-center gap-2 rounded px-2.5 text-xs font-semibold tracking-wider text-[#e2e5ea] transition-colors hover:bg-[#2e3238]"
          :class="{ 'bg-[#2e3238]': desktop.launcherOpen }"
          @click.stop="desktop.toggleLauncher()"
        >
          <LayoutGrid :size="14" :stroke-width="1.8" class="text-[#a1a7b3]" />
          <span>{{ t('taskbar.menu') }}</span>
        </button>

        <!-- Launcher Dropdown -->
        <div
          v-if="desktop.launcherOpen"
          class="absolute left-0 top-9 z-50 w-80 rounded border border-[#3a3f47] bg-[#23262b] p-2 shadow-xl"
        >
          <div class="mb-1.5 flex items-center justify-between border-b border-[#32363d] px-2 pb-1.5">
            <span class="text-[11px] font-medium uppercase tracking-wider text-[#8c93a0]">
              {{ t('taskbar.launcherTitle') }}
            </span>
            <span v-if="auth.actor?.seatCode" class="font-mono text-[11px] text-[#707784]">
              {{ auth.actor.seatCode }}
            </span>
          </div>
          <div class="max-h-96 space-y-0.5 overflow-y-auto">
            <button
              v-for="service in availableServices"
              :key="service.id"
              type="button"
              class="flex w-full items-center justify-between rounded px-2 py-1.5 text-left transition-colors hover:bg-[#2e3238]"
              @click="desktop.openService(service.id)"
            >
              <div class="flex min-w-0 items-center gap-2.5">
                <ServiceIcon :name="service.iconName" :size="15" class="shrink-0 text-[#a1a7b3]" />
                <div class="min-w-0">
                  <div class="truncate text-xs font-medium text-[#e2e5ea]">
                    {{ locale === 'uk' ? service.titleUk : service.titleEn }}
                  </div>
                  <div class="truncate text-[11px] text-[#7c8390]">
                    {{ locale === 'uk' ? service.descriptionUk : service.descriptionEn }}
                  </div>
                </div>
              </div>
              <span
                class="ml-2 shrink-0 rounded px-1.5 py-0.5 font-mono text-[10px]"
                :class="
                  service.implemented
                    ? 'bg-[#2b3430] text-[#8eb89e]'
                    : 'bg-[#2a2d33] text-[#7b8290]'
                "
              >
                {{ service.implemented ? 'OK' : `P${service.phase}` }}
              </span>
            </button>
          </div>
        </div>
      </div>

      <button
        type="button"
        class="flex h-7 items-center gap-1.5 rounded px-2 text-xs text-[#a1a7b3] transition-colors hover:bg-[#2e3238] hover:text-[#e2e5ea]"
        :class="{ 'bg-[#2a2d33] text-[#e2e5ea]': !desktop.activeWindow }"
        @click="desktop.showDesktop()"
      >
        <Monitor :size="14" :stroke-width="1.7" />
        <span>{{ t('taskbar.desktop') }}</span>
      </button>

      <div class="mx-1 h-4 w-px bg-[#32363d]" />
    </div>

    <!-- Center: Open Services Tabs -->
    <div class="flex min-w-0 flex-1 items-center gap-1 overflow-x-auto px-1">
      <span
        v-if="desktop.openWindows.length === 0"
        class="px-2 text-[11px] text-[#666d7a]"
      >
        {{ t('taskbar.noWindows') }}
      </span>
      <div
        v-for="win in desktop.openWindows"
        :key="win.serviceId"
        class="group flex h-7 max-w-48 shrink-0 items-center rounded border transition-colors"
        :class="
          desktop.activeServiceId === win.serviceId && !win.minimized
            ? 'border-[#414650] bg-[#2e3238] text-[#e2e5ea]'
            : 'border-transparent bg-[#25282d] text-[#9ca3af] hover:bg-[#2b2f35] hover:text-[#d5d9e0]'
        "
      >
        <button
          type="button"
          class="flex min-w-0 flex-1 items-center gap-1.5 px-2 py-1 text-left text-xs"
          @click="desktop.focusService(win.serviceId)"
        >
          <ServiceIcon
            :name="getServiceById(win.serviceId)?.iconName ?? 'Layers'"
            :size="13"
            class="shrink-0"
          />
          <span class="truncate">
            {{
              locale === 'uk'
                ? getServiceById(win.serviceId)?.titleUk
                : getServiceById(win.serviceId)?.titleEn
            }}
          </span>
        </button>
        <button
          type="button"
          class="mr-1 flex h-4 w-4 shrink-0 items-center justify-center rounded text-[#7c8390] opacity-70 transition-colors hover:bg-[#3a3f48] hover:text-[#e2e5ea] group-hover:opacity-100"
          :title="t('window.close')"
          @click.stop="desktop.closeService(win.serviceId)"
        >
          <X :size="11" />
        </button>
      </div>
    </div>

    <!-- Right: System Tray -->
    <div class="flex shrink-0 items-center gap-1.5 pl-2">
      <!-- Simulation control strip -->
      <div class="hidden items-center gap-1 rounded border border-[#32363d] bg-[#1e2024] px-1.5 py-0.5 md:flex">
        <button
          v-if="auth.canControlSimulation"
          type="button"
          class="flex h-5 w-5 items-center justify-center rounded text-[#a1a7b3] hover:bg-[#2e3238] hover:text-[#e2e5ea]"
          :title="desktop.simRunning ? t('taskbar.simPaused') : t('taskbar.simRunning')"
          @click="desktop.toggleSimPreview()"
        >
          <Pause v-if="desktop.simRunning" :size="12" />
          <Play v-else :size="12" />
        </button>
        <span class="font-mono text-[11px] text-[#c4c9d1]">{{ simClockFormatted }}</span>
        <button
          v-if="auth.canControlSimulation"
          type="button"
          class="rounded px-1 font-mono text-[10px] text-[#8c93a0] hover:bg-[#2e3238] hover:text-[#e2e5ea]"
          @click="desktop.cycleSimSpeed()"
        >
          {{ desktop.simSpeed }}x
        </button>
      </div>

      <!-- Role indicator / switcher -->
      <div class="relative" data-taskbar-role>
        <button
          type="button"
          class="flex h-7 items-center gap-1.5 rounded border border-[#32363d] bg-[#25282d] px-2 text-xs text-[#d5d9e0] transition-colors"
          :class="auth.canSwitchPreviewRole ? 'hover:bg-[#2e3238]' : 'cursor-default'"
          @click.stop="auth.canSwitchPreviewRole ? (roleMenuOpen = !roleMenuOpen) : undefined"
        >
          <span
            class="h-2 w-2 rounded-full"
            :style="{ backgroundColor: roleDotColor(auth.activeRole) }"
          />
          <span class="max-w-32 truncate">{{ roleLabel(auth.activeRole) }}</span>
          <span v-if="auth.actor?.seatCode" class="font-mono text-[10px] text-[#7c8390]">
            {{ auth.actor.seatCode }}
          </span>
          <ChevronDown v-if="auth.canSwitchPreviewRole" :size="12" class="text-[#7c8390]" />
        </button>

        <div
          v-if="roleMenuOpen && auth.canSwitchPreviewRole"
          class="absolute right-0 top-9 z-50 w-56 rounded border border-[#3a3f47] bg-[#23262b] p-1.5 shadow-xl"
        >
          <div class="mb-1 border-b border-[#32363d] px-2 pb-1 text-[10px] font-medium uppercase tracking-wider text-[#7c8390]">
            {{ t('taskbar.roleSwitch') }}
          </div>
          <button
            v-for="role in previewRoles"
            :key="role"
            type="button"
            class="flex w-full items-center justify-between rounded px-2 py-1.5 text-left text-xs transition-colors hover:bg-[#2e3238]"
            :class="role === auth.activeRole ? 'bg-[#2c3036] text-[#e2e5ea]' : 'text-[#a1a7b3]'"
            @click="handleSwitchRole(role)"
          >
            <span class="flex items-center gap-2">
              <span
                class="h-2 w-2 rounded-full"
                :style="{ backgroundColor: roleDotColor(role) }"
              />
              {{ roleLabel(role) }}
            </span>
            <span v-if="role === auth.baseRole" class="font-mono text-[10px] text-[#707784]">BASE</span>
          </button>
        </div>
      </div>

      <!-- Language switcher UA / EN -->
      <button
        type="button"
        class="h-7 rounded border border-[#32363d] bg-[#25282d] px-2 font-mono text-[11px] text-[#a1a7b3] transition-colors hover:bg-[#2e3238] hover:text-[#e2e5ea]"
        @click="toggleLocale()"
      >
        {{ locale === 'uk' ? 'UA' : 'EN' }}
      </button>

      <!-- LAN Status + Active Seats -->
      <div
        class="hidden h-7 items-center gap-1.5 rounded border border-[#32363d] bg-[#1e2024] px-2 text-[11px] text-[#9ca3af] sm:flex"
      >
        <span
          class="h-1.5 w-1.5 rounded-full"
          :class="auth.lanConnected ? 'bg-[#68987b]' : 'bg-[#a86565]'"
        />
        <span class="font-mono">
          {{ auth.lanConnected ? t('taskbar.lanOnline') : t('taskbar.lanOffline') }}
        </span>
        <span class="text-[#4a505b]">·</span>
        <span class="font-mono text-[#c4c9d1]">
          {{ auth.activeSeats }}/{{ auth.totalSeats }}
        </span>
      </div>

      <!-- Clock -->
      <div class="hidden w-16 text-right font-mono text-[11px] text-[#c4c9d1] lg:block">
        {{ clockText }}
      </div>

      <!-- Sign out -->
      <button
        type="button"
        class="flex h-7 w-7 items-center justify-center rounded text-[#8c93a0] transition-colors hover:bg-[#2e3238] hover:text-[#e2e5ea]"
        :title="t('taskbar.logout')"
        @click="handleLogout()"
      >
        <LogOut :size="14" :stroke-width="1.7" />
      </button>
    </div>
  </header>
</template>
