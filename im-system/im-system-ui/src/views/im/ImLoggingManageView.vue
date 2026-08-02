<template>
  <div class="admin-page logging-page">
    <AdminTableSection class="logging-main-section">

    <AdminQueryBar v-if="activeSection !== 'cleanup'" :title="t('common.filters')" :default-expanded="false" compact>
        <el-col :span="7" :xs="24" :sm="12" :md="8" :lg="7">
          <el-date-picker
            v-model="query.timeRange"
            type="datetimerange"
            value-format="YYYY-MM-DD HH:mm:ss"
            :start-placeholder="t('im.logging.startTime')"
            :end-placeholder="t('im.logging.endTime')"
            clearable
          />
        </el-col>
        <el-col :span="4" :xs="24" :sm="12" :md="8" :lg="4">
          <el-select v-model="query.service" :placeholder="t('im.logging.service')" clearable filterable>
            <el-option v-for="item in serviceOptions" :key="item" :label="item" :value="item" />
          </el-select>
        </el-col>
        <el-col :span="3" :xs="24" :sm="12" :md="8" :lg="3">
          <el-input v-model.trim="query.env" :placeholder="t('im.logging.env')" clearable @keyup.enter="reload" />
        </el-col>
        <el-col :span="3" :xs="24" :sm="12" :md="8" :lg="3">
          <el-select v-model="query.level" :placeholder="t('im.logging.level')" clearable>
            <el-option v-for="level in levelOptions" :key="level" :label="level" :value="level" />
          </el-select>
        </el-col>
        <el-col :span="4" :xs="24" :sm="12" :md="8" :lg="4">
          <el-input v-model.trim="query.traceId" :placeholder="t('im.logging.traceId')" clearable @keyup.enter="reload" />
        </el-col>
        <el-col :span="3" :xs="24" :sm="12" :md="8" :lg="3">
          <el-input v-model.trim="query.keyword" :placeholder="t('im.logging.keyword')" clearable @keyup.enter="reload" />
        </el-col>
        <el-col :span="24">
          <div class="admin-query-actions">
            <el-button type="primary" :icon="Search" @click="reload">{{ t('common.search') }}</el-button>
            <el-button :icon="Refresh" @click="resetQuery">{{ t('common.reset') }}</el-button>
          </div>
        </el-col>
      </AdminQueryBar>

      <section v-if="activeSection === 'analysis'" class="logging-analysis">
        <div class="logging-summary">
          <div v-for="card in metricCards" :key="card.key" class="logging-summary__item">
            <div class="logging-summary__text">
              <span>{{ card.label }}</span>
              <em>{{ card.caption }}</em>
            </div>
            <strong :class="card.tone">{{ card.value }}</strong>
          </div>
        </div>

        <div class="logging-analysis__grid">
          <section class="logging-panel logging-panel--wide">
            <h3>{{ t('im.logging.trend') }}</h3>
            <AdminTablePanel :data="trendItems" compact>
              <el-table-column prop="bucket" :label="t('im.logging.bucket')" min-width="180" />
              <el-table-column :label="t('im.logging.count')" width="120">
                <template #default="{ row }">{{ formatNumber(row.count) }}</template>
              </el-table-column>
              <el-table-column :label="t('im.logging.distribution')" min-width="220">
                <template #default="{ row }">
                  <div class="logging-bar"><i :style="{ width: trendWidth(row.count) }" /></div>
                </template>
              </el-table-column>
            </AdminTablePanel>
          </section>

          <section class="logging-panel">
            <h3>{{ t('im.logging.topServices') }}</h3>
            <div class="logging-rank-list">
              <div v-for="item in overview.topServices" :key="item.name" class="logging-rank-list__item">
                <span>{{ item.name || '-' }}</span>
                <strong>{{ formatNumber(item.count) }}</strong>
              </div>
              <el-empty v-if="!overview.topServices.length" :description="t('common.noData')" :image-size="64" />
            </div>
          </section>

          <section class="logging-panel">
            <h3>{{ t('im.logging.topErrors') }}</h3>
            <div class="logging-rank-list">
              <div v-for="item in overview.topErrors" :key="item.name" class="logging-rank-list__item">
                <span>{{ item.name || '-' }}</span>
                <strong>{{ formatNumber(item.count) }}</strong>
              </div>
              <el-empty v-if="!overview.topErrors.length" :description="t('common.noData')" :image-size="64" />
            </div>
          </section>

          <section class="logging-panel">
            <h3>{{ t('im.logging.topAddresses') }}</h3>
            <div class="logging-rank-list">
              <div v-for="item in overview.topAddresses" :key="item.name" class="logging-rank-list__item">
                <span>{{ item.name || '-' }}</span>
                <strong>{{ formatNumber(item.count) }}</strong>
              </div>
              <el-empty v-if="!overview.topAddresses.length" :description="t('common.noData')" :image-size="64" />
            </div>
          </section>
        </div>
      </section>

      <section v-else-if="activeSection === 'cleanup'" class="logging-cleanup">
        <div class="logging-cleanup__layout">
          <section class="logging-cleanup__panel logging-cleanup__panel--main">
            <div class="logging-cleanup__head">
              <div>
                <h3>{{ t('im.logging.cleanupScope') }}</h3>
                <p>{{ t('im.logging.cleanupScopeDesc') }}</p>
              </div>
            </div>

            <el-form :model="cleanupForm" label-position="top" class="logging-cleanup__form">
              <el-row :gutter="18">
                <el-col :span="10" :xs="24" :sm="12" :md="10">
                  <el-form-item :label="t('im.logging.module')">
                    <el-input v-model.trim="cleanupForm.module" :placeholder="t('im.logging.allModules')" clearable />
                  </el-form-item>
                </el-col>
                <el-col :span="14" :xs="24" :sm="12" :md="14">
                  <el-form-item :label="t('im.logging.cutoff')" required>
                    <el-date-picker
                      v-model="cleanupForm.cutoff"
                      type="datetime"
                      value-format="YYYY-MM-DD HH:mm:ss"
                      :placeholder="t('im.logging.cutoffPlaceholder')"
                    />
                  </el-form-item>
                </el-col>
              </el-row>
            </el-form>

            <div class="logging-cleanup__summary">
              <div v-for="item in cleanupCards" :key="item.key">
                <span>{{ item.label }}</span>
                <strong>{{ item.value }}</strong>
                <em>{{ item.hint }}</em>
              </div>
            </div>
          </section>

          <aside class="logging-cleanup__panel logging-cleanup__panel--danger">
            <div class="logging-cleanup__head">
              <div>
                <h3>{{ t('im.logging.cleanupSafety') }}</h3>
                <p>{{ t('im.logging.cleanupSafetyDesc') }}</p>
              </div>
            </div>

            <ul class="logging-cleanup__tips">
              <li>{{ t('im.logging.cleanupIrreversible') }}</li>
              <li>{{ t('im.logging.cleanupBackupTip') }}</li>
            </ul>

            <div class="logging-cleanup__confirm">
              <span>{{ t('im.logging.confirmCleanup') }}</span>
              <el-switch
                v-model="cleanupForm.confirmed"
                :active-text="t('common.confirm')"
                inline-prompt
              />
            </div>

            <el-button
              type="danger"
              :icon="Delete"
              :loading="cleanupLoading"
              :disabled="!cleanupForm.confirmed"
              @click="submitCleanup"
            >
              {{ t('im.logging.executeCleanup') }}
            </el-button>
          </aside>
        </div>
      </section>

      <template v-else>
        <AdminListToolbar class="logging-toolbar">
          <template #meta>
            {{ t('im.logging.selected', { count: selectedRows.length }) }}
          </template>
          <el-button type="danger" plain :icon="Delete" :disabled="!selectedRows.length" @click="batchDelete">
            {{ t('common.batchDelete') }}
          </el-button>
          <el-button :icon="Refresh" @click="reload">{{ t('common.refresh') }}</el-button>
        </AdminListToolbar>

        <AdminTablePanel :data="rows" row-key="id" v-loading="loading" stripe @selection-change="selectedRows = $event">
          <el-table-column type="selection" width="46" />
          <el-table-column prop="timestamp" :label="t('im.logging.timestamp')" width="170" />
          <el-table-column :label="t('im.logging.level')" width="90">
            <template #default="{ row }">
              <el-tag :type="levelType(row.level)" effect="light">{{ row.level || '-' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="service" :label="t('im.logging.service')" width="150" />
          <el-table-column prop="module" :label="t('im.logging.module')" width="130" />
          <el-table-column prop="env" :label="t('im.logging.env')" width="90" />
          <el-table-column prop="traceId" :label="t('im.logging.traceId')" width="220" />
          <el-table-column prop="userId" :label="t('detailFields.userId')" width="110" />
          <el-table-column prop="address" :label="t('im.logging.address')" width="140" />
          <el-table-column prop="message" :label="t('im.logging.message')" min-width="280" />
          <el-table-column prop="exception" :label="t('im.logging.exception')" min-width="220" />
          <el-table-column fixed="right" :label="t('common.actions')" width="150">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">{{ t('common.detail') }}</el-button>
              <el-button
                link
                type="primary"
                :disabled="!hasTrace(row)"
                @click="openTrace(row)"
              >
                {{ t('im.logging.trace') }}
              </el-button>
            </template>
          </el-table-column>
        </AdminTablePanel>

        <AdminTablePagination
          :page-num="pagination.pageNum"
          :page-size="pagination.pageSize"
          :total="total"
          @page-change="changePage"
          @size-change="changeSize"
        />
      </template>
    </AdminTableSection>

    <el-dialog v-model="detailVisible" :title="t('im.logging.detailTitle')" width="980px" class="logging-detail-dialog">
      <div v-if="currentLog" v-loading="detailLoading" class="logging-detail">
        <div v-for="field in detailFields" :key="field.key" class="logging-detail__item">
          <span>{{ field.label }}</span>
          <strong>{{ displayValue(currentLog[field.key]) }}</strong>
        </div>
        <div class="logging-detail__block">
          <span>{{ t('im.logging.message') }}</span>
          <pre>{{ currentLog.message || '-' }}</pre>
        </div>
        <div class="logging-detail__block">
          <span>{{ t('im.logging.exception') }}</span>
          <pre>{{ currentLog.exception || '-' }}</pre>
        </div>
        <div class="logging-detail__block logging-detail__block--half">
          <span>{{ t('im.logging.tags') }}</span>
          <pre>{{ currentLog.tags || '-' }}</pre>
        </div>
        <div class="logging-detail__block logging-detail__block--half">
          <span>{{ t('im.logging.context') }}</span>
          <pre>{{ currentLog.context || '-' }}</pre>
        </div>
      </div>
    </el-dialog>

    <el-dialog v-model="traceVisible" :title="t('im.logging.traceTitle')" width="1120px" class="logging-trace-dialog">
      <div v-loading="traceLoading" class="logging-trace">
        <section class="logging-trace__summary">
          <div>
            <span>{{ t('im.logging.traceId') }}</span>
            <strong>{{ currentTrace?.traceId || '-' }}</strong>
          </div>
          <div>
            <span>{{ t('im.logging.total') }}</span>
            <strong>{{ formatNumber(currentTrace?.total) }}</strong>
          </div>
          <div>
            <span>{{ t('im.logging.error') }}</span>
            <strong class="danger">{{ formatNumber(currentTrace?.errors) }}</strong>
          </div>
          <div>
            <span>{{ t('im.logging.duration') }}</span>
            <strong>{{ formatDuration(currentTrace?.durationMs) }}</strong>
          </div>
        </section>

        <section class="logging-trace__grid">
          <div class="logging-trace__panel">
            <h3>{{ t('im.logging.traceTimeline') }}</h3>
            <div v-if="currentTrace?.spans?.length" class="logging-trace-spans">
              <div v-for="span in currentTrace.spans" :key="span.spanId || `${span.service}-${span.logger}`" class="logging-trace-span">
                <div class="logging-trace-span__meta">
                  <strong>{{ span.service || '-' }}</strong>
                  <span>{{ span.module || '-' }}</span>
                  <em :class="{ danger: span.error }">{{ formatDuration(span.durationMs) }} · {{ span.logs || 0 }}</em>
                </div>
                <div class="logging-trace-span__bar">
                  <i :class="{ danger: span.error }" :style="{ width: traceSpanWidth(span.durationMs) }" />
                </div>
                <p>{{ span.spanId || span.logger || '-' }}</p>
              </div>
            </div>
            <el-empty v-else :description="t('common.noData')" :image-size="64" />
          </div>

          <div class="logging-trace__panel">
            <h3>{{ t('im.logging.traceLogs') }}</h3>
            <div v-if="currentTrace?.logs?.length" class="logging-trace-logs">
              <div v-for="item in currentTrace.logs" :key="item.id" class="logging-trace-log">
                <div class="logging-trace-log__head">
                  <span>{{ item.timestamp }}</span>
                  <el-tag :type="levelType(item.level)" effect="light">{{ item.level || '-' }}</el-tag>
                  <strong>{{ item.service || '-' }}</strong>
                </div>
                <pre>{{ item.message || '-' }}</pre>
                <pre v-if="item.exception" class="danger">{{ item.exception }}</pre>
              </div>
            </div>
            <el-empty v-else :description="t('common.noData')" :image-size="64" />
          </div>
        </section>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { Delete, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminListToolbar from '@/components/common/AdminListToolbar.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import { imAdminApi } from '@/api'
import { normalizePageResult } from '@/utils/pagination'
import type { AdminQuery, AdminRecord } from '@/api/modules/im'

interface LogRow extends AdminRecord {
  id: string
  timestamp?: string
  level?: string
  module?: string
  service?: string
  env?: string
  traceId?: string
  spanId?: string
  requestId?: string
  userId?: string | number
  address?: string
  logger?: string
  thread?: string
  message?: string
  exception?: string
  tags?: string
  context?: string
}

interface TopItem {
  name: string
  count: number
}

interface Bucket {
  bucket: string
  count: number
}

interface Overview {
  total: number
  error: number
  warn: number
  services: number
  errorRate: number
  levels: Record<string, number>
  trend: Bucket[]
  topServices: TopItem[]
  topAddresses: TopItem[]
  topErrors: TopItem[]
}

interface TraceSpan {
  spanId?: string
  service?: string
  module?: string
  logger?: string
  startTime?: string
  endTime?: string
  durationMs?: number
  logs?: number
  error?: boolean
}

interface TraceLog {
  id: string
  timestamp?: string
  level?: string
  service?: string
  module?: string
  spanId?: string
  message?: string
  exception?: string
}

interface TraceView {
  traceId?: string
  total?: number
  errors?: number
  startTime?: string
  endTime?: string
  durationMs?: number
  spans?: TraceSpan[]
  logs?: TraceLog[]
}

const route = useRoute()
const { t } = useI18n()

const levelOptions = ['TRACE', 'DEBUG', 'INFO', 'WARN', 'ERROR']
const defaultRange = () => [
  dayjs().subtract(24, 'hour').format('YYYY-MM-DD HH:mm:ss'),
  dayjs().format('YYYY-MM-DD HH:mm:ss')
]

const query = reactive({
  timeRange: defaultRange() as string[],
  service: '',
  module: '',
  env: '',
  level: '',
  traceId: '',
  keyword: ''
})

const pagination = reactive({ pageNum: 1, pageSize: 20 })
const rows = ref<LogRow[]>([])
const selectedRows = ref<LogRow[]>([])
const total = ref(0)
const loading = ref(false)
const serviceOptions = ref<string[]>([])
const detailVisible = ref(false)
const detailLoading = ref(false)
const currentLog = ref<LogRow | null>(null)
const traceVisible = ref(false)
const traceLoading = ref(false)
const currentTrace = ref<TraceView | null>(null)
const cleanupLoading = ref(false)
const cleanupForm = reactive({
  module: '',
  cutoff: dayjs().subtract(30, 'day').format('YYYY-MM-DD HH:mm:ss'),
  confirmed: false
})
const overview = reactive<Overview>({
  total: 0,
  error: 0,
  warn: 0,
  services: 0,
  errorRate: 0,
  levels: {},
  trend: [],
  topServices: [],
  topAddresses: [],
  topErrors: []
})

const activeSection = computed(() => {
  const tab = route.meta?.tab
  return tab === 'analysis' || tab === 'cleanup' ? tab : 'logs'
})
const pageTitle = computed(() => t(`im.logging.${activeSection.value}Title`))
const trendItems = computed(() => overview.trend || [])
const maxTrend = computed(() => Math.max(1, ...trendItems.value.map((item) => Number(item.count || 0))))
const metricCards = computed(() => [
  { key: 'total', label: t('im.logging.total'), value: formatNumber(overview.total), caption: t('im.logging.totalHint'), tone: '' },
  { key: 'error', label: t('im.logging.error'), value: formatNumber(overview.error), caption: `${overview.errorRate || 0}%`, tone: 'danger' },
  { key: 'warn', label: t('im.logging.warn'), value: formatNumber(overview.warn), caption: t('im.logging.warnHint'), tone: 'warning' },
  { key: 'service', label: t('im.logging.serviceCount'), value: formatNumber(overview.services), caption: t('im.logging.serviceHint'), tone: '' }
])
const cleanupRetentionText = computed(() => {
  if (!cleanupForm.cutoff) return '-'
  const days = dayjs().diff(dayjs(cleanupForm.cutoff), 'day')
  return t('im.logging.days', { count: Math.max(0, days) })
})
const cleanupCards = computed(() => [
  {
    key: 'module',
    label: t('im.logging.affectedModule'),
    value: cleanupForm.module || t('im.logging.allModules'),
    hint: t('im.logging.affectedModuleHint')
  },
  {
    key: 'cutoff',
    label: t('im.logging.cleanupBefore'),
    value: cleanupForm.cutoff || '-',
    hint: t('im.logging.cleanupBeforeHint')
  },
  {
    key: 'retention',
    label: t('im.logging.retentionDays'),
    value: cleanupRetentionText.value,
    hint: t('im.logging.retentionHint')
  }
])

const detailFields = computed(() => [
  { key: 'timestamp', label: t('im.logging.timestamp') },
  { key: 'level', label: t('im.logging.level') },
  { key: 'service', label: t('im.logging.service') },
  { key: 'module', label: t('im.logging.module') },
  { key: 'env', label: t('im.logging.env') },
  { key: 'traceId', label: t('im.logging.traceId') },
  { key: 'spanId', label: t('im.logging.spanId') },
  { key: 'requestId', label: t('im.logging.requestId') },
  { key: 'userId', label: t('detailFields.userId') },
  { key: 'address', label: t('im.logging.address') },
  { key: 'logger', label: t('im.logging.logger') },
  { key: 'thread', label: t('im.logging.thread') }
] as Array<{ key: keyof LogRow; label: string }>)

const maxTraceDuration = computed(() => Math.max(1, ...(currentTrace.value?.spans || []).map((item) => Number(item.durationMs || 0))))

function buildQuery(): AdminQuery {
  const [start, end] = query.timeRange || []
  const payload: AdminQuery = {
    pageNum: pagination.pageNum,
    pageSize: pagination.pageSize,
    service: query.service,
    module: query.module,
    env: query.env,
    level: query.level,
    traceId: query.traceId,
    keyword: query.keyword,
    start,
    end
  }
  Object.keys(payload).forEach((key) => {
    const value = payload[key]
    if (value === '' || value === undefined || value === null) {
      delete payload[key]
    }
  })
  return payload
}

async function loadServices() {
  try {
    serviceOptions.value = await imAdminApi.logging.services(query.env)
  } catch {
    serviceOptions.value = []
  }
}

async function loadOverview() {
  try {
    const data = await imAdminApi.logging.overview(buildQuery()) as unknown as Overview
    Object.assign(overview, {
      total: Number(data?.total || 0),
      error: Number(data?.error || 0),
      warn: Number(data?.warn || 0),
      services: Number(data?.services || 0),
      errorRate: Number(data?.errorRate || 0),
      levels: data?.levels || {},
      trend: data?.trend || [],
      topServices: data?.topServices || [],
      topAddresses: data?.topAddresses || [],
      topErrors: data?.topErrors || []
    })
  } catch {
    Object.assign(overview, {
      total: 0,
      error: 0,
      warn: 0,
      services: 0,
      errorRate: 0,
      levels: {},
      trend: [],
      topServices: [],
      topAddresses: [],
      topErrors: []
    })
  }
}

async function loadLogs() {
  loading.value = true
  try {
    const raw = await imAdminApi.logging.logs(buildQuery())
    const page = normalizePageResult<LogRow>(raw, pagination)
    rows.value = page.records
    total.value = page.total
    pagination.pageNum = page.pageNum
    pagination.pageSize = page.pageSize
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function reload() {
  pagination.pageNum = 1
  await Promise.all([loadServices(), loadOverview(), activeSection.value === 'logs' ? loadLogs() : Promise.resolve()])
}

function resetQuery() {
  Object.assign(query, {
    timeRange: defaultRange(),
    service: '',
    module: '',
    env: '',
    level: '',
    traceId: '',
    keyword: ''
  })
  void reload()
}

function changePage(page: number) {
  pagination.pageNum = page
  void loadLogs()
}

function changeSize(size: number) {
  pagination.pageSize = size
  pagination.pageNum = 1
  void loadLogs()
}

async function openDetail(row: LogRow) {
  currentLog.value = row
  detailVisible.value = true
  detailLoading.value = true
  try {
    currentLog.value = await imAdminApi.logging.detail(row.id) as LogRow
  } finally {
    detailLoading.value = false
  }
}

async function openTrace(row: LogRow) {
  if (!hasTrace(row)) {
    return
  }
  traceVisible.value = true
  traceLoading.value = true
  currentTrace.value = null
  try {
    const [start, end] = query.timeRange || []
    currentTrace.value = await imAdminApi.logging.trace({
      traceId: row.traceId,
      start,
      end
    }) as TraceView
  } finally {
    traceLoading.value = false
  }
}

function hasTrace(row: LogRow) {
  return Boolean(row.traceId && row.traceId !== '-')
}

async function batchDelete() {
  await ElMessageBox.confirm(t('im.logging.deleteConfirm', { count: selectedRows.value.length }), t('common.warning'), {
    type: 'warning'
  })
  await imAdminApi.logging.batchRemove(selectedRows.value.map((row) => row.id))
  ElMessage.success(t('common.success'))
  selectedRows.value = []
  await reload()
}

async function submitCleanup() {
  if (!cleanupForm.cutoff || !cleanupForm.confirmed) {
    ElMessage.warning(t('im.logging.confirmCleanupTip'))
    return
  }
  await ElMessageBox.confirm(t('im.logging.cleanupConfirm'), t('common.warning'), { type: 'warning' })
  cleanupLoading.value = true
  try {
    await imAdminApi.logging.cleanup({
      module: cleanupForm.module,
      cutoff: cleanupForm.cutoff,
      confirmed: cleanupForm.confirmed
    })
    ElMessage.success(t('common.success'))
    await loadOverview()
  } finally {
    cleanupLoading.value = false
  }
}

function levelType(level?: string) {
  if (level === 'ERROR') return 'danger'
  if (level === 'WARN') return 'warning'
  if (level === 'INFO') return 'success'
  return 'info'
}

function trendWidth(count: number) {
  return `${Math.max(4, Math.round((Number(count || 0) * 100) / maxTrend.value))}%`
}

function displayValue(value: unknown) {
  return value === undefined || value === null || value === '' ? '-' : String(value)
}

function formatNumber(value: unknown) {
  return Number(value || 0).toLocaleString()
}

function formatDuration(value: unknown) {
  const ms = Number(value || 0)
  if (ms < 1000) return `${ms}ms`
  return `${(ms / 1000).toFixed(ms < 10_000 ? 2 : 1)}s`
}

function traceSpanWidth(value: unknown) {
  return `${Math.max(6, Math.round((Number(value || 0) * 100) / maxTraceDuration.value))}%`
}

watch(
  () => activeSection.value,
  () => {
    void reload()
  }
)

onMounted(() => {
  void reload()
})
</script>

<style scoped>
.logging-page {
  gap: 0;
}

.logging-main-section {
  flex: 1 1 0;
  min-height: 0;
}

.logging-analysis {
  display: flex;
  flex: 1 1 0;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.logging-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  flex-shrink: 0;
  gap: 0;
  margin: 0 0 10px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--app-panel-bg);
}

.logging-summary__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
  height: 54px;
  padding: 0 16px;
  border-right: 1px solid var(--app-border-light);
}

.logging-summary__item:last-child {
  border-right: 0;
}

.logging-summary__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.logging-summary__text span,
.logging-summary__text em {
  overflow: hidden;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-style: normal;
  line-height: 1.35;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-summary__text span {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 500;
}

.logging-summary__item strong {
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
  line-height: 1.1;
}

.logging-summary__item strong.danger {
  color: var(--el-color-danger);
}

.logging-summary__item strong.warning {
  color: var(--el-color-warning);
}

.logging-analysis__grid {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(260px, 1fr);
  grid-template-rows: repeat(3, minmax(0, 1fr));
  flex: 1 1 0;
  gap: 10px;
  min-height: 0;
  overflow: hidden;
}

.logging-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: 10px 12px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--app-panel-bg);
  overflow: hidden;
}

.logging-panel h3 {
  flex-shrink: 0;
  margin: 0 0 8px;
  color: var(--app-text);
  font-size: 13px;
  font-weight: 600;
  line-height: 22px;
}

.logging-panel--wide {
  grid-row: 1 / span 3;
}

.logging-bar {
  width: 100%;
  height: 6px;
  overflow: hidden;
  border-radius: 999px;
  background: var(--el-fill-color-light);
}

.logging-bar i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--el-color-primary);
}

.logging-rank-list {
  display: flex;
  flex-direction: column;
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.logging-rank-list__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 34px;
  border-bottom: 1px solid var(--app-border-light);
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.logging-rank-list__item span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-rank-list__item strong {
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.logging-cleanup {
  flex: 1 1 0;
  min-height: 0;
  padding: 16px;
  overflow: auto;
}

.logging-cleanup__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  max-width: 1280px;
}

.logging-cleanup__panel {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);
  padding: 20px 22px;
}

.logging-cleanup__panel--danger {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-height: 256px;
}

.logging-cleanup__panel--danger .el-button {
  align-self: stretch;
  height: 40px;
  font-weight: 600;
}

.logging-cleanup__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 18px;
}

.logging-cleanup__head h3 {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
}

.logging-cleanup__head p {
  margin: 6px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.5;
}

.logging-cleanup__form {
  max-width: none;
}

.logging-cleanup__form :deep(.el-form-item__label) {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  font-weight: 500;
}

.logging-cleanup__form :deep(.el-input),
.logging-cleanup__form :deep(.el-date-editor) {
  width: 100%;
}

.logging-cleanup__summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-top: 10px;
}

.logging-cleanup__summary > div {
  min-width: 0;
  border: 1px solid var(--el-border-color-extra-light);
  border-radius: 6px;
  background: var(--el-fill-color-extra-light);
  padding: 14px 16px;
}

.logging-cleanup__summary span,
.logging-cleanup__summary em {
  display: block;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.4;
}

.logging-cleanup__summary strong {
  display: block;
  margin: 8px 0 4px;
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-cleanup__tips {
  display: grid;
  gap: 10px;
  margin: 0;
  padding: 0;
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.6;
  list-style: none;
}

.logging-cleanup__tips li {
  position: relative;
  padding-left: 16px;
}

.logging-cleanup__tips li::before {
  position: absolute;
  top: 9px;
  left: 0;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--el-color-danger);
  content: '';
}

.logging-cleanup__confirm {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border: 1px solid var(--el-color-danger-light-7);
  border-radius: 6px;
  background: var(--el-color-danger-light-9);
  padding: 12px 14px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
}

.logging-table {
  flex: 1 1 0;
  min-height: 0;
}

.logging-toolbar {
  flex-shrink: 0;
  margin-bottom: 10px;
}

.logging-detail {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.logging-detail__item,
.logging-detail__block {
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid var(--app-border-light);
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
}

.logging-detail__item span,
.logging-detail__block span {
  display: block;
  margin-bottom: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.logging-detail__item strong {
  display: block;
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-detail__block {
  grid-column: span 3;
}

.logging-detail__block--half {
  grid-column: span 3;
}

.logging-detail__block pre {
  max-height: 220px;
  margin: 0;
  overflow: auto;
  color: var(--el-text-color-primary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.logging-trace {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 560px;
}

.logging-trace__summary {
  display: grid;
  grid-template-columns: 2fr repeat(3, minmax(120px, 1fr));
  gap: 10px;
}

.logging-trace__summary > div,
.logging-trace__panel {
  border: 1px solid var(--app-border-light);
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
}

.logging-trace__summary > div {
  min-width: 0;
  padding: 10px 12px;
}

.logging-trace__summary span {
  display: block;
  margin-bottom: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.logging-trace__summary strong {
  display: block;
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-trace__summary strong.danger {
  color: var(--el-color-danger);
}

.logging-trace__grid {
  display: grid;
  grid-template-columns: minmax(320px, 0.9fr) minmax(0, 1.4fr);
  flex: 1 1 0;
  gap: 12px;
  min-height: 0;
}

.logging-trace__panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: 12px;
}

.logging-trace__panel h3 {
  margin: 0 0 10px;
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
}

.logging-trace-spans,
.logging-trace-logs {
  flex: 1 1 0;
  min-height: 0;
  overflow: auto;
}

.logging-trace-span {
  padding: 10px 0;
  border-bottom: 1px solid var(--app-border-light);
}

.logging-trace-span__meta,
.logging-trace-log__head {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.logging-trace-span__meta strong,
.logging-trace-log__head strong {
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-trace-span__meta span,
.logging-trace-log__head span,
.logging-trace-span p {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.logging-trace-span__meta em {
  margin-left: auto;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-style: normal;
}

.logging-trace-span__meta em.danger {
  color: var(--el-color-danger);
}

.logging-trace-span__bar {
  height: 7px;
  margin: 8px 0 6px;
  overflow: hidden;
  border-radius: 999px;
  background: var(--el-fill-color);
}

.logging-trace-span__bar i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--el-color-primary);
}

.logging-trace-span__bar i.danger {
  background: var(--el-color-danger);
}

.logging-trace-span p {
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logging-trace-log {
  padding: 10px 0;
  border-bottom: 1px solid var(--app-border-light);
}

.logging-trace-log pre {
  margin: 6px 0 0;
  color: var(--el-text-color-primary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}

.logging-trace-log pre.danger {
  color: var(--el-color-danger);
}

@media (max-width: 1280px) {
  .logging-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .logging-analysis__grid {
    grid-template-columns: 1fr;
    grid-template-rows: none;
    overflow: auto;
  }

  .logging-panel,
  .logging-panel--wide {
    grid-row: auto;
    min-height: 220px;
  }
}

@media (max-width: 768px) {
  .logging-summary,
  .logging-analysis__grid,
  .logging-detail {
    grid-template-columns: 1fr;
  }

  .logging-detail__block {
    grid-column: auto;
  }

  .logging-trace__summary,
  .logging-trace__grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 1180px) {
  .logging-cleanup__layout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 900px) {
  .logging-cleanup__summary {
    grid-template-columns: 1fr;
  }
}
</style>
