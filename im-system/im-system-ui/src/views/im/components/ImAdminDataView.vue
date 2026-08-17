<template>
  <div class="admin-page">
    <PageHeader v-if="!compact" :title="headerTitle" :description="tr(config.description)" />

    <AdminTableSection :fill="!compact" :compact="compact">
      <el-tabs v-if="!forcedTab && config.tabs.length > 1" v-model="activeTabKey" class="im-admin-tabs" @tab-change="handleTabChange">
        <el-tab-pane v-for="tab in config.tabs" :key="tab.key" :label="tr(tab.label)" :name="tab.key" />
      </el-tabs>

      <AdminQueryBar :default-expanded="compact" :compact="compact">
        <el-col v-for="field in activeTab.filters" :key="field.key" :xs="24" :sm="12" :md="8" :lg="7">
          <el-input
            v-if="field.type !== 'select'"
            v-model="query[field.key]"
            clearable
            :placeholder="tr(field.label)"
            @keyup.enter="search"
          />
          <el-select v-else v-model="query[field.key]" clearable :placeholder="tr(field.label)">
            <el-option v-for="option in field.options" :key="String(option.value)" :label="tr(option.label)" :value="option.value" />
          </el-select>
        </el-col>
        <el-col :xs="24" :lg="8" class="admin-query-actions">
          <el-button type="primary" :icon="Search" @click="search">{{ t('common.search') }}</el-button>
          <el-button :icon="RefreshLeft" @click="resetQuery">{{ t('common.reset') }}</el-button>
        </el-col>
      </AdminQueryBar>

      <AdminListToolbar>
        <el-radio-group v-if="activeTab.media?.cardView" v-model="viewMode" size="default">
          <el-radio-button value="list"><el-icon><List /></el-icon></el-radio-button>
          <el-radio-button value="card"><el-icon><Grid /></el-icon></el-radio-button>
        </el-radio-group>
        <el-button
          v-if="activeTab.batchRemoveHandler && !showCards"
          type="danger"
          plain
          :icon="Delete"
          :disabled="!selectedRows.length"
          @click="batchRemoveRows"
        >
          {{ t('common.batchDelete') }}
        </el-button>
        <el-button v-if="activeTab.form?.creatable" type="primary" :icon="Plus" @click="openCreate">
          {{ activeTab.form.createLabel ? tr(activeTab.form.createLabel) : t('common.create') }}
        </el-button>
        <el-button :icon="Refresh" @click="loadData">{{ t('common.refresh') }}</el-button>
      </AdminListToolbar>

      <template v-if="!showCards">
      <AdminTablePanel
        class="im-desktop-table"
        :data="records"
        v-loading="loading"
        stripe
        :row-key="rowKey"
        @selection-change="handleSelectionChange"
      >
        <el-table-column v-if="activeTab.batchRemoveHandler" type="selection" width="48" reserve-selection />
        <el-table-column v-if="activeTab.media?.image" :label="t('common.preview')" width="72">
          <template #default="{ row }">
            <el-image
              class="im-media-thumb"
              :src="mediaUrl(row)"
              :preview-src-list="[mediaUrl(row)]"
              preview-teleported
              fit="cover"
              loading="lazy"
            >
              <template #error><el-icon><Picture /></el-icon></template>
            </el-image>
          </template>
        </el-table-column>
        <el-table-column v-for="column in activeTab.columns" :key="column.prop" :prop="column.prop" :label="tr(column.label)" :min-width="column.width || 130" show-overflow-tooltip>
          <template #default="{ row }">
            <el-button
              v-if="column.type === 'user' && hasUserValue(row[column.prop])"
              link
              type="primary"
              class="user-link"
              @click="openUserProfile(row[column.prop])"
            >{{ userNames.label(row[column.prop]) }}</el-button>
            <el-tag v-else-if="isTagColumn(column)" :type="cellTagType(row[column.prop], column)" size="small">{{ cellText(row[column.prop], column) }}</el-tag>
            <span v-else>{{ cellText(row[column.prop], column) }}</span>
          </template>
        </el-table-column>
        <el-table-column fixed="right" :label="t('common.actions')" :width="actionColumnWidth" :show-overflow-tooltip="false">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">{{ t('common.detail') }}</el-button>
            <el-button v-if="activeTab.form" link type="primary" @click="openEdit(row)">{{ t('common.edit') }}</el-button>
            <el-button v-if="activeTab.media?.download" link type="primary" @click="downloadRow(row)">{{ t('common.download') }}</el-button>
            <el-button v-if="activeTab.removeHandler" link type="danger" @click="removeRow(row)">{{ t('common.delete') }}</el-button>
            <el-dropdown v-if="visibleRowActions(row).length" trigger="click" @command="(key: string) => runRowAction(key, row)">
              <el-button link type="primary">{{ t('common.more') }}</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="action in visibleRowActions(row)" :key="action.key" :command="action.key">
                    {{ tr(action.label) }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </AdminTablePanel>

      <div class="im-mobile-records" v-loading="loading">
        <article v-for="row in records" :key="rowKey(row)" class="im-mobile-record">
          <header class="im-mobile-record__header">
            <el-checkbox
              v-if="activeTab.batchRemoveHandler"
              :model-value="isMobileRowSelected(row)"
              :aria-label="`选择${mobileRecordTitle(row)}`"
              @change="(checked) => toggleMobileSelection(row, Boolean(checked))"
            />
            <div class="im-mobile-record__identity">
              <span>{{ tr(mobilePrimaryColumn.label) }}</span>
              <strong>{{ mobileRecordTitle(row) }}</strong>
            </div>
            <el-tag
              v-if="mobileStatusColumn"
              :type="cellTagType(row[mobileStatusColumn.prop], mobileStatusColumn)"
              size="small"
            >{{ cellText(row[mobileStatusColumn.prop], mobileStatusColumn) }}</el-tag>
          </header>

          <dl class="im-mobile-record__fields">
            <div v-for="column in mobileRecordColumns" :key="column.prop">
              <dt>{{ tr(column.label) }}</dt>
              <dd>
                <el-button
                  v-if="column.type === 'user' && hasUserValue(row[column.prop])"
                  link
                  type="primary"
                  @click="openUserProfile(row[column.prop])"
                >{{ userNames.label(row[column.prop]) }}</el-button>
                <el-tag v-else-if="isTagColumn(column)" :type="cellTagType(row[column.prop], column)" size="small">
                  {{ cellText(row[column.prop], column) }}
                </el-tag>
                <span v-else>{{ cellText(row[column.prop], column) }}</span>
              </dd>
            </div>
          </dl>

          <footer class="im-mobile-record__actions">
            <el-button link type="primary" @click="openDetail(row)">{{ t('common.detail') }}</el-button>
            <el-button v-if="activeTab.form" link type="primary" @click="openEdit(row)">{{ t('common.edit') }}</el-button>
            <el-button v-if="activeTab.media?.download" link type="primary" @click="downloadRow(row)">{{ t('common.download') }}</el-button>
            <el-button v-if="activeTab.removeHandler" link type="danger" @click="removeRow(row)">{{ t('common.delete') }}</el-button>
            <el-dropdown v-if="visibleRowActions(row).length" trigger="click" @command="(key: string) => runRowAction(key, row)">
              <el-button link type="primary">{{ t('common.more') }}</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="action in visibleRowActions(row)" :key="action.key" :command="action.key">
                    {{ tr(action.label) }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </footer>
        </article>
        <el-empty v-if="!records.length && !loading" :description="t('common.noData')" :image-size="72" />
      </div>
      </template>

      <div v-else v-loading="loading" class="im-media-grid">
        <article v-for="row in records" :key="String(row.id ?? mediaUrl(row))" class="im-media-card">
          <div class="im-media-card__thumb">
            <el-image
              v-if="activeTab.media?.image"
              :src="mediaUrl(row)"
              :preview-src-list="[mediaUrl(row)]"
              preview-teleported
              fit="cover"
              loading="lazy"
            >
              <template #error><el-icon :size="28"><Picture /></el-icon></template>
            </el-image>
            <el-icon v-else :size="32"><Document /></el-icon>
          </div>
          <div class="im-media-card__name" :title="mediaName(row)">{{ mediaName(row) }}</div>
          <div class="im-media-card__meta">
            <span>{{ formatBytes(row.fileSize as number) }}</span>
            <span class="im-media-card__bucket">{{ row.bucketName }}</span>
          </div>
          <div class="im-media-card__actions">
            <el-button link type="primary" @click="openDetail(row)">{{ t('common.detail') }}</el-button>
            <el-button v-if="activeTab.media?.download" link type="primary" @click="downloadRow(row)">{{ t('common.download') }}</el-button>
            <el-button v-if="activeTab.removeHandler" link type="danger" @click="removeRow(row)">{{ t('common.delete') }}</el-button>
          </div>
        </article>
        <el-empty v-if="!records.length && !loading" :description="t('common.noData')" />
      </div>

      <AdminTablePagination
        :page-num="pagination.pageNum"
        :page-size="pagination.pageSize"
        :total="pagination.total"
        @page-change="changePage"
        @size-change="changeSize"
      />
    </AdminTableSection>

    <el-dialog v-model="detailVisible" :title="t('common.detail')" width="640px" append-to-body destroy-on-close>
      <div class="im-admin-page__detail-dialog" v-loading="detailLoading">
        <el-descriptions v-if="detailItems.length" :column="1" border size="small">
          <el-descriptions-item v-for="item in detailItems" :key="item.key" :label="item.label">
            <el-tag v-if="item.tagType" :type="item.tagType" size="small">{{ item.value }}</el-tag>
            <span v-else class="im-admin-page__detail-value">{{ item.value }}</span>
          </el-descriptions-item>
        </el-descriptions>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">{{ t('common.close') }}</el-button>
      </template>
    </el-dialog>

    <UserProfileDialog v-model="userProfile.visible" :user-id="userProfile.userId" />

    <AdminFormDialog v-model="formDialog.visible" :title="formDialog.title" :size="formDialogSize" :loading="formDialog.submitting" @confirm="submitForm">
      <el-form ref="formRef" :model="formDialog.model" label-position="top" class="im-admin-form" @submit.prevent>
        <el-row :gutter="20" class="im-admin-form-grid">
          <el-col v-for="field in formDialog.fields" :key="field.prop" :span="fieldSpan(field)">
            <el-form-item
              :label="tr(field.label)"
              :prop="field.prop"
              :rules="field.required ? [requiredRule(tr(field.label), isChangeField(field) ? 'change' : 'blur')] : []"
            >
              <el-input-number
                v-if="field.type === 'number'"
                v-model="formDialog.model[field.prop]"
                :min="field.min"
                :max="field.max"
                controls-position="right"
                style="width: 100%"
              />
              <el-switch v-else-if="field.type === 'switch'" v-model="formDialog.model[field.prop]" />
              <el-radio-group
                v-else-if="isRadioSelectField(field)"
                v-model="formDialog.model[field.prop]"
                class="im-admin-radio-group"
              >
                <el-radio v-for="opt in field.options" :key="String(opt.value)" :value="opt.value">
                  {{ tr(opt.label) }}
                </el-radio>
              </el-radio-group>
              <el-select
                v-else-if="field.type === 'select'"
                v-model="formDialog.model[field.prop]"
                style="width: 100%"
                :placeholder="tr(field.label)"
              >
                <el-option v-for="opt in field.options" :key="String(opt.value)" :label="tr(opt.label)" :value="opt.value" />
              </el-select>
              <el-select
                v-else-if="field.type === 'remote-select'"
                v-model="formDialog.model[field.prop]"
                filterable
                remote
                clearable
                reserve-keyword
                style="width: 100%"
                :placeholder="field.placeholder || tr(field.label)"
                :loading="remoteSelectLoading[field.prop]"
                :remote-method="(keyword: string) => debounceRemoteOptions(field, keyword)"
                @visible-change="(visible: boolean) => handleRemoteSelectVisible(field, visible)"
              >
                <el-option
                  v-for="opt in remoteSelectOptions[field.prop] || []"
                  :key="String(opt.value)"
                  :label="tr(opt.label)"
                  :value="opt.value"
                />
              </el-select>
              <el-select
                v-else-if="field.type === 'tag-list'"
                v-model="formDialog.model[field.prop]"
                multiple
                filterable
                allow-create
                default-first-option
                :reserve-keyword="false"
                style="width: 100%"
                :placeholder="field.placeholder || tr(field.label)"
                @change="normalizeTags(field.prop)"
              />
              <el-date-picker
                v-else-if="field.type === 'datetime'"
                v-model="formDialog.model[field.prop]"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                format="YYYY-MM-DD HH:mm:ss"
                style="width: 100%"
                :placeholder="field.placeholder || tr(field.label)"
              />
              <CronPicker
                v-else-if="field.type === 'cron'"
                v-model="formDialog.model[field.prop]"
                :placeholder="field.placeholder || tr(field.label)"
                :disabled="field.disabledOnEdit && formDialog.mode === 'edit'"
              />
              <RiskConditionEditor
                v-else-if="field.type === 'risk-conditions'"
                v-model="formDialog.model[field.prop]"
                :scene="String(formDialog.model.bizScene || '')"
              />
              <el-input
                v-else-if="field.type === 'textarea'"
                v-model="formDialog.model[field.prop]"
                type="textarea"
                :rows="3"
                :placeholder="field.placeholder"
              />
              <el-input
                v-else
                v-model="formDialog.model[field.prop]"
                :disabled="field.disabledOnEdit && formDialog.mode === 'edit'"
                :placeholder="field.placeholder"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
    </AdminFormDialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox, type FormInstance } from 'element-plus'
import { Delete, Document, Grid, List, Picture, Plus, Refresh, RefreshLeft, Search } from '@element-plus/icons-vue'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminListToolbar from '@/components/common/AdminListToolbar.vue'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import UserProfileDialog from '@/components/common/UserProfileDialog.vue'
import RiskConditionEditor from './RiskConditionEditor.vue'
import { useUserNames } from '@/composables/useUserNames'
import { imAdminApi, type AdminQuery, type AdminRecord } from '@/api'
import { normalizePageQuery, normalizePageResult } from '@/utils/pagination'
import { formatBytes, formatDateTime } from '@/utils/format'
import { requiredRule } from '@/utils/form-rules'
import { buildOssObjectUrl, downloadObjectUrl } from '@/utils/oss'
import type { TagType } from '@/views/im/im-field-maps'
import type { ColumnDef, FormField, ImAdminPageConfig, RowAction, SelectOption } from '@/features/im/admin-data/types'

const props = defineProps<{ config: ImAdminPageConfig; compact?: boolean }>()
const { t, te } = useI18n()
const route = useRoute()

/** 路由 meta.tab：当从三级菜单进入单个列表页时锁定该 tab 并隐藏页内 tab 条。 */
const forcedTab = computed(() => {
  const tab = route.meta?.tab
  return typeof tab === 'string' && props.config.tabs.some((item) => item.key === tab) ? tab : undefined
})

const pagination = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const query = reactive<Record<string, string | number | undefined>>({})
const activeTabKey = ref(forcedTab.value || props.config.tabs[0]?.key || '')
const records = ref<AdminRecord[]>([])
const selectedRows = ref<AdminRecord[]>([])
const loading = ref(false)
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailRow = ref<AdminRecord | null>(null)

// 用户 id→用户名 映射 + 资料弹窗
const userNames = useUserNames()
const userProfile = reactive<{ visible: boolean; userId: string | number | null }>({ visible: false, userId: null })

function hasUserValue(value: unknown) {
  return value !== null && value !== undefined && value !== ''
}

function openUserProfile(id: string | number) {
  userProfile.userId = id
  userProfile.visible = true
}

/** 收集当前页所有 user 列的 id，批量解析用户名。 */
function resolveUserColumns() {
  const userProps = (activeTab.value?.columns || []).filter((c) => c.type === 'user').map((c) => c.prop)
  if (!userProps.length) return
  const ids: Array<string | number> = []
  for (const row of records.value) {
    for (const prop of userProps) {
      const v = row[prop]
      if (hasUserValue(v)) ids.push(v as string | number)
    }
  }
  userNames.ensure(ids)
}

const formRef = ref<FormInstance>()
const formDialog = reactive({
  visible: false,
  title: '',
  submitting: false,
  mode: 'create' as 'create' | 'edit' | 'action',
  fields: [] as FormField[],
  model: {} as Record<string, any>,
  submit: (async () => {}) as (payload: AdminRecord) => Promise<unknown>
})
const remoteSelectOptions = reactive<Record<string, SelectOption[]>>({})
const remoteSelectLoading = reactive<Record<string, boolean>>({})
const remoteSelectTimers = new Map<string, ReturnType<typeof setTimeout>>()
const remoteSelectRequestSeq = new Map<string, number>()
const formDialogSize = computed(() => (formDialog.fields.length > 6 ? 'lg' : 'md'))

const TEXT_KEY: Record<string, string> = {
  'IM 用户管理': 'page.im.user.title',
  '管理 IM 账号、资料、状态与登录令牌。': 'page.im.user.description',
  '用户列表': 'page.im.tabs.users',
  '登录令牌': 'page.im.tabs.tokens',
  '用户 ID / 昵称 / 手机': 'page.im.filters.userKeyword',
  '状态': 'common.status',
  '用户ID': 'page.im.columns.userId',
  '昵称': 'page.im.columns.nickname',
  '手机号': 'page.im.columns.mobile',
  '创建时间': 'page.im.columns.createdAt',
  '保存用户': 'page.im.actions.saveUser',
  '保存资料': 'page.im.actions.saveProfile',
  '禁用账号': 'page.im.actions.disableAccount',
  '启用账号': 'page.im.actions.enableAccount',
  '删除账号': 'page.im.actions.deleteAccount',
  '用户ID / 群ID / 关键字': 'page.im.filters.keyword',
  '用户ID / 设备ID': 'page.im.filters.tokenKeyword',
  '设备ID': 'page.im.columns.deviceId',
  '过期时间': 'page.im.columns.expireAt',
  '撤销令牌': 'page.im.actions.revokeToken',
  '群管理': 'page.im.group.title',
  '管理群资料、成员、入群申请和群公告。': 'page.im.group.description',
  '群列表': 'page.im.tabs.groups',
  '群成员': 'page.im.tabs.members',
  '入群申请': 'page.im.tabs.groupRequests',
  '群公告': 'page.im.tabs.groupNotices',
  '群ID / 群名': 'page.im.filters.groupKeyword',
  '群主ID': 'page.im.columns.ownerId',
  '群ID': 'page.im.columns.groupId',
  '群名称': 'page.im.columns.groupName',
  '成员数': 'page.im.columns.memberCount',
  '保存群': 'page.im.actions.saveGroup',
  '保存群资料': 'page.im.actions.saveGroupProfile',
  '停用群': 'page.im.actions.disableGroup',
  '启用群': 'page.im.actions.enableGroup',
  '角色': 'page.im.columns.role',
  '加入时间': 'page.im.columns.joinedAt',
  '保存成员': 'page.im.actions.saveMember',
  '禁用成员': 'page.im.actions.disableMember',
  '启用成员': 'page.im.actions.enableMember',
  '申请人': 'page.im.columns.applicant',
  '申请时间': 'page.im.columns.appliedAt',
  '通过': 'page.im.actions.approve',
  '拒绝': 'page.im.actions.reject',
  '标题': 'page.im.columns.title',
  '发布时间': 'page.im.columns.publishedAt',
  '保存群公告': 'page.im.actions.saveGroupNotice',
  '消息审计': 'page.im.message.title',
  '查询私聊、群聊、会话、离线和投递出箱消息。': 'page.im.message.description',
  '私聊消息': 'page.im.tabs.privateMessages',
  '群聊消息': 'page.im.tabs.groupMessages',
  '会话': 'page.im.tabs.sessions',
  '离线消息': 'page.im.tabs.offlineMessages',
  '投递出箱': 'page.im.tabs.outbox',
  '消息ID': 'page.im.columns.messageId',
  '发送人': 'page.im.columns.sender',
  '接收人/群': 'page.im.columns.receiver',
  '类型': 'page.im.columns.type',
  '发送时间': 'page.im.columns.sentAt',
  '删除消息': 'page.im.actions.deleteMessage',
  '关系链管理': 'page.im.relationship.title',
  '管理好友关系、拉黑状态和好友申请。': 'page.im.relationship.description',
  '好友关系': 'page.im.tabs.friends',
  '好友申请': 'page.im.tabs.friendRequests',
  '好友ID': 'page.im.columns.friendId',
  '删除关系': 'page.im.actions.deleteRelationship',
  '通知公告': 'page.im.notice.title',
  '管理系统公告、送达回执和系统消息。': 'page.im.notice.description',
  '公告': 'page.im.tabs.notices',
  '送达回执': 'page.im.tabs.receipts',
  '系统消息': 'page.im.tabs.systemMessages',
  '发布': 'page.im.actions.publish',
  '下线': 'page.im.actions.offline',
  '表情管理': 'page.im.sticker.title',
  '管理表情包、表情资源和上下架状态。': 'page.im.sticker.description',
  '表情包': 'page.im.tabs.stickerPacks',
  '表情项': 'page.im.tabs.stickerItems',
  '编码': 'common.code',
  '名称': 'common.name',
  '排序': 'page.im.columns.sortOrder',
  '保存表情包': 'page.im.actions.saveStickerPack',
  '保存表情项': 'page.im.actions.saveStickerItem',
  '删除表情': 'page.im.actions.deleteSticker',
  '通话管理': 'page.im.call.title',
  '查询音视频通话记录、参与人和通话状态。': 'page.im.call.description',
  '通话记录': 'page.im.tabs.calls',
  '参与人': 'page.im.tabs.participants',
  '通话ID': 'page.im.columns.callId',
  '发起人': 'page.im.columns.caller',
  '接收人': 'page.im.columns.callee',
  '发起时间': 'page.im.columns.startedAt',
  'OSS 管理': 'page.im.oss.title',
  '管理文件、图片、未完成上传和 bucket 统计。': 'page.im.oss.description',
  '文件': 'page.im.tabs.files',
  '未完成上传': 'page.im.tabs.uploads',
  '图片': 'page.im.tabs.images',
  'Bucket 统计': 'page.im.tabs.bucketStats',
  '对象键': 'page.im.columns.objectKey',
  '大小': 'page.im.columns.size',
  '标记完成': 'page.im.actions.finish',
  '删除文件': 'page.im.actions.deleteFile',
  '删除图片': 'page.im.actions.deleteImage',
  'Leaf 发号管理': 'page.im.leaf.title',
  '管理业务号段、当前值、步长和发号重置。': 'page.im.leaf.description',
  '号段': 'page.im.tabs.segments',
  '业务标识': 'page.im.columns.bizTag',
  '最大ID': 'page.im.columns.maxId',
  '步长': 'page.im.columns.step',
  '更新时间': 'page.im.columns.updatedAt',
  '保存号段': 'page.im.actions.saveSegment',
  '重置号段': 'page.im.actions.resetSegment',
  '删除号段': 'page.im.actions.deleteSegment'
}

function tr(text: string) {
  const key = TEXT_KEY[text] || text
  return te(key) ? t(key) : text
}

const activeTab = computed(() => props.config.tabs.find((tab) => tab.key === activeTabKey.value) || props.config.tabs[0])
const mobilePrimaryColumn = computed(() => activeTab.value.columns[0])
const mobileStatusColumn = computed(() => activeTab.value.columns.find((column) => column.prop === 'status'))
const mobileRecordColumns = computed(() => activeTab.value.columns.filter(
  (column) => column !== mobilePrimaryColumn.value && column !== mobileStatusColumn.value
))

const ROW_KEY_FIELDS = ['id', 'messageId', 'sessionId', 'deviceId', 'noticeId', 'callId', 'roomId', 'fileId', 'objectKey']

function rowKey(row: AdminRecord) {
  for (const field of ROW_KEY_FIELDS) {
    const value = row[field]
    if (value !== null && value !== undefined && value !== '') {
      return `${field}:${String(value)}`
    }
  }
  return JSON.stringify(row)
}

/** 单列表页（三级菜单进入）用当前列表名作为页头标题，多 tab 页仍用域标题。 */
const headerTitle = computed(() => (forcedTab.value ? tr(activeTab.value.label) : tr(props.config.title)))

/** 操作列宽度随操作数量自适应（详情 + 编辑 + 删除 + 更多）。 */
const actionColumnWidth = computed(() => {
  const tab = activeTab.value
  let width = 70
  if (tab.form) width += 52
  if (tab.media?.download) width += 52
  if (tab.removeHandler) width += 52
  if (tab.rowActions?.length) width += 64
  return width
})

/** OSS 媒体视图：卡片/列表切换。 */
const viewMode = ref<'list' | 'card'>('list')
const showCards = computed(() => viewMode.value === 'card' && !!activeTab.value.media?.cardView)

function mediaUrl(row: AdminRecord) {
  const media = activeTab.value.media
  if (media?.url) return media.url(row)
  return buildOssObjectUrl(row.bucketName as string, row.objectKey as string)
}

function mediaName(row: AdminRecord) {
  const media = activeTab.value.media
  if (media?.name) return media.name(row)
  return String(row.fileName || row.objectKey || 'download')
}

function downloadRow(row: AdminRecord) {
  void downloadObjectUrl(mediaUrl(row), mediaName(row))
}

function formatCell(value: unknown) {
  if (value == null || value === '') {
    return '-'
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  return String(value)
}

/** 通用状态色兜底（无 enum map 时）：1/成功 → 绿，0/失败 → 红。 */
function genericTagType(value: unknown): TagType {
  if (value === 1 || value === '1' || value === true || value === 'ONLINE' || value === 'SUCCESS') {
    return 'success'
  }
  if (value === 0 || value === '0' || value === false || value === 'DISABLED' || value === 'FAILED') {
    return 'danger'
  }
  return 'info'
}

function isTagColumn(column: ColumnDef) {
  return column.type === 'enum' || column.type === 'tag' || column.tag === true
}

/** 单元格文本：datetime/bytes/enum 按类型格式化，其余走通用格式化。 */
function cellText(value: unknown, column: ColumnDef) {
  if (column.type === 'datetime') {
    return formatDateTime(value as string)
  }
  if (column.type === 'bytes') {
    return value == null || value === '' ? '-' : formatBytes(value as number)
  }
  if (column.map && value != null) {
    return column.map[value as string | number]?.label ?? formatCell(value)
  }
  return formatCell(value)
}

function cellTagType(value: unknown, column: ColumnDef): TagType {
  if (column.map && value != null) {
    return column.map[value as string | number]?.type ?? 'info'
  }
  return genericTagType(value)
}

const HIDDEN_DETAIL_FIELDS = new Set([
  '__rowKey'
])

/** 把未在列定义中的字段 key humanize 成可读标签（camelCase → 空格分词）。 */
function humanizeKey(key: string) {
  return key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/^./, (c) => c.toUpperCase())
}

function detailLabel(key: string) {
  const i18nKey = `detailFields.${key}`
  return te(i18nKey) ? t(i18nKey) : humanizeKey(key)
}

/** 详情弹窗条目：优先用列定义的标签/格式化，其余字段走 i18n 字段字典。 */
const detailItems = computed(() => {
  const row = detailRow.value
  if (!row) {
    return [] as Array<{ key: string; label: string; value: string; tagType?: TagType }>
  }
  const columnMap = new Map(activeTab.value.columns.map((col) => [col.prop, col]))
  return Object.entries(row)
    .filter(([key, value]) => !HIDDEN_DETAIL_FIELDS.has(key) && (typeof value !== 'object' || value === null))
    .map(([key, value]) => {
      const column = columnMap.get(key)
      if (column) {
        return {
          key,
          label: tr(column.label),
          value: column.type === 'user' && hasUserValue(value) ? userNames.label(value) : cellText(value, column),
          tagType: isTagColumn(column) ? cellTagType(value, column) : undefined
        }
      }
      return { key, label: detailLabel(key), value: formatCell(value) }
    })
})

function buildQuery(): AdminQuery {
  const page = normalizePageQuery(pagination.pageNum, pagination.pageSize)
  const data: AdminQuery = { pageNum: page.pageNum, pageSize: page.pageSize }
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== '') {
      data[key] = value
    }
  }
  return data
}

async function loadData() {
  loading.value = true
  try {
    selectedRows.value = []
    const result = await activeTab.value.loader(buildQuery())
    if (Array.isArray(result)) {
      records.value = result as AdminRecord[]
      pagination.total = records.value.length
      resolveUserColumns()
      return
    }
    const page = normalizePageResult(result as never, pagination)
    records.value = page.records as AdminRecord[]
    pagination.total = page.total
    resolveUserColumns()
  } catch {
    records.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

function search() {
  pagination.pageNum = 1
  void loadData()
}

function resetQuery() {
  for (const key of Object.keys(query)) {
    delete query[key]
  }
  search()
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

function handleTabChange() {
  viewMode.value = 'list'
  selectedRows.value = []
  clearRemoteSelectTimers()
  resetQuery()
}

function handleSelectionChange(rows: AdminRecord[]) {
  selectedRows.value = rows
}

function mobileRecordTitle(row: AdminRecord) {
  const column = mobilePrimaryColumn.value
  if (column.type === 'user' && hasUserValue(row[column.prop])) {
    return userNames.label(row[column.prop])
  }
  return cellText(row[column.prop], column)
}

function isMobileRowSelected(row: AdminRecord) {
  const key = rowKey(row)
  return selectedRows.value.some((item) => rowKey(item) === key)
}

function toggleMobileSelection(row: AdminRecord, selected: boolean) {
  const key = rowKey(row)
  selectedRows.value = selected
    ? [...selectedRows.value.filter((item) => rowKey(item) !== key), row]
    : selectedRows.value.filter((item) => rowKey(item) !== key)
}

function visibleRowActions(row: AdminRecord) {
  return (activeTab.value.rowActions || []).filter((action) => !action.visible || action.visible(row))
}

function clearRemoteSelectTimers() {
  for (const timer of remoteSelectTimers.values()) {
    clearTimeout(timer)
  }
  remoteSelectTimers.clear()
}

async function openDetail(row: AdminRecord) {
  detailRow.value = row
  detailVisible.value = true
  const loader = activeTab.value.detailLoader
  if (!loader) {
    return
  }
  detailLoading.value = true
  try {
    detailRow.value = await loader(row)
    resolveUserColumns()
  } finally {
    detailLoading.value = false
  }
}

/** 按字段类型给出新增时的默认值。 */
function defaultFieldValue(field: FormField) {
  if (field.default !== undefined) return field.default
  if (field.type === 'tag-list') return []
  if (field.type === 'number') return undefined
  if (field.type === 'switch') return false
  return ''
}

function normalizeTags(prop: string) {
  const value = formDialog.model[prop]
  if (!Array.isArray(value)) {
    formDialog.model[prop] = []
    return
  }
  formDialog.model[prop] = [...new Set(value
    .map((item) => String(item).trim().toUpperCase())
    .filter(Boolean))]
}

function isChangeField(field: FormField) {
  return field.type === 'select' || field.type === 'remote-select' || field.type === 'tag-list'
    || field.type === 'switch' || field.type === 'cron'
}

function isRadioSelectField(field: FormField) {
  return field.type === 'select' && field.options?.length === 2
}

function fieldSpan(field: FormField) {
  if (field.span) return field.span
  return field.type === 'textarea' || field.type === 'cron' || field.type === 'risk-conditions' ? 24 : 12
}

async function loadRemoteOptions(field: FormField, keyword = '') {
  if (field.type !== 'remote-select' || !field.optionLoader) {
    return
  }
  const requestSeq = (remoteSelectRequestSeq.get(field.prop) || 0) + 1
  remoteSelectRequestSeq.set(field.prop, requestSeq)
  remoteSelectLoading[field.prop] = true
  try {
    const options = await field.optionLoader(keyword)
    if (remoteSelectRequestSeq.get(field.prop) === requestSeq) {
      remoteSelectOptions[field.prop] = options
    }
  } finally {
    if (remoteSelectRequestSeq.get(field.prop) === requestSeq) {
      remoteSelectLoading[field.prop] = false
    }
  }
}

function debounceRemoteOptions(field: FormField, keyword = '') {
  const timerKey = `${activeTabKey.value}:${field.prop}`
  const oldTimer = remoteSelectTimers.get(timerKey)
  if (oldTimer) {
    clearTimeout(oldTimer)
  }
  const delay = keyword ? 320 : 0
  const timer = setTimeout(() => {
    remoteSelectTimers.delete(timerKey)
    void loadRemoteOptions(field, keyword)
  }, delay)
  remoteSelectTimers.set(timerKey, timer)
}

function handleRemoteSelectVisible(field: FormField, visible: boolean) {
  if (!visible) {
    return
  }
  if (remoteSelectOptions[field.prop]?.length) {
    return
  }
  debounceRemoteOptions(field, '')
}

async function preloadRemoteOptions(fields: FormField[], model: AdminRecord) {
  await Promise.all(
    fields
      .filter((field) => field.type === 'remote-select' && field.optionLoader)
      .map((field) => loadRemoteOptions(field, model[field.prop] == null ? '' : String(model[field.prop])))
  )
}

function buildFormModel(fields: FormField[], row?: AdminRecord) {
  const model: AdminRecord = {}
  for (const field of fields) {
    model[field.prop] = row ? row[field.prop] ?? defaultFieldValue(field) : defaultFieldValue(field)
  }
  return model
}

async function presentForm(title: string, mode: 'create' | 'edit' | 'action', fields: FormField[], model: AdminRecord, submit: (payload: AdminRecord) => Promise<unknown>) {
  formDialog.title = title
  formDialog.mode = mode
  formDialog.fields = fields
  formDialog.model = model
  formDialog.submit = submit
  formDialog.visible = true
  await nextTick()
  formRef.value?.clearValidate()
  await preloadRemoteOptions(fields, model)
}

function openCreate() {
  const form = activeTab.value.form
  if (!form) return
  void presentForm(
    `${t('common.create')} · ${tr(activeTab.value.label)}`,
    'create',
    form.fields,
    buildFormModel(form.fields),
    (payload) => form.save(payload)
  )
}

function openEdit(row: AdminRecord) {
  const form = activeTab.value.form
  if (!form) return
  const idProp = form.idProp || 'id'
  void presentForm(
    `${t('common.edit')} · ${tr(activeTab.value.label)}`,
    'edit',
    form.fields,
    { ...buildFormModel(form.fields, row), [idProp]: row[idProp] },
    (payload) => form.save({ ...payload, [idProp]: row[idProp] })
  )
}

function openActionForm(action: RowAction, row: AdminRecord) {
  void presentForm(
    tr(action.formTitle || action.label),
    'action',
    action.form || [],
    action.prefill ? action.prefill(row) : buildFormModel(action.form || [], row),
    (payload) => action.handler(row, payload)
  )
}

async function removeRow(row: AdminRecord) {
  const remove = activeTab.value.removeHandler
  if (!remove) return
  await ElMessageBox.confirm(t('validation.confirmDelete'), t('common.tip'), { type: 'warning' })
  await remove(row)
  ElMessage.success(t('common.success'))
  await loadData()
}

async function batchRemoveRows() {
  const remove = activeTab.value.batchRemoveHandler
  if (!remove || !selectedRows.value.length) return
  await ElMessageBox.confirm(
    t('validation.confirmBatchDelete', { count: selectedRows.value.length }),
    t('common.tip'),
    { type: 'warning' }
  )
  await remove([...selectedRows.value])
  ElMessage.success(t('common.success'))
  await loadData()
}

async function runRowAction(key: string, row: AdminRecord) {
  const action = activeTab.value.rowActions?.find((item) => item.key === key)
  if (!action) {
    return
  }
  if (action.form) {
    openActionForm(action, row)
    return
  }
  if (action.confirm) {
    await ElMessageBox.confirm(action.confirm, t('common.tip'), { type: 'warning' })
  }
  await action.handler(row)
  ElMessage.success(t('common.success'))
  await loadData()
}

async function submitForm() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  formDialog.submitting = true
  try {
    await formDialog.submit({ ...formDialog.model })
    ElMessage.success(t('common.success'))
    formDialog.visible = false
    await loadData()
  } finally {
    formDialog.submitting = false
  }
}

watch(
  () => props.config,
  () => {
    activeTabKey.value = forcedTab.value || props.config.tabs[0]?.key || ''
    resetQuery()
  }
)

// 同一组件实例在三级菜单间切换（如 群列表→群成员）：路由 meta.tab 变化时切换并重载。
watch(forcedTab, (tab) => {
  if (tab && tab !== activeTabKey.value) {
    activeTabKey.value = tab
    resetQuery()
  }
})

onMounted(loadData)
onBeforeUnmount(clearRemoteSelectTimers)

defineExpose({ loadData })
</script>

<style scoped>
.im-admin-tabs {
  flex-shrink: 0;
  margin-bottom: 4px;
}

.im-admin-page__detail-value {
  word-break: break-word;
}

.im-admin-page__detail-dialog {
  max-height: min(68vh, 640px);
  overflow: auto;
}

.im-admin-form {
  padding: 2px 2px 0;
}

.im-admin-form-grid {
  row-gap: 4px;
}

.im-admin-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.im-admin-form :deep(.el-form-item__label) {
  height: auto;
  margin-bottom: 6px;
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 600;
  line-height: 20px;
}

.im-admin-form :deep(.el-input__wrapper),
.im-admin-form :deep(.el-select__wrapper) {
  min-height: 34px;
}

.im-admin-radio-group {
  display: inline-flex;
  align-items: center;
  min-height: 34px;
  gap: 24px;
  flex-wrap: wrap;
}

.im-admin-radio-group :deep(.el-radio) {
  margin-right: 0;
  height: 30px;
}

.im-admin-radio-group :deep(.el-radio__label) {
  font-weight: 500;
}

/* 列表缩略图 */
.im-media-thumb {
  width: 44px;
  height: 44px;
  border-radius: 6px;
  border: 1px solid var(--app-border-light);
  background: var(--el-fill-color-light);
  cursor: zoom-in;
}

.im-media-thumb :deep(.el-image__error),
.im-media-thumb :deep(.el-image__placeholder) {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--app-text-tertiary);
}

/* 卡片视图 */
.im-media-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  grid-auto-rows: min-content;
  gap: 14px;
  flex: 1 1 auto;
  min-height: 0;
  padding: 4px 2px;
  overflow: auto;
}

.im-media-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  background: var(--app-bg-card);
  border: 1px solid var(--app-border);
  border-radius: 10px;
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.im-media-card:hover {
  border-color: var(--app-primary);
  box-shadow: 0 4px 16px rgb(0 0 0 / 8%);
}

.im-media-card__thumb {
  display: flex;
  align-items: center;
  justify-content: center;
  aspect-ratio: 4 / 3;
  border-radius: 8px;
  overflow: hidden;
  background: var(--el-fill-color-light);
  color: var(--app-text-tertiary);
}

.im-media-card__thumb .el-image {
  width: 100%;
  height: 100%;
  cursor: zoom-in;
}

.im-media-card__name {
  font-size: 13px;
  font-weight: 600;
  color: var(--app-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.im-media-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  color: var(--app-text-secondary);
}

.im-media-card__bucket {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.im-media-card__actions {
  display: flex;
  align-items: center;
  gap: 4px;
  padding-top: 4px;
  border-top: 1px solid var(--app-border-light);
}

.im-mobile-records { display: none; }

@media (max-width: 768px) {
  :deep(.im-desktop-table) { display: none !important; }

  .im-mobile-records {
    display: grid;
    gap: 10px;
    min-height: 120px;
  }

  .im-mobile-record {
    overflow: hidden;
    border: 1px solid var(--app-border-light);
    border-radius: 6px;
    background: var(--app-panel-bg);
  }

  .im-mobile-record__header {
    display: flex;
    align-items: center;
    gap: 10px;
    min-height: 52px;
    padding: 10px 12px;
    border-bottom: 1px solid var(--app-border-light);
    background: var(--el-fill-color-light);
  }

  .im-mobile-record__identity {
    display: grid;
    flex: 1;
    gap: 2px;
    min-width: 0;
  }

  .im-mobile-record__identity span,
  .im-mobile-record__fields dt {
    color: var(--el-text-color-secondary);
    font-size: 11px;
  }

  .im-mobile-record__identity strong {
    overflow: hidden;
    color: var(--el-text-color-primary);
    font-size: 14px;
    font-weight: 600;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .im-mobile-record__fields {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 14px 18px;
    margin: 0;
    padding: 14px 12px;
  }

  .im-mobile-record__fields > div { min-width: 0; }
  .im-mobile-record__fields dt { margin-bottom: 4px; }
  .im-mobile-record__fields dd {
    min-width: 0;
    margin: 0;
    overflow: hidden;
    color: var(--el-text-color-primary);
    font-size: 13px;
    line-height: 24px;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .im-mobile-record__fields :deep(.el-button) { height: 24px; padding: 0; }

  .im-mobile-record__actions {
    display: flex;
    flex-wrap: wrap;
    justify-content: flex-end;
    gap: 2px 10px;
    padding: 8px 12px;
    border-top: 1px solid var(--app-border-light);
  }

  .im-mobile-record__actions :deep(.el-button) { margin-left: 0; }
}
</style>
