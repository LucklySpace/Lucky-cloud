import { request, secureRequest } from '@/utils/http'
import type { PageQuery, PageResult } from '@/types/common'

export type AdminRecord = Record<string, unknown>
export type AdminQuery = PageQuery & Record<string, unknown>
export type LookupOption = { value: string | number | boolean; label: string }

function page<T extends AdminRecord = AdminRecord>(url: string, data: AdminQuery) {
  return secureRequest<PageResult<T>>({ url, method: 'post', data })
}

function get<T = AdminRecord>(url: string) {
  return request<T>({ url, method: 'get' })
}

function save<T = AdminRecord>(url: string, data: AdminRecord) {
  return secureRequest<T>({ url, method: 'put', data })
}

function post<T = AdminRecord>(url: string, data: AdminRecord) {
  return secureRequest<T>({ url, method: 'post', data })
}

function remove(url: string) {
  return request<boolean>({ url, method: 'delete' })
}

export interface DashboardOverview {
  totalUsers: number
  totalGroups: number
  privateMessages: number
  groupMessages: number
  totalMessages: number
  sessions: number
  ossFiles: number
  stickers: number
  systemNotices: number
  leafSegments: number
  serviceCount: number
  serviceInstances: number
  connectNodes: number
  liveConnections: number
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
    forbids: (data: AdminQuery) => page('/api/v1/im-admin/groups/forbids/page', data),
    forbidSave: (data: AdminRecord) => save('/api/v1/im-admin/groups/forbids', data),
    forbidRemove: (id: string | number) => remove(`/api/v1/im-admin/groups/forbids/${id}`),
    memberLogs: (data: AdminQuery) => page('/api/v1/im-admin/groups/member-logs/page', data),
    memberPolicies: (data: AdminQuery) => page('/api/v1/im-admin/groups/member-policies/page', data),
    memberPolicySave: (data: AdminRecord) => save('/api/v1/im-admin/groups/member-policies', data),
    memberPolicyRemove: (id: string | number) => remove(`/api/v1/im-admin/groups/member-policies/${id}`)
  },
  security: {
    devices: (data: AdminQuery) => page('/api/v1/im-admin/security/devices/page', data),
    deviceStatus: (data: AdminRecord) => save('/api/v1/im-admin/security/devices/status', data),
    deviceRemove: (id: string | number) => remove(`/api/v1/im-admin/security/devices/${id}`),
    blacklist: (data: AdminQuery) => page('/api/v1/im-admin/security/blacklist/page', data),
    blacklistSave: (data: AdminRecord) => save('/api/v1/im-admin/security/blacklist', data),
    blacklistRemove: (id: string | number) => remove(`/api/v1/im-admin/security/blacklist/${id}`)
  },
  message: {
    privatePage: (data: AdminQuery) => page('/api/v1/im-admin/messages/private/page', data),
    removePrivate: (messageId: string | number) => remove(`/api/v1/im-admin/messages/private/${messageId}`),
    groupPage: (data: AdminQuery) => page('/api/v1/im-admin/messages/group/page', data),
    removeGroup: (messageId: string | number) => remove(`/api/v1/im-admin/messages/group/${messageId}`),
    sessions: (data: AdminQuery) => page('/api/v1/im-admin/messages/sessions/page', data),
    removeSession: (sessionId: string | number) => remove(`/api/v1/im-admin/messages/sessions/${sessionId}`),
    offline: (data: AdminQuery) => page('/api/v1/im-admin/messages/offline/page', data),
    removeOffline: (id: string | number) => remove(`/api/v1/im-admin/messages/offline/${id}`),
    outbox: (data: AdminQuery) => page('/api/v1/im-admin/messages/outbox/page', data),
    removeOutbox: (id: string | number) => remove(`/api/v1/im-admin/messages/outbox/${id}`)
  },
  relationship: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/relationships/page', data),
    update: (data: AdminRecord) => save('/api/v1/im-admin/relationships', data),
    remove: (id: string | number) => remove(`/api/v1/im-admin/relationships/${id}`),
    requests: (data: AdminQuery) => page('/api/v1/im-admin/relationships/requests/page', data),
    handleRequest: (data: AdminRecord) => save('/api/v1/im-admin/relationships/requests/handle', data),
    removeRequest: (id: string | number) => remove(`/api/v1/im-admin/relationships/requests/${id}`)
  },
  notice: {
    page: (data: AdminQuery) => page('/api/v1/im-admin/notices/page', data),
    update: (data: AdminRecord) => save('/api/v1/im-admin/notices', data),
    status: (data: AdminRecord) => save('/api/v1/im-admin/notices/status', data),
    remove: (id: string | number) => remove(`/api/v1/im-admin/notices/${id}`),
    receipts: (data: AdminQuery) => page('/api/v1/im-admin/notices/receipts/page', data),
    systemMessages: (data: AdminQuery) => page('/api/v1/im-admin/notices/system-messages/page', data),
    systemMessageSave: (data: AdminRecord) => save('/api/v1/im-admin/notices/system-messages', data),
    systemMessageRemove: (id: string | number) => remove(`/api/v1/im-admin/notices/system-messages/${id}`)
  },
  sticker: {
    packs: (data: AdminQuery) => page('/api/v1/im-admin/stickers/packs/page', data),
    packOptions: (keyword?: string) =>
      get<LookupOption[]>(`/api/v1/im-admin/stickers/packs/options${keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''}`),
    packSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/packs', data),
    packRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/packs/${id}`),
    items: (data: AdminQuery) => page('/api/v1/im-admin/stickers/items/page', data),
    itemSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/items', data),
    itemRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/items/${id}`),
    userItems: (data: AdminQuery) => page('/api/v1/im-admin/stickers/user/items/page', data),
    userItemSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/user/items', data),
    userItemRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/user/items/${id}`),
    userPacks: (data: AdminQuery) => page('/api/v1/im-admin/stickers/user/packs/page', data),
    userPackSave: (data: AdminRecord) => save('/api/v1/im-admin/stickers/user/packs', data),
    userPackRemove: (id: string | number) => remove(`/api/v1/im-admin/stickers/user/packs/${id}`)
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
    removeParticipant: (id: string | number) => remove(`/api/v1/im-admin/calls/participants/${id}`)
  },
  livekit: {
    rooms: (data: AdminQuery) => page('/api/v1/im-admin/livekit/rooms/page', data),
    roomSave: (data: AdminRecord) => save('/api/v1/im-admin/livekit/rooms', data),
    roomRemove: (id: string | number) => remove(`/api/v1/im-admin/livekit/rooms/${id}`)
  },
  risk: {
    loginRules: (data: AdminQuery) => page('/api/v1/im-admin/risk/login-rules/page', data),
    loginRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/login-rules', data),
    loginRuleRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/login-rules/${id}`),
    rateLimitRules: (data: AdminQuery) => page('/api/v1/im-admin/risk/rate-limit-rules/page', data),
    rateLimitRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/rate-limit-rules', data),
    rateLimitRuleRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/rate-limit-rules/${id}`),
    ipRules: (data: AdminQuery) => page('/api/v1/im-admin/risk/ip-rules/page', data),
    ipRuleSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/ip-rules', data),
    ipRuleRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/ip-rules/${id}`),
    userBans: (data: AdminQuery) => page('/api/v1/im-admin/risk/user-bans/page', data),
    userBanSave: (data: AdminRecord) => save('/api/v1/im-admin/risk/user-bans', data),
    userBanRemove: (id: string | number) => remove(`/api/v1/im-admin/risk/user-bans/${id}`)
  },
  review: {
    tasks: (data: AdminQuery) => page('/api/v1/im-admin/review/tasks/page', data),
    taskSave: (data: AdminRecord) => save('/api/v1/im-admin/review/tasks', data),
    taskRemove: (id: string | number) => remove(`/api/v1/im-admin/review/tasks/${id}`)
  },
  analytics: {
    overview: () => get<AdminRecord>('/api/v1/im-admin/analytics/overview'),
    daily: (data: AdminQuery) => page('/api/v1/im-admin/analytics/daily/page', data)
  },
  oss: {
    files: (data: AdminQuery) => page('/api/v1/im-admin/oss/files/page', data),
    uploads: (data: AdminQuery) => page('/api/v1/im-admin/oss/uploads/unfinished/page', data),
    images: (data: AdminQuery) => page('/api/v1/im-admin/oss/images/page', data),
    fileDetail: (id: string | number) => get(`/api/v1/im-admin/oss/files/${id}`),
    imageDetail: (id: string | number) => get(`/api/v1/im-admin/oss/images/${id}`),
    bucketStats: () => get<AdminRecord[]>('/api/v1/im-admin/oss/stats/buckets'),
    finishFile: (id: string | number, data: AdminRecord) => save(`/api/v1/im-admin/oss/files/${id}/finish`, data),
    removeFile: (id: string | number) => remove(`/api/v1/im-admin/oss/files/${id}`),
    removeImage: (id: string | number) => remove(`/api/v1/im-admin/oss/images/${id}`)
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
    appSave: (data: AdminRecord) => save('/api/v1/im-admin/releases/apps', data),
    versions: (data: AdminQuery) => page('/api/v1/im-admin/releases/versions/page', data),
    versionSave: (data: AdminRecord) => save('/api/v1/im-admin/releases/versions', data),
    versionStatus: (data: AdminRecord) => save('/api/v1/im-admin/releases/versions/status', data),
    assets: (data: AdminQuery) => page('/api/v1/im-admin/releases/assets/page', data),
    assetSave: (data: AdminRecord) => save('/api/v1/im-admin/releases/assets', data),
    assetStatus: (data: AdminRecord) => save('/api/v1/im-admin/releases/assets/status', data),
    assetRemove: (id: string | number) => remove(`/api/v1/im-admin/releases/assets/${id}`),
    uploadAsset: (data: FormData) =>
      request<AdminRecord>({ url: '/api/v1/im-admin/releases/assets/upload', method: 'post', data }),
    latestJson: (appCode: string, channel = 'stable') =>
      get<AdminRecord>(`/api/v1/im-admin/releases/tauri/${appCode}/latest.json?channel=${encodeURIComponent(channel)}`),
    latest: (appCode: string, channel = 'stable') =>
      get<AdminRecord>(`/api/v1/im-admin/releases/public/${appCode}/latest?channel=${encodeURIComponent(channel)}`)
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
    messageImport: (data: AdminRecord) => save<number>('/api/v1/im-admin/i18n/messages/import', data),
    messageExport: (namespaceId: string | number, localeCode: string) =>
      get<Record<string, string>>(`/api/v1/im-admin/i18n/messages/export?namespaceId=${namespaceId}&localeCode=${encodeURIComponent(localeCode)}`),
    bundles: (data: AdminQuery) => page('/api/v1/im-admin/i18n/bundles/page', data),
    publishBundle: (data: AdminRecord) => save('/api/v1/im-admin/i18n/bundles/publish', data),
    publicBundle: (namespaceCode: string, localeCode: string) =>
      get<AdminRecord>(`/api/v1/im-admin/i18n/public/${encodeURIComponent(namespaceCode)}/${encodeURIComponent(localeCode)}`)
  },
  push: {
    overview: () => get<AdminRecord>('/api/v1/im-admin/push/overview'),
    providers: () => get<AdminRecord[]>('/api/v1/im-admin/push/providers'),
    devices: (data: AdminQuery) => page('/api/v1/im-admin/push/devices/page', data),
    deviceStatus: (data: AdminRecord) => save('/api/v1/im-admin/push/devices/status', data),
    deviceInvalidate: (data: AdminRecord) => save('/api/v1/im-admin/push/devices/invalidate', data),
    deviceRemove: (id: string | number) => remove(`/api/v1/im-admin/push/devices/${id}`),
    tasks: (data: AdminQuery) => page('/api/v1/im-admin/push/tasks/page', data),
    taskRetry: (data: AdminRecord) => save('/api/v1/im-admin/push/tasks/retry', data),
    taskCancel: (data: AdminRecord) => save('/api/v1/im-admin/push/tasks/cancel', data),
    taskRemove: (id: string | number) => remove(`/api/v1/im-admin/push/tasks/${id}`),
    attempts: (data: AdminQuery) => page('/api/v1/im-admin/push/attempts/page', data),
    templates: (data: AdminQuery) => page('/api/v1/im-admin/push/templates/page', data),
    templateSave: (data: AdminRecord) => save('/api/v1/im-admin/push/templates', data),
    templateStatus: (data: AdminRecord) => save('/api/v1/im-admin/push/templates/status', data),
    templateRemove: (id: string | number) => remove(`/api/v1/im-admin/push/templates/${id}`),
    preferences: (data: AdminQuery) => page('/api/v1/im-admin/push/preferences/page', data),
    preferenceSave: (data: AdminRecord) => save('/api/v1/im-admin/push/preferences', data),
    preferenceRemove: (id: string | number) => remove(`/api/v1/im-admin/push/preferences/${id}`)
  },
  raw: { page, get, save, post, remove }
}
