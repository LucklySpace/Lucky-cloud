<template>
  <AdminTableSection class="admin-crud-panel">
    <header class="admin-crud-panel__head">
      <div class="admin-crud-panel__title">
        <span>{{ title }}</span>
        <el-tag v-if="total" type="info" size="small" effect="plain" round>{{ total }}</el-tag>
      </div>
      <div class="admin-crud-panel__tools">
        <slot name="toolbar" />
        <el-button
          v-if="batchRemoveHandler"
          type="danger"
          plain
          size="small"
          :icon="Delete"
          :disabled="disabled || !selectedRows.length"
          @click="batchRemoveRows"
        >
          {{ t('common.batchDelete') }}
        </el-button>
        <el-button v-if="form?.creatable" type="primary" size="small" :icon="Plus" :disabled="disabled" @click="openCreate">
          {{ form.createLabel || t('common.create') }}
        </el-button>
        <el-button size="small" :icon="Refresh" circle @click="reload" />
      </div>
    </header>

    <AdminTablePanel
      :data="rows"
      v-loading="loading"
      size="small"
      stripe
      highlight-current-row
      row-key="__rowKey"
      :row-class-name="rowClassName"
      class="admin-crud-panel__table"
      @row-click="onRowClick"
      @selection-change="handleSelectionChange"
    >
      <el-table-column v-if="batchRemoveHandler" type="selection" width="42" reserve-selection />
      <el-table-column v-for="column in columns" :key="column.prop" :prop="column.prop" :label="column.label" :min-width="column.width || 110" show-overflow-tooltip>
        <template #default="{ row }">
          <el-image
            v-if="column.type === 'image'"
            :src="String(row[column.prop] || '')"
            :preview-src-list="row[column.prop] ? [String(row[column.prop])] : []"
            preview-teleported
            fit="cover"
            class="admin-crud-panel__thumb"
          >
            <template #error><el-icon><Picture /></el-icon></template>
          </el-image>
          <el-switch
            v-else-if="column.type === 'switch'"
            :model-value="Boolean(row[column.prop])"
            :loading="togglingKey === row.__rowKey + ':' + column.prop"
            @change="(val: boolean) => onToggle(column, row, val)"
          />
          <el-button
            v-else-if="column.type === 'user' && hasUserValue(row[column.prop])"
            link
            type="primary"
            @click.stop="openUserProfile(row[column.prop])"
          >
            {{ userNames.label(row[column.prop]) }}
          </el-button>
          <el-tag v-else-if="column.type === 'enum'" :type="tagType(row, column)" size="small">{{ cellText(row, column) }}</el-tag>
          <span v-else>{{ cellText(row, column) }}</span>
        </template>
      </el-table-column>
      <el-table-column v-if="canEdit || removeHandler || rowActions?.length" fixed="right" :label="t('common.actions')" :width="actionWidth">
        <template #default="{ row }">
          <el-button v-if="canEdit" link type="primary" @click.stop="openEdit(row)">{{ t('common.edit') }}</el-button>
          <el-button v-if="removeHandler" link type="danger" @click.stop="removeRow(row)">{{ t('common.delete') }}</el-button>
          <el-dropdown v-if="rowActions?.length" trigger="click" @command="(key: string) => runActionByKey(key, row)">
            <el-button link type="primary" @click.stop>{{ t('common.more') }}</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-for="action in rowActions" :key="action.key" :command="action.key">{{ action.label }}</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :description="disabled ? (placeholder || t('common.noData')) : t('common.noData')" :image-size="60" />
      </template>
    </AdminTablePanel>

    <AdminTablePagination
      class="admin-crud-panel__pager"
      :page-num="pagination.pageNum"
      :page-size="pagination.pageSize"
      :total="total"
      :page-sizes="[10, 20, 50]"
      justify="end"
      small
      @page-change="changePage"
      @size-change="changeSize"
    />

    <AdminFormDialog v-model="dialog.visible" :title="dialog.title" size="md" :loading="dialog.submitting" @confirm="submitForm">
      <el-form ref="formRef" :model="dialog.model" label-width="92px" @submit.prevent>
        <el-form-item
          v-for="field in visibleFields"
          :key="field.prop"
          :label="field.label"
          :prop="field.prop"
          :rules="field.required ? [requiredRule(field.label, isChangeField(field) ? 'change' : 'blur')] : []"
        >
          <ImageUploadField v-if="field.type === 'image'" v-model="dialog.model[field.prop]" />
          <el-input-number v-else-if="field.type === 'number'" v-model="dialog.model[field.prop]" :min="field.min" :max="field.max" controls-position="right" style="width: 100%" />
          <el-switch v-else-if="field.type === 'switch'" v-model="dialog.model[field.prop]" />
          <el-date-picker
            v-else-if="field.type === 'datetime'"
            v-model="dialog.model[field.prop]"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
            :placeholder="field.placeholder || field.label"
          />
          <CronPicker
            v-else-if="field.type === 'cron'"
            v-model="dialog.model[field.prop]"
            :placeholder="field.placeholder || field.label"
            :disabled="field.disabledOnEdit && dialog.mode === 'edit'"
          />
          <el-select
            v-else-if="field.type === 'remote-select'"
            v-model="dialog.model[field.prop]"
            filterable
            remote
            clearable
            reserve-keyword
            style="width: 100%"
            :placeholder="field.placeholder || field.label"
            :loading="remoteSelectLoading[field.prop]"
            :remote-method="(keyword: string) => debounceRemoteOptions(field, keyword)"
            @visible-change="(visible: boolean) => handleRemoteSelectVisible(field, visible)"
          >
            <el-option v-for="opt in remoteSelectOptions[field.prop] || []" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
          </el-select>
          <el-radio-group v-else-if="isRadioSelectField(field)" v-model="dialog.model[field.prop]">
            <el-radio v-for="opt in field.options" :key="String(opt.value)" :value="opt.value">{{ opt.label }}</el-radio>
          </el-radio-group>
          <el-select v-else-if="field.type === 'select'" v-model="dialog.model[field.prop]" style="width: 100%">
            <el-option v-for="opt in field.options" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
          </el-select>
          <el-input v-else-if="field.type === 'textarea'" v-model="dialog.model[field.prop]" type="textarea" :rows="3" />
          <el-input v-else v-model="dialog.model[field.prop]" :disabled="field.disabledOnEdit && dialog.mode === 'edit'" />
        </el-form-item>
      </el-form>
    </AdminFormDialog>
    <UserProfileDialog v-model="userProfile.visible" :user-id="userProfile.userId" />
  </AdminTableSection>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance } from 'element-plus'
import { Delete, Picture, Plus, Refresh } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import ImageUploadField from '@/components/common/ImageUploadField.vue'
import UserProfileDialog from '@/components/common/UserProfileDialog.vue'
import { useUserNames } from '@/composables/useUserNames'
import { requiredRule } from '@/utils/form-rules'
import { formatBytes, formatDateTime } from '@/utils/format'
import { normalizePageResult } from '@/utils/pagination'
import type { LookupOption } from '@/api'
import type { EnumMap, TagType } from '@/views/im/im-field-maps'

type Row = Record<string, any>

export type CrudColumn = {
  prop: string
  label: string
  width?: number
  type?: 'text' | 'datetime' | 'bytes' | 'enum' | 'image' | 'switch' | 'user'
  map?: EnumMap
  /** type='switch' 时的切换回调；返回后本地乐观更新，失败自动回滚。 */
  toggle?: (row: Row, value: boolean) => Promise<unknown>
}

export type CrudFormField = {
  prop: string
  label: string
  type?: 'input' | 'number' | 'textarea' | 'select' | 'remote-select' | 'datetime' | 'switch' | 'image' | 'cron'
  required?: boolean
  options?: Array<{ label: string; value: string | number | boolean }>
  optionLoader?: (keyword?: string) => Promise<LookupOption[]>
  placeholder?: string
  default?: string | number | boolean
  disabledOnEdit?: boolean
  /** 新增时隐藏（如后端自动生成的编码）。 */
  hideOnCreate?: boolean
  min?: number
  max?: number
}

export type CrudForm = {
  idProp?: string
  fields: CrudFormField[]
  save: (payload: Row) => Promise<unknown>
  creatable?: boolean
  editable?: boolean
  createLabel?: string
}

export type CrudRowAction = {
  key: string
  label: string
  confirm?: string
  success?: boolean
  reload?: boolean
  handler: (row: Row) => Promise<unknown>
}

const props = withDefaults(
  defineProps<{
    title: string
    columns: CrudColumn[]
    loader: (params: Row) => Promise<unknown>
    form?: CrudForm
    removeHandler?: (row: Row) => Promise<unknown>
    batchRemoveHandler?: (rows: Row[]) => Promise<unknown>
    rowActions?: CrudRowAction[]
    extraParams?: Row
    rowSelectable?: boolean
    activeKey?: string | number | null
    idKey?: string
    pageSize?: number
    disabled?: boolean
    placeholder?: string
  }>(),
  { idKey: 'id', pageSize: 10 }
)

const emit = defineEmits<{ select: [row: Row] }>()
const { t } = useI18n()
const userNames = useUserNames()

const rows = ref<Row[]>([])
const selectedRows = ref<Row[]>([])
const loading = ref(false)
const togglingKey = ref('')
const total = ref(0)
const pagination = reactive({ pageNum: 1, pageSize: props.pageSize })
const formRef = ref<FormInstance>()
const dialog = reactive({
  visible: false,
  title: '',
  submitting: false,
  mode: 'create' as 'create' | 'edit',
  model: {} as Row
})
const userProfile = reactive<{ visible: boolean; userId: string | number | null }>({ visible: false, userId: null })
const remoteSelectOptions = reactive<Record<string, LookupOption[]>>({})
const remoteSelectLoading = reactive<Record<string, boolean>>({})
const remoteSelectTimers = new Map<string, ReturnType<typeof setTimeout>>()
const remoteSelectRequestSeq = new Map<string, number>()

// 新增时隐藏 hideOnCreate 字段（如后端自动生成编码）。
const visibleFields = computed(() =>
  (props.form?.fields || []).filter((field) => !(field.hideOnCreate && dialog.mode === 'create'))
)

const canEdit = computed(() => Boolean(props.form && props.form.editable !== false))
const actionWidth = computed(() => {
  let width = 24
  if (canEdit.value) width += 48
  if (props.removeHandler) width += 48
  if (props.rowActions?.length) width += 52
  return width
})

async function loadData() {
  if (props.disabled) {
    rows.value = []
    selectedRows.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    selectedRows.value = []
    const params: Row = { pageNum: pagination.pageNum, pageSize: pagination.pageSize, ...(props.extraParams || {}) }
    const result = await props.loader(params)
    const page = normalizePageResult(result as never, pagination)
    rows.value = (page.records as Row[]).map((row, index) => ({ ...row, __rowKey: String(row[props.idKey] ?? index) }))
    total.value = page.total
    resolveUserColumns()
  } finally {
    loading.value = false
  }
}

function reload() {
  pagination.pageNum = 1
  void loadData()
}

function changePage(pageNum: number) {
  pagination.pageNum = pageNum
  void loadData()
}

function changeSize(pageSize: number) {
  pagination.pageNum = 1
  pagination.pageSize = pageSize
  void loadData()
}

function cellText(row: Row, column: CrudColumn) {
  const value = row[column.prop]
  if (column.type === 'datetime') return formatDateTime(value as string)
  if (column.type === 'bytes') return value == null || value === '' ? '-' : formatBytes(value as number)
  if (column.type === 'enum' && column.map && value != null) return column.map[value as string | number]?.label ?? String(value)
  if (value == null || value === '') return '-'
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}

function hasUserValue(value: unknown) {
  return value !== null && value !== undefined && value !== ''
}

function openUserProfile(value: unknown) {
  if (!hasUserValue(value)) return
  userProfile.userId = value as string | number
  userProfile.visible = true
}

function resolveUserColumns() {
  const userProps = props.columns.filter((column) => column.type === 'user').map((column) => column.prop)
  if (!userProps.length) return
  const ids: Array<string | number> = []
  for (const row of rows.value) {
    for (const prop of userProps) {
      const value = row[prop]
      if (hasUserValue(value)) ids.push(value as string | number)
    }
  }
  userNames.ensure(ids)
}

function tagType(row: Row, column: CrudColumn): TagType {
  return (column.map && column.map[row[column.prop] as string | number]?.type) || 'info'
}

async function onToggle(column: CrudColumn, row: Row, value: boolean) {
  if (!column.toggle) return
  const old = row[column.prop]
  const next = typeof old === 'number' ? (value ? 1 : 0) : value
  row[column.prop] = next // 乐观更新，保留 1/0 字段语义
  togglingKey.value = `${row.__rowKey}:${column.prop}`
  try {
    await column.toggle(row, value)
    ElMessage.success(t('common.success'))
  } catch {
    row[column.prop] = old // 失败回滚
  } finally {
    togglingKey.value = ''
  }
}

function onRowClick(row: Row) {
  if (props.rowSelectable) {
    emit('select', row)
  }
}

function handleSelectionChange(rows: Row[]) {
  selectedRows.value = rows
}

function rowClassName({ row }: { row: Row }) {
  return props.rowSelectable && props.activeKey != null && row[props.idKey] === props.activeKey ? 'is-active-row' : ''
}

function defaultValue(field: CrudFormField) {
  if (field.default !== undefined) return field.default
  if (field.type === 'switch') return false
  if (field.type === 'number') return undefined
  return ''
}

function isChangeField(field: CrudFormField) {
  return field.type === 'select' || field.type === 'remote-select' || field.type === 'switch' || field.type === 'cron'
}

function isRadioSelectField(field: CrudFormField) {
  return field.type === 'select' && field.options?.length === 2
}

async function loadRemoteOptions(field: CrudFormField, keyword = '') {
  if (field.type !== 'remote-select' || !field.optionLoader) return
  const seq = (remoteSelectRequestSeq.get(field.prop) || 0) + 1
  remoteSelectRequestSeq.set(field.prop, seq)
  remoteSelectLoading[field.prop] = true
  try {
    const options = await field.optionLoader(keyword)
    if (remoteSelectRequestSeq.get(field.prop) === seq) {
      remoteSelectOptions[field.prop] = options
    }
  } finally {
    if (remoteSelectRequestSeq.get(field.prop) === seq) {
      remoteSelectLoading[field.prop] = false
    }
  }
}

function debounceRemoteOptions(field: CrudFormField, keyword = '') {
  const timerKey = field.prop
  const oldTimer = remoteSelectTimers.get(timerKey)
  if (oldTimer) clearTimeout(oldTimer)
  const timer = setTimeout(() => {
    remoteSelectTimers.delete(timerKey)
    void loadRemoteOptions(field, keyword)
  }, keyword ? 320 : 0)
  remoteSelectTimers.set(timerKey, timer)
}

function handleRemoteSelectVisible(field: CrudFormField, visible: boolean) {
  if (!visible || remoteSelectOptions[field.prop]?.length) return
  debounceRemoteOptions(field, '')
}

async function preloadRemoteOptions(model: Row) {
  const fields = (props.form?.fields || []).filter((field) => field.type === 'remote-select' && field.optionLoader)
  await Promise.all(fields.map((field) => loadRemoteOptions(field, model[field.prop] == null ? '' : String(model[field.prop]))))
}

function clearRemoteSelectTimers() {
  for (const timer of remoteSelectTimers.values()) {
    clearTimeout(timer)
  }
  remoteSelectTimers.clear()
}

function buildModel(row?: Row) {
  const model: Row = {}
  for (const field of props.form?.fields || []) {
    model[field.prop] = row ? row[field.prop] ?? defaultValue(field) : defaultValue(field)
  }
  return model
}

async function present(title: string, mode: 'create' | 'edit', model: Row) {
  dialog.title = title
  dialog.mode = mode
  dialog.model = model
  dialog.visible = true
  await nextTick()
  formRef.value?.clearValidate()
  await preloadRemoteOptions(model)
}

function openCreate() {
  if (!props.form) return
  const model = buildModel()
  // 明细面板：新增时带上主表关联字段（extraParams），如 packId / typeId。
  Object.assign(model, props.extraParams || {})
  void present(`${t('common.create')} · ${props.title}`, 'create', model)
}

function openEdit(row: Row) {
  if (!props.form) return
  const idProp = props.form.idProp || 'id'
  void present(`${t('common.edit')} · ${props.title}`, 'edit', { ...buildModel(row), [idProp]: row[idProp] })
}

async function removeRow(row: Row) {
  if (!props.removeHandler) return
  await ElMessageBox.confirm(t('validation.confirmDelete'), t('common.tip'), { type: 'warning' })
  await props.removeHandler(row)
  ElMessage.success(t('common.success'))
  await loadData()
}

async function batchRemoveRows() {
  if (!props.batchRemoveHandler || !selectedRows.value.length) return
  await ElMessageBox.confirm(
    t('validation.confirmBatchDelete', { count: selectedRows.value.length }),
    t('common.tip'),
    { type: 'warning' }
  )
  await props.batchRemoveHandler([...selectedRows.value])
  ElMessage.success(t('common.success'))
  await loadData()
}

async function runActionByKey(key: string, row: Row) {
  const action = props.rowActions?.find((item) => item.key === key)
  if (!action) return
  if (action.confirm) {
    await ElMessageBox.confirm(action.confirm, t('common.tip'), { type: 'warning' })
  }
  await action.handler(row)
  if (action.success !== false) {
    ElMessage.success(t('common.success'))
  }
  if (action.reload !== false) {
    await loadData()
  }
}

async function submitForm() {
  if (!props.form) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  const idProp = props.form.idProp || 'id'
  dialog.submitting = true
  try {
    const payload = { ...dialog.model }
    if (dialog.mode === 'edit') payload[idProp] = dialog.model[idProp]
    await props.form.save(payload)
    ElMessage.success(t('common.success'))
    dialog.visible = false
    await loadData()
  } finally {
    dialog.submitting = false
  }
}

watch(
  () => props.extraParams,
  () => reload(),
  { deep: true }
)
watch(
  () => props.disabled,
  () => loadData()
)

onMounted(loadData)
onBeforeUnmount(clearRemoteSelectTimers)

defineExpose({ reload, loadData })
</script>

<style scoped>
.admin-crud-panel {
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  flex: 1 1 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
}

.admin-crud-panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  flex-shrink: 0;
  margin-bottom: 10px;
}

.admin-crud-panel__title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--app-text);
  flex: 0 0 auto;
  white-space: nowrap;
}

.admin-crud-panel__tools {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex: 1 1 auto;
  min-width: 0;
  gap: 8px;
}

.admin-crud-panel__table {
  flex: 1 1 0;
  min-height: 0;
  width: 100%;
  cursor: pointer;
}

.admin-crud-panel__table :deep(.is-active-row > td.el-table__cell) {
  background: var(--app-primary-soft) !important;
}

.admin-crud-panel__pager {
  flex-shrink: 0;
  margin-top: 8px;
}

.admin-crud-panel__thumb {
  width: 40px;
  height: 40px;
  border-radius: 6px;
  border: 1px solid var(--app-border-light);
  background: var(--el-fill-color-light);
  cursor: zoom-in;
}

.admin-crud-panel__thumb :deep(.el-image__error) {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--app-text-tertiary);
}
</style>
