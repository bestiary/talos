import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { OpenWindowState, ServiceId } from '../types/desktop'

export const useDesktopStore = defineStore('desktop-os', () => {
  const openWindows = ref<OpenWindowState[]>([])
  const activeServiceId = ref<ServiceId | null>(null)
  const launcherOpen = ref(false)

  // Phase 1 simulation clock preview controls in top tray (bound to excon-session in Phase 6)
  const simRunning = ref(false)
  const simSpeed = ref<number>(1)
  const simElapsedSeconds = ref(0)
  let simTimer: number | null = null

  const activeWindow = computed(
    () =>
      openWindows.value.find(
        (w) => w.serviceId === activeServiceId.value && !w.minimized,
      ) ?? null,
  )

  function openService(serviceId: ServiceId): void {
    const existing = openWindows.value.find((w) => w.serviceId === serviceId)
    if (existing) {
      existing.minimized = false
    } else {
      openWindows.value.push({ serviceId, minimized: false })
    }
    activeServiceId.value = serviceId
    launcherOpen.value = false
  }

  function focusService(serviceId: ServiceId): void {
    const target = openWindows.value.find((w) => w.serviceId === serviceId)
    if (!target) {
      openService(serviceId)
      return
    }
    if (activeServiceId.value === serviceId && !target.minimized) {
      target.minimized = true
      activeServiceId.value = findNextVisibleService(serviceId)
      return
    }
    target.minimized = false
    activeServiceId.value = serviceId
    launcherOpen.value = false
  }

  function minimizeService(serviceId: ServiceId): void {
    const target = openWindows.value.find((w) => w.serviceId === serviceId)
    if (target) {
      target.minimized = true
    }
    if (activeServiceId.value === serviceId) {
      activeServiceId.value = findNextVisibleService(serviceId)
    }
  }

  function closeService(serviceId: ServiceId): void {
    openWindows.value = openWindows.value.filter((w) => w.serviceId !== serviceId)
    if (activeServiceId.value === serviceId) {
      activeServiceId.value = findNextVisibleService(serviceId)
    }
  }

  function showDesktop(): void {
    for (const w of openWindows.value) {
      w.minimized = true
    }
    activeServiceId.value = null
    launcherOpen.value = false
  }

  function toggleLauncher(): void {
    launcherOpen.value = !launcherOpen.value
  }

  function closeLauncher(): void {
    launcherOpen.value = false
  }

  function resetWindows(): void {
    openWindows.value = []
    activeServiceId.value = null
    launcherOpen.value = false
    stopSimPreview()
    simElapsedSeconds.value = 0
  }

  function toggleSimPreview(): void {
    if (simRunning.value) {
      stopSimPreview()
    } else {
      simRunning.value = true
      simTimer = window.setInterval(() => {
        simElapsedSeconds.value += simSpeed.value
      }, 1000)
    }
  }

  function stopSimPreview(): void {
    simRunning.value = false
    if (simTimer !== null) {
      window.clearInterval(simTimer)
      simTimer = null
    }
  }

  function cycleSimSpeed(): void {
    const speeds = [0.5, 1, 2, 4, 10]
    const currentIdx = speeds.indexOf(simSpeed.value)
    simSpeed.value = speeds[(currentIdx + 1) % speeds.length] ?? 1
  }

  function findNextVisibleService(excludeId: ServiceId): ServiceId | null {
    const visible = openWindows.value.filter(
      (w) => w.serviceId !== excludeId && !w.minimized,
    )
    return visible.length > 0 ? (visible[visible.length - 1]?.serviceId ?? null) : null
  }

  return {
    openWindows,
    activeServiceId,
    activeWindow,
    launcherOpen,
    simRunning,
    simSpeed,
    simElapsedSeconds,
    openService,
    focusService,
    minimizeService,
    closeService,
    showDesktop,
    toggleLauncher,
    closeLauncher,
    resetWindows,
    toggleSimPreview,
    stopSimPreview,
    cycleSimSpeed,
  }
})
