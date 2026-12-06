import { apiRequest } from '@/app/apiClient'
import type { SystemHealth } from '@/shared/types/system'
import type {
  ActorContext,
  AuditPage,
  AuthConfig,
  AuthSession,
  ClassroomSeat,
  ClassroomSettings,
  HeartbeatResponse,
  RoleCode,
  RoleDto,
  SessionInfo,
  UserSummary,
} from '../types/iam'

export const iamApi = {
  getSystemHealth(): Promise<SystemHealth> {
    return apiRequest<SystemHealth>('/api/v1/system/health', { skipAuth: true })
  },

  getAuthConfig(): Promise<AuthConfig> {
    return apiRequest<AuthConfig>('/api/v1/iam/auth/config', { skipAuth: true })
  },

  login(username: string, password: string, seatCode?: string): Promise<AuthSession> {
    return apiRequest<AuthSession>('/api/v1/iam/auth/login', {
      method: 'POST',
      skipAuth: true,
      body: { username, password, seatCode: seatCode || null },
    })
  },

  quickSeatLogin(seatCode: string): Promise<AuthSession> {
    return apiRequest<AuthSession>('/api/v1/iam/auth/quick-seat', {
      method: 'POST',
      skipAuth: true,
      body: { seatCode },
    })
  },

  logout(): Promise<void> {
    return apiRequest<void>('/api/v1/iam/auth/logout', { method: 'POST' })
  },

  me(): Promise<SessionInfo> {
    return apiRequest<SessionInfo>('/api/v1/iam/auth/me')
  },

  heartbeat(): Promise<HeartbeatResponse> {
    return apiRequest<HeartbeatResponse>('/api/v1/iam/auth/heartbeat', { method: 'POST' })
  },

  switchRole(targetRole: RoleCode): Promise<ActorContext> {
    return apiRequest<ActorContext>('/api/v1/iam/auth/switch-role', {
      method: 'POST',
      body: { targetRole },
    })
  },

  listRoles(): Promise<RoleDto[]> {
    return apiRequest<RoleDto[]>('/api/v1/iam/roles')
  },

  listUsers(): Promise<UserSummary[]> {
    return apiRequest<UserSummary[]>('/api/v1/iam/users')
  },

  createUser(payload: {
    username: string
    displayName: string
    password: string
    role: RoleCode
  }): Promise<UserSummary> {
    return apiRequest<UserSummary>('/api/v1/iam/users', {
      method: 'POST',
      body: payload,
    })
  },

  updateUser(
    id: string,
    payload: {
      displayName?: string
      role?: RoleCode
      active?: boolean
      newPassword?: string
    },
  ): Promise<UserSummary> {
    return apiRequest<UserSummary>(`/api/v1/iam/users/${id}`, {
      method: 'PATCH',
      body: payload,
    })
  },

  listSeats(): Promise<ClassroomSeat[]> {
    return apiRequest<ClassroomSeat[]>('/api/v1/iam/seats')
  },

  updateSeat(
    id: string,
    payload: {
      label?: string
      defaultRole?: RoleCode
      assignedUserId?: string
      clearAssignedUser?: boolean
      assignedOobNodeRef?: string
      quickLoginEnabled?: boolean
      locked?: boolean
    },
  ): Promise<ClassroomSeat> {
    return apiRequest<ClassroomSeat>(`/api/v1/iam/seats/${id}`, {
      method: 'PATCH',
      body: payload,
    })
  },

  kickSeat(id: string): Promise<{ revokedSessions: number }> {
    return apiRequest<{ revokedSessions: number }>(`/api/v1/iam/seats/${id}/kick`, {
      method: 'POST',
    })
  },

  getSettings(): Promise<ClassroomSettings> {
    return apiRequest<ClassroomSettings>('/api/v1/iam/settings')
  },

  updateSettings(payload: {
    classroomName?: string
    quickSeatLoginEnabled?: boolean
    maxSeats?: number
  }): Promise<ClassroomSettings> {
    return apiRequest<ClassroomSettings>('/api/v1/iam/settings', {
      method: 'PUT',
      body: payload,
    })
  },

  searchAudit(params: {
    action?: string
    username?: string
    role?: RoleCode | ''
    page?: number
    size?: number
  }): Promise<AuditPage> {
    const query = new URLSearchParams()
    if (params.action) query.set('action', params.action)
    if (params.username) query.set('username', params.username)
    if (params.role) query.set('role', params.role)
    query.set('page', String(params.page ?? 0))
    query.set('size', String(params.size ?? 30))
    return apiRequest<AuditPage>(`/api/v1/iam/audit?${query.toString()}`)
  },
}
