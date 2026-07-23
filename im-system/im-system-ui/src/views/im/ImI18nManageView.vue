<template>
  <div class="i18n-page">
    <el-tabs v-model="activeTab" class="i18n-tabs">
      <el-tab-pane :label="t('im.i18n.languages')" name="languages">
        <div class="i18n-toolbar">
          <el-input v-model="languageQuery.keyword" :placeholder="t('im.i18n.searchLanguage')" clearable @keyup.enter="loadLanguages" />
          <el-button type="primary" :icon="Plus" @click="openLanguageDialog()">{{ t('common.add') }}</el-button>
          <el-button circle :icon="Refresh" @click="loadLanguages" />
        </div>
        <el-table :data="languagePage.records" height="100%">
          <el-table-column prop="localeCode" :label="t('im.i18n.localeCode')" width="120" />
          <el-table-column prop="languageName" :label="t('im.i18n.languageName')" min-width="150" />
          <el-table-column prop="nativeName" :label="t('im.i18n.nativeName')" min-width="140" />
          <el-table-column prop="direction" :label="t('im.i18n.direction')" width="90" />
          <el-table-column prop="fallbackLocale" :label="t('im.i18n.fallbackLocale')" width="130" />
          <el-table-column :label="t('im.i18n.defaultLocale')" width="110">
            <template #default="{ row }">
              <el-tag v-if="row.defaultLocale" type="success" effect="plain">{{ t('common.yes') }}</el-tag>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('common.status')" width="90">
            <template #default="{ row }">
              <el-switch :model-value="row.status === 1" @change="(enabled) => changeLanguageStatus(row, enabled)" />
            </template>
          </el-table-column>
          <el-table-column :label="t('common.actions')" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openLanguageDialog(row)">{{ t('common.edit') }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="t('im.i18n.namespaces')" name="namespaces">
        <div class="i18n-toolbar">
          <el-input v-model="namespaceQuery.keyword" :placeholder="t('im.i18n.searchNamespace')" clearable @keyup.enter="loadNamespaces" />
          <el-button type="primary" :icon="Plus" @click="openNamespaceDialog()">{{ t('common.add') }}</el-button>
          <el-button circle :icon="Refresh" @click="loadNamespaces" />
        </div>
        <el-table :data="namespacePage.records" height="100%" highlight-current-row @current-change="selectNamespace">
          <el-table-column prop="namespaceCode" :label="t('im.i18n.namespaceCode')" width="180" />
          <el-table-column prop="namespaceName" :label="t('im.i18n.namespaceName')" min-width="180" />
          <el-table-column prop="appCode" :label="t('im.i18n.appCode')" width="140" />
          <el-table-column prop="description" :label="t('common.remark')" min-width="220" show-overflow-tooltip />
          <el-table-column :label="t('common.status')" width="90">
            <template #default="{ row }">
              <el-switch :model-value="row.status === 1" @change="(enabled) => changeNamespaceStatus(row, enabled)" />
            </template>
          </el-table-column>
          <el-table-column :label="t('common.actions')" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openNamespaceDialog(row)">{{ t('common.edit') }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="t('im.i18n.messages')" name="messages">
        <div class="i18n-toolbar">
          <el-select v-model="messageQuery.namespaceId" filterable :placeholder="t('im.i18n.namespace')" @change="loadMessages">
            <el-option v-for="item in namespaceOptions" :key="String(item.value)" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="messageQuery.localeCode" filterable :placeholder="t('im.i18n.language')" @change="loadMessages">
            <el-option v-for="item in languageOptions" :key="String(item.value)" :label="item.label" :value="item.value" />
          </el-select>
          <el-input v-model="messageQuery.keyword" :placeholder="t('im.i18n.searchMessage')" clearable @keyup.enter="loadMessages" />
          <el-button type="primary" :icon="Plus" :disabled="!messageQuery.namespaceId || !messageQuery.localeCode" @click="openMessageDialog()">{{ t('common.add') }}</el-button>
          <el-button :icon="Upload" :disabled="!messageQuery.namespaceId || !messageQuery.localeCode" @click="openImportDialog">{{ t('im.i18n.importJson') }}</el-button>
          <el-button :icon="Download" :disabled="!messageQuery.namespaceId || !messageQuery.localeCode" @click="exportMessages">{{ t('im.i18n.exportJson') }}</el-button>
          <el-button type="danger" plain :icon="Delete" :disabled="!selectedMessages.length" @click="batchRemoveMessages">{{ t('common.batchDelete') }}</el-button>
          <el-button circle :icon="Refresh" @click="loadMessages" />
        </div>
        <el-table :data="messagePage.records" height="100%" row-key="id" @selection-change="handleMessageSelectionChange">
          <el-table-column type="selection" width="48" reserve-selection />
          <el-table-column prop="messageKey" :label="t('im.i18n.messageKey')" width="240" show-overflow-tooltip />
          <el-table-column prop="localeCode" :label="t('im.i18n.localeCode')" width="100" />
          <el-table-column prop="messageValue" :label="t('im.i18n.messageValue')" min-width="260" show-overflow-tooltip />
          <el-table-column prop="sourceValue" :label="t('im.i18n.sourceValue')" min-width="220" show-overflow-tooltip />
          <el-table-column :label="t('im.i18n.translateStatus')" width="110">
            <template #default="{ row }">
              <el-tag :type="translateStatusType(row.translateStatus)" effect="plain">{{ translateStatusText(row.translateStatus) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column :label="t('im.i18n.reviewStatus')" width="110">
            <template #default="{ row }">
              <el-tag :type="reviewStatusType(row.reviewStatus)" effect="plain">{{ reviewStatusText(row.reviewStatus) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="publishedAt" :label="t('im.i18n.publishedAt')" width="170" />
          <el-table-column :label="t('common.actions')" width="180" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openMessageDialog(row)">{{ t('common.edit') }}</el-button>
              <el-button link type="success" @click="reviewMessage(row, 1)">{{ t('im.i18n.approve') }}</el-button>
              <el-button link type="warning" @click="reviewMessage(row, 2)">{{ t('im.i18n.reject') }}</el-button>
              <el-button link type="danger" @click="removeMessage(row)">{{ t('common.delete') }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="t('im.i18n.bundles')" name="bundles">
        <div class="i18n-toolbar">
          <el-select v-model="bundleQuery.namespaceId" filterable :placeholder="t('im.i18n.namespace')" @change="loadBundles">
            <el-option v-for="item in namespaceOptions" :key="String(item.value)" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="bundleQuery.localeCode" filterable :placeholder="t('im.i18n.language')" @change="loadBundles">
            <el-option v-for="item in languageOptions" :key="String(item.value)" :label="item.label" :value="item.value" />
          </el-select>
          <el-button type="primary" :icon="Promotion" :disabled="!bundleQuery.namespaceId || !bundleQuery.localeCode" @click="publishBundle">
            {{ t('im.i18n.publishBundle') }}
          </el-button>
          <el-button :icon="Document" :disabled="!selectedNamespaceCode || !bundleQuery.localeCode" @click="previewPublicBundle">{{ t('common.detail') }}</el-button>
          <el-button circle :icon="Refresh" @click="loadBundles" />
        </div>
        <el-table :data="bundlePage.records" height="100%">
          <el-table-column prop="localeCode" :label="t('im.i18n.localeCode')" width="120" />
          <el-table-column prop="versionNo" :label="t('im.i18n.versionNo')" width="100" />
          <el-table-column prop="entryCount" :label="t('im.i18n.entryCount')" width="100" />
          <el-table-column prop="bundleHash" :label="t('im.i18n.bundleHash')" min-width="260" show-overflow-tooltip />
          <el-table-column prop="publishTime" :label="t('im.i18n.publishTime')" width="170" />
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <AdminFormDialog v-model="languageDialog.visible" :title="languageDialog.form.id ? t('im.i18n.editLanguage') : t('im.i18n.addLanguage')" @confirm="submitLanguage">
      <el-form :model="languageDialog.form" label-width="120px" class="i18n-form">
        <el-form-item :label="t('im.i18n.localeCode')" required><el-input v-model="languageDialog.form.localeCode" placeholder="zh-CN" /></el-form-item>
        <el-form-item :label="t('im.i18n.languageName')" required><el-input v-model="languageDialog.form.languageName" /></el-form-item>
        <el-form-item :label="t('im.i18n.nativeName')"><el-input v-model="languageDialog.form.nativeName" /></el-form-item>
        <el-form-item :label="t('im.i18n.regionCode')"><el-input v-model="languageDialog.form.regionCode" /></el-form-item>
        <el-form-item :label="t('im.i18n.direction')">
          <el-radio-group v-model="languageDialog.form.direction">
            <el-radio-button label="ltr" />
            <el-radio-button label="rtl" />
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="t('im.i18n.fallbackLocale')"><el-input v-model="languageDialog.form.fallbackLocale" placeholder="zh-CN" /></el-form-item>
        <el-form-item :label="t('im.i18n.defaultLocale')"><el-switch v-model="languageDialog.form.defaultLocale" /></el-form-item>
        <el-form-item :label="t('common.status')"><el-switch v-model="languageDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item :label="t('common.remark')" class="span-2"><el-input v-model="languageDialog.form.remark" type="textarea" :rows="3" /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="namespaceDialog.visible" :title="namespaceDialog.form.id ? t('im.i18n.editNamespace') : t('im.i18n.addNamespace')" @confirm="submitNamespace">
      <el-form :model="namespaceDialog.form" label-width="130px" class="i18n-form">
        <el-form-item :label="t('im.i18n.namespaceCode')" required><el-input v-model="namespaceDialog.form.namespaceCode" placeholder="im-system" /></el-form-item>
        <el-form-item :label="t('im.i18n.namespaceName')" required><el-input v-model="namespaceDialog.form.namespaceName" /></el-form-item>
        <el-form-item :label="t('im.i18n.appCode')"><el-input v-model="namespaceDialog.form.appCode" placeholder="im-system" /></el-form-item>
        <el-form-item :label="t('common.status')"><el-switch v-model="namespaceDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item :label="t('common.remark')" class="span-2"><el-input v-model="namespaceDialog.form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="messageDialog.visible" :title="messageDialog.form.id ? t('im.i18n.editMessage') : t('im.i18n.addMessage')" @confirm="submitMessage">
      <el-form :model="messageDialog.form" label-width="120px">
        <el-form-item :label="t('im.i18n.messageKey')" required><el-input v-model="messageDialog.form.messageKey" placeholder="page.login.title" /></el-form-item>
        <el-form-item :label="t('im.i18n.valueType')">
          <el-select v-model="messageDialog.form.valueType">
            <el-option label="text" value="text" />
            <el-option label="rich" value="rich" />
            <el-option label="json" value="json" />
            <el-option label="plural" value="plural" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('im.i18n.messageValue')" required><el-input v-model="messageDialog.form.messageValue" type="textarea" :rows="4" /></el-form-item>
        <el-form-item :label="t('im.i18n.sourceValue')"><el-input v-model="messageDialog.form.sourceValue" type="textarea" :rows="3" /></el-form-item>
        <el-form-item :label="t('common.remark')"><el-input v-model="messageDialog.form.remark" /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="importDialog.visible" :title="t('im.i18n.importJson')" @confirm="submitImport">
      <el-input v-model="importDialog.content" type="textarea" :rows="14" placeholder='{"page.login.title":"登录"}' />
    </AdminFormDialog>

    <el-dialog v-model="previewDialog.visible" :title="previewDialog.title" width="760px">
      <pre class="json-preview">{{ previewDialog.content }}</pre>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Delete, Document, Download, Plus, Promotion, Refresh, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import { imAdminApi, type AdminRecord, type LookupOption } from '@/api'
import { normalizePageResult } from '@/utils/pagination'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
const route = useRoute()
const i18nTabs = ['languages', 'namespaces', 'messages', 'bundles']
const routeTab = () => {
  const tab = route.meta?.tab
  return typeof tab === 'string' && i18nTabs.includes(tab) ? tab : 'languages'
}
const activeTab = ref(routeTab())

const languageQuery = reactive({ pageNum: 1, pageSize: 50, keyword: '' })
const namespaceQuery = reactive({ pageNum: 1, pageSize: 50, keyword: '' })
const messageQuery = reactive({ pageNum: 1, pageSize: 100, keyword: '', namespaceId: undefined as unknown, localeCode: '' })
const bundleQuery = reactive({ pageNum: 1, pageSize: 50, namespaceId: undefined as unknown, localeCode: '' })

const languagePage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 50 }))
const namespacePage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 50 }))
const messagePage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 100 }))
const bundlePage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 50 }))

const languageOptions = ref<LookupOption[]>([])
const namespaceOptions = ref<LookupOption[]>([])
const selectedNamespace = ref<AdminRecord | null>(null)
const selectedMessages = ref<AdminRecord[]>([])

const languageDialog = reactive({ visible: false, form: {} as AdminRecord })
const namespaceDialog = reactive({ visible: false, form: {} as AdminRecord })
const messageDialog = reactive({ visible: false, form: {} as AdminRecord })
const importDialog = reactive({ visible: false, content: '' })
const previewDialog = reactive({ visible: false, title: '', content: '' })

const selectedNamespaceCode = computed(() => {
  const id = String(bundleQuery.namespaceId || '')
  const option = namespaceOptions.value.find((item) => String(item.value) === id)
  if (!option) return ''
  return String(option.label).split(' / ').pop() || ''
})

async function loadLanguages() {
  const raw = await imAdminApi.i18n.languages(languageQuery)
  Object.assign(languagePage, normalizePageResult(raw, { pageNum: 1, pageSize: 50 }))
  languageOptions.value = await imAdminApi.i18n.languageOptions()
  if (!messageQuery.localeCode && languageOptions.value.length) {
    messageQuery.localeCode = String(languageOptions.value[0].value)
    bundleQuery.localeCode = String(languageOptions.value[0].value)
  }
}

async function loadNamespaces() {
  const raw = await imAdminApi.i18n.namespaces(namespaceQuery)
  Object.assign(namespacePage, normalizePageResult(raw, { pageNum: 1, pageSize: 50 }))
  namespaceOptions.value = await imAdminApi.i18n.namespaceOptions()
  if (!messageQuery.namespaceId && namespaceOptions.value.length) {
    messageQuery.namespaceId = namespaceOptions.value[0].value
    bundleQuery.namespaceId = namespaceOptions.value[0].value
  }
}

async function loadMessages() {
  if (!messageQuery.namespaceId || !messageQuery.localeCode) return
  const raw = await imAdminApi.i18n.messages(messageQuery)
  Object.assign(messagePage, normalizePageResult(raw, { pageNum: 1, pageSize: 100 }))
  selectedMessages.value = []
}

async function loadBundles() {
  if (!bundleQuery.namespaceId || !bundleQuery.localeCode) return
  const raw = await imAdminApi.i18n.bundles(bundleQuery)
  Object.assign(bundlePage, normalizePageResult(raw, { pageNum: 1, pageSize: 50 }))
}

function selectNamespace(row: AdminRecord | null) {
  selectedNamespace.value = row
}

function openLanguageDialog(row?: AdminRecord) {
  languageDialog.form = { direction: 'ltr', defaultLocale: false, status: 1, ...(row || {}) }
  languageDialog.visible = true
}

async function submitLanguage() {
  await imAdminApi.i18n.languageSave(languageDialog.form)
  languageDialog.visible = false
  await loadLanguages()
}

async function changeLanguageStatus(row: AdminRecord, enabled: boolean | string | number) {
  await imAdminApi.i18n.languageStatus({ id: row.id, status: enabled ? 1 : 0 })
  await loadLanguages()
}

function openNamespaceDialog(row?: AdminRecord) {
  namespaceDialog.form = { status: 1, sortOrder: 100, ...(row || {}) }
  namespaceDialog.visible = true
}

async function submitNamespace() {
  await imAdminApi.i18n.namespaceSave(namespaceDialog.form)
  namespaceDialog.visible = false
  await loadNamespaces()
}

async function changeNamespaceStatus(row: AdminRecord, enabled: boolean | string | number) {
  await imAdminApi.i18n.namespaceStatus({ id: row.id, status: enabled ? 1 : 0 })
  await loadNamespaces()
}

function openMessageDialog(row?: AdminRecord) {
  messageDialog.form = {
    namespaceId: messageQuery.namespaceId,
    localeCode: messageQuery.localeCode,
    valueType: 'text',
    translateStatus: 1,
    reviewStatus: 0,
    ...(row || {})
  }
  messageDialog.visible = true
}

async function submitMessage() {
  await imAdminApi.i18n.messageSave(messageDialog.form)
  messageDialog.visible = false
  await loadMessages()
}

async function reviewMessage(row: AdminRecord, reviewStatus: number) {
  await imAdminApi.i18n.messageReview({ id: row.id, reviewStatus, reviewedBy: 'admin' })
  await loadMessages()
}

async function removeMessage(row: AdminRecord) {
  await ElMessageBox.confirm(t('common.deleteConfirm'), t('common.tip'), { type: 'warning' })
  await imAdminApi.i18n.messageRemove(row.id as string | number)
  await loadMessages()
}

function handleMessageSelectionChange(rows: AdminRecord[]) {
  selectedMessages.value = rows
}

async function batchRemoveMessages() {
  if (!selectedMessages.value.length) return
  await ElMessageBox.confirm(t('validation.confirmBatchDelete', { count: selectedMessages.value.length }), t('common.tip'), { type: 'warning' })
  await imAdminApi.i18n.messageBatchRemove(selectedMessages.value.map((row) => row.id as string | number))
  await loadMessages()
}

function openImportDialog() {
  importDialog.content = ''
  importDialog.visible = true
}

async function submitImport() {
  let messages: Record<string, unknown>
  try {
    messages = JSON.parse(importDialog.content || '{}')
  } catch {
    ElMessage.error(t('common.invalidJson'))
    return
  }
  const count = await imAdminApi.i18n.messageImport({
    namespaceId: messageQuery.namespaceId,
    localeCode: messageQuery.localeCode,
    valueType: 'text',
    messages
  })
  importDialog.visible = false
  ElMessage.success(`${t('im.i18n.imported')} ${count}`)
  await loadMessages()
}

async function exportMessages() {
  const data = await imAdminApi.i18n.messageExport(String(messageQuery.namespaceId), String(messageQuery.localeCode))
  previewDialog.title = t('im.i18n.exportJson')
  previewDialog.content = JSON.stringify(data, null, 2)
  previewDialog.visible = true
}

async function publishBundle() {
  await imAdminApi.i18n.publishBundle({ namespaceId: bundleQuery.namespaceId, localeCode: bundleQuery.localeCode })
  await loadBundles()
  ElMessage.success(t('im.i18n.publishSuccess'))
}

async function previewPublicBundle() {
  const data = await imAdminApi.i18n.publicBundle(selectedNamespaceCode.value, String(bundleQuery.localeCode))
  previewDialog.title = `${selectedNamespaceCode.value} / ${bundleQuery.localeCode}`
  previewDialog.content = JSON.stringify(data, null, 2)
  previewDialog.visible = true
}

function translateStatusText(status: unknown) {
  return status === 1 ? t('im.i18n.translated') : status === 2 ? t('im.i18n.needUpdate') : t('im.i18n.untranslated')
}

function translateStatusType(status: unknown) {
  return status === 1 ? 'success' : status === 2 ? 'warning' : 'info'
}

function reviewStatusText(status: unknown) {
  return status === 1 ? t('im.i18n.approved') : status === 2 ? t('im.i18n.rejected') : t('im.i18n.pendingReview')
}

function reviewStatusType(status: unknown) {
  return status === 1 ? 'success' : status === 2 ? 'danger' : 'warning'
}

onMounted(async () => {
  await Promise.all([loadLanguages(), loadNamespaces()])
  await Promise.all([loadMessages(), loadBundles()])
})

watch(
  () => route.meta?.tab,
  () => {
    activeTab.value = routeTab()
  }
)
</script>

<style scoped>
.i18n-page {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  background: var(--el-bg-color);
  overflow: hidden;
}

.i18n-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.i18n-tabs :deep(.el-tabs__header) {
  margin: 0;
  padding: 0 18px;
}

.i18n-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
}

.i18n-tabs :deep(.el-tab-pane) {
  height: 100%;
  min-height: 0;
  padding: 12px 16px 16px;
  display: flex;
  flex-direction: column;
}

.i18n-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-bottom: 12px;
}

.i18n-toolbar .el-input {
  width: 240px;
}

.i18n-toolbar .el-select {
  width: 220px;
}

.i18n-form {
  display: grid;
  grid-template-columns: 1fr 1fr;
  column-gap: 18px;
}

.i18n-form .span-2 {
  grid-column: 1 / -1;
}

.json-preview {
  max-height: 560px;
  overflow: auto;
  padding: 14px;
  border-radius: 6px;
  background: #f7f8fa;
  font-size: 13px;
}
</style>
