<script setup lang="ts">
import {
  Box,
  Crosshair,
  Cuboid,
  Database,
  GitBranch,
  Globe,
  History,
  Layers,
  Map,
  Shield,
  Sliders,
  Users,
} from 'lucide-vue-next'
import type { Component } from 'vue'

const props = withDefaults(
  defineProps<{
    name: string
    size?: number
  }>(),
  { size: 16 },
)

const iconMap: Record<string, Component> = {
  Layers,
  Map,
  Box,
  Crosshair,
  Globe,
  Database,
  Cuboid,
  Shield,
  GitBranch,
  Sliders,
  History,
  Users,
}
</script>

<template>
  <component :is="iconMap[props.name] ?? Layers" :size="props.size" :stroke-width="1.65" />
</template>
