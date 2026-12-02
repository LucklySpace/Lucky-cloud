import { request, secureRequest } from '@/utils/http'
import type { PageQuery, PageResult } from '@/types/common'

export type AdminRecord = Record<string, unknown>
export type AdminQuery = PageQuery & Record<string, unknown>
export type LookupOption = { value: string | number | boolean; label: string }

function page<T extends AdminRecord = AdminRecord>(url: string, data: AdminQuery) {
  return secureRequest<PageResult<T>>({ url, method: 'post', data })
}

function silentPage<T extends AdminRecord = AdminRecord>(url: string, data: AdminQuery) {
  return secureRequest<PageResult<T>>({ url, method: 'post', data, silentError: true })
}

function get<T = AdminRecord>(url: string) {
  return request<T>({ url, method: 'get' })
}

function silentGet<T = AdminRecord>(url: string) {
  return request<T>({ url, method: 'get', silentError: true })
}

function save<T = AdminRecord>(url: string, data: AdminRecord) {
  return secureRequest<T>({ url, method: 'put', data })
}

function post<T = AdminRecord>(url: string, data: AdminRecord) {
  return secureRequest<T>({ url, method: 'post', data })
}

function silentPost<T = AdminRecord>(url: string, data: AdminRecord) {
  return secureRequest<T>({ url, method: 'post', data, silentError: true })
}

function remove(url: string) {
  return request<boolean>({ url, method: 'delete' })
}

function batchRemove(url: string, ids: Array<string | number>) {
  return secureRequest<boolean>({ url, method: 'post', data: { ids } })
}

function buildQuery(params: Record<string, unknown>) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value))
    }
  })
  const text = search.toString()
  return text ? `?${text}` : ''
}

export interface DashboardOverview {
  totalUsers: number
  totalGroups: number
  todayDau: number
  privateMessages: number
  groupMessages: number
  totalMessages: number
  todayPrivateMessages: number
  todayGroupMessages: number
  todayMessages: number
  sessions: number
  ossFiles: number
  todayUploads: number
  storageBytes: number
  stickers: number
  systemNotices: number
  pendingFriendRequests: number
  pendingGroupRequests: number
  pendingReviews: number
  highRiskReviews: number
  activeUserBans: number
  riskRules: number
  pushPendingTasks: number
  pushFailedTasks: number
  pushTodaySent: number
  pushTodayFailed: number
  releaseApps: number
  publishedReleases: number
  releaseAssets: number
  i18nLocales: number
  i18nNamespaces: number
  i18nPendingReviews: number
  leafSegments: number
  serviceCount: number
  serviceInstances: number
  connectNodes: number
  liveConnections: number
}

export interface AnalyticsOverview {
  dau: number
  messageTotal: number
  privateMessages: number
  groupMessages: number
  groupGrowth: number
  activeGroups: number
  fileUploads: number
}

export interface MonitorOverview {
  serviceCount: number
  instanceCount: number
  connectNodes: number
  connections: number
}

export interface ServiceInstanceInfo {
  host: string
  port: number
  secure: boolean
  status: string
  connections: number | null
  enabled: boolean
  weight: number
  clusterName: string
  ephemeral: boolean
  metadata: Record<string, string>
}

export interface ServiceHealth {
  service: string
  instanceCount: number
  connections: number
  status: string
  instances: ServiceInstanceInfo[]
}

export interface RiskSnapshot {
  version: number
  loadedAtEpochMillis: number
  rateRuleCount: number
  featureRuleCount: number
  ipRuleCount: number
  profileCount: number
  punishmentCount: number
}

export interface RiskDashboard {
  decisionTotal: number
  interceptedTotal: number
  interceptionRate: number
  pendingCaseTotal: number
  pendingAppealTotal: number
  decisionP95Micros: number
  trend: Array<{ bucket: string; allowed: number; reviewed: number; rejected: number }>
  scenes: Array<{ scene: string; total: number; intercepted: number }>
  generatedAt: string
}

function withRiskTags(data: AdminRecord) {
  const value = data.riskTags
  if (typeof value !== 'string') return data
  return { ...data, riskTags: value.split(',').map((item) => item.trim()).filter(Boolean) }
}

function withEditableRiskTags(data: AdminRecord) {
  const value = data.riskTags
  return Array.isArray(value) ? { ...data, riskTags: value.join(',') } : data
}

async function riskTagPage(url: string, data: AdminQuery) {
  const result = await page(url, data)
  const records = result.records.map(withEditableRiskTags)
  return { ...result, records, list: records }
}

export interface ServiceInstanceKey {
  service: string
  host: string
  port: number
}

export const imAdminApi = {
  dashboard: {
    overview: () => get<DashboardOverview>('/api/v1/im-admin/dashboard/overview')
  },
  monitor: {
    overview: () => get<MonitorOverview>('/api/v1/im-admin/monitor/overview'),
    services: () => get<ServiceHealth[]>('/api/v1/im-admin/monitor/services'),
    instances: (data: PageQuery & { service: string }) =>
      page<ServiceInstanceInfo>('/api/v1/im-admin/monitor/instances/page', data),
    setEnabled: (data: ServiceInstanceKey & { enabled: boolean }) =>
      save<ServiceHealth>('/api/v1/im-admin/monitor/instances/enabled', data),
    deregister: (data: ServiceInstanceKey) =>
      secureRequest<boolean>({ url: '/api/v1/im-admin/monitor/instances', method: 'delete', data })
  },
  user: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/users/page', data),
    options: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/users/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    names: (ids: Array<string | number>) => post<LookupOption[]>('/api/v1/im-admin/users/names', { ids }),
    detail: (userId: string | number) => get(`/api/v1/im-admin/users/${userId}`),
    profile: (userId: string | number) => get(`/api/v1/im-admin/users/${userId}/profile`),
    update: (data: AdminRecord) => save('/api/v1/im-admin/users', data),
    status: (data: AdminRecord) => save('/api/v1/im-admin/users/status', data),
    remove: (userId: string | number) => remove(`/api/v1/im-admin/users/${userId}`),
    updateProfile: (data: AdminRecord) => save('/api/v1/im-admin/users/profile', data),
    tokens: (data: AdminQuery) => page('/api/v1/im-admin/users/tokens/page', data),
    revokeToken: (data: AdminRecord) => save('/api/v1/im-admin/users/tokens/revoke', data)
  },
  group: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/groups/page', data),
    options: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/groups/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    detail: (groupId: string | number) => get(`/api/v1/im-admin/groups/${groupId}`),
    update: (data: AdminRecord) => save('/api/v1/im-admin/groups', data),
    status: (data: AdminRecord) => save('/api/v1/im-admin/groups/status', data),
    profile: (data: AdminRecord) => save('/api/v1/im-admin/groups/profile', data),
    members: (data: AdminQuery) => page('/api/v1/im-admin/groups/members/page', data),
    memberSave: (data: AdminRecord) => save('/api/v1/im-admin/groups/members', data),
    memberStatus: (data: AdminRecord) => save('/api/v1/im-admin/groups/members/status', data),
    requests: (data: AdminQuery) => page('/api/v1/im-admin/groups/requests/page', data),
    handleRequest: (data: AdminRecord) => save('/api/v1/im-admin/groups/requests/handle', data),
    notices: (data: AdminQuery) => page('/api/v1/im-admin/groups/notices/page', data),
    noticeSave: (data: AdminRecord) => save('/api/v1/im-admin/groups/notices', data),
    noticeRemove: (id: string | number) => remove(`/api/v1/im-admin/groups/notices/${id}`),
    noticeBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/groups/notices/batch-delete', ids),
    forbids: (data: AdminQuery) => page('/api/v1/im-admin/groups/forbids/page', data),
    forbidSave: (data: AdminRecord) => save('/api/v1/im-admin/groups/forbids', data),
    forbidRemove: (id: string | number) => remove(`/api/v1/im-admin/groups/forbids/${id}`),
    forbidBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/groups/forbids/batch-delete', ids),
    memberLogs: (data: AdminQuery) => page('/api/v1/im-admin/groups/member-logs/page', data),
    memberLogBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/groups/member-logs/batch-delete', ids),
    memberPolicies: (data: AdminQuery) => page('/api/v1/im-admin/groups/member-policies/page', data),
    memberPolicySave: (data: AdminRecord) => save('/api/v1/im-admin/groups/member-policies', data),
    memberPolicyRemove: (id: string | number) => remove(`/api/v1/im-admin/groups/member-policies/${id}`),
    memberPolicyBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/groups/member-policies/batch-delete', ids)
  },
  security: {
    devices: (data: AdminQuery) => page('/api/v1/im-admin/security/devices/page', data),
    deviceStatus: (data: AdminRecord) => save('/api/v1/im-admin/security/devices/status', data),
    deviceRemove: (id: string | number) => remove(`/api/v1/im-admin/security/devices/${id}`),
    deviceBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/security/devices/batch-delete', ids),
    blacklist: (data: AdminQuery) => page('/api/v1/im-admin/security/blacklist/page', data),
    blacklistSave: (data: AdminRecord) => save('/api/v1/im-admin/security/blacklist', data),
    blacklistRemove: (id: string | number) => remove(`/api/v1/im-admin/security/blacklist/${id}`),
    blacklistBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/security/blacklist/batch-delete', ids)
  },
  message: {
    privatePage: (data: AdminQuery) => page('/api/v1/im-admin/messages/private/page', data),
    removePrivate: (messageId: string | number) => remove(`/api/v1/im-admin/messages/private/${messageId}`),
    batchRemovePrivate: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/messages/private/batch-delete', ids),
    groupPage: (data: AdminQuery) => page('/api/v1/im-admin/messages/group/page', data),
    removeGroup: (messageId: string | number) => remove(`/api/v1/im-admin/messages/group/${messageId}`),
    batchRemoveGroup: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/messages/group/batch-delete', ids),
    sessions: (data: AdminQuery) => page('/api/v1/im-admin/messages/sessions/page', data),
    removeSession: (sessionId: string | number) => remove(`/api/v1/im-admin/messages/sessions/${sessionId}`),
    batchRemoveSessions: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/messages/sessions/batch-delete', ids),
    offline: (data: AdminQuery) => page('/api/v1/im-admin/messages/offline/page', data),
    removeOffline: (id: string | number) => remove(`/api/v1/im-admin/messages/offline/${id}`),
    batchRemoveOffline: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/messages/offline/batch-delete', ids),
    outbox: (data: AdminQuery) => page('/api/v1/im-admin/messages/outbox/page', data),
    removeOutbox: (id: string | number) => remove(`/api/v1/im-admin/messages/outbox/${id}`),
    batchRemoveOutbox: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/messages/outbox/batch-delete', ids)
  },
  relationship: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/relationships/page', data),
    update: (data: AdminRecord) => save('/api/v1/im-admin/relationships', data),
    remove: (id: string | number) => remove(`/api/v1/im-admin/relationships/${id}`),
    batchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/relationships/batch-delete', ids),
    requests: (data: AdminQuery) => page('/api/v1/im-admin/relationships/requests/page', data),
    handleRequest: (data: AdminRecord) => save('/api/v1/im-admin/relationships/requests/handle', data),
    removeRequest: (id: string | number) => remove(`/api/v1/im-admin/relationships/requests/${id}`),
    batchRemoveRequests: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/relationships/requests/batch-delete', ids)
  },
  notice: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/notices/page', data),
    update: (data: AdminRecord) => save('/api/v1/im-admin/notices', data),
    status: (data: AdminRecord) => save('/api/v1/im-admin/notices/status', data),
    remove: (id: string | number) => remove(`/api/v1/im-admin/notices/${id}`),
    batchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/notices/batch-delete', ids),
    receipts: (data: AdminQuery) => page('/api/v1/im-admin/notices/receipts/page', data),
    receiptBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/notices/receipts/batch-delete', ids),
    systemMessages: (data: AdminQuery) => page('/api/v1/im-admin/notices/system-messages/page', data),
    systemMessageSave: (data: AdminRecord) => save('/api/v1/im-admin/notices/system-messages', data),
    systemMessageRemove: (id: string | number) => remove(`/api/v1/im-admin/notices/system-messages/${id}`),
    systemMessageBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/notices/system-messages/batch-delete', ids)
  },
  sticker: {
    packs: (data: AdminQuery) => page('/api/v1/im-admin/stickers/packs/page', data),
    packOptions: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/stickers/packs/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    packSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/packs', data),
    packRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/packs/${id}`),
    packBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/stickers/packs/batch-delete', ids),
    items: (data: AdminQuery) => page('/api/v1/im-admin/stickers/items/page', data),
    itemSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/items', data),
    itemRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/items/${id}`),
    itemBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/stickers/items/batch-delete', ids),
    userItems: (data: AdminQuery) => page('/api/v1/im-admin/stickers/user/items/page', data),
    userItemSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/user/items', data),
    userItemRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/user/items/${id}`),
    userItemBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/stickers/user/items/batch-delete', ids),
    userPacks: (data: AdminQuery) => page('/api/v1/im-admin/stickers/user/packs/page', data),
    userPackSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/user/packs', data),
    userPackRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/user/packs/${id}`),
    userPackBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/stickers/user/packs/batch-delete', ids)
  },
  sensitive: {
    words: (data: AdminQuery) => page('/api/v1/im-admin/sensitive-words/words/page', data),
    wordSave: (data: AdminRecord) => save('/api/v1/im-admin/sensitive-words/words', data),
    wordRemove: (id: string | number) => remove(`/api/v1/im-admin/sensitive-words/words/${id}`),
    types: (data: AdminQuery) => page('/api/v1/im-admin/sensitive-words/types/page', data),
    typeSave: (data: AdminRecord) => save('/api/v1/im-admin/sensitive-words/types', data),
    typeRemove: (id: string | number) => remove(`/api/v1/im-admin/sensitive-words/types/${id}`),
    importWords: (data: AdminRecord) => post<number>('/api/v1/im-admin/sensitive-words/words/import', data)
  },
  call: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/calls/page', data),
    participants: (data: AdminQuery) => page('/api/v1/im-admin/calls/participants/page', data),
    remove: (id: string | number) => remove(`/api/v1/im-admin/calls/${id}`),
    batchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/calls/batch-delete', ids),
    removeParticipant: (id: string | number) => remove(`/api/v1/im-admin/calls/participants/${id}`),
    batchRemoveParticipants: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/calls/participants/batch-delete', ids)
  },
  livekit: {
    rooms: (data: AdminQuery) => page('/api/v1/im-admin/livekit/rooms/page', data),
    roomSave: (data: AdminRecord) => save('/api/v1/im-admin/livekit/rooms', data),
    roomRemove: (id: string | number) => remove(`/api/v1/im-admin/livekit/rooms/${id}`),
    roomBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/livekit/rooms/batch-delete', ids)
  },
  risk: {
    dashboard: () => get<RiskDashboard>('/api/v1/im-admin/risk/dashboard'),
    events: (data: AdminQuery) => page('/api/v1/im-admin/risk/events/page', data),
    snapshot: () => get<RiskSnapshot>('/api/v1/im-admin/risk/runtime/snapshot'),
    reload: () => post<RiskSnapshot>('/api/v1/im-admin/risk/runtime/reload', {}),
    simulate: (data: AdminRecord) => post('/api/v1/im-admin/risk/simulate', data),
    loginRules: (data: AdminQuery) => page('/api/v1/im-admin/risk/login-rules/page', data),
    loginRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/login-rules', data),
    loginRuleRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/login-rules/${id}`),
    loginRuleBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/risk/login-rules/batch-delete', ids),
    rateLimitRules: (data: AdminQuery) => page('/api/v1/im-admin/risk/rate-limit-rules/page', data),
    rateLimitRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/rate-limit-rules', data),
    rateLimitRuleRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/rate-limit-rules/${id}`),
    rateLimitRuleBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/risk/rate-limit-rules/batch-delete', ids),
    ipRules: (data: AdminQuery) => page('/api/v1/im-admin/risk/ip-rules/page', data),
    ipRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/ip-rules', data),
    ipRuleRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/ip-rules/${id}`),
    ipRuleBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/risk/ip-rules/batch-delete', ids),
    userBans: (data: AdminQuery) => page('/api/v1/im-admin/risk/user-bans/page', data),
    userBanSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/user-bans', data),
    userBanRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/user-bans/${id}`),
    userBanBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/risk/user-bans/batch-delete', ids),
    profiles: (data: AdminQuery) => riskTagPage('/api/v1/im-admin/risk/profiles/page', data),
    associations: (data: AdminQuery) => page('/api/v1/im-admin/risk/associations/page', data),
    profileSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/profiles', withRiskTags(data)),
    featureRules: (data: AdminQuery) => riskTagPage('/api/v1/im-admin/risk/feature-rules/page', data),
    featureRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/feature-rules', withRiskTags(data)),
    punishments: (data: AdminQuery) => page('/api/v1/im-admin/risk/punishments/page', data),
    punishmentSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/punishments', data),
    cases: (data: AdminQuery) => page('/api/v1/im-admin/risk/cases/page', data),
    caseHandle: (data: AdminRecord) => save('/api/v1/im-admin/risk/cases/handle', data),
    reports: (data: AdminQuery) => page('/api/v1/im-admin/risk/reports/page', data),
    evidence: (reportId: string | number) => get(`/api/v1/im-admin/risk/reports/${reportId}/evidence`),
    appeals: (data: AdminQuery) => page('/api/v1/im-admin/risk/appeals/page', data),
    appealReview: (data: AdminRecord) => save('/api/v1/im-admin/risk/appeals/review', data)
  },
  review: {
    tasks: (data: AdminQuery) => page('/api/v1/im-admin/review/tasks/page', data),
    taskSave: (data: AdminRecord) => save('/api/v1/im-admin/review/tasks', data),
    taskRemove: (id: string | number) => remove(`/api/v1/im-admin/review/tasks/${id}`),
    taskBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/review/tasks/batch-delete', ids)
  },
  analytics: {
    overview: () => get<AnalyticsOverview>('/api/v1/im-admin/analytics/overview'),
    daily: (data: AdminQuery) => page('/api/v1/im-admin/analytics/daily/page', data)
  },
  oss: {
    files: (data: AdminQuery) => page('/api/v1/im-admin/oss/files/page', data),
    uploads: (data: AdminQuery) => page('/api/v1/im-admin/oss/uploads/unfinished/page', data),
    images: (data: AdminQuery) => page('/api/v1/im-admin/oss/images/page', data),
    fileDetail: (id: string | number) => get(`/api/v1/im-admin/oss/files/${id}`),
    imageDetail: (id: string | number) => get(`/api/v1/im-admin/oss/images/${id}`),
    bucketStats: () => get<AdminRecord[]>('/api/v1/im-admin/oss/stats/buckets'),
    finishFile: (id: string | number) => request<boolean>({ url: `/api/v1/im-admin/oss/files/${id}/finish`, method: 'put' }),
    removeFile: (id: string | number) => remove(`/api/v1/im-admin/oss/files/${id}`),
    batchRemoveFiles: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/oss/files/batch-delete', ids),
    removeImage: (id: string | number) => remove(`/api/v1/im-admin/oss/images/${id}`),
    batchRemoveImages: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/oss/images/batch-delete', ids)
  },
  quartz: {
    tasks: (data: AdminQuery) => page('/api/v1/im-admin/quartz/tasks/page', data),
    taskDetail: (id: string | number) => get(`/api/v1/im-admin/quartz/tasks/${id}`),
    addTask: (data: AdminRecord) => post('/api/v1/im-admin/quartz/tasks', data),
    updateTask: (data: AdminRecord) => save('/api/v1/im-admin/quartz/tasks', data),
    removeTask: (id: string | number) => remove(`/api/v1/im-admin/quartz/tasks/${id}`),
    startTask: (id: string | number) => post(`/api/v1/im-admin/quartz/tasks/${id}/start`, {}),
    stopTask: (id: string | number) => post(`/api/v1/im-admin/quartz/tasks/${id}/stop`, {}),
    pauseTask: (id: string | number) => post(`/api/v1/im-admin/quartz/tasks/${id}/pause`, {}),
    resumeTask: (id: string | number) => post(`/api/v1/im-admin/quartz/tasks/${id}/resume`, {}),
    triggerTask: (id: string | number, params?: string) =>
      post(`/api/v1/im-admin/quartz/tasks/${id}/trigger`, params ? { params } : {}),
    previewTriggers: (data: AdminRecord, count = 5) => post<string[]>(`/api/v1/im-admin/quartz/tasks/preview-triggers?count=${count}`, data),
    executors: () => get<AdminRecord[]>('/api/v1/im-admin/quartz/executors'),
    dashboard: (days = 7) => get<AdminRecord>(`/api/v1/im-admin/quartz/dashboard?days=${days}`),
    logs: (data: AdminQuery) => page('/api/v1/im-admin/quartz/logs/page', data)
  },
  logging: {
    logs: (data: AdminQuery) => silentPage('/api/v1/im-admin/logging/logs/page', data),
    detail: (id: string | number) => get<AdminRecord>(`/api/v1/im-admin/logging/logs/${id}`),
    trace: (data: AdminQuery) => silentPost<AdminRecord>('/api/v1/im-admin/logging/traces', data),
    overview: (data: AdminQuery) => silentPost<AdminRecord>('/api/v1/im-admin/logging/overview', data),
    histogram: (data: AdminQuery, interval = 'hour') =>
      silentPost<AdminRecord[]>(`/api/v1/im-admin/logging/logs/histogram?interval=${encodeURIComponent(interval)}`, data),
    services: (env?: string) =>
      silentGet<string[]>(`/api/v1/im-admin/logging/logs/services${env ? `?env=${encodeURIComponent(env)}` : ''}`),
    batchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/logging/logs/batch-delete', ids),
    cleanup: (data: AdminRecord) => post<AdminRecord>('/api/v1/im-admin/logging/logs/cleanup', data)
  },
  leaf: {
    segments: (data: AdminQuery) => page('/api/v1/im-admin/leaf/segments/page', data),
    detail: (id: string | number) => get(`/api/v1/im-admin/leaf/segments/${id}`),
    save: (data: AdminRecord) => save('/api/v1/im-admin/leaf/segments', data),
    reset: (data: AdminRecord) => save('/api/v1/im-admin/leaf/segments/reset', data),
    remove: (id: string | number) => remove(`/api/v1/im-admin/leaf/segments/${id}`),
    bizKeys: () => get<AdminRecord[]>('/api/v1/im-admin/leaf/biz-keys')
  },
  release: {
    apps: (data: AdminQuery) => page('/api/v1/im-admin/releases/apps/page', data),
    appOptions: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/releases/apps/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    appDetail: (id: string | number) => get(`/api/v1/im-admin/releases/apps/${id}`),
    appSave: (data: AdminRecord) => save('/api/v1/im-admin/releases/apps', data),
    versions: (data: AdminQuery) => page('/api/v1/im-admin/releases/versions/page', data),
    versionDetail: (id: string | number) => get(`/api/v1/im-admin/releases/versions/${id}`),
    versionSave: (data: AdminRecord) => save('/api/v1/im-admin/releases/versions', data),
    versionStatus: (data: AdminRecord) => save('/api/v1/im-admin/releases/versions/status', data),
    assets: (data: AdminQuery) => page('/api/v1/im-admin/releases/assets/page', data),
    assetDetail: (id: string | number) => get(`/api/v1/im-admin/releases/assets/${id}`),
    assetSave: (data: AdminRecord) => save('/api/v1/im-admin/releases/assets', data),
    assetStatus: (data: AdminRecord) => save('/api/v1/im-admin/releases/assets/status', data),
    assetRemove: (id: string | number) => remove(`/api/v1/im-admin/releases/assets/${id}`),
    uploadAsset: (data: FormData) =>
      request<AdminRecord>({ url: '/api/v1/im-admin/releases/assets/upload', method: 'post', data }),
    latestJson: (appCode: string, channel = 'stable') =>
      get<AdminRecord>(`/api/v1/im-admin/releases/tauri/${encodeURIComponent(appCode)}/latest.json${buildQuery({ channel })}`),
    latest: (appCode: string, options: { channel?: string; platform?: string; arch?: string; packageType?: string } = {}) =>
      get<AdminRecord>(
        `/api/v1/im-admin/releases/public/${encodeURIComponent(appCode)}/latest${buildQuery({
          channel: options.channel || 'stable',
          platform: options.platform,
          arch: options.arch,
          packageType: options.packageType
        })}`
      ),
    tauriUpdate: (appCode: string, target: string, arch: string, currentVersion: string, channel = 'stable') =>
      get<AdminRecord>(`/api/v1/im-admin/releases/tauri/${encodeURIComponent(appCode)}/${encodeURIComponent(target)}/${encodeURIComponent(arch)}/${encodeURIComponent(currentVersion)}${buildQuery({ channel })}`)
  },
  i18n: {
    languages: (data: AdminQuery) => page('/api/v1/im-admin/i18n/languages/page', data),
    languageOptions: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/i18n/languages/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    languageSave: (data: AdminRecord) => save('/api/v1/im-admin/i18n/languages', data),
    languageStatus: (data: AdminRecord) => save('/api/v1/im-admin/i18n/languages/status', data),
    namespaces: (data: AdminQuery) => page('/api/v1/im-admin/i18n/namespaces/page', data),
    namespaceOptions: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/i18n/namespaces/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    namespaceSave: (data: AdminRecord) => save('/api/v1/im-admin/i18n/namespaces', data),
    namespaceStatus: (data: AdminRecord) => save('/api/v1/im-admin/i18n/namespaces/status', data),
    messages: (data: AdminQuery) => page('/api/v1/im-admin/i18n/messages/page', data),
    messageSave: (data: AdminRecord) => save('/api/v1/im-admin/i18n/messages', data),
    messageReview: (data: AdminRecord) => save('/api/v1/im-admin/i18n/messages/review', data),
    messageRemove: (id: string | number) => remove(`/api/v1/im-admin/i18n/messages/${id}`),
    messageBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/i18n/messages/batch-delete', ids),
    messageImport: (data: AdminRecord) => save<number>('/api/v1/im-admin/i18n/messages/import', data),
    messageExport: (namespaceId: string | number, localeCode: string) =>
      get<Record<string, string>>(`/api/v1/im-admin/i18n/messages/export?namespaceId=${namespaceId}&localeCode=${encodeURIComponent(localeCode)}`),
    bundles: (data: AdminQuery) => page('/api/v1/im-admin/i18n/bundles/page', data),
    publishBundle: (data: AdminRecord) => save('/api/v1/im-admin/i18n/bundles/publish', data),
    publicBundle: (namespaceCode: string, localeCode: string) =>
      get<AdminRecord>(`/api/v1/im-admin/i18n/public/${encodeURIComponent(namespaceCode)}/${encodeURIComponent(localeCode)}`)
  },
  sms: {
    records: (data: AdminQuery) => page('/api/v1/im-admin/sms/records/page', data),
    dashboard: (params?: { startTime?: string; endTime?: string }) => {
      const q = new URLSearchParams()
      if (params?.startTime) q.set('startTime', params.startTime)
      if (params?.endTime) q.set('endTime', params.endTime)
      const qs = q.toString()
      return get<AdminRecord>(`/api/v1/im-admin/sms/dashboard${qs ? `?${qs}` : ''}`)
    },
    channels: () => get<AdminRecord>('/api/v1/im-admin/sms/channels'),
    channelsSave: (data: AdminRecord) => save<AdminRecord>('/api/v1/im-admin/sms/channels', data)
  },
  email: {
    records: (data: AdminQuery) => page('/api/v1/im-admin/email/records/page', data),
    dashboard: (params?: { startTime?: string; endTime?: string }) => {
      const q = new URLSearchParams()
      if (params?.startTime) q.set('startTime', params.startTime)
      if (params?.endTime) q.set('endTime', params.endTime)
      const qs = q.toString()
      return get<AdminRecord>(`/api/v1/im-admin/email/dashboard${qs ? `?${qs}` : ''}`)
    },
    channel: () => get<AdminRecord>('/api/v1/im-admin/email/channel'),
    channelSave: (data: AdminRecord) => save<AdminRecord>('/api/v1/im-admin/email/channel', data)
  },
  push: {
    overview: () => get<AdminRecord>('/api/v1/im-admin/push/overview'),
    providers: () => get<AdminRecord[]>('/api/v1/im-admin/push/providers'),
    devices: (data: AdminQuery) => page('/api/v1/im-admin/push/devices/page', data),
    deviceStatus: (data: AdminRecord) => save('/api/v1/im-admin/push/devices/status', data),
    deviceInvalidate: (data: AdminRecord) => save('/api/v1/im-admin/push/devices/invalidate', data),
    deviceRemove: (id: string | number) => remove(`/api/v1/im-admin/push/devices/${id}`),
    deviceBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/push/devices/batch-delete', ids),
    tasks: (data: AdminQuery) => page('/api/v1/im-admin/push/tasks/page', data),
    taskRetry: (data: AdminRecord) => save('/api/v1/im-admin/push/tasks/retry', data),
    taskCancel: (data: AdminRecord) => save('/api/v1/im-admin/push/tasks/cancel', data),
    taskRemove: (id: string | number) => remove(`/api/v1/im-admin/push/tasks/${id}`),
    taskBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/push/tasks/batch-delete', ids),
    attempts: (data: AdminQuery) => page('/api/v1/im-admin/push/attempts/page', data),
    attemptBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/push/attempts/batch-delete', ids),
    templates: (data: AdminQuery) => page('/api/v1/im-admin/push/templates/page', data),
    templateSave: (data: AdminRecord) => save('/api/v1/im-admin/push/templates', data),
    templateStatus: (data: AdminRecord) => save('/api/v1/im-admin/push/templates/status', data),
    templateRemove: (id: string | number) => remove(`/api/v1/im-admin/push/templates/${id}`),
    templateBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/push/templates/batch-delete', ids),
    templateImport: (items: AdminRecord[]) => post('/api/v1/im-admin/push/templates/import', { items }),
    templatePreview: (data: AdminRecord) => post('/api/v1/im-admin/push/templates/preview', data),
    templateTestSend: (data: AdminRecord) => post('/api/v1/im-admin/push/templates/test-send', data),
    preferences: (data: AdminQuery) => page('/api/v1/im-admin/push/preferences/page', data),
    preferenceSave: (data: AdminRecord) => save('/api/v1/im-admin/push/preferences', data),
    preferenceRemove: (id: string | number) => remove(`/api/v1/im-admin/push/preferences/${id}`),
    preferenceBatchRemove: (ids: Array<string | number>) => batchRemove('/api/v1/im-admin/push/preferences/batch-delete', ids)
  },
  media: {
    uploadImage: (data: FormData, params: { identifier?: string; prefix?: string } = {}) =>
      request<AdminRecord>({ url: `/api/media/image/upload${buildQuery(params)}`, method: 'post', data })
  },
  raw: { page, get, save, post, remove }
}
