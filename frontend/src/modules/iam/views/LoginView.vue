<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { KeyRound, Monitor, Shield } from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { iamApi } from '../api/iamApi'
import { useAuthStore } from '../store/authStore'
import type { AuthConfig, RoleCode } from '../types/iam'

const router = useRouter()
const { locale, toggleLocale, t } = useI18n()
const auth = useAuthStore()

const activeTab = ref<'credentials' | 'quick-seat'>('credentials')
const username = ref('admin')
const password = ref('')
const selectedSeatCode = ref('')
const submitting = ref(false)
const errorMessage = ref<string | null>(null)
const config = ref<AuthConfig | null>(null)

function roleDotColor(role: RoleCode): string {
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

async function loadLoginData(): Promise<void> {
  await auth.refreshHealth()
  try {
    config.value = await iamApi.getAuthConfig()
  } catch {
    config.value = null
  }
}

async function handleCredentialsSubmit(): Promise<void> {
  errorMessage.value = null
  submitting.value = true
  try {
    await auth.loginWithPassword(
      username.value.trim(),
      password.value,
      selectedSeatCode.value || undefined,
    )
    await router.push('/')
  } catch (err) {
    errorMessage.value = err instanceof ApiClientError ? err.message : 'Authentication failed'
  } finally {
    submitting.value = false
  }
}

async function handleQuickSeat(seatCode: string): Promise<void> {
  errorMessage.value = null
  submitting.value = true
  try {
    await auth.loginQuickSeat(seatCode)
    await router.push('/')
  } catch (err) {
    errorMessage.value = err instanceof ApiClientError ? err.message : 'Quick seat login failed'
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadLoginData()
})
</script>

<template>
  <div class="flex h-screen w-screen flex-col items-center justify-center bg-[#1b1c1f] p-4">
    <div class="w-full max-w-xl rounded-md border border-[#32363d] bg-[#212327] shadow-2xl">
      <!-- Top Bar -->
      <div class="flex items-center justify-between border-b border-[#32363d] px-5 py-4">
        <div class="flex items-center gap-3">
          <div
            class="flex h-9 w-9 items-center justify-center rounded border border-[#3a3f47] bg-[#272a2f] text-[#d5d9e0]"
          >
            <Shield :size="18" :stroke-width="1.7" />
          </div>
          <div>
            <h1 class="text-sm font-semibold tracking-wider text-[#e2e5ea]">TALOS</h1>
            <p class="text-[11px] text-[#8c93a0]">
              {{ config?.classroomName ?? t('app.subtitle') }}
            </p>
          </div>
        </div>
        <button
          type="button"
          class="h-7 rounded border border-[#32363d] bg-[#272a2f] px-2.5 font-mono text-[11px] text-[#a1a7b3] transition-colors hover:bg-[#2e3238] hover:text-[#e2e5ea]"
          @click="toggleLocale()"
        >
          {{ locale === 'uk' ? 'UA' : 'EN' }}
        </button>
      </div>

      <!-- Mode Tabs -->
      <div class="grid grid-cols-2 border-b border-[#32363d] bg-[#1e2024]">
        <button
          type="button"
          class="flex items-center justify-center gap-2 py-2.5 text-xs font-medium transition-colors"
          :class="
            activeTab === 'credentials'
              ? 'border-b-2 border-[#7b8290] bg-[#23262b] text-[#e2e5ea]'
              : 'text-[#8c93a0] hover:text-[#d5d9e0]'
          "
          @click="activeTab = 'credentials'"
        >
          <KeyRound :size="14" />
          <span>{{ t('login.tabCredentials') }}</span>
        </button>
        <button
          type="button"
          class="flex items-center justify-center gap-2 py-2.5 text-xs font-medium transition-colors"
          :class="
            activeTab === 'quick-seat'
              ? 'border-b-2 border-[#7b8290] bg-[#23262b] text-[#e2e5ea]'
              : 'text-[#8c93a0] hover:text-[#d5d9e0]'
          "
          @click="activeTab = 'quick-seat'"
        >
          <Monitor :size="14" />
          <span>{{ t('login.tabQuickSeat') }}</span>
        </button>
      </div>

      <!-- Body -->
      <div class="p-5">
        <div
          v-if="errorMessage"
          class="mb-4 rounded border border-[#5c3d3f] bg-[#2c2224] px-3 py-2 text-xs text-[#d6a2a2]"
        >
          {{ errorMessage }}
        </div>

        <!-- Tab 1: Credentials -->
        <form
          v-if="activeTab === 'credentials'"
          class="space-y-3.5"
          @submit.prevent="handleCredentialsSubmit"
        >
          <div>
            <label class="mb-1 block text-xs text-[#a1a7b3]" for="talos-username">
              {{ t('login.username') }}
            </label>
            <input
              id="talos-username"
              v-model="username"
              type="text"
              autocomplete="username"
              required
              class="w-full rounded border border-[#363b43] bg-[#1b1c1f] px-3 py-2 text-xs text-[#e2e5ea] placeholder-[#666d7a] focus:border-[#555c68] focus:outline-none"
            />
          </div>

          <div>
            <label class="mb-1 block text-xs text-[#a1a7b3]" for="talos-password">
              {{ t('login.password') }}
            </label>
            <input
              id="talos-password"
              v-model="password"
              type="password"
              autocomplete="current-password"
              required
              class="w-full rounded border border-[#363b43] bg-[#1b1c1f] px-3 py-2 text-xs text-[#e2e5ea] placeholder-[#666d7a] focus:border-[#555c68] focus:outline-none"
            />
          </div>

          <div v-if="config && config.quickSeats.length > 0">
            <label class="mb-1 block text-xs text-[#a1a7b3]" for="talos-seat">
              {{ t('login.seatOptional') }}
            </label>
            <select
              id="talos-seat"
              v-model="selectedSeatCode"
              class="w-full rounded border border-[#363b43] bg-[#1b1c1f] px-3 py-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            >
              <option value="">{{ t('login.seatNone') }}</option>
              <option v-for="seat in config.quickSeats" :key="seat.seatCode" :value="seat.seatCode">
                {{ seat.seatCode }} — {{ seat.label }}
              </option>
            </select>
          </div>

          <button
            type="submit"
            :disabled="submitting"
            class="w-full rounded border border-[#454b56] bg-[#30343c] py-2 text-xs font-medium text-[#eceff4] transition-colors hover:bg-[#3a3f49] disabled:opacity-50"
          >
            {{ submitting ? t('login.signingIn') : t('login.submit') }}
          </button>

          <p class="pt-1 font-mono text-[11px] text-[#707784]">
            {{ t('login.demoHint') }}
          </p>
        </form>

        <!-- Tab 2: Quick Seat Classroom Grid -->
        <div v-else>
          <div v-if="config?.quickSeatLoginEnabled && config.quickSeats.length > 0">
            <p class="mb-3 text-xs text-[#9ca3af]">
              {{ t('login.quickSeatHint') }}
            </p>
            <div class="grid max-h-72 grid-cols-2 gap-2 overflow-y-auto pr-1 sm:grid-cols-3">
              <button
                v-for="seat in config.quickSeats"
                :key="seat.seatCode"
                type="button"
                :disabled="submitting"
                class="flex flex-col rounded border border-[#32363d] bg-[#1e2024] p-2.5 text-left transition-colors hover:border-[#4a505b] hover:bg-[#272a30] disabled:opacity-50"
                @click="handleQuickSeat(seat.seatCode)"
              >
                <div class="flex items-center justify-between">
                  <span class="font-mono text-xs font-semibold text-[#e2e5ea]">
                    {{ seat.seatCode }}
                  </span>
                  <span
                    class="h-2 w-2 rounded-full"
                    :style="{ backgroundColor: roleDotColor(seat.defaultRole) }"
                  />
                </div>
                <span class="mt-1 truncate text-[11px] text-[#c4c9d1]">
                  {{ seat.label }}
                </span>
                <span class="mt-1 font-mono text-[10px] text-[#7c8390]">
                  {{ t(`role.${seat.defaultRole}`) }}
                </span>
              </button>
            </div>
          </div>
          <div
            v-else
            class="rounded border border-[#32363d] bg-[#1e2024] p-4 text-center text-xs text-[#8c93a0]"
          >
            {{ t('login.quickSeatDisabled') }}
          </div>
        </div>
      </div>

      <!-- Footer: Local Server & DB Status -->
      <div
        class="flex flex-wrap items-center justify-between gap-2 border-t border-[#32363d] bg-[#1c1e22] px-5 py-2.5 font-mono text-[11px] text-[#7c8390]"
      >
        <div class="flex items-center gap-2">
          <span
            class="h-2 w-2 rounded-full"
            :class="auth.lanConnected ? 'bg-[#68987b]' : 'bg-[#a86565]'"
          />
          <span>{{ t('login.serverStatus') }}</span>
        </div>
        <div v-if="auth.health" class="flex items-center gap-2">
          <span>PG {{ auth.health.postgresVersion }}</span>
          <span class="text-[#3a3f48]">·</span>
          <span>PostGIS {{ auth.health.postgisVersion }}</span>
          <span class="text-[#3a3f48]">·</span>
          <span>{{ auth.health.activeSeats }}/{{ auth.health.totalSeats }}</span>
        </div>
        <div v-else>{{ t('login.dbChecking') }}</div>
      </div>
    </div>
  </div>
</template>
