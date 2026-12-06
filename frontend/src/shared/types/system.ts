export type Locale = 'uk' | 'en'

export interface ApiErrorPayload {
  timestamp: string
  status: number
  code: string
  message: string
  path: string
  fieldErrors: Record<string, string>
}

export interface SystemHealth {
  product: string
  version: string
  status: string
  networkMode: string
  serverTime: string
  postgresVersion: string
  postgisVersion: string
  activeSeats: number
  totalSeats: number
  loadedModules: string[]
}
