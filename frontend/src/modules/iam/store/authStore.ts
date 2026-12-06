import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { iamApi } from '../api/iamApi'
import type { ActorContext, RoleCode } from '../types/iam'
import type { SystemHealth } from '@/shared/types/system'

const TOKEN_STORAGE_KEY = 'talos.session.token'

export const useAuthStore = defineStore('iam-auth', () => {
  const token = ref<string | null>(localStorage.getItem(TOKEN_STORAGE_KEY))
  const actor = ref<ActorContext | null>(null)
  const initialized = ref(false)
  const lanConnected = ref(true)
  const activeSeats = ref(0)
  const totalSeats = ref(32)
  const health = ref<SystemHealth | null>(null)

  let heartbeatTimer: number | null = null

  const isAuthenticated = computed(() => Boolean(token.value && actor.value))
  const activeRole = computed<RoleCode | null>(() => actor.value?.activeRole ?? null)
  const baseRole = computed<RoleCode | null>(() => actor.value?.baseRole ?? null)
  const canSwitchPreviewRole = computed(
    () => baseRole.value === 'ADMIN' || baseRole.value === 'EXCON',
  )
  const canControlSimulation = computed(
    () => activeRole.value === 'ADMIN' || activeRole.value === 'EXCON',
  )

  function setToken(nextToken: string | null): void {
    token.value = nextToken
    if (nextToken) {
      localStorage.setItem(TOKEN_STORAGE_KEY, nextToken)
    } else {
      localStorage.removeItem(TOKEN_STORAGE_KEY)
    }
  }

  function startHeartbeat(): void {
    stopHeartbeat()
    heartbeatTimer = window.setInterval(async () => {
      if (!token.value) return
      try {
        const res = await iamApi.heartbeat()
        activeSeats.value = res.activeSeats
        totalSeats.value = res.totalSeats
        lanConnected.value = true
      } catch {
        lanConnected.value = false
      }
    }, 30_000)
  }

  function stopHeartbeat(): void {
    if (heartbeatTimer !== null) {
      window.clearInterval(heartbeatTimer)
      heartbeatTimer = null
    }
  }

  async function refreshHealth(): Promise<void> {
    try {
      const h = await iamApi.getSystemHealth()
      health.value = h
      activeSeats.value = h.activeSeats
      totalSeats.value = h.totalSeats
      lanConnected.value = h.status === 'OK'
    } catch {
      lanConnected.value = false
    }
  }

  async function bootstrap(): Promise<void> {
    if (initialized.value) return
    await refreshHealth()
    if (token.value) {
      try {
        const info = await iamApi.me()
        actor.value = info.actor
        activeSeats.value = info.activeSeats
        totalSeats.value = info.totalSeats
        lanConnected.value = true
        startHeartbeat()
      } catch {
        clearSessionLocal()
      }
    }
    initialized.value = true
  }

  async function loginWithPassword(
    username: string,
    password: string,
    seatCode?: string,
  ): Promise<void> {
    const session = await iamApi.login(username, password, seatCode)
    setToken(session.token)
    actor.value = session.actor
    lanConnected.value = true
    await refreshSeatCounts()
    startHeartbeat()
  }

  async function loginQuickSeat(seatCode: string): Promise<void> {
    const session = await iamApi.quickSeatLogin(seatCode)
    setToken(session.token)
    actor.value = session.actor
    lanConnected.value = true
    await refreshSeatCounts()
    startHeartbeat()
  }

  async function refreshSeatCounts(): Promise<void> {
    try {
      const hb = await iamApi.heartbeat()
      activeSeats.value = hb.activeSeats
      totalSeats.value = hb.totalSeats
      lanConnected.value = true
    } catch {
      // Ignore non-fatal count update errors
    }
  }

  async function switchRole(targetRole: RoleCode): Promise<void> {
    const updated = await iamApi.switchRole(targetRole)
    actor.value = updated
  }

  async function logout(): Promise<void> {
    try {
      if (token.value) {
        await iamApi.logout()
      }
    } catch {
      // Best-effort server revocation
    } finally {
      clearSessionLocal()
    }
  }

  function clearSessionLocal(): void {
    stopHeartbeat()
    setToken(null)
    actor.value = null
  }

  return {
    token,
    actor,
    initialized,
    lanConnected,
    activeSeats,
    totalSeats,
    health,
    isAuthenticated,
    activeRole,
    baseRole,
    canSwitchPreviewRole,
    canControlSimulation,
    bootstrap,
    refreshHealth,
    loginWithPassword,
    loginQuickSeat,
    switchRole,
    logout,
    clearSessionLocal,
  }
})
