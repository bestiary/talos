export type RoleCode =
  | 'ADMIN'
  | 'EXCON'
  | 'BLUE_COMMANDER'
  | 'RED_COMMANDER'
  | 'SUB_UNIT_OPERATOR'
  | 'OBSERVER'

export type SeatStatus = 'ONLINE' | 'OFFLINE' | 'LOCKED'

export interface ActorContext {
  userId: string
  username: string
  displayName: string
  baseRole: RoleCode
  activeRole: RoleCode
  seatId: string | null
  seatCode: string | null
  seatLabel: string | null
  sessionId: string
  permissions: string[]
}

export interface QuickSeatOption {
  seatCode: string
  seatNumber: number
  label: string
  defaultRole: RoleCode
  status: SeatStatus
}

export interface AuthConfig {
  classroomName: string
  quickSeatLoginEnabled: boolean
  quickSeats: QuickSeatOption[]
}

export interface AuthSession {
  token: string
  expiresAt: string
  actor: ActorContext
}

export interface SessionInfo {
  actor: ActorContext
  serverTime: string
  activeSeats: number
  totalSeats: number
}

export interface HeartbeatResponse {
  serverTime: string
  activeSeats: number
  totalSeats: number
}

export interface RoleDto {
  code: RoleCode
  nameUk: string
  nameEn: string
  descriptionUk: string
  descriptionEn: string
  permissions: string[]
}

export interface UserSummary {
  id: string
  username: string
  displayName: string
  role: RoleCode
  active: boolean
  createdAt: string
  updatedAt: string
}

export interface ClassroomSeat {
  id: string
  seatNumber: number
  seatCode: string
  label: string
  defaultRole: RoleCode
  assignedUserId: string | null
  assignedUsername: string | null
  assignedDisplayName: string | null
  assignedOobNodeRef: string | null
  quickLoginEnabled: boolean
  status: SeatStatus
  lastIp: string | null
  lastSeenAt: string | null
  activeSessionCount: number
}

export interface ClassroomSettings {
  classroomName: string
  quickSeatLoginEnabled: boolean
  maxSeats: number
  updatedAt: string
}

export interface AuditEntry {
  id: number
  occurredAt: string
  actorUserId: string | null
  actorUsername: string
  actorRole: RoleCode
  seatCode: string | null
  action: string
  targetType: string | null
  targetId: string | null
  details: Record<string, unknown>
  ipAddress: string | null
}

export interface AuditPage {
  items: AuditEntry[]
  totalElements: number
  totalPages: number
  page: number
  size: number
}
