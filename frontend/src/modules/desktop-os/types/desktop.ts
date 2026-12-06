import type { Component } from 'vue'
import type { RoleCode } from '@/modules/iam/types/iam'

export type ServiceId =
  | 'sim-workspace'
  | 'tactical-2d'
  | 'tactical-3d'
  | 'uav-station'
  | 'map-studio'
  | 'catalog-studio'
  | 'asset-studio'
  | 'symbology'
  | 'scenario-studio'
  | 'excon-console'
  | 'aar-studio'
  | 'iam-admin'

export interface DesktopServiceDef {
  id: ServiceId
  titleUk: string
  titleEn: string
  descriptionUk: string
  descriptionEn: string
  iconName: string
  phase: number
  implemented: boolean
  backendModule: string
  dbSchema: string
  frontendModule: string
  allowedRoles: RoleCode[]
  component: () => Promise<Component>
}

export interface OpenWindowState {
  serviceId: ServiceId
  minimized: boolean
}
