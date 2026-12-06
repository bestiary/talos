<script setup lang="ts">
import { useDesktopStore } from '../store/desktopStore'
import { getServiceById } from '../store/serviceRegistry'
import DesktopGrid from '../components/DesktopGrid.vue'
import ServiceWindow from '../components/ServiceWindow.vue'
import TopTaskbar from '../components/TopTaskbar.vue'

const desktop = useDesktopStore()
</script>

<template>
  <div class="flex h-screen w-screen flex-col overflow-hidden bg-[#1b1c1f]">
    <TopTaskbar />

    <div class="relative min-h-0 flex-1 overflow-hidden">
      <!-- Desktop canvas remains beneath windows -->
      <DesktopGrid />

      <!-- Keep mounted windows alive via v-show for zero-state-loss 1-click switching -->
      <template v-for="win in desktop.openWindows" :key="win.serviceId">
        <div
          v-show="desktop.activeServiceId === win.serviceId && !win.minimized"
          class="absolute inset-0 z-20"
        >
          <ServiceWindow
            v-if="getServiceById(win.serviceId)"
            :service="getServiceById(win.serviceId)!"
            @minimize="desktop.minimizeService(win.serviceId)"
            @close="desktop.closeService(win.serviceId)"
          />
        </div>
      </template>
    </div>
  </div>
</template>
