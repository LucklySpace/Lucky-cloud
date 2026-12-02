<template>
  <div class="admin-page push-page">
    <header class="push-header">
      <div>
        <h1>{{ t('im.push.title') }}</h1>
        <p>{{ t('im.push.description') }}</p>
      </div>
      <div class="push-overview">
        <span>{{ t('im.push.deviceTotal') }} <b>{{ overview.deviceTotal || 0 }}</b></span>
        <span>{{ t('im.push.pendingTasks') }} <b>{{ overview.pendingTaskCount || 0 }}</b></span>
        <span>{{ t('im.push.failedTasks') }} <b>{{ overview.failedTaskCount || 0 }}</b></span>
      </div>
    </header>

    <AdminMasterDetail master-width="460px">
      <template #master>
        <section class="push-pane push-pane--devices">
          <div class="pane-head pane-head--stack">
            <div class="pane-title">
              <span>{{ t('im.push.devices') }}</span>
              <el-tag type="info" size="small" effect="plain" round>{{ deviceTotal }}</el-tag>
            </div>
            <div class="pane-actions pane-actions--filters">
              <el-input
                v-model="deviceQuery.keyword"
                size="small"
                :placeholder="t('im.push.searchDevice')"
                clearable
                @keyup.enter="loadDevices"
              />
              <el-select v-model="deviceQuery.channel" size="small" clearable :placeholder="t('im.push.channel')" @change="loadDevices">
                <el-option v-for="opt in channelOptions" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
              </el-select>
              <el-select v-model="deviceQuery.status" size="small" clearable :placeholder="t('common.status')" @change="loadDevices">
                <el-option v-for="opt in deviceStatusOptions" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
              </el-select>
              <el-button size="small" type="danger" plain :icon="Delete" :disabled="!selectedDeviceRows.length" @click="batchRemoveDevices">
                {{ t('common.batchDelete') }}
              </el-button>
              <el-button size="small" circle :icon="Refresh" @click="loadDevices" />
            </div>
          </div>

          <AdminTablePanel
            :data="deviceRows"
            v-loading="deviceLoading"
            size="small"
            stripe
            highlight-current-row
            row-key="id"
            class="push-table"
            :row-class-name="deviceRowClass"
            @row-click="selectDevice"
            @selection-change="handleDeviceSelectionChange"
          >
            <el-table-column type="selection" width="42" reserve-selection />
            <el-table-column prop="userId" :label="t('im.push.user')" min-width="110">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="openUserProfile(row.userId)">{{ userLabel(row.userId) }}</el-button>
              </template>
            </el-table-column>
            <el-table-column prop="platform" :label="t('im.push.platform')" width="92">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ row.platform || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="channel" :label="t('im.push.channel')" width="112" />
            <el-table-column :label="t('common.status')" width="86">
              <template #default="{ row }">
                <el-tag :type="enumTag(PUSH_DEVICE_STATUS, row.status)" size="small">{{ enumLabel(PUSH_DEVICE_STATUS, row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('im.push.notify')" width="82">
              <template #default="{ row }">
                <el-switch
                  :model-value="row.status === 1"
                  @change="(value: boolean) => changeDeviceStatus(row, value ? 1 : 0)"
                  @click.stop
                />
              </template>
            </el-table-column>
            <el-table-column :label="t('common.actions')" width="106" fixed="right">
              <template #default="{ row }">
                <el-dropdown trigger="click" @command="(key: string) => runDeviceAction(row, key)">
                  <el-button link type="primary" @click.stop>{{ t('common.more') }}</el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="invalidate">{{ t('im.push.invalidate') }}</el-dropdown-item>
                      <el-dropdown-item command="delete">{{ t('common.delete') }}</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </template>
            </el-table-column>
          </AdminTablePanel>

          <AdminTablePagination
            class="push-pager"
            :page-num="deviceQuery.pageNum"
            :page-size="deviceQuery.pageSize"
            :total="deviceTotal"
            :page-sizes="[10, 20, 50]"
            justify="end"
            small
            @page-change="changeDevicePage"
            @size-change="changeDeviceSize"
          />
        </section>
      </template>

      <template #detail>
        <section class="push-pane push-pane--detail">
          <div class="push-device-card" v-if="selectedDevice">
            <div>
              <h2>{{ selectedDevice.deviceName || selectedDevice.deviceModel || selectedDevice.deviceId }}</h2>
              <p>{{ selectedDevice.userId }} · {{ selectedDevice.appCode }} · {{ selectedDevice.packageName || '-' }}</p>
            </div>
            <div class="push-device-meta">
              <span>{{ selectedDevice.platform }}</span>
              <span>{{ selectedDevice.channel }}</span>
              <span>{{ formatDateTime(selectedDevice.lastActiveTime) }}</span>
            </div>
          </div>
          <el-empty v-else-if="activeTab !== 'providers'" class="push-empty" :description="t('im.push.selectDevice')" :image-size="80" />

          <el-tabs v-model="activeTab" class="push-tabs">
            <el-tab-pane :label="t('im.push.devices')" name="devices">
              <section v-if="selectedDevice" class="push-device-detail">
                <div class="device-detail-toolbar">
                  <div>
                    <h3>{{ t('im.push.deviceDetail') }}</h3>
                    <p>{{ selectedDevice.deviceId || '-' }}</p>
                  </div>
                  <div class="device-detail-actions">
                    <el-button
                      size="small"
                      :type="selectedDevice.status === 1 ? 'warning' : 'success'"
                      @click="changeDeviceStatus(selectedDevice, selectedDevice.status === 1 ? 0 : 1)"
                    >
                      {{ selectedDevice.status === 1 ? t('common.disabled') : t('common.enabled') }}
                    </el-button>
                    <el-button size="small" type="danger" plain @click="runDeviceAction(selectedDevice, 'invalidate')">
                      {{ t('im.push.invalidate') }}
                    </el-button>
                  </div>
                </div>

                <el-descriptions :column="2" border class="device-descriptions">
                  <el-descriptions-item :label="t('im.push.user')">
                    <el-button link type="primary" @click="openUserProfile(selectedDevice.userId)">
                      {{ userLabel(selectedDevice.userId) }}
                    </el-button>
                  </el-descriptions-item>
                  <el-descriptions-item :label="t('common.status')">
                    <el-tag :type="enumTag(PUSH_DEVICE_STATUS, selectedDevice.status)" size="small">
                      {{ enumLabel(PUSH_DEVICE_STATUS, selectedDevice.status) }}
                    </el-tag>
                  </el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.platform')">{{ selectedDevice.platform || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.channel')">{{ selectedDevice.channel || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.appCode')">{{ selectedDevice.appCode || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.packageName')">{{ selectedDevice.packageName || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.deviceName')">{{ selectedDevice.deviceName || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.deviceModel')">{{ selectedDevice.deviceModel || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.osVersion')">{{ selectedDevice.osVersion || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.appVersion')">{{ selectedDevice.appVersion || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.language')">{{ selectedDevice.language || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.timezone')">{{ selectedDevice.timezone || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.notificationEnabled')">
                    {{ selectedDevice.notificationEnabled ? t('common.yes') : t('common.no') }}
                  </el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.tokenMask')">{{ selectedDevice.tokenMask || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.tokenHash')" :span="2">{{ selectedDevice.tokenHash || '-' }}</el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.lastRegisterTime')">
                    {{ formatDateTime(selectedDevice.lastRegisterTime) }}
                  </el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.lastActiveTime')">
                    {{ formatDateTime(selectedDevice.lastActiveTime) }}
                  </el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.invalidTime')">
                    {{ formatDateTime(selectedDevice.invalidTime) }}
                  </el-descriptions-item>
                  <el-descriptions-item :label="t('im.push.invalidReason')">{{ selectedDevice.invalidReason || '-' }}</el-descriptions-item>
                </el-descriptions>

                <div class="push-meta-block">
                  <span>{{ t('im.push.metadata') }}</span>
                  <pre>{{ prettyJson(selectedDevice.metadata) }}</pre>
                </div>
              </section>
              <el-empty v-else class="push-empty" :description="t('im.push.selectDevice')" :image-size="80" />
            </el-tab-pane>
            <el-tab-pane :label="t('im.push.providers')" name="providers">
              <section class="push-provider-panel">
                <div class="pane-head">
                  <div class="pane-title">
                    <span>{{ t('im.push.providers') }}</span>
                    <el-tag type="info" size="small" effect="plain" round>{{ providerRows.length }}</el-tag>
                  </div>
                  <el-button size="small" circle :icon="Refresh" @click="loadProviders" />
                </div>
                <AdminTablePanel :data="providerRows" v-loading="providerLoading" stripe class="push-table">
                  <el-table-column prop="channel" :label="t('im.push.channel')" width="120" fixed="left" />
                  <el-table-column :label="t('im.push.globalEnabled')" width="110">
                    <template #default="{ row }">
                      <el-tag :type="row.globalEnabled ? 'success' : 'info'" size="small" effect="plain">
                        {{ row.globalEnabled ? t('common.enabled') : t('common.disabled') }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column :label="t('im.push.enabled')" width="100">
                    <template #default="{ row }">
                      <el-tag :type="row.enabled ? 'success' : 'info'" size="small" effect="plain">
                        {{ row.enabled ? t('common.enabled') : t('common.disabled') }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column :label="t('im.push.configured')" width="110">
                    <template #default="{ row }">
                      <el-tag :type="row.configured ? 'success' : 'warning'" size="small" effect="plain">
                        {{ row.configured ? t('im.push.configured') : t('im.push.notConfigured') }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column :label="t('im.push.dryRun')" width="90">
                    <template #default="{ row }">
                      <el-tag :type="row.dryRun ? 'warning' : 'info'" size="small" effect="plain">
                        {{ row.dryRun ? 'ON' : 'OFF' }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column :label="t('im.push.production')" width="90">
                    <template #default="{ row }">
                      <el-tag :type="row.production ? 'danger' : 'info'" size="small" effect="plain">
                        {{ row.production ? 'PROD' : 'DEV' }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column prop="topic" :label="t('im.push.topic')" min-width="150" show-overflow-tooltip />
                  <el-table-column prop="packageName" :label="t('im.push.packageName')" min-width="150" show-overflow-tooltip />
                  <el-table-column prop="region" :label="t('im.push.region')" width="100" />
                  <el-table-column prop="clickAction" :label="t('im.push.clickAction')" min-width="140" show-overflow-tooltip />
                  <el-table-column prop="connectTimeoutMs" :label="t('im.push.connectTimeout')" width="120" />
                  <el-table-column prop="readTimeoutMs" :label="t('im.push.readTimeout')" width="120" />
                </AdminTablePanel>
              </section>
            </el-tab-pane>
            <el-tab-pane :label="t('im.push.tasks')" name="tasks">
              <AdminCrudPanel
                ref="taskPanel"
                :title="t('im.push.tasks')"
                :columns="taskColumns"
                :loader="imAdminApi.push.tasks"
                :row-actions="taskActions"
                :remove-handler="(row) => imAdminApi.push.taskRemove(String(row.id))"
                :batch-remove-handler="(rows) => imAdminApi.push.taskBatchRemove(rows.map((row) => String(row.id)))"
                :extra-params="taskParams"
                :disabled="!selectedDevice"
                :placeholder="t('im.push.selectDevice')"
              />
            </el-tab-pane>
            <el-tab-pane :label="t('im.push.attempts')" name="attempts">
              <AdminCrudPanel
                :title="t('im.push.attempts')"
                :columns="attemptColumns"
                :loader="imAdminApi.push.attempts"
                :batch-remove-handler="(rows) => imAdminApi.push.attemptBatchRemove(rows.map((row) => String(row.id)))"
                :extra-params="attemptParams"
                :disabled="!selectedDevice"
                :placeholder="t('im.push.selectDevice')"
              />
            </el-tab-pane>
            <el-tab-pane :label="t('im.push.templates')" name="templates">
              <AdminCrudPanel
                ref="templatePanel"
                :title="t('im.push.templates')"
                :columns="templateColumns"
                :loader="imAdminApi.push.templates"
                :form="templateForm"
                :row-actions="templateRowActions"
                :remove-handler="(row) => imAdminApi.push.templateRemove(String(row.id))"
                :batch-remove-handler="(rows) => imAdminApi.push.templateBatchRemove(rows.map((row) => String(row.id)))"
              >
                <template #toolbar>
                  <el-button size="small" @click="templateImport.visible = true">{{ t('im.push.importTemplates') }}</el-button>
                  <el-button size="small" @click="openTemplateTestSend()">{{ t('im.push.testSend') }}</el-button>
                </template>
              </AdminCrudPanel>
            </el-tab-pane>
            <el-tab-pane :label="t('im.push.preferences')" name="preferences">
              <AdminCrudPanel
                :title="t('im.push.preferences')"
                :columns="preferenceColumns"
                :loader="imAdminApi.push.preferences"
                :form="preferenceForm"
                :remove-handler="(row) => imAdminApi.push.preferenceRemove(String(row.id))"
                :batch-remove-handler="(rows) => imAdminApi.push.preferenceBatchRemove(rows.map((row) => String(row.id)))"
                :extra-params="preferenceParams"
              />
            </el-tab-pane>
          </el-tabs>
        </section>
      </template>
    </AdminMasterDetail>

    <UserProfileDialog v-model="userProfile.visible" :user-id="userProfile.userId" />

    <NotifyTestSendDialog
      v-model="templateTestSend.visible"
      :lock-channel="templateTestSend.channel"
      :template-code="templateTestSend.templateCode"
      :locale="templateTestSend.locale"
    />

    <el-dialog v-model="templateImport.visible" :title="t('im.push.importTemplates')" width="680px" destroy-on-close>
      <p class="import-hint">{{ t('im.push.importTemplatesHint') }}</p>
      <el-input v-model="templateImport.json" type="textarea" :rows="14" :placeholder="templateImportPlaceholder" />
      <template #footer>
        <el-button @click="templateImport.visible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="templateImport.loading" @click="submitTemplateImport">{{ t('common.confirm') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Refresh } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'
import AdminMasterDetail from '@/components/common/AdminMasterDetail.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import AdminCrudPanel from '@/components/common/AdminCrudPanel.vue'
import type { CrudColumn, CrudForm, CrudRowAction } from '@/features/admin-crud/types'
import UserProfileDialog from '@/components/common/UserProfileDialog.vue'
import NotifyTestSendDialog from './components/notify/NotifyTestSendDialog.vue'
import type { NotifyChannel } from './components/notify/notify-templates'
import { imAdminApi, type AdminRecord } from '@/api'
import { useUserNames } from '@/composables/useUserNames'
import { formatDateTime } from '@/utils/format'
import { normalizePageResult } from '@/utils/pagination'
import {
  ENABLED_FLAG,
  PUSH_ATTEMPT_STATUS,
  PUSH_DEVICE_STATUS,
  PUSH_PRIORITY,
  PUSH_TASK_STATUS,
  type EnumMap,
  type TagType
} from './im-field-maps'

type Row = Record<string, any>

const { t } = useI18n()
const route = useRoute()
const userNames = useUserNames()
const pushTabs = ['devices', 'providers', 'tasks', 'attempts', 'templates', 'preferences']
const routeTab = () => {
  const tab = route.meta?.tab
  return typeof tab === 'string' && pushTabs.includes(tab) ? tab : 'devices'
}
const activeTab = ref(routeTab())
const taskPanel = ref<InstanceType<typeof AdminCrudPanel> | null>(null)

const overview = reactive<AdminRecord>({})
const providerRows = ref<Row[]>([])
const deviceRows = ref<Row[]>([])
const selectedDevice = ref<Row | null>(null)
const selectedDeviceRows = ref<Row[]>([])
const providerLoading = ref(false)
const deviceLoading = ref(false)
const deviceTotal = ref(0)
const deviceQuery = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  channel: '',
  status: undefined as number | undefined
})

const userProfile = reactive<{ visible: boolean; userId: string | number | null }>({ visible: false, userId: null })

const platformOptions = ['IOS', 'ANDROID', 'HARMONY', 'DESKTOP', 'WEB', 'UNKNOWN'].map((value) => ({ label: value, value }))
const channelOptions = ['APNS', 'APNS_VOIP', 'FCM', 'HUAWEI', 'XIAOMI', 'OPPO', 'VIVO', 'HONOR', 'MEIZU', 'WEB_PUSH', 'INTERNAL'].map((value) => ({
  label: value,
  value
}))
const categoryOptions = ['MESSAGE', 'AT_MESSAGE', 'CALL', 'FRIEND', 'GROUP', 'SYSTEM', 'BUSINESS', 'SECURITY', 'CUSTOM'].map((value) => ({
  label: value,
  value
}))
const priorityOptions = ['HIGH', 'NORMAL'].map((value) => ({ label: value, value }))
const taskStatusOptions = Object.keys(PUSH_TASK_STATUS).map((value) => ({ label: PUSH_TASK_STATUS[value].label, value }))
const deviceStatusOptions = [
  { label: PUSH_DEVICE_STATUS[1].label, value: 1 },
  { label: PUSH_DEVICE_STATUS[0].label, value: 0 },
  { label: PUSH_DEVICE_STATUS[-1].label, value: -1 }
]

const taskParams = computed(() => (selectedDevice.value ? { receiverId: selectedDevice.value.userId } : {}))
const attemptParams = computed(() => (selectedDevice.value ? { userId: selectedDevice.value.userId, channel: selectedDevice.value.channel } : {}))
const preferenceParams = computed(() =>
  selectedDevice.value ? { userId: selectedDevice.value.userId, appCode: selectedDevice.value.appCode } : {}
)

const taskColumns: CrudColumn[] = [
  { prop: 'taskId', label: 'Task ID', width: 180 },
  { prop: 'messageId', label: t('im.push.messageId'), width: 150 },
  { prop: 'category', label: t('im.push.category'), width: 110 },
  { prop: 'priority', label: t('im.push.priority'), type: 'enum', map: PUSH_PRIORITY, width: 90 },
  { prop: 'senderId', label: t('im.push.sender'), type: 'user', width: 110 },
  { prop: 'receiverId', label: t('im.push.receiver'), type: 'user', width: 110 },
  { prop: 'title', label: t('im.push.titleText'), width: 150 },
  { prop: 'status', label: t('common.status'), type: 'enum', map: PUSH_TASK_STATUS, width: 100 },
  { prop: 'attemptCount', label: t('im.push.attemptCount'), width: 90 },
  { prop: 'nextRetryTime', label: t('im.push.nextRetryTime'), type: 'datetime', width: 170 },
  { prop: 'failReason', label: t('im.push.failReason'), width: 180 }
]

const attemptColumns: CrudColumn[] = [
  { prop: 'taskId', label: 'Task ID', width: 180 },
  { prop: 'deviceId', label: t('im.push.deviceId'), width: 110 },
  { prop: 'userId', label: t('im.push.user'), type: 'user', width: 110 },
  { prop: 'channel', label: t('im.push.channel'), width: 110 },
  { prop: 'providerMessageId', label: t('im.push.providerMessageId'), width: 160 },
  { prop: 'status', label: t('common.status'), type: 'enum', map: PUSH_ATTEMPT_STATUS, width: 110 },
  { prop: 'errorCode', label: t('im.push.errorCode'), width: 130 },
  { prop: 'errorMessage', label: t('im.push.errorMessage'), width: 200 },
  { prop: 'costMs', label: t('im.push.costMs'), width: 90 },
  { prop: 'createTime', label: t('common.createTime'), type: 'datetime', width: 170 }
]

const notificationChannelOptions = ['PUSH', 'SMS', 'EMAIL', 'INBOX'].map((value) => ({ label: value, value }))
const contentTypeOptions = ['TEXT', 'HTML'].map((value) => ({ label: value, value }))

const templateColumns: CrudColumn[] = [
  { prop: 'templateCode', label: t('im.push.templateCode'), width: 170 },
  { prop: 'channel', label: t('im.push.channel'), width: 90 },
  { prop: 'category', label: t('im.push.category'), width: 110 },
  { prop: 'locale', label: t('im.push.locale'), width: 90 },
  { prop: 'titleTemplate', label: t('im.push.titleTemplate'), width: 160 },
  { prop: 'bodyTemplate', label: t('im.push.bodyTemplate'), width: 220 },
  { prop: 'contentType', label: t('im.push.contentType'), width: 90 },
  { prop: 'variables', label: t('im.push.variables'), width: 140 },
  { prop: 'previewSensitive', label: t('im.push.previewSensitive'), type: 'enum', map: ENABLED_FLAG, width: 100 },
  {
    prop: 'status',
    label: t('common.status'),
    type: 'switch',
    width: 90,
    toggle: (row, value) => imAdminApi.push.templateStatus({ id: row.id, status: value ? 1 : 0 })
  }
]

const preferenceColumns: CrudColumn[] = [
  { prop: 'userId', label: t('im.push.user'), type: 'user', width: 120 },
  { prop: 'appCode', label: t('im.push.appCode'), width: 120 },
  { prop: 'enabled', label: t('im.push.enabled'), type: 'enum', map: ENABLED_FLAG, width: 90 },
  { prop: 'showPreview', label: t('im.push.showPreview'), type: 'enum', map: ENABLED_FLAG, width: 110 },
  { prop: 'quietStart', label: t('im.push.quietStart'), width: 110 },
  { prop: 'quietEnd', label: t('im.push.quietEnd'), width: 110 },
  { prop: 'timezone', label: t('im.push.timezone'), width: 130 },
  { prop: 'mutedSessionIds', label: t('im.push.mutedSessions'), width: 220 },
  { prop: 'updateTime', label: t('common.updateTime'), type: 'datetime', width: 170 }
]

const templateForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: t('im.push.addTemplate'),
  fields: [
    { prop: 'templateCode', label: t('im.push.templateCode'), required: true, placeholder: 'message.default' },
    { prop: 'channel', label: t('im.push.channel'), type: 'select', required: true, default: 'PUSH', options: notificationChannelOptions },
    { prop: 'category', label: t('im.push.category'), type: 'select', required: true, options: categoryOptions },
    { prop: 'locale', label: t('im.push.locale'), required: true, placeholder: 'zh-CN' },
    { prop: 'titleTemplate', label: t('im.push.titleTemplate'), placeholder: t('im.push.titleTemplateHint') },
    { prop: 'bodyTemplate', label: t('im.push.bodyTemplate'), type: 'textarea', required: true },
    { prop: 'contentType', label: t('im.push.contentType'), type: 'select', default: 'TEXT', options: contentTypeOptions },
    { prop: 'variables', label: t('im.push.variables'), placeholder: '["code","name"]' },
    { prop: 'previewSensitive', label: t('im.push.previewSensitive'), type: 'switch', default: false },
    { prop: 'status', label: t('common.status'), type: 'select', default: 1, options: deviceStatusOptions.filter((item) => item.value >= 0) }
  ],
  save: imAdminApi.push.templateSave
}

/** 模板行操作：预览 / 测试发送 → 通用弹层（渠道随行锁定）；导入：JSON 数组 upsert（键 templateCode+channel+locale）。 */
const templatePanel = ref<InstanceType<typeof AdminCrudPanel> | null>(null)
const templateTestSend = reactive({ visible: false, channel: undefined as NotifyChannel | undefined, templateCode: '', locale: 'zh-CN' })
function openTemplateTestSend(row?: AdminRecord) {
  templateTestSend.channel = row?.channel ? (String(row.channel) as NotifyChannel) : undefined
  templateTestSend.templateCode = row ? String(row.templateCode) : ''
  templateTestSend.locale = row?.locale ? String(row.locale) : 'zh-CN'
  templateTestSend.visible = true
}
const templateRowActions: CrudRowAction[] = [
  { key: 'preview', label: t('im.push.preview'), reload: false, handler: async (row) => openTemplateTestSend(row) },
  { key: 'testSend', label: t('im.push.testSend'), reload: false, handler: async (row) => openTemplateTestSend(row) }
]
const templateImport = reactive({ visible: false, loading: false, json: '' })
const templateImportPlaceholder = `[
  {"templateCode":"verify.code","channel":"SMS","category":"SECURITY","locale":"zh-CN","titleTemplate":"","bodyTemplate":"您的验证码是 {code}，{minutes} 分钟内有效。","contentType":"TEXT","variables":"[\"code\",\"minutes\"]"}
]`
async function submitTemplateImport() {
  let items: AdminRecord[]
  try {
    const parsed = JSON.parse(templateImport.json)
    if (!Array.isArray(parsed) || !parsed.length) throw new Error('empty')
    items = parsed as AdminRecord[]
  } catch {
    ElMessage.error(t('im.push.importTemplatesInvalid'))
    return
  }
  templateImport.loading = true
  try {
    const result = (await imAdminApi.push.templateImport(items)) as AdminRecord
    ElMessage.success(t('im.push.importTemplatesDone', { inserted: String(result?.inserted ?? 0), updated: String(result?.updated ?? 0), failed: String(result?.failed ?? 0) }))
    templateImport.visible = false
    templateImport.json = ''
    templatePanel.value?.reload?.()
  } finally {
    templateImport.loading = false
  }
}

const preferenceForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: t('im.push.addPreference'),
  fields: [
    { prop: 'userId', label: t('im.push.user'), type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
    { prop: 'appCode', label: t('im.push.appCode'), default: 'default' },
    { prop: 'enabled', label: t('im.push.enabled'), type: 'switch', default: true },
    { prop: 'showPreview', label: t('im.push.showPreview'), type: 'switch', default: false },
    { prop: 'quietStart', label: t('im.push.quietStart'), placeholder: '22:00' },
    { prop: 'quietEnd', label: t('im.push.quietEnd'), placeholder: '08:00' },
    { prop: 'timezone', label: t('im.push.timezone'), placeholder: 'Asia/Shanghai' },
    { prop: 'mutedSessionIds', label: t('im.push.mutedSessions'), type: 'textarea', placeholder: '["10001:10002"]' }
  ],
  save: imAdminApi.push.preferenceSave
}

const taskActions: CrudRowAction[] = [
  {
    key: 'retry',
    label: t('im.push.retry'),
    confirm: t('im.push.confirmRetry'),
    handler: (row) => imAdminApi.push.taskRetry({ id: row.id, reason: t('im.push.adminRetry') })
  },
  {
    key: 'cancel',
    label: t('im.push.cancel'),
    confirm: t('im.push.confirmCancel'),
    handler: (row) => imAdminApi.push.taskCancel({ id: row.id, reason: t('im.push.adminCancel') })
  }
]

async function loadOverview() {
  Object.assign(overview, await imAdminApi.push.overview())
}

async function loadProviders() {
  providerLoading.value = true
  try {
    providerRows.value = await imAdminApi.push.providers()
  } finally {
    providerLoading.value = false
  }
}

async function loadDevices() {
  deviceLoading.value = true
  try {
    const raw = await imAdminApi.push.devices(deviceQuery as unknown as AdminRecord)
    const page = normalizePageResult<Row>(raw as never, deviceQuery)
    deviceRows.value = page.records
    deviceTotal.value = page.total
    selectedDeviceRows.value = []
    userNames.ensure(deviceRows.value.map((row) => row.userId).filter(Boolean))
    if (!selectedDevice.value || !deviceRows.value.some((row) => row.id === selectedDevice.value?.id)) {
      selectedDevice.value = deviceRows.value[0] || null
    }
  } finally {
    deviceLoading.value = false
  }
}

function selectDevice(row: Row) {
  selectedDevice.value = row
}

function handleDeviceSelectionChange(rows: Row[]) {
  selectedDeviceRows.value = rows
}

function deviceRowClass({ row }: { row: Row }) {
  return selectedDevice.value?.id === row.id ? 'is-active-row' : ''
}

function changeDevicePage(pageNum: number) {
  deviceQuery.pageNum = pageNum
  void loadDevices()
}

function changeDeviceSize(pageSize: number) {
  deviceQuery.pageNum = 1
  deviceQuery.pageSize = pageSize
  void loadDevices()
}

async function changeDeviceStatus(row: Row, status: number) {
  await imAdminApi.push.deviceStatus({ id: row.id, status })
  ElMessage.success(t('common.success'))
  await Promise.all([loadDevices(), loadOverview()])
}

async function runDeviceAction(row: Row, key: string) {
  if (key === 'invalidate') {
    await ElMessageBox.confirm(t('im.push.confirmInvalidate'), t('common.tip'), { type: 'warning' })
    await imAdminApi.push.deviceInvalidate({ id: row.id, reason: t('im.push.adminInvalidate') })
  }
  if (key === 'delete') {
    await ElMessageBox.confirm(t('validation.confirmDelete'), t('common.tip'), { type: 'warning' })
    await imAdminApi.push.deviceRemove(String(row.id))
  }
  ElMessage.success(t('common.success'))
  await Promise.all([loadDevices(), loadOverview()])
}

async function batchRemoveDevices() {
  if (!selectedDeviceRows.value.length) return
  await ElMessageBox.confirm(t('validation.confirmBatchDelete', { count: selectedDeviceRows.value.length }), t('common.tip'), { type: 'warning' })
  await imAdminApi.push.deviceBatchRemove(selectedDeviceRows.value.map((row) => String(row.id)))
  ElMessage.success(t('common.success'))
  await Promise.all([loadDevices(), loadOverview()])
}

function enumLabel(map: EnumMap, value: string | number) {
  return map[value]?.label ?? String(value ?? '-')
}

function enumTag(map: EnumMap, value: string | number): TagType {
  return map[value]?.type || 'info'
}

function userLabel(userId: string | number) {
  return userNames.label(userId)
}

function openUserProfile(userId: string | number) {
  userProfile.userId = userId
  userProfile.visible = true
}

function prettyJson(value: unknown) {
  if (!value) return '-'
  if (typeof value !== 'string') return JSON.stringify(value, null, 2)
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

onMounted(() => {
  void Promise.all([loadOverview(), loadProviders(), loadDevices()])
})

watch(
  () => route.meta?.tab,
  () => {
    activeTab.value = routeTab()
  }
)
</script>

<style scoped>
.import-hint { margin: 0 0 8px; font-size: 12px; color: var(--el-text-color-secondary); }
.push-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
  gap: 10px;
}

.push-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 18px;
  border: 1px solid var(--app-border-light);
  border-radius: 8px;
  background: var(--app-panel-bg);
  flex-shrink: 0;
}

.push-header h1 {
  margin: 0;
  font-size: 18px;
  line-height: 1.4;
  color: var(--app-text);
}

.push-header p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.push-overview {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.push-overview span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 10px;
  border: 1px solid var(--app-border-light);
  border-radius: 6px;
  color: var(--app-text-secondary);
  background: var(--el-fill-color-lighter);
}

.push-overview b {
  color: var(--app-text);
}

.push-pane {
  display: flex;
  flex-direction: column;
  min-height: 0;
  height: 100%;
  border: 1px solid var(--app-border-light);
  background: var(--app-panel-bg);
  overflow: hidden;
}

.push-pane--devices {
  border-radius: 8px 0 0 8px;
}

.push-pane--detail {
  border-left: 0;
  border-radius: 0 8px 8px 0;
}

.pane-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--app-border-light);
  flex-shrink: 0;
}

.pane-head--stack {
  align-items: stretch;
  flex-direction: column;
}

.pane-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--app-text);
}

.pane-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.pane-actions--filters {
  flex-wrap: wrap;
}

.pane-actions--filters .el-input {
  flex: 1 1 180px;
}

.pane-actions--filters .el-select {
  flex: 0 0 112px;
}

.push-table {
  flex: 1 1 0;
  min-height: 0;
}

.push-table :deep(.is-active-row > td.el-table__cell) {
  background: var(--app-primary-soft) !important;
}

.push-pager {
  flex-shrink: 0;
  padding: 8px 10px 10px;
  border-top: 1px solid var(--app-border-light);
}

.push-device-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--app-border-light);
  background: var(--app-panel-bg);
  flex-shrink: 0;
}

.push-device-card h2 {
  margin: 0;
  font-size: 17px;
  line-height: 1.35;
  color: var(--app-text);
}

.push-device-card p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.push-device-meta {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
  color: var(--app-text-secondary);
  font-size: 12px;
}

.push-device-meta span {
  padding: 5px 8px;
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
}

.push-tabs {
  display: flex;
  flex-direction: column;
  flex: 1 1 0;
  min-height: 0;
  padding: 0 12px 12px;
}

.push-tabs :deep(.el-tabs__header) {
  flex-shrink: 0;
  margin-bottom: 10px;
}

.push-tabs :deep(.el-tabs__content),
.push-tabs :deep(.el-tab-pane) {
  display: flex;
  flex-direction: column;
  flex: 1 1 0;
  min-height: 0;
}

.push-provider-panel {
  display: flex;
  flex-direction: column;
  flex: 1 1 0;
  min-height: 0;
  border: 1px solid var(--app-border-light);
  border-radius: 8px;
  overflow: hidden;
  background: var(--app-panel-bg);
}

.push-device-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
  padding: 12px;
  border: 1px solid var(--app-border-light);
  border-radius: 8px;
  background: var(--app-panel-bg);
  overflow: auto;
}

.device-detail-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.device-detail-toolbar h3 {
  margin: 0;
  font-size: 16px;
  line-height: 1.4;
  color: var(--app-text);
}

.device-detail-toolbar p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--app-text-secondary);
}

.device-detail-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.device-descriptions {
  flex-shrink: 0;
}

.push-meta-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
}

.push-meta-block span {
  font-size: 13px;
  font-weight: 600;
  color: var(--app-text);
}

.push-meta-block pre {
  margin: 0;
  max-height: 180px;
  overflow: auto;
  padding: 10px 12px;
  border: 1px solid var(--app-border-light);
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.push-empty {
  flex-shrink: 0;
  padding: 20px 0 4px;
}

@media (max-width: 960px) {
  .push-pane--devices,
  .push-pane--detail {
    border-radius: 8px;
    border-left: 1px solid var(--app-border-light);
  }
}
</style>
