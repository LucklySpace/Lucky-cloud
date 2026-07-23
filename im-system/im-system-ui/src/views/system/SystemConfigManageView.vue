<template>
  <div class="admin-page">
    <PageHeader :title="t('page.system.config.title')" :description="t('page.system.config.description')" />

    <AdminTableSection>
      <AdminQueryBar>
        <el-col :xs="24" :sm="12" :md="7" :lg="6">
          <el-input v-model="query.keyword" clearable :placeholder="t('page.system.config.search')" @keyup.enter="fetchData" />
        </el-col>
        <el-col :xs="24" :sm="12" :md="5" :lg="4">
          <el-select v-model="query.category" clearable filterable :placeholder="t('page.system.config.category')">
            <el-option v-for="category in categories" :key="category" :label="category" :value="category" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="5" :lg="4">
          <el-select v-model="query.valueType" clearable :placeholder="t('page.system.config.valueType')">
            <el-option v-for="item in valueTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="5" :lg="4">
          <el-select v-model="query.scope" clearable :placeholder="t('page.system.config.scope')">
            <el-option v-for="item in scopeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="5" :lg="3">
          <el-select v-model="query.clientVisible" clearable :placeholder="t('page.system.config.clientVisible')">
            <el-option :label="t('page.system.config.clientVisibleYes')" :value="1" />
            <el-option :label="t('page.system.config.clientVisibleNo')" :value="0" />
          </el-select>
        </el-col>
        <el-col :xs="24" :sm="12" :md="4" :lg="3">
          <el-select v-model="query.status" clearable :placeholder="t('common.status')">
            <el-option :label="t('common.enabled')" :value="1" />
            <el-option :label="t('common.disabled')" :value="0" />
          </el-select>
        </el-col>
        <el-col :xs="24" :lg="7" class="admin-query-actions">
          <el-button type="primary" :icon="Search" @click="fetchData">{{ t('common.search') }}</el-button>
          <el-button :icon="RefreshLeft" @click="resetQuery">{{ t('common.reset') }}</el-button>
          <el-button type="primary" :icon="Plus" @click="openCreate">{{ t('page.system.config.add') }}</el-button>
        </el-col>
      </AdminQueryBar>

      <AdminTablePanel :data="rows" v-loading="loading" stripe>
        <el-table-column prop="configKey" :label="t('page.system.config.key')" min-width="230" show-overflow-tooltip />
        <el-table-column prop="configName" :label="t('page.system.config.name')" min-width="160" show-overflow-tooltip />
        <el-table-column prop="category" :label="t('page.system.config.category')" width="120">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.category }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="scope" :label="t('page.system.config.scope')" width="130">
          <template #default="{ row }">
            <el-tag size="small" effect="plain" :type="scopeTagType(row.scope)">{{ scopeLabel(row.scope) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="clientVisible" :label="t('page.system.config.clientVisible')" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="row.clientVisible === 1 ? 'success' : 'info'" effect="plain">
              {{ row.clientVisible === 1 ? t('page.system.config.clientVisibleYes') : t('page.system.config.clientVisibleNo') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="valueType" :label="t('page.system.config.valueType')" width="110" />
        <el-table-column prop="configValue" :label="t('page.system.config.value')" min-width="240" show-overflow-tooltip />
        <el-table-column prop="status" :label="t('common.status')" width="110">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status"
              :active-value="1"
              :inactive-value="0"
              inline-prompt
              :active-text="t('common.enabled')"
              :inactive-text="t('common.disabled')"
              @change="(value) => updateStatus(row, Number(value))"
            />
          </template>
        </el-table-column>
        <el-table-column prop="builtIn" :label="t('page.system.config.builtIn')" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.builtIn === 1 ? 'info' : 'success'" effect="plain">
              {{ row.builtIn === 1 ? t('page.system.config.builtInYes') : t('page.system.config.builtInNo') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updatedAt" :label="t('common.updateTime')" min-width="170">
          <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column fixed="right" :label="t('common.actions')" width="220" :show-overflow-tooltip="false">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">{{ t('common.edit') }}</el-button>
            <el-button link type="primary" @click="restoreDefault(row)">{{ t('page.system.config.restoreDefault') }}</el-button>
            <el-button link type="danger" :disabled="row.builtIn === 1" @click="removeConfig(row)">{{ t('common.delete') }}</el-button>
          </template>
        </el-table-column>
      </AdminTablePanel>

      <AdminTablePagination
        :page-num="pagination.pageNum"
        :page-size="pagination.pageSize"
        :total="pagination.total"
        @page-change="onPageChange"
        @size-change="onPageSizeChange"
      />
    </AdminTableSection>

    <AdminFormDialog
      v-model="dialogVisible"
      :title="form.id ? t('page.system.config.edit') : t('page.system.config.add')"
      size="lg"
      :loading="saving"
      @confirm="saveConfig"
    >
      <el-form label-position="top" class="system-config-form">
        <el-form-item :label="t('page.system.config.key')" required>
          <el-input v-model="form.configKey" :disabled="Boolean(form.id)" maxlength="128" show-word-limit />
        </el-form-item>
        <el-form-item :label="t('page.system.config.name')" required>
          <el-input v-model="form.configName" maxlength="128" show-word-limit />
        </el-form-item>
        <el-form-item :label="t('page.system.config.category')" required>
          <el-input v-model="form.category" maxlength="64" />
        </el-form-item>
        <el-form-item :label="t('page.system.config.scope')" required>
          <el-select v-model="form.scope">
            <el-option v-for="item in scopeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('page.system.config.clientVisible')">
          <el-switch
            v-model="form.clientVisible"
            :active-value="1"
            :inactive-value="0"
            inline-prompt
            :active-text="t('page.system.config.clientVisibleYes')"
            :inactive-text="t('page.system.config.clientVisibleNo')"
          />
        </el-form-item>
        <el-form-item :label="t('page.system.config.valueType')" required>
          <el-select v-model="form.valueType">
            <el-option v-for="item in valueTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('page.system.config.value')" class="system-config-form__wide">
          <el-input v-model="form.configValue" type="textarea" :autosize="{ minRows: 3, maxRows: 8 }" />
        </el-form-item>
        <el-form-item :label="t('page.system.config.defaultValue')" class="system-config-form__wide">
          <el-input v-model="form.defaultValue" type="textarea" :autosize="{ minRows: 2, maxRows: 6 }" />
        </el-form-item>
        <el-form-item :label="t('page.system.config.options')" class="system-config-form__wide">
          <el-input v-model="form.options" type="textarea" :autosize="{ minRows: 2, maxRows: 6 }" :placeholder="t('page.system.config.optionsPlaceholder')" />
        </el-form-item>
        <el-form-item :label="t('common.status')">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item :label="t('common.remark')" class="system-config-form__wide">
          <el-input v-model="form.description" type="textarea" maxlength="500" show-word-limit :autosize="{ minRows: 2, maxRows: 5 }" />
        </el-form-item>
      </el-form>
    </AdminFormDialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, RefreshLeft, Search } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import { systemConfigApi, type SystemConfigSave, type SystemConfigVO } from '@/api'
import { usePagedQuery } from '@/composables/usePagedQuery'
import { formatDateTime } from '@/utils/format'

const { t } = useI18n()

const valueTypeOptions = [
  { label: 'String', value: 'string' },
  { label: 'Number', value: 'number' },
  { label: 'Boolean', value: 'boolean' },
  { label: 'JSON', value: 'json' }
]

const scopeOptions = [
  { label: t('page.system.config.scopeAdmin'), value: 'admin' },
  { label: t('page.system.config.scopeServer'), value: 'server' },
  { label: t('page.system.config.scopeClient'), value: 'client' },
  { label: t('page.system.config.scopeShared'), value: 'shared' }
]

const { loading, rows, query, pagination, fetchData, resetQuery, onPageChange, onPageSizeChange } = usePagedQuery<SystemConfigVO, {
  keyword: string
  category: string
  scope: string
  clientVisible: number | undefined
  valueType: string
  status: number | undefined
}>(
  (params) => systemConfigApi.page(params),
  { keyword: '', category: '', scope: '', clientVisible: undefined, valueType: '', status: undefined }
)

const categories = ref<string[]>([])
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive<SystemConfigSave>({
  configKey: '',
  configName: '',
  category: '',
  scope: 'server',
  clientVisible: 0,
  valueType: 'string',
  configValue: '',
  defaultValue: '',
  options: '',
  status: 1,
  builtIn: 0,
  description: ''
})

function resetForm(row?: SystemConfigVO) {
  Object.assign(form, {
    id: row?.id,
    configKey: row?.configKey || '',
    configName: row?.configName || '',
    category: row?.category || '',
    scope: row?.scope || 'server',
    clientVisible: row?.clientVisible ?? 0,
    valueType: row?.valueType || 'string',
    configValue: row?.configValue || '',
    defaultValue: row?.defaultValue || '',
    options: row?.options || '',
    status: row?.status ?? 1,
    builtIn: row?.builtIn ?? 0,
    description: row?.description || ''
  })
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: SystemConfigVO) {
  resetForm(row)
  dialogVisible.value = true
}

async function saveConfig() {
  saving.value = true
  try {
    if (form.id) {
      await systemConfigApi.update(form as SystemConfigSave & { id: number })
    } else {
      await systemConfigApi.create(form)
    }
    ElMessage.success(t('common.success'))
    dialogVisible.value = false
    await Promise.all([fetchData(), loadCategories()])
  } finally {
    saving.value = false
  }
}

async function updateStatus(row: SystemConfigVO, status: number) {
  const updated = await systemConfigApi.updateStatus(row.id, status)
  Object.assign(row, updated)
  ElMessage.success(t('common.success'))
}

async function restoreDefault(row: SystemConfigVO) {
  await ElMessageBox.confirm(t('page.system.config.restoreConfirm'), t('common.tip'), { type: 'warning' })
  const updated = await systemConfigApi.restoreDefault(row.id)
  Object.assign(row, updated)
  ElMessage.success(t('common.success'))
}

async function removeConfig(row: SystemConfigVO) {
  await ElMessageBox.confirm(t('common.deleteConfirm'), t('common.warning'), { type: 'warning' })
  await systemConfigApi.remove(row.id)
  ElMessage.success(t('common.success'))
  await Promise.all([fetchData(), loadCategories()])
}

async function loadCategories() {
  categories.value = await systemConfigApi.categories()
}

function scopeLabel(scope: string) {
  return scopeOptions.find((item) => item.value === scope)?.label || scope
}

function scopeTagType(scope: string) {
  if (scope === 'client') return 'success'
  if (scope === 'shared') return 'warning'
  if (scope === 'admin') return 'info'
  return 'primary'
}

onMounted(() => {
  void fetchData()
  void loadCategories()
})
</script>

<style scoped>
.system-config-form {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 2px 16px;
}

.system-config-form__wide {
  grid-column: 1 / -1;
}

@media (max-width: 768px) {
  .system-config-form {
    grid-template-columns: 1fr;
  }
}
</style>
