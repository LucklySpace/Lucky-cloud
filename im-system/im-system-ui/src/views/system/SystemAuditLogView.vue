<template>
  <div class="admin-page">
    <PageHeader :title="t('page.system.audit.title')" :description="t('page.system.audit.description')" />

    <AdminTableSection>
      <AdminQueryBar>
        <el-col :xs="24" :sm="12" :md="7" :lg="5">
          <el-input v-model="query.keyword" clearable :placeholder="t('page.system.audit.search')" @keyup.enter="loadData" />
        </el-col>
        <el-col :xs="24" :sm="12" :md="5" :lg="4">
          <el-input-number v-model="query.adminUserId" :min="1" controls-position="right" :placeholder="t('page.system.audit.adminUserId')" />
        </el-col>
        <el-col :xs="24" :sm="12" :md="5" :lg="4">
          <el-input v-model="query.actionModule" clearable :placeholder="t('page.system.audit.module')" />
        </el-col>
        <el-col :xs="24" :sm="12" :md="4" :lg="3">
          <el-select v-model="query.requestMethod" clearable :placeholder="t('page.system.audit.method')">
            <el-option v-for="method in methods" :key="method" :label="method" :value="method" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="4" :lg="3">
          <el-select v-model="query.status" clearable :placeholder="t('common.status')">
            <el-option :label="t('page.system.audit.success')" :value="1" />
            <el-option :label="t('page.system.audit.failed')" :value="0" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="24" :md="10" :lg="7">
          <el-date-picker
            v-model="dateRange"
            type="datetimerange"
            start-placeholder="Start"
            end-placeholder="End"
            value-format="YYYY-MM-DDTHH:mm:ssZ"
          />
        </el-col>
        <el-col :xs="24" :lg="9" class="admin-query-actions">
          <el-button type="primary" :icon="Search" @click="loadData">{{ t('common.search') }}</el-button>
          <el-button :icon="RefreshLeft" @click="reset">{{ t('common.reset') }}</el-button>
          <el-button :icon="Delete" @click="openCleanup">{{ t('page.system.audit.cleanup') }}</el-button>
          <el-button type="danger" plain :icon="Delete" :disabled="selectedRows.length === 0" @click="batchRemove">
            {{ t('common.batchDelete') }}
          </el-button>
        </el-col>
      </AdminQueryBar>

      <AdminTablePanel :data="records" v-loading="loading" stripe row-key="id" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="48" reserve-selection />
        <el-table-column prop="createdAt" :label="t('common.createTime')" min-width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="adminUsername" :label="t('page.system.audit.admin')" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.adminUsername || row.adminUserId || '-' }}</template>
        </el-table-column>
        <el-table-column prop="actionModule" :label="t('page.system.audit.module')" width="120" />
        <el-table-column prop="actionType" :label="t('page.system.audit.action')" min-width="190" show-overflow-tooltip />
        <el-table-column prop="requestMethod" :label="t('page.system.audit.method')" width="95">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.requestMethod || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" :label="t('common.status')" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'" effect="plain">
              {{ row.status === 1 ? t('page.system.audit.success') : t('page.system.audit.failed') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="httpStatus" label="HTTP" width="90" />
        <el-table-column prop="costMs" :label="t('page.system.audit.cost')" width="100">
          <template #default="{ row }">{{ row.costMs ?? 0 }}ms</template>
        </el-table-column>
        <el-table-column prop="clientIp" label="IP" min-width="130" />
        <el-table-column prop="requestUri" :label="t('page.system.audit.uri')" min-width="260" show-overflow-tooltip />
        <el-table-column fixed="right" :label="t('common.actions')" width="100" :show-overflow-tooltip="false">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">{{ t('common.detail') }}</el-button>
          </template>
        </el-table-column>
      </AdminTablePanel>

      <AdminTablePagination
        :page-num="page.pageNum"
        :page-size="page.pageSize"
        :total="page.total"
        @page-change="changePage"
        @size-change="changeSize"
      />
    </AdminTableSection>

    <AdminFormDialog v-model="detailVisible" :title="t('page.system.audit.detail')" size="lg" :show-confirm="false">
      <el-descriptions v-if="current" :column="2" border>
        <el-descriptions-item :label="t('page.system.audit.admin')">{{ current.adminUsername || current.adminUserId || '-' }}</el-descriptions-item>
        <el-descriptions-item :label="t('common.status')">
          <el-tag size="small" :type="current.status === 1 ? 'success' : 'danger'">
            {{ current.status === 1 ? t('page.system.audit.success') : t('page.system.audit.failed') }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item :label="t('page.system.audit.module')">{{ current.actionModule || '-' }}</el-descriptions-item>
        <el-descriptions-item :label="t('page.system.audit.action')">{{ current.actionType || '-' }}</el-descriptions-item>
        <el-descriptions-item :label="t('page.system.audit.permission')">{{ current.permission || '-' }}</el-descriptions-item>
        <el-descriptions-item label="HTTP">{{ current.requestMethod }} {{ current.httpStatus || '-' }}</el-descriptions-item>
        <el-descriptions-item label="IP">{{ current.clientIp || '-' }}</el-descriptions-item>
        <el-descriptions-item :label="t('page.system.audit.cost')">{{ current.costMs ?? 0 }}ms</el-descriptions-item>
        <el-descriptions-item :label="t('page.system.audit.uri')" :span="2">{{ current.requestUri || '-' }}</el-descriptions-item>
        <el-descriptions-item label="User-Agent" :span="2">{{ current.userAgent || '-' }}</el-descriptions-item>
        <el-descriptions-item label="Trace ID" :span="2">{{ current.traceId || '-' }}</el-descriptions-item>
        <el-descriptions-item :label="t('page.system.audit.error')" :span="2">{{ current.errorMessage || '-' }}</el-descriptions-item>
      </el-descriptions>
    </AdminFormDialog>

    <AdminFormDialog v-model="cleanupVisible" :title="t('page.system.audit.cleanup')" size="sm" :loading="cleanupLoading" @confirm="cleanup">
      <el-form label-position="top">
        <el-form-item :label="t('page.system.audit.keepDays')">
          <el-input-number v-model="cleanupForm.keepDays" :min="1" :max="3650" controls-position="right" />
        </el-form-item>
        <el-form-item :label="t('page.system.audit.dryRun')">
          <el-switch v-model="cleanupForm.dryRun" />
        </el-form-item>
      </el-form>
      <el-alert v-if="cleanupResult" class="audit-cleanup-result" :closable="false" type="success">
        {{ t('page.system.audit.cleanupResult', { matched: cleanupResult.matched, deleted: cleanupResult.deleted }) }}
      </el-alert>
    </AdminFormDialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, RefreshLeft, Search } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import { systemAuditApi, type AuditCleanupResult, type SystemAuditLogVO } from '@/api'
import { formatDateTime } from '@/utils/format'
import { normalizePageQuery, normalizePageResult } from '@/utils/pagination'

const { t } = useI18n()
const methods = ['POST', 'PUT', 'DELETE', 'PATCH']
const query = reactive({
  keyword: '',
  adminUserId: undefined as number | undefined,
  actionModule: '',
  requestMethod: '',
  status: undefined as number | undefined
})
const dateRange = ref<string[]>([])
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const records = ref<SystemAuditLogVO[]>([])
const selectedRows = ref<SystemAuditLogVO[]>([])
const loading = ref(false)
const current = ref<SystemAuditLogVO | null>(null)
const detailVisible = ref(false)
const cleanupVisible = ref(false)
const cleanupLoading = ref(false)
const cleanupResult = ref<AuditCleanupResult | null>(null)
const cleanupForm = reactive({ keepDays: 180, dryRun: true })

async function loadData() {
  loading.value = true
  try {
    const [startAt, endAt] = dateRange.value || []
    const result = await systemAuditApi.page({
      pageNum: page.pageNum,
      pageSize: page.pageSize,
      ...query,
      startAt,
      endAt
    })
    const normalized = normalizePageResult(result, page)
    records.value = normalized.records
    page.total = normalized.total
    selectedRows.value = []
  } finally {
    loading.value = false
  }
}

function reset() {
  Object.assign(query, { keyword: '', adminUserId: undefined, actionModule: '', requestMethod: '', status: undefined })
  dateRange.value = []
  page.pageNum = 1
  void loadData()
}

function changePage(value: number) {
  page.pageNum = value
  void loadData()
}

function changeSize(value: number) {
  const next = normalizePageQuery(1, value)
  page.pageNum = next.pageNum
  page.pageSize = next.pageSize
  void loadData()
}

async function openDetail(row: SystemAuditLogVO) {
  current.value = await systemAuditApi.detail(row.id)
  detailVisible.value = true
}

function handleSelectionChange(rows: SystemAuditLogVO[]) {
  selectedRows.value = rows
}

async function batchRemove() {
  if (selectedRows.value.length === 0) {
    return
  }
  await ElMessageBox.confirm(t('validation.confirmBatchDelete', { count: selectedRows.value.length }), t('common.batchDelete'), { type: 'warning' })
  await systemAuditApi.batchRemove(selectedRows.value.map(row => row.id))
  ElMessage.success(t('common.success'))
  await loadData()
}

function openCleanup() {
  cleanupResult.value = null
  cleanupVisible.value = true
}

async function cleanup() {
  cleanupLoading.value = true
  try {
    cleanupResult.value = await systemAuditApi.cleanup({ keepDays: cleanupForm.keepDays, dryRun: cleanupForm.dryRun })
    ElMessage.success(t('common.success'))
    if (!cleanupForm.dryRun) {
      await loadData()
    }
  } finally {
    cleanupLoading.value = false
  }
}

void loadData()
</script>

<style scoped>
.audit-cleanup-result {
  margin-top: 12px;
}
</style>
