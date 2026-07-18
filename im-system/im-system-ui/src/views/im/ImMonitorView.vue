<template>
  <div class="admin-page monitor-page">
    <PageHeader title="服务监控" description="基于 Nacos 注册中心的服务发现 + HTTP 健康探测，实时反映集群与长连接状态。" />

    <AdminTableSection class="monitor-section">
      <AdminListToolbar>
        <template #meta>
          <span class="monitor-toolbar__meta">{{ lastUpdated ? `更新于 ${lastUpdated}` : '等待刷新' }}</span>
        </template>
        <el-switch
          v-model="autoRefresh"
          size="small"
          inline-prompt
          active-text="自动"
          inactive-text="手动"
        />
        <span class="monitor-toolbar__interval">10s</span>
        <el-button :icon="Refresh" @click="loadAll">{{ t('common.refresh') }}</el-button>
      </AdminListToolbar>

      <div v-loading="loading" class="monitor-cards">
        <article
          v-for="svc in services"
          :key="svc.service"
          class="monitor-card"
          :class="{ 'is-down': svc.status === 'DOWN', 'is-connect': isConnect(svc.service) }"
          role="button"
          tabindex="0"
          @click="openService(svc)"
          @keydown.enter="openService(svc)"
        >
          <div class="monitor-card__head">
            <div class="monitor-card__title">
              <span class="monitor-card__signal" :class="`is-${statusTag(svc.status).type}`" />
              <span class="monitor-card__name">{{ svc.service }}</span>
            </div>
            <div class="monitor-card__badges">
              <el-tag :type="statusTag(svc.status).type" size="small" effect="light" round>{{ statusTag(svc.status).label }}</el-tag>
              <el-tag v-if="isConnect(svc.service)" type="warning" size="small" effect="plain" round>长连接</el-tag>
            </div>
          </div>

          <div class="monitor-card__stats">
            <div class="monitor-stat">
              <span class="monitor-stat__num">{{ svc.instanceCount }}</span>
              <span class="monitor-stat__label">实例数</span>
            </div>
            <div v-if="isConnect(svc.service)" class="monitor-stat">
              <span class="monitor-stat__num monitor-stat__num--accent">{{ svc.connections }}</span>
              <span class="monitor-stat__label">实时连接数</span>
            </div>
          </div>

          <div class="monitor-card__foot">
            <span>{{ svc.instanceCount ? `${svc.instanceCount} 个节点` : '无在线节点' }}</span>
            <span class="monitor-card__link">查看节点</span>
          </div>
        </article>

        <el-empty
          v-if="!loading && !services.length"
          description="未从注册中心读取到服务（Nacos 未连接或无注册实例）"
          :image-size="70"
          class="monitor-empty"
        />
      </div>
    </AdminTableSection>

    <el-dialog
      v-model="serviceDialogVisible"
      :title="selectedService?.service ? `${selectedService.service} 节点管理` : '服务节点管理'"
      width="900px"
      top="7vh"
      class="monitor-dialog"
    >
      <div v-if="selectedService" class="monitor-dialog__body">
        <div class="monitor-dialog__summary">
          <div>
            <h3>{{ selectedService.service }}</h3>
            <p>{{ instanceTotal }} 个节点，{{ selectedService.connections }} 个实时连接</p>
          </div>
          <el-tag :type="statusTag(selectedService.status).type" effect="light" round>
            {{ statusTag(selectedService.status).label }}
          </el-tag>
        </div>

        <el-table :data="instanceRows" stripe height="100%" class="monitor-node-table">
          <el-table-column label="节点地址" min-width="250">
            <template #default="{ row }">
              <div class="monitor-node-cell">
                <div class="monitor-node__main">
                  <span class="monitor-node__dot" :class="`is-${statusTag(row.status).type}`" />
                  <span class="monitor-node__addr">{{ row.secure ? 'https' : 'http' }}://{{ row.host }}:{{ row.port }}</span>
                </div>
                <span class="monitor-node-cell__meta">{{ metadataText(row.metadata) }}</span>
            </div>
            </template>
          </el-table-column>
          <el-table-column label="Nacos健康" width="96">
            <template #default="{ row }">
              <el-tag :type="statusTag(row.status).type" effect="light" size="small">{{ statusTag(row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="流量" width="92">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" effect="plain" size="small">
                {{ row.enabled ? '接入中' : '已摘除' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="集群" prop="clusterName" min-width="100" show-overflow-tooltip />
          <el-table-column label="权重" prop="weight" width="70" />
          <el-table-column v-if="isConnect(selectedService.service)" label="连接数" width="78">
            <template #default="{ row }">{{ row.connections ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="142" align="right">
            <template #default="{ row }">
              <div class="monitor-node-actions">
                <el-button size="small" :type="row.enabled ? 'warning' : 'success'" @click="toggleInstance(row)">
                  {{ row.enabled ? '摘除' : '恢复' }}
                </el-button>
                <el-button size="small" type="danger" text @click="deregisterInstance(row)">注销</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="monitor-dialog__pagination">
          <el-pagination
            v-model:current-page="instancePage"
            v-model:page-size="instancePageSize"
            :total="instanceTotal"
            :page-sizes="[5, 10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @current-change="loadInstances"
            @size-change="handleInstancePageSizeChange"
          />
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useI18n } from 'vue-i18n'
import PageHeader from '@/components/common/PageHeader.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminListToolbar from '@/components/common/AdminListToolbar.vue'
import { imAdminApi, type MonitorOverview, type ServiceHealth, type ServiceInstanceInfo } from '@/api'

const { t } = useI18n()
const overview = ref<MonitorOverview | null>(null)
const services = ref<ServiceHealth[]>([])
const loading = ref(false)
const lastUpdated = ref('')
const autoRefresh = ref(false)
const serviceDialogVisible = ref(false)
const selectedService = ref<ServiceHealth | null>(null)
const instanceRows = ref<ServiceInstanceInfo[]>([])
const instanceTotal = ref(0)
const instancePage = ref(1)
const instancePageSize = ref(10)
let timer: ReturnType<typeof setInterval> | undefined

function isConnect(name: string) {
  return name?.toLowerCase().includes('connect')
}

function statusTag(status: string): { type: 'success' | 'danger' | 'info'; label: string } {
  if (status === 'UP') return { type: 'success', label: '在线' }
  if (status === 'DOWN') return { type: 'danger', label: '离线' }
  return { type: 'info', label: '未探测' }
}

// 端口/协议等噪声元数据已通过地址展示，卡片里只保留业务相关标签
function nodeMeta(metadata: Record<string, string> | undefined) {
  const hidden = new Set(['netty', 'protocol', 'secure'])
  const out: Record<string, string> = {}
  Object.entries(metadata || {}).forEach(([key, value]) => {
    if (!hidden.has(key)) out[key] = value
  })
  return out
}

function metadataText(metadata: Record<string, string> | undefined) {
  const meta = nodeMeta(metadata)
  const text = Object.entries(meta).map(([key, value]) => `${key}=${value}`).join('，')
  return text || '-'
}

function openService(service: ServiceHealth) {
  selectedService.value = service
  instancePage.value = 1
  serviceDialogVisible.value = true
  void loadInstances()
}

function instanceKey(instance: ServiceInstanceInfo) {
  return {
    service: selectedService.value?.service || '',
    host: instance.host,
    port: instance.port
  }
}

async function toggleInstance(instance: ServiceInstanceInfo) {
  const nextEnabled = !instance.enabled
  await ElMessageBox.confirm(
    nextEnabled ? '确认恢复该节点接入流量？' : '确认摘除该节点流量？已有连接不一定会被立即断开。',
    nextEnabled ? '恢复节点' : '摘除节点',
    { type: nextEnabled ? 'success' : 'warning' }
  )
  const updated = await imAdminApi.monitor.setEnabled({ ...instanceKey(instance), enabled: nextEnabled })
  selectedService.value = updated
  services.value = services.value.map((service) => service.service === updated.service ? updated : service)
  ElMessage.success(nextEnabled ? '节点已恢复' : '节点已摘除')
  await refreshOverviewOnly()
  await loadInstances()
}

async function deregisterInstance(instance: ServiceInstanceInfo) {
  await ElMessageBox.confirm('确认从注册中心注销该节点？运行中的实例可能会自动重新注册。', '注销节点', { type: 'error' })
  await imAdminApi.monitor.deregister(instanceKey(instance))
  ElMessage.success('节点已注销')
  await loadAll()
  selectedService.value = services.value.find((item) => item.service === selectedService.value?.service) || null
  if (!selectedService.value) serviceDialogVisible.value = false
  await loadInstances()
}

async function loadAll() {
  loading.value = true
  try {
    const [ov, svc] = await Promise.all([imAdminApi.monitor.overview(), imAdminApi.monitor.services()])
    overview.value = ov
    services.value = svc || []
    lastUpdated.value = new Date().toLocaleTimeString()
  } finally {
    loading.value = false
  }
}

async function refreshOverviewOnly() {
  overview.value = await imAdminApi.monitor.overview()
  lastUpdated.value = new Date().toLocaleTimeString()
}

async function loadInstances() {
  if (!selectedService.value) return
  const result = await imAdminApi.monitor.instances({
    service: selectedService.value.service,
    pageNum: instancePage.value,
    pageSize: instancePageSize.value
  })
  instanceRows.value = result.records || result.list || []
  instanceTotal.value = result.total || 0
}

function handleInstancePageSizeChange() {
  instancePage.value = 1
  void loadInstances()
}

watch(autoRefresh, (on) => {
  if (timer) {
    clearInterval(timer)
    timer = undefined
  }
  if (on) {
    timer = setInterval(loadAll, 10000)
  }
})

onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
})

void loadAll()
</script>

<style scoped>
.monitor-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
  gap: 12px;
  overflow: hidden;
}

.monitor-page :deep(.page-header) {
  flex-shrink: 0;
}

.monitor-section {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  max-width: 100%;
  overflow: hidden;
}

.monitor-section :deep(.admin-list-toolbar),
.monitor-section :deep(.admin-table-section__toolbar) {
  flex-shrink: 0;
}

.monitor-toolbar__meta {
  color: var(--el-text-color-secondary);
}

.monitor-toolbar__interval {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  margin-left: -6px;
}

.monitor-cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 14px;
  align-content: start;
  flex: 1;
  max-width: 100%;
  min-height: 120px;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 2px 4px 16px 0;
  scrollbar-gutter: stable;
}

.monitor-card {
  min-width: 0;
  padding: 18px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);
  box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
  transition: border-color .18s ease, box-shadow .18s ease, transform .18s ease;
  cursor: pointer;
  outline: none;
}

.monitor-card:hover,
.monitor-card:focus-visible {
  border-color: var(--el-border-color);
  box-shadow: 0 8px 22px rgb(15 23 42 / 7%);
  transform: translateY(-1px);
}

.monitor-card:focus-visible {
  border-color: var(--el-color-primary);
}

.monitor-card.is-down {
  border-color: #ffe1e1;
  background: linear-gradient(180deg, #fff, #fffafa);
}

.monitor-card.is-connect {
  border-color: #ffdca8;
}

.monitor-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.monitor-card__title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.monitor-card__signal {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex: 0 0 auto;
  background: var(--el-color-info);
  box-shadow: 0 0 0 3px var(--el-fill-color-light);
}

.monitor-card__signal.is-success {
  background: var(--el-color-success);
  box-shadow: 0 0 0 3px #edf8e9;
}

.monitor-card__signal.is-danger {
  background: var(--el-color-danger);
  box-shadow: 0 0 0 3px #fff0f0;
}

.monitor-card__name {
  font-size: 16px;
  font-weight: 700;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.monitor-card__badges {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 0 0 auto;
}

.monitor-card__stats {
  display: flex;
  gap: 32px;
  margin: 18px 0 16px;
}

.monitor-stat {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.monitor-stat__num {
  font-size: 28px;
  font-weight: 700;
  color: var(--el-text-color-primary);
}

.monitor-stat__num--accent {
  color: var(--el-color-primary);
}

.monitor-stat__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}

.monitor-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-lighter);
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.monitor-card__link {
  color: var(--el-color-primary);
  font-weight: 600;
}

.monitor-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.monitor-node--empty {
  color: var(--el-text-color-placeholder);
}

:global(.monitor-dialog.el-dialog) {
  display: flex;
  flex-direction: column;
  height: 620px;
  max-width: calc(100vw - 48px);
  max-height: calc(100vh - 56px);
}

.monitor-dialog :deep(.el-dialog__body) {
  flex: 1;
  min-height: 0;
  box-sizing: border-box;
  padding: 12px 24px 18px;
  overflow: hidden;
}

.monitor-dialog :deep(.el-dialog__header) {
  flex-shrink: 0;
  padding: 20px 24px 14px;
  margin-right: 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.monitor-dialog__body {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  gap: 14px;
}

.monitor-dialog__summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  width: 100%;
  box-sizing: border-box;
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: #fafcff;
}

.monitor-dialog__summary > div {
  min-width: 0;
}

.monitor-dialog__summary h3 {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  line-height: 22px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.monitor-dialog__summary p {
  margin: 4px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.monitor-dialog__summary :deep(.el-tag) {
  flex: 0 0 auto;
}

.monitor-node-table {
  flex: 1;
  width: 100%;
  min-height: 0;
}

.monitor-node-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.monitor-node-table :deep(.el-scrollbar__bar.is-horizontal) {
  display: none;
}

.monitor-node-table :deep(.el-table__header th) {
  height: 42px;
  background: #fbfcff;
  color: var(--el-text-color-secondary);
  font-weight: 600;
}

.monitor-node-table :deep(.el-table__row) {
  height: 54px;
}

.monitor-node-table :deep(.el-table__cell) {
  border-color: var(--el-border-color-lighter);
}

.monitor-node-table :deep(.el-table__empty-block) {
  min-height: 180px;
}

.monitor-node-cell {
  display: flex;
  flex-direction: column;
  min-width: 0;
  gap: 4px;
}

.monitor-node-cell__meta {
  display: block;
  max-width: 100%;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.monitor-node-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  white-space: nowrap;
}

.monitor-dialog__pagination {
  display: flex;
  flex-shrink: 0;
  justify-content: flex-end;
  padding-top: 2px;
}

.monitor-node__main {
  display: flex;
  align-items: center;
  min-width: 0;
  gap: 8px;
}

.monitor-node__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
  background: var(--el-color-info);
}

.monitor-node__dot.is-success {
  background: var(--el-color-success);
}

.monitor-node__dot.is-danger {
  background: var(--el-color-danger);
}

.monitor-node__addr {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  min-width: 0;
}

.monitor-node__conn {
  color: var(--el-color-primary);
  font-weight: 600;
}

.monitor-node__meta {
  margin-left: 2px;
}

.monitor-empty {
  grid-column: 1 / -1;
}

@media (max-width: 760px) {
  .monitor-cards {
    grid-template-columns: 1fr;
  }

  .monitor-card__head,
  .monitor-dialog__summary {
    align-items: flex-start;
  }

  .monitor-card__badges {
    justify-content: flex-start;
  }
}
</style>
