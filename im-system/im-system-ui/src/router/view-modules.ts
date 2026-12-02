import type { RouteRecordRaw } from 'vue-router'

/** 页面组件注册表：后端 route_path 映射到 Vue 懒加载组件（白名单，不可从接口直接加载任意路径）。 */
export interface ViewModuleDef {
  name: string
  component: RouteRecordRaw['component']
  permission?: string
  permissions?: string[]
  /** 全屏页，注册在布局路由之外 */
  fullscreen?: boolean
  /** 外层访问页签去重 key；用于同一页面内的 query tab 或历史别名路由。 */
  tabKey?: string
  /** 三级菜单：同一域视图按此 tab key 只渲染对应列表（ImAdminDataView 读 route.meta.tab）。 */
  tab?: string
}

// 各域的懒加载组件（多个列表路由复用同一域视图，靠 tab 区分）。
const imUser = () => import('@/views/im/ImUserManageView.vue')
const imRelationship = () => import('@/views/im/ImRelationshipManageView.vue')
const imGroup = () => import('@/views/im/ImGroupManageView.vue')
const imGroupWorkspace = () => import('@/views/im/ImGroupWorkspaceView.vue')
const imMessage = () => import('@/views/im/ImMessageAuditView.vue')
const imNotice = () => import('@/views/im/ImNoticeManageView.vue')
const imSticker = () => import('@/views/im/ImStickerManageView.vue')
const imUserSticker = () => import('@/views/im/ImUserStickerManageView.vue')
const imSensitive = () => import('@/views/im/ImSensitiveWordManageView.vue')
const imSecurity = () => import('@/views/im/ImSecurityManageView.vue')
const imMonitor = () => import('@/views/im/ImMonitorView.vue')
const imCall = () => import('@/views/im/ImCallManageView.vue')
const imLivekit = () => import('@/views/im/ImLivekitManageView.vue')
const imQuartz = () => import('@/views/im/ImQuartzManageView.vue')
const imLogging = () => import('@/views/im/ImLoggingManageView.vue')
const imOss = () => import('@/views/im/ImOssManageView.vue')
const imLeaf = () => import('@/views/im/ImLeafManageView.vue')
const imRisk = () => import('@/views/im/ImRiskManageView.vue')
const imReview = () => import('@/views/im/ImContentReviewView.vue')
const imAnalytics = () => import('@/views/im/ImAnalyticsView.vue')
const imRelease = () => import('@/views/im/ImAppReleaseManageView.vue')
const imI18n = () => import('@/views/im/ImI18nManageView.vue')
const imPush = () => import('@/views/im/ImPushManageView.vue')
const imSms = () => import('@/views/im/ImSmsManageView.vue')
const imEmail = () => import('@/views/im/ImEmailManageView.vue')
const systemLoginDevice = () => import('@/views/system/SystemLoginDeviceView.vue')

export const VIEW_MODULES: Record<string, ViewModuleDef> = {
  // 用户与关系
  'im/user/list': { name: 'ImUserList', component: imUser, permission: 'im:user', tab: 'users' },
  'im/user/tokens': { name: 'ImUserTokens', component: imUser, permission: 'im:user', tab: 'tokens' },
  'im/user/stickers': { name: 'ImUserStickers', component: imUserSticker, permission: 'im:user-sticker' },
  'im/relationship/friends': { name: 'ImRelationshipFriends', component: imRelationship, permission: 'im:relationship', tab: 'friends' },
  'im/relationship/requests': { name: 'ImRelationshipRequests', component: imRelationship, permission: 'im:relationship', tab: 'requests' },
  // 群管理
  'im/group/list': { name: 'ImGroupList', component: imGroupWorkspace, permission: 'im:group' },
  'im/group/members': { name: 'ImGroupMembers', component: imGroup, permission: 'im:group', tab: 'members' },
  'im/group/requests': { name: 'ImGroupRequests', component: imGroup, permission: 'im:group', tab: 'requests' },
  'im/group/notices': { name: 'ImGroupNotices', component: imGroup, permission: 'im:group', tab: 'notices' },
  'im/group/forbids': { name: 'ImGroupForbids', component: imGroup, permission: 'im:group', tab: 'forbids' },
  'im/group/logs': { name: 'ImGroupMemberLogs', component: imGroup, permission: 'im:group', tab: 'memberLogs' },
  'im/group/policies': { name: 'ImGroupMemberPolicies', component: imGroup, permission: 'im:group', tab: 'memberPolicies' },
  // 消息与运营 —— 消息审计
  'im/message/private': { name: 'ImMessagePrivate', component: imMessage, permission: 'im:message', tab: 'private' },
  'im/message/group': { name: 'ImMessageGroup', component: imMessage, permission: 'im:message', tab: 'group' },
  'im/message/sessions': { name: 'ImMessageSessions', component: imMessage, permission: 'im:message', tab: 'sessions' },
  'im/message/offline': { name: 'ImMessageOffline', component: imMessage, permission: 'im:message', tab: 'offline' },
  'im/message/outbox': { name: 'ImMessageOutbox', component: imMessage, permission: 'im:message', tab: 'outbox' },
  // 消息与运营 —— 通知公告
  'im/notice/list': { name: 'ImNoticeList', component: imNotice, permission: 'im:notice', tab: 'notices' },
  'im/notice/receipts': { name: 'ImNoticeReceipts', component: imNotice, permission: 'im:notice', tab: 'receipts' },
  'im/notice/system': { name: 'ImNoticeSystem', component: imNotice, permission: 'im:notice', tab: 'systemMessages' },
  // 表情管理（左右主从：表情包 + 表情项）
  'im/sticker/manage': { name: 'ImStickerManage', component: imSticker, permission: 'im:sticker' },
  // 敏感词管理（左右主从：分类 + 敏感词 + 字典导入）
  'im/sensitive/manage': { name: 'ImSensitiveWordManage', component: imSensitive, permission: 'im:sensitive' },
  'im/sensitive/types': { name: 'ImSensitiveWordTypes', component: imSensitive, permission: 'im:sensitive' },
  // 安全风控（登录设备 + 黑名单）
  'im/security/devices': { name: 'ImSecurityDevices', component: imSecurity, permission: 'im:security', tab: 'devices' },
  'im/security/blacklist': { name: 'ImSecurityBlacklist', component: imSecurity, permission: 'im:security', tab: 'blacklist' },
  'im/risk/login': { name: 'ImRiskLogin', component: imRisk, permission: 'im:risk', tab: 'loginRules' },
  'im/risk/events': { name: 'ImRiskEvents', component: imRisk, permission: 'im:risk', tab: 'events' },
  'im/risk/rate-limit': { name: 'ImRiskRateLimit', component: imRisk, permission: 'im:risk', tab: 'rateLimitRules' },
  'im/risk/ip': { name: 'ImRiskIp', component: imRisk, permission: 'im:risk', tab: 'ipRules' },
  'im/risk/bans': { name: 'ImRiskBans', component: imRisk, permission: 'im:risk', tab: 'userBans' },
  'im/risk/cases': { name: 'ImRiskCases', component: imRisk, permission: 'im:risk', tab: 'cases' },
  'im/risk/reports': { name: 'ImRiskReports', component: imRisk, permission: 'im:risk', tab: 'reports' },
  'im/risk/appeals': { name: 'ImRiskAppeals', component: imRisk, permission: 'im:risk', tab: 'appeals' },
  'im/risk/features': { name: 'ImRiskFeatures', component: imRisk, permission: 'im:risk', tab: 'featureRules' },
  'im/risk/profiles': { name: 'ImRiskProfiles', component: imRisk, permission: 'im:risk', tab: 'profiles' },
  'im/risk/punishments': { name: 'ImRiskPunishments', component: imRisk, permission: 'im:risk', tab: 'punishments' },
  'im/review/ai': { name: 'ImReviewAi', component: imReview, permission: 'im:review', tab: 'ai' },
  'im/review/images': { name: 'ImReviewImages', component: imReview, permission: 'im:review', tab: 'image' },
  'im/review/videos': { name: 'ImReviewVideos', component: imReview, permission: 'im:review', tab: 'video' },
  // 运维监控（Nacos 集群健康）
  'im/monitor/services': { name: 'ImMonitorServices', component: imMonitor, permission: 'im:monitor' },
  // 消息与运营 —— 通话
  'im/call/records': { name: 'ImCallRecords', component: imCall, permission: 'im:call', tab: 'calls' },
  'im/call/participants': { name: 'ImCallParticipants', component: imCall, permission: 'im:call', tab: 'participants' },
  'im/livekit/rooms': { name: 'ImLivekitRooms', component: imLivekit, permission: 'im:livekit', tab: 'rooms' },
  // 基础设施 —— OSS
  'im/oss/files': { name: 'ImOssFiles', component: imOss, permission: 'im:oss', tab: 'files' },
  'im/oss/uploads': { name: 'ImOssUploads', component: imOss, permission: 'im:oss', tab: 'uploads' },
  'im/oss/images': { name: 'ImOssImages', component: imOss, permission: 'im:oss', tab: 'images' },
  'im/oss/buckets': { name: 'ImOssBuckets', component: imOss, permission: 'im:oss', tab: 'buckets' },
  // 基础设施 —— Leaf
  'im/leaf/segments': { name: 'ImLeafSegments', component: imLeaf, permission: 'im:leaf', tab: 'segments' },
  'im/leaf/bizkeys': { name: 'ImLeafBizKeys', component: imLeaf, permission: 'im:leaf', tab: 'bizKeys' },
  'im/release/manage': { name: 'ImAppReleaseManage', component: imRelease, permission: 'im:release' },
  'im/release/versions': { name: 'ImAppReleaseVersions', component: imRelease, permission: 'im:release', tab: 'versions' },
  'im/release/assets': { name: 'ImAppReleaseAssets', component: imRelease, permission: 'im:release', tab: 'assets' },
  'im/push/manage': { name: 'ImPushManage', component: imPush, permission: 'im:push' },
  'im/sms/records': { name: 'ImSmsRecords', component: imSms, permission: 'im:sms', tab: 'records' },
  'im/sms/overview': { name: 'ImSmsOverview', component: imSms, permission: 'im:sms', tab: 'overview' },
  'im/sms/channels': { name: 'ImSmsChannels', component: imSms, permission: 'im:sms', tab: 'channels' },
  'im/sms/templates': { name: 'ImSmsTemplates', component: imSms, permission: 'im:sms', tab: 'templates' },
  'im/email/manage': { name: 'ImEmailManage', component: imEmail, permission: 'im:email', tab: 'overview' },
  'im/email/records': { name: 'ImEmailRecords', component: imEmail, permission: 'im:email', tab: 'records' },
  'im/email/channels': { name: 'ImEmailChannels', component: imEmail, permission: 'im:email', tab: 'channels' },
  'im/email/templates': { name: 'ImEmailTemplates', component: imEmail, permission: 'im:email', tab: 'templates' },
  'im/quartz/tasks': { name: 'ImQuartzTasks', component: imQuartz, permission: 'im:quartz', tab: 'tasks' },
  'im/quartz/overview': { name: 'ImQuartzOverview', component: imQuartz, permission: 'im:quartz', tab: 'overview' },
  'im/quartz/executors': { name: 'ImQuartzExecutors', component: imQuartz, permission: 'im:quartz', tab: 'executors' },
  'im/quartz/logs': { name: 'ImQuartzLogs', component: imQuartz, permission: 'im:quartz', tab: 'logs' },
  'im/logging/logs': { name: 'ImLoggingLogs', component: imLogging, permission: 'im:logging', tab: 'logs' },
  'im/logging/analysis': { name: 'ImLoggingAnalysis', component: imLogging, permission: 'im:logging', tab: 'analysis' },
  'im/logging/cleanup': { name: 'ImLoggingCleanup', component: imLogging, permission: 'im:logging', tab: 'cleanup' },
  'im/push/providers': { name: 'ImPushProviders', component: imPush, permission: 'im:push', tab: 'providers' },
  'im/push/devices': { name: 'ImPushDevices', component: imPush, permission: 'im:push', tab: 'devices' },
  'im/push/tasks': { name: 'ImPushTasks', component: imPush, permission: 'im:push', tab: 'tasks' },
  'im/push/attempts': { name: 'ImPushAttempts', component: imPush, permission: 'im:push', tab: 'attempts' },
  'im/push/templates': { name: 'ImPushTemplates', component: imPush, permission: 'im:push', tab: 'templates' },
  'im/push/preferences': { name: 'ImPushPreferences', component: imPush, permission: 'im:push', tab: 'preferences' },
  'im/analytics/overview': { name: 'ImAnalyticsOverview', component: imAnalytics, permission: 'im:analytics', tab: 'overview' },
  'im/analytics/daily': { name: 'ImAnalyticsDaily', component: imAnalytics, permission: 'im:analytics', tab: 'daily' },
  'im/i18n/manage': { name: 'ImI18nManage', component: imI18n, permission: 'im:i18n' },
  'im/i18n/languages': { name: 'ImI18nLanguages', component: imI18n, permission: 'im:i18n', tab: 'languages' },
  'im/i18n/namespaces': { name: 'ImI18nNamespaces', component: imI18n, permission: 'im:i18n', tab: 'namespaces' },
  'im/i18n/messages': { name: 'ImI18nMessages', component: imI18n, permission: 'im:i18n', tab: 'messages' },
  'im/i18n/bundles': { name: 'ImI18nBundles', component: imI18n, permission: 'im:i18n', tab: 'bundles' },
  // 系统权限（单列表页，无 tab）
  'system/role/manage': {
    name: 'RoleManage',
    component: () => import('@/views/system/SystemRoleManageView.vue'),
    permission: 'system:role'
  },
  'system/user/manage': {
    name: 'SystemUserManage',
    component: () => import('@/views/system/SystemUserManageView.vue'),
    permission: 'system:user'
  },
  'system/menu/manage': {
    name: 'MenuManage',
    component: () => import('@/views/system/SystemMenuManageView.vue'),
    permission: 'system:menu'
  },
  'system/organization/manage': {
    name: 'SystemOrganizationManage',
    component: () => import('@/views/system/SystemOrganizationManageView.vue'),
    permission: 'system:organization'
  },
  'system/dictionary/manage': {
    name: 'SystemDictionaryManage',
    component: () => import('@/views/system/SystemDictionaryManageView.vue'),
    permission: 'system:dictionary'
  },
  'system/config/manage': {
    name: 'SystemConfigManage',
    component: () => import('@/views/system/SystemConfigManageView.vue'),
    permission: 'system:config'
  },
  'system/audit/logs': {
    name: 'SystemAuditLogs',
    component: () => import('@/views/system/SystemAuditLogView.vue'),
    permission: 'system:audit'
  },
  'system/login-devices': {
    name: 'SystemLoginDevices',
    component: systemLoginDevice,
    permission: 'system:user'
  }
}

export function resolveViewModule(routePath: string): ViewModuleDef | undefined {
  return VIEW_MODULES[normalizePath(routePath)]
}

export function normalizeRoutePath(routePath: string) {
  return routePath.replace(/^\/+/, '')
}

function normalizePath(path: string) {
  return normalizeRoutePath(path)
}
