<template>
  <div class="admin-page dashboard-page">
    <section class="overview-bar">
      <div>
        <h2>IM 工作台</h2>
      </div>
      <div class="overview-bar__right">
        <span class="ws-state" :class="`is-${wsState}`">
          <i />
          {{ wsStatusText }}
        </span>
        <span class="overview-bar__time">更新于 {{ lastUpdatedText }}</span>
        <el-button :icon="Refresh" :loading="metricsLoading" @click="loadOverview">刷新</el-button>
      </div>
    </section>

    <section v-loading="metricsLoading" class="kpi-strip">
      <article v-for="metric in primaryMetrics" :key="metric.key" class="kpi-card">
        <div class="kpi-card__icon" :class="metric.tone">
          <el-icon><component :is="metric.icon" /></el-icon>
        </div>
        <div>
          <span>{{ metric.title }}</span>
          <strong>{{ formatNumber(metric.value) }}</strong>
          <small>{{ metric.caption }}</small>
        </div>
      </article>
    </section>

    <section class="dashboard-grid">
      <div class="dashboard-column dashboard-column--main">
        <article class="panel message-panel">
          <div class="panel__title">
            <div>
              <h3>消息审计概览</h3>
            </div>
            <strong>{{ formatNumber(totalMessages) }}</strong>
          </div>
          <div class="message-summary">
            <div v-for="item in messageMix" :key="item.key" class="message-row">
              <div class="message-row__head">
                <span>{{ item.label }}</span>
                <b>{{ formatNumber(item.value) }}</b>
              </div>
              <div class="message-row__bar">
                <i :class="item.key" :style="{ width: item.percent + '%' }" />
              </div>
              <small>{{ item.percent }}%</small>
            </div>
          </div>
        </article>

        <article class="panel asset-panel">
          <div class="panel__title">
            <div>
              <h3>资源治理</h3>
            </div>
          </div>
          <div class="asset-list">
            <div v-for="item in resourceMetrics" :key="item.key">
              <span>{{ item.title }}</span>
              <strong>{{ formatNumber(item.value) }}</strong>
              <small>{{ item.caption }}</small>
            </div>
          </div>
        </article>
      </div>

      <div class="dashboard-column dashboard-column--side">
        <article class="panel service-panel">
          <div class="panel__title">
            <div>
              <h3>服务链路</h3>
            </div>
            <span class="service-status" :class="{ active: current.liveConnections > 0 }">
              {{ current.liveConnections > 0 ? '连接中' : '无连接' }}
            </span>
          </div>
          <div class="service-list">
            <div>
              <span>服务数</span>
              <strong>{{ formatNumber(current.serviceCount) }}</strong>
            </div>
            <div>
              <span>实例数</span>
              <strong>{{ formatNumber(current.serviceInstances) }}</strong>
            </div>
            <div>
              <span>连接节点</span>
              <strong>{{ formatNumber(current.connectNodes) }}</strong>
            </div>
            <div>
              <span>实时连接</span>
              <strong class="primary">{{ formatNumber(current.liveConnections) }}</strong>
            </div>
          </div>
        </article>

        <article class="panel shortcut-panel">
          <div class="panel__title">
            <div>
              <h3>常用管理</h3>
            </div>
          </div>
          <div class="shortcut-list">
            <button v-for="item in cards" :key="item.title" type="button" @click="go(item.path)">
              <el-icon><component :is="item.icon" /></el-icon>
              <span>
                <b>{{ item.title }}</b>
                <small>{{ item.description }}</small>
              </span>
              <el-icon><ArrowRight /></el-icon>
            </button>
          </div>
        </article>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  ArrowRight,
  ChatDotRound,
  Connection,
  Cpu,
  DataLine,
  FolderOpened,
  Refresh,
  User,
  UserFilled
} from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { imAdminApi, type DashboardOverview } from '@/api'
import { appConfig } from '@/config/app'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const authStore = useAuthStore()

const emptyOverview: DashboardOverview = {
  totalUsers: 0,
  totalGroups: 0,
  privateMessages: 0,
  groupMessages: 0,
  totalMessages: 0,
  sessions: 0,
  ossFiles: 0,
  stickers: 0,
  systemNotices: 0,
  leafSegments: 0,
  serviceCount: 0,
  serviceInstances: 0,
  connectNodes: 0,
  liveConnections: 0
}

const overview = ref<DashboardOverview | null>(null)
const metricsLoading = ref(false)
const lastUpdated = ref<Date | null>(null)
const wsState = ref<'connecting' | 'open' | 'closed'>('closed')
let ws: WebSocket | null = null
let reconnectTimer: number | undefined
let stopped = false

const current = computed<DashboardOverview>(() => ({ ...emptyOverview, ...(overview.value ?? {}) }))
const totalMessages = computed(() => current.value.totalMessages || current.value.privateMessages + current.value.groupMessages)

const primaryMetrics = computed(() => [
  { key: 'users', title: '用户总数', value: current.value.totalUsers, caption: `${formatNumber(current.value.sessions)} 个会话`, icon: UserFilled, tone: 'blue' },
  { key: 'groups', title: '群总数', value: current.value.totalGroups, caption: '群资料与成员', icon: User, tone: 'green' },
  { key: 'messages', title: '消息总量', value: totalMessages.value, caption: '私聊 + 群聊', icon: ChatDotRound, tone: 'amber' },
  { key: 'services', title: '在线服务', value: current.value.serviceCount, caption: `${formatNumber(current.value.serviceInstances)} 个实例`, icon: DataLine, tone: 'cyan' },
  { key: 'connect', title: '实时连接', value: current.value.liveConnections, caption: `${formatNumber(current.value.connectNodes)} 个节点`, icon: Connection, tone: 'violet' }
])

const resourceMetrics = computed(() => [
  { key: 'ossFiles', title: 'OSS 文件', value: current.value.ossFiles, caption: '文件与媒体' },
  { key: 'stickers', title: '表情条目', value: current.value.stickers, caption: '表情内容' },
  { key: 'systemNotices', title: '系统通知', value: current.value.systemNotices, caption: '通知公告' },
  { key: 'leafSegments', title: 'Leaf 号段', value: current.value.leafSegments, caption: '发号配置' }
])

const messageMix = computed(() => {
  const total = totalMessages.value
  const percent = (value: number) => (total > 0 ? Math.round((value / total) * 100) : 0)
  return [
    { key: 'private', label: '私聊消息', value: current.value.privateMessages, percent: percent(current.value.privateMessages) },
    { key: 'group', label: '群聊消息', value: current.value.groupMessages, percent: percent(current.value.groupMessages) }
  ]
})

const wsStatusText = computed(() => {
  if (wsState.value === 'open') return '实时连接'
  if (wsState.value === 'connecting') return '正在连接'
  return '实时断开'
})

const lastUpdatedText = computed(() => {
  if (!lastUpdated.value) return '--:--:--'
  return lastUpdated.value.toLocaleTimeString('zh-CN', { hour12: false })
})

async function loadOverview() {
  metricsLoading.value = true
  try {
    overview.value = await imAdminApi.dashboard.overview()
    lastUpdated.value = new Date()
  } finally {
    metricsLoading.value = false
  }
}

function connectDashboardSocket() {
  if (appConfig.enableMockAuth || !authStore.token) {
    return
  }
  clearReconnectTimer()
  wsState.value = 'connecting'
  closeDashboardSocket()
  ws = new WebSocket(`${resolveWsBaseUrl()}/api/v1/im-admin/dashboard/ws?token=${encodeURIComponent(authStore.token)}`)
  ws.onopen = () => {
    wsState.value = 'open'
    ws?.send('refresh')
  }
  ws.onmessage = (event) => {
    try {
      const payload = JSON.parse(event.data)
      overview.value = payload.data ?? payload
      lastUpdated.value = payload.timestamp ? new Date(payload.timestamp) : new Date()
    } catch {
      void loadOverview()
    }
  }
  ws.onerror = () => {
    wsState.value = 'closed'
  }
  ws.onclose = () => {
    wsState.value = 'closed'
    if (!stopped) {
      reconnectTimer = window.setTimeout(connectDashboardSocket, 3000)
    }
  }
}

function resolveWsBaseUrl() {
  const base = appConfig.apiBaseUrl || window.location.origin
  const url = new URL(base, window.location.origin)
  url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
  return url.toString().replace(/\/$/, '')
}

function clearReconnectTimer() {
  if (reconnectTimer) {
    window.clearTimeout(reconnectTimer)
    reconnectTimer = undefined
  }
}

function closeDashboardSocket() {
  if (!ws) return
  ws.onopen = null
  ws.onmessage = null
  ws.onerror = null
  ws.onclose = null
  ws.close()
  ws = null
}

function formatNumber(value: number | undefined) {
  return Number(value ?? 0).toLocaleString('zh-CN')
}

const cards = [
  { title: '用户管理', description: '账号、资料、令牌', path: '/im/user/list', icon: UserFilled },
  { title: '群管理', description: '群资料、成员、策略', path: '/im/group/list', icon: User },
  { title: '消息审计', description: '私聊、群聊、离线', path: '/im/message/private', icon: ChatDotRound },
  { title: 'OSS 管理', description: '文件、媒体、上传', path: '/im/oss/files', icon: FolderOpened },
  { title: 'Leaf 发号', description: '号段、水位、Key', path: '/im/leaf/segments', icon: Cpu }
]

function go(path: string) {
  void router.push(path)
}

onMounted(() => {
  void loadOverview()
  connectDashboardSocket()
})

onBeforeUnmount(() => {
  stopped = true
  clearReconnectTimer()
  closeDashboardSocket()
})
</script>

<style scoped lang="scss">
.dashboard-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
  min-height: 0;
  padding-bottom: 10px;
  overflow-x: hidden;
  overflow-y: auto;
}

.overview-bar,
.kpi-card,
.panel {
  background: #fff;
  border: 1px solid #e7ebf2;
  border-radius: 8px;
}

.overview-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding: 16px 22px;
}

.overview-bar h2 {
  margin: 0;
  font-size: 21px;
  font-weight: 700;
  color: #1f2937;
}

.overview-bar__right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.overview-bar__time {
  font-size: 13px;
  color: #8a94a6;
}

.ws-state {
  display: inline-flex;
  align-items: center;
  height: 30px;
  padding: 0 12px;
  font-size: 13px;
  color: #6b7280;
  background: #f7f8fa;
  border: 1px solid #e7ebf2;
  border-radius: 6px;
}

.ws-state i {
  width: 7px;
  height: 7px;
  margin-right: 7px;
  background: #9ca3af;
  border-radius: 50%;
}

.ws-state.is-open {
  color: #237804;
  background: #f6ffed;
  border-color: #b7eb8f;
}

.ws-state.is-open i {
  background: #52c41a;
}

.ws-state.is-connecting {
  color: #ad6800;
  background: #fff7e6;
  border-color: #ffd591;
}

.ws-state.is-connecting i {
  background: #faad14;
}

.kpi-strip {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
}

.kpi-card {
  display: flex;
  align-items: center;
  min-width: 0;
  padding: 14px 16px;
}

.kpi-card__icon {
  display: grid;
  place-items: center;
  flex: 0 0 38px;
  width: 38px;
  height: 38px;
  margin-right: 13px;
  font-size: 20px;
  border-radius: 8px;
}

.kpi-card__icon.blue { color: #1677ff; background: #eef5ff; }
.kpi-card__icon.green { color: #52c41a; background: #f0f9eb; }
.kpi-card__icon.amber { color: #d48806; background: #fff7e6; }
.kpi-card__icon.cyan { color: #0891b2; background: #ecfeff; }
.kpi-card__icon.violet { color: #7c3aed; background: #f4f0ff; }

.kpi-card span,
.kpi-card small {
  display: block;
  color: #7b8494;
}

.kpi-card span {
  font-size: 13px;
}

.kpi-card strong {
  display: block;
  margin: 4px 0 2px;
  font-size: 25px;
  line-height: 1;
  color: #1f2937;
}

.kpi-card small {
  overflow: hidden;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dashboard-grid {
  display: grid;
  grid-template-columns: minmax(0, 7fr) minmax(360px, 5fr);
  gap: 12px;
  align-items: start;
}

.dashboard-column {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

.panel {
  min-width: 0;
  padding: 18px 20px;
}

.message-panel {
  min-height: 214px;
}

.service-panel {
  min-height: 214px;
}

.panel__title {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.panel__title h3 {
  margin: 0;
  font-size: 17px;
  font-weight: 700;
  color: #1f2937;
}

.panel__title > strong {
  font-size: 30px;
  line-height: 1;
  color: #1f2937;
}

.message-summary {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  padding-top: 2px;
}

.message-row {
  min-height: 128px;
  padding: 16px;
  background: #fafbfc;
  border: 1px solid #edf0f5;
  border-radius: 8px;
}

.message-row__head {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 16px;
}

.message-row__head span,
.message-row small {
  color: #7b8494;
}

.message-row__head b {
  font-size: 28px;
  line-height: 1;
  color: #1f2937;
}

.message-row__bar {
  height: 9px;
  overflow: hidden;
  background: #f0f3f8;
  border-radius: 999px;
}

.message-row__bar i {
  display: block;
  height: 100%;
  min-width: 0;
  border-radius: inherit;
}

.message-row__bar .private {
  background: #409eff;
}

.message-row__bar .group {
  background: #67c23a;
}

.message-row small {
  display: block;
  margin-top: 10px;
  text-align: right;
}

.service-status {
  height: 28px;
  padding: 0 10px;
  font-size: 13px;
  line-height: 28px;
  color: #8a94a6;
  background: #f7f8fa;
  border: 1px solid #e7ebf2;
  border-radius: 6px;
}

.service-status.active {
  color: #237804;
  background: #f6ffed;
  border-color: #b7eb8f;
}

.service-list,
.asset-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.service-list {
  height: auto;
}

.service-list div,
.asset-list div {
  display: flex;
  flex-direction: column;
  justify-content: center;
  min-height: 72px;
  padding: 10px 14px;
  background: #fafbfc;
  border: 1px solid #edf0f5;
  border-radius: 8px;
}

.service-list span,
.asset-list span {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  color: #7b8494;
}

.service-list strong,
.asset-list strong {
  font-size: 23px;
  color: #1f2937;
}

.asset-list small {
  display: block;
  overflow: hidden;
  margin-top: 4px;
  font-size: 12px;
  color: #9aa3b2;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.service-list .primary {
  color: #409eff;
}

.shortcut-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.shortcut-list button {
  display: grid;
  grid-template-columns: 34px minmax(0, 1fr);
  align-items: center;
  gap: 10px;
  width: 100%;
  min-height: 66px;
  padding: 10px 12px;
  text-align: left;
  cursor: pointer;
  background: #fff;
  border: 1px solid #edf0f5;
  border-radius: 8px;
  transition: background 0.16s ease, border-color 0.16s ease;
}

.shortcut-list button:hover {
  background: #f5f9ff;
  border-color: #b7d8ff;
}

.shortcut-list button > .el-icon:first-child {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  color: #409eff;
  background: #eef5ff;
  border-radius: 8px;
}

.shortcut-list b,
.shortcut-list small {
  display: block;
}

.shortcut-list b {
  margin-bottom: 2px;
  font-size: 14px;
  color: #1f2937;
}

.shortcut-list small {
  font-size: 12px;
  color: #8a94a6;
}

.shortcut-list button > .el-icon:last-child {
  display: none;
}

@media (max-width: 1380px) {
  .kpi-strip {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 1080px) {
  .overview-bar,
  .overview-bar__right {
    align-items: flex-start;
    flex-direction: column;
  }

  .dashboard-grid {
    grid-template-columns: 1fr;
  }

  .dashboard-column {
    min-width: 0;
  }

  .message-panel,
  .service-panel,
  .asset-panel,
  .shortcut-panel {
    min-height: auto;
  }
}

@media (max-width: 720px) {
  .kpi-strip,
  .service-list,
  .asset-list {
    grid-template-columns: 1fr;
  }
}
</style>
