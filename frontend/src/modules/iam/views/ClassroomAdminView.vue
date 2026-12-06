<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Lock, Plus, RefreshCw, ShieldCheck, Unlock, UserX } from 'lucide-vue-next'
import { ApiClientError } from '@/app/apiClient'
import { useI18n } from '@/app/i18n'
import { iamApi } from '../api/iamApi'
import { useAuthStore } from '../store/authStore'
import type {
  AuditPage,
  ClassroomSeat,
  ClassroomSettings,
  RoleCode,
  RoleDto,
  UserSummary,
} from '../types/iam'

const { locale, t } = useI18n()
const auth = useAuthStore()

type AdminTab = 'seats' | 'users' | 'roles' | 'audit'
const ALL_ROLES: RoleCode[] = [
  'ADMIN',
  'EXCON',
  'BLUE_COMMANDER',
  'RED_COMMANDER',
  'SUB_UNIT_OPERATOR',
  'OBSERVER',
]

const activeTab = ref<AdminTab>('seats')
const loading = ref(false)
const feedback = ref<{ type: 'ok' | 'err'; text: string } | null>(null)

const seats = ref<ClassroomSeat[]>([])
const users = ref<UserSummary[]>([])
const roles = ref<RoleDto[]>([])
const settings = ref<ClassroomSettings | null>(null)
const auditPage = ref<AuditPage | null>(null)

// Settings form
const settingsName = ref('')
const settingsQuickLogin = ref(true)

// Create user form
const showCreateUser = ref(false)
const newUsername = ref('')
const newDisplayName = ref('')
const newPassword = ref('')
const newRole = ref<RoleCode>('SUB_UNIT_OPERATOR')

// Audit filters
const auditActionFilter = ref('')
const auditUserFilter = ref('')
const auditRoleFilter = ref<RoleCode | ''>('')
const auditPageNum = ref(0)

const isAdmin = computed(() => auth.activeRole === 'ADMIN')

function showFeedback(type: 'ok' | 'err', text: string): void {
  feedback.value = { type, text }
  window.setTimeout(() => {
    if (feedback.value?.text === text) {
      feedback.value = null
    }
  }, 4000)
}

function formatUtc(iso: string | null): string {
  if (!iso) return '—'
  const d = new Date(iso)
  return d.toISOString().replace('T', ' ').slice(0, 19)
}

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const [seatList, userList, roleList, cfg, audit] = await Promise.all([
      iamApi.listSeats(),
      iamApi.listUsers(),
      iamApi.listRoles(),
      iamApi.getSettings(),
      iamApi.searchAudit({
        action: auditActionFilter.value,
        username: auditUserFilter.value,
        role: auditRoleFilter.value,
        page: auditPageNum.value,
        size: 30,
      }),
    ])
    seats.value = seatList
    users.value = userList
    roles.value = roleList
    settings.value = cfg
    settingsName.value = cfg.classroomName
    settingsQuickLogin.value = cfg.quickSeatLoginEnabled
    auditPage.value = audit
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Failed to load IAM data')
  } finally {
    loading.value = false
  }
}

async function reloadAudit(page = 0): Promise<void> {
  auditPageNum.value = page
  try {
    auditPage.value = await iamApi.searchAudit({
      action: auditActionFilter.value,
      username: auditUserFilter.value,
      role: auditRoleFilter.value,
      page,
      size: 30,
    })
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Audit query failed')
  }
}

async function saveSettings(): Promise<void> {
  if (!isAdmin.value) return
  try {
    const updated = await iamApi.updateSettings({
      classroomName: settingsName.value,
      quickSeatLoginEnabled: settingsQuickLogin.value,
    })
    settings.value = updated
    showFeedback('ok', `${t('iam.saveSettings')}: OK`)
    await reloadAudit(0)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Update failed')
  }
}

async function updateSeatRole(seat: ClassroomSeat, role: RoleCode): Promise<void> {
  try {
    const updated = await iamApi.updateSeat(seat.id, { defaultRole: role })
    replaceSeat(updated)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Seat update failed')
  }
}

async function updateSeatOob(seat: ClassroomSeat, oobRef: string): Promise<void> {
  try {
    const updated = await iamApi.updateSeat(seat.id, { assignedOobNodeRef: oobRef })
    replaceSeat(updated)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Seat update failed')
  }
}

async function toggleSeatLock(seat: ClassroomSeat): Promise<void> {
  try {
    const updated = await iamApi.updateSeat(seat.id, { locked: seat.status !== 'LOCKED' })
    replaceSeat(updated)
    await reloadAudit(0)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Lock toggle failed')
  }
}

async function kickSeat(seat: ClassroomSeat): Promise<void> {
  try {
    const res = await iamApi.kickSeat(seat.id)
    showFeedback('ok', `${seat.seatCode}: revoked ${res.revokedSessions} session(s)`)
    seats.value = await iamApi.listSeats()
    await reloadAudit(0)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Kick failed')
  }
}

function replaceSeat(updated: ClassroomSeat): void {
  const idx = seats.value.findIndex((s) => s.id === updated.id)
  if (idx !== -1) {
    seats.value[idx] = updated
  }
}

async function handleCreateUser(): Promise<void> {
  if (!isAdmin.value) return
  try {
    const created = await iamApi.createUser({
      username: newUsername.value.trim(),
      displayName: newDisplayName.value.trim(),
      password: newPassword.value,
      role: newRole.value,
    })
    users.value = [...users.value, created].sort((a, b) => a.username.localeCompare(b.username))
    newUsername.value = ''
    newDisplayName.value = ''
    newPassword.value = ''
    showCreateUser.value = false
    showFeedback('ok', `Created user ${created.username}`)
    await reloadAudit(0)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'User creation failed')
  }
}

async function toggleUserActive(user: UserSummary): Promise<void> {
  if (!isAdmin.value) return
  try {
    const updated = await iamApi.updateUser(user.id, { active: !user.active })
    const idx = users.value.findIndex((u) => u.id === updated.id)
    if (idx !== -1) users.value[idx] = updated
    await reloadAudit(0)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'User update failed')
  }
}

async function updateUserRole(user: UserSummary, role: RoleCode): Promise<void> {
  if (!isAdmin.value) return
  try {
    const updated = await iamApi.updateUser(user.id, { role })
    const idx = users.value.findIndex((u) => u.id === updated.id)
    if (idx !== -1) users.value[idx] = updated
    await reloadAudit(0)
  } catch (err) {
    showFeedback('err', err instanceof ApiClientError ? err.message : 'Role update failed')
  }
}

onMounted(() => {
  void loadAll()
})
</script>

<template>
  <div class="flex h-full flex-col bg-[#1e2024] text-[#e2e5ea]">
    <!-- Top Settings & Tabs Bar -->
    <div class="flex flex-wrap items-center justify-between gap-3 border-b border-[#32363d] bg-[#212327] px-4 py-2.5">
      <div class="flex items-center gap-1">
        <button
          v-for="tab in (['seats', 'users', 'roles', 'audit'] as AdminTab[])"
          :key="tab"
          type="button"
          class="rounded px-3 py-1.5 text-xs font-medium transition-colors"
          :class="
            activeTab === tab
              ? 'bg-[#2e3238] text-[#e2e5ea]'
              : 'text-[#9ca3af] hover:bg-[#272a2f] hover:text-[#d5d9e0]'
          "
          @click="activeTab = tab"
        >
          {{
            tab === 'seats'
              ? `${t('iam.tabSeats')} (${seats.length})`
              : tab === 'users'
                ? `${t('iam.tabUsers')} (${users.length})`
                : tab === 'roles'
                  ? `${t('iam.tabRoles')} (${roles.length})`
                  : t('iam.tabAudit')
          }}
        </button>
      </div>

      <div class="flex flex-wrap items-center gap-2">
        <template v-if="settings && isAdmin">
          <input
            v-model="settingsName"
            type="text"
            class="h-7 w-52 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea] focus:border-[#555c68] focus:outline-none"
            :placeholder="t('iam.classroomName')"
          />
          <label class="flex cursor-pointer items-center gap-1.5 text-xs text-[#a1a7b3]">
            <input
              v-model="settingsQuickLogin"
              type="checkbox"
              class="accent-[#68987b]"
            />
            <span>{{ t('iam.quickLoginToggle') }}</span>
          </label>
          <button
            type="button"
            class="h-7 rounded border border-[#3e434d] bg-[#2a2e35] px-2.5 text-xs text-[#e2e5ea] hover:bg-[#343942]"
            @click="saveSettings()"
          >
            {{ t('iam.saveSettings') }}
          </button>
        </template>

        <button
          type="button"
          class="flex h-7 items-center gap-1.5 rounded border border-[#363b43] bg-[#25282e] px-2.5 text-xs text-[#a1a7b3] hover:bg-[#2e3238] hover:text-[#e2e5ea]"
          :disabled="loading"
          @click="loadAll()"
        >
          <RefreshCw :size="12" :class="{ 'animate-spin': loading }" />
          <span>{{ t('iam.refresh') }}</span>
        </button>
      </div>
    </div>

    <!-- Feedback strip -->
    <div
      v-if="feedback"
      class="border-b px-4 py-1.5 text-xs"
      :class="
        feedback.type === 'ok'
          ? 'border-[#33463a] bg-[#212b25] text-[#9fc5ae]'
          : 'border-[#5c3d3f] bg-[#2c2224] text-[#d6a2a2]'
      "
    >
      {{ feedback.text }}
    </div>

    <!-- Content Area -->
    <div class="min-h-0 flex-1 overflow-auto p-4">
      <!-- TAB 1: CLASSROOM SEATS -->
      <div v-if="activeTab === 'seats'" class="overflow-x-auto rounded border border-[#32363d]">
        <table class="w-full border-collapse text-left text-xs">
          <thead class="border-b border-[#32363d] bg-[#23262b] text-[11px] uppercase text-[#8c93a0]">
            <tr>
              <th class="px-3 py-2 font-medium">{{ t('iam.seatCode') }}</th>
              <th class="px-3 py-2 font-medium">{{ t('iam.seatLabel') }}</th>
              <th class="px-3 py-2 font-medium">{{ t('iam.seatRole') }}</th>
              <th class="px-3 py-2 font-medium">{{ t('iam.seatUser') }}</th>
              <th class="px-3 py-2 font-medium">{{ t('iam.seatOob') }}</th>
              <th class="px-3 py-2 font-medium">{{ t('iam.seatStatus') }}</th>
              <th class="px-3 py-2 font-medium text-right">{{ t('iam.seatActions') }}</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#2a2d33]">
            <tr
              v-for="seat in seats"
              :key="seat.id"
              class="transition-colors hover:bg-[#24272d]"
            >
              <td class="px-3 py-2 font-mono font-medium text-[#e2e5ea]">{{ seat.seatCode }}</td>
              <td class="px-3 py-2 text-[#d5d9e0]">{{ seat.label }}</td>
              <td class="px-3 py-2">
                <select
                  :value="seat.defaultRole"
                  class="rounded border border-[#363b43] bg-[#1b1c1f] px-2 py-1 text-xs text-[#d5d9e0] focus:outline-none"
                  @change="updateSeatRole(seat, ($event.target as HTMLSelectElement).value as RoleCode)"
                >
                  <option v-for="r in ALL_ROLES" :key="r" :value="r">
                    {{ t(`role.${r}`) }}
                  </option>
                </select>
              </td>
              <td class="px-3 py-2 font-mono text-[11px] text-[#a1a7b3]">
                {{ seat.assignedUsername ?? '—' }}
              </td>
              <td class="px-3 py-2">
                <input
                  type="text"
                  :value="seat.assignedOobNodeRef ?? ''"
                  placeholder="—"
                  class="w-36 rounded border border-[#32363d] bg-[#1b1c1f] px-2 py-1 font-mono text-[11px] text-[#d5d9e0] focus:border-[#555c68] focus:outline-none"
                  @change="updateSeatOob(seat, ($event.target as HTMLInputElement).value)"
                />
              </td>
              <td class="px-3 py-2">
                <span class="inline-flex items-center gap-1.5 font-mono text-[11px]">
                  <span
                    class="h-1.5 w-1.5 rounded-full"
                    :class="
                      seat.status === 'ONLINE'
                        ? 'bg-[#68987b]'
                        : seat.status === 'LOCKED'
                          ? 'bg-[#a86565]'
                          : 'bg-[#666d7a]'
                    "
                  />
                  <span>{{ seat.status }}</span>
                  <span v-if="seat.lastIp" class="text-[#707784]">({{ seat.lastIp }})</span>
                </span>
              </td>
              <td class="px-3 py-2 text-right">
                <div class="inline-flex items-center gap-1">
                  <button
                    type="button"
                    class="inline-flex items-center gap-1 rounded border border-[#363b43] bg-[#25282e] px-2 py-1 text-[11px] text-[#c4c9d1] hover:bg-[#30343c]"
                    :title="seat.status === 'LOCKED' ? t('iam.unlock') : t('iam.lock')"
                    @click="toggleSeatLock(seat)"
                  >
                    <Unlock v-if="seat.status === 'LOCKED'" :size="11" />
                    <Lock v-else :size="11" />
                    <span>{{ seat.status === 'LOCKED' ? t('iam.unlock') : t('iam.lock') }}</span>
                  </button>
                  <button
                    v-if="seat.activeSessionCount > 0"
                    type="button"
                    class="inline-flex items-center gap-1 rounded border border-[#4f393b] bg-[#2a2123] px-2 py-1 text-[11px] text-[#d6a2a2] hover:bg-[#382a2c]"
                    @click="kickSeat(seat)"
                  >
                    <UserX :size="11" />
                    <span>{{ t('iam.kick') }}</span>
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- TAB 2: USERS -->
      <div v-else-if="activeTab === 'users'" class="space-y-3">
        <div v-if="isAdmin" class="flex justify-end">
          <button
            type="button"
            class="inline-flex items-center gap-1.5 rounded border border-[#3e434d] bg-[#2a2e35] px-3 py-1.5 text-xs text-[#e2e5ea] hover:bg-[#343942]"
            @click="showCreateUser = !showCreateUser"
          >
            <Plus :size="13" />
            <span>{{ t('iam.createUser') }}</span>
          </button>
        </div>

        <form
          v-if="showCreateUser && isAdmin"
          class="grid grid-cols-1 gap-2.5 rounded border border-[#3a3f47] bg-[#23262b] p-3 sm:grid-cols-5"
          @submit.prevent="handleCreateUser"
        >
          <input
            v-model="newUsername"
            required
            minlength="3"
            :placeholder="t('login.username')"
            class="rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 py-1.5 text-xs text-[#e2e5ea] focus:outline-none"
          />
          <input
            v-model="newDisplayName"
            required
            :placeholder="t('iam.displayName')"
            class="rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 py-1.5 text-xs text-[#e2e5ea] focus:outline-none"
          />
          <input
            v-model="newPassword"
            type="password"
            required
            minlength="6"
            :placeholder="t('login.password')"
            class="rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 py-1.5 text-xs text-[#e2e5ea] focus:outline-none"
          />
          <select
            v-model="newRole"
            class="rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 py-1.5 text-xs text-[#e2e5ea] focus:outline-none"
          >
            <option v-for="r in ALL_ROLES" :key="r" :value="r">{{ t(`role.${r}`) }}</option>
          </select>
          <div class="flex gap-1.5">
            <button
              type="submit"
              class="flex-1 rounded border border-[#454b56] bg-[#30343c] px-2.5 py-1.5 text-xs text-[#e2e5ea] hover:bg-[#3a3f49]"
            >
              {{ t('iam.save') }}
            </button>
            <button
              type="button"
              class="rounded border border-[#363b43] bg-[#23262b] px-2.5 py-1.5 text-xs text-[#9ca3af] hover:bg-[#2d3138]"
              @click="showCreateUser = false"
            >
              {{ t('iam.cancel') }}
            </button>
          </div>
        </form>

        <div class="overflow-x-auto rounded border border-[#32363d]">
          <table class="w-full border-collapse text-left text-xs">
            <thead class="border-b border-[#32363d] bg-[#23262b] text-[11px] uppercase text-[#8c93a0]">
              <tr>
                <th class="px-3 py-2 font-medium">{{ t('login.username') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.displayName') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.seatRole') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.seatStatus') }}</th>
                <th v-if="isAdmin" class="px-3 py-2 text-right font-medium">{{ t('iam.seatActions') }}</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#2a2d33]">
              <tr v-for="u in users" :key="u.id" class="hover:bg-[#24272d]">
                <td class="px-3 py-2 font-mono text-[#e2e5ea]">{{ u.username }}</td>
                <td class="px-3 py-2 text-[#d5d9e0]">{{ u.displayName }}</td>
                <td class="px-3 py-2">
                  <select
                    v-if="isAdmin"
                    :value="u.role"
                    class="rounded border border-[#363b43] bg-[#1b1c1f] px-2 py-1 text-xs text-[#d5d9e0]"
                    @change="updateUserRole(u, ($event.target as HTMLSelectElement).value as RoleCode)"
                  >
                    <option v-for="r in ALL_ROLES" :key="r" :value="r">{{ t(`role.${r}`) }}</option>
                  </select>
                  <span v-else>{{ t(`role.${u.role}`) }}</span>
                </td>
                <td class="px-3 py-2 font-mono text-[11px]">
                  <span :class="u.active ? 'text-[#8eb89e]' : 'text-[#c98b8b]'">
                    {{ u.active ? t('iam.active') : t('iam.disabled') }}
                  </span>
                </td>
                <td v-if="isAdmin" class="px-3 py-2 text-right">
                  <button
                    type="button"
                    :disabled="u.id === auth.actor?.userId"
                    class="rounded border border-[#363b43] bg-[#25282e] px-2.5 py-1 text-[11px] text-[#c4c9d1] hover:bg-[#30343c] disabled:opacity-40"
                    @click="toggleUserActive(u)"
                  >
                    {{ u.active ? t('iam.disable') : t('iam.enable') }}
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- TAB 3: ROLES -->
      <div v-else-if="activeTab === 'roles'" class="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-3">
        <div
          v-for="role in roles"
          :key="role.code"
          class="rounded border border-[#32363d] bg-[#23262b] p-4"
        >
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2">
              <ShieldCheck :size="15" class="text-[#a1a7b3]" />
              <span class="text-xs font-semibold text-[#e2e5ea]">
                {{ locale === 'uk' ? role.nameUk : role.nameEn }}
              </span>
            </div>
            <span class="font-mono text-[10px] text-[#7c8390]">{{ role.code }}</span>
          </div>
          <p class="mt-2 text-xs leading-relaxed text-[#9ca3af]">
            {{ locale === 'uk' ? role.descriptionUk : role.descriptionEn }}
          </p>
          <div class="mt-3 flex flex-wrap gap-1">
            <span
              v-for="perm in role.permissions"
              :key="perm"
              class="rounded border border-[#32363d] bg-[#1c1e22] px-1.5 py-0.5 font-mono text-[10px] text-[#9ca3af]"
            >
              {{ perm }}
            </span>
          </div>
        </div>
      </div>

      <!-- TAB 4: AUDIT LOG -->
      <div v-else class="space-y-3">
        <div class="flex flex-wrap items-center gap-2">
          <input
            v-model="auditActionFilter"
            type="text"
            :placeholder="t('iam.filterAction')"
            class="h-7 w-52 rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
            @keyup.enter="reloadAudit(0)"
          />
          <input
            v-model="auditUserFilter"
            type="text"
            :placeholder="t('iam.filterUser')"
            class="h-7 w-40 rounded border border-[#363b43] bg-[#1b1c1f] px-2.5 text-xs text-[#e2e5ea] focus:outline-none"
            @keyup.enter="reloadAudit(0)"
          />
          <select
            v-model="auditRoleFilter"
            class="h-7 rounded border border-[#363b43] bg-[#1b1c1f] px-2 text-xs text-[#e2e5ea]"
            @change="reloadAudit(0)"
          >
            <option value="">{{ t('iam.allRoles') }}</option>
            <option v-for="r in ALL_ROLES" :key="r" :value="r">{{ t(`role.${r}`) }}</option>
          </select>
          <button
            type="button"
            class="h-7 rounded border border-[#3e434d] bg-[#2a2e35] px-3 text-xs text-[#e2e5ea] hover:bg-[#343942]"
            @click="reloadAudit(0)"
          >
            {{ t('iam.refresh') }}
          </button>
        </div>

        <div class="overflow-x-auto rounded border border-[#32363d]">
          <table class="w-full border-collapse text-left text-xs">
            <thead class="border-b border-[#32363d] bg-[#23262b] text-[11px] uppercase text-[#8c93a0]">
              <tr>
                <th class="px-3 py-2 font-medium">{{ t('iam.auditTime') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.auditActor') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.seatRole') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.auditAction') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.auditTarget') }}</th>
                <th class="px-3 py-2 font-medium">{{ t('iam.auditIp') }}</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#2a2d33]">
              <tr v-if="!auditPage || auditPage.items.length === 0">
                <td colspan="6" class="px-3 py-6 text-center text-[#7c8390]">
                  {{ t('iam.noRecords') }}
                </td>
              </tr>
              <tr v-for="entry in auditPage?.items ?? []" :key="entry.id" class="hover:bg-[#24272d]">
                <td class="px-3 py-1.5 font-mono text-[11px] text-[#9ca3af]">
                  {{ formatUtc(entry.occurredAt) }}
                </td>
                <td class="px-3 py-1.5 font-mono text-[#e2e5ea]">
                  {{ entry.actorUsername }}
                  <span v-if="entry.seatCode" class="text-[#707784]">({{ entry.seatCode }})</span>
                </td>
                <td class="px-3 py-1.5 text-[11px] text-[#a1a7b3]">
                  {{ t(`role.${entry.actorRole}`) }}
                </td>
                <td class="px-3 py-1.5 font-mono text-[11px] text-[#d5d9e0]">
                  {{ entry.action }}
                </td>
                <td class="px-3 py-1.5 font-mono text-[11px] text-[#9ca3af]">
                  {{ entry.targetType ? `${entry.targetType}:${entry.targetId ?? ''}` : '—' }}
                </td>
                <td class="px-3 py-1.5 font-mono text-[11px] text-[#7c8390]">
                  {{ entry.ipAddress ?? '—' }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
</template>
