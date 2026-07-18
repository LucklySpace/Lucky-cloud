<template>
  <div class="group-detail" v-loading="loading">
    <div class="gd-header">
      <div class="gd-header__top">
        <div class="gd-header__title">
          <span>{{ groupName || '未命名群' }}</span>
          <el-tag :type="groupInfo?.groupStatus === 1 ? 'success' : 'info'" size="small" effect="light" round>
            {{ groupInfo?.groupStatus === 1 ? '正常' : '停用' }}
          </el-tag>
        </div>
        <div class="gd-header__metrics">
          <span>成员 <b>{{ groupInfo?.memberCount ?? '-' }}</b></span>
          <span>管理员 <b>{{ managers.length }}</b></span>
        </div>
      </div>
      <div class="gd-header__meta">
        <button type="button" class="gd-owner-link" @click="openOwnerProfile">群主 {{ ownerLabel }}</button>
        <span>创建 {{ formatDateTime(groupInfo?.createTime) }}</span>
      </div>
    </div>

    <!-- 内容 Tabs -->
    <el-tabs v-model="activeTab" class="group-detail__tabs">
      <el-tab-pane label="概览" name="overview" lazy>
        <el-descriptions :column="2" border size="small" class="gd-desc">
          <el-descriptions-item label="群名称">{{ groupName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="群主">{{ ownerLabel }}</el-descriptions-item>
          <el-descriptions-item label="成员数">{{ groupInfo?.memberCount ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="groupInfo?.groupStatus === 1 ? 'success' : 'info'" size="small">
              {{ groupInfo?.groupStatus === 1 ? '正常' : '停用' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ formatDateTime(groupInfo?.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="简介" :span="2">{{ profile?.introduction || profile?.notification || '-' }}</el-descriptions-item>
        </el-descriptions>
      </el-tab-pane>

      <el-tab-pane label="成员" name="members" lazy>
        <AdminCrudPanel title="群成员" :columns="memberColumns" :loader="imAdminApi.group.members" :form="memberForm"
          :extra-params="scoped" />
      </el-tab-pane>

      <el-tab-pane label="管理员" name="managers" lazy>
        <el-table :data="managers" size="small" stripe height="100%" class="gd-fill-table">
          <el-table-column label="用户" min-width="200">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openUserProfile(row.userId)">{{ userNames.label(row.userId) }}</el-button>
            </template>
          </el-table-column>
          <el-table-column label="角色" width="120">
            <template #default="{ row }">
              <el-tag :type="row.groupRole === 1 ? 'warning' : 'primary'" size="small">{{ roleText(row.groupRole) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="joinTime" label="加入时间" width="180">
            <template #default="{ row }">{{ formatDateTime(row.joinTime) }}</template>
          </el-table-column>
          <template #empty><el-empty description="暂无管理员" :image-size="60" /></template>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="公告" name="notices" lazy>
        <AdminCrudPanel title="群公告" :columns="noticeColumns" :loader="imAdminApi.group.notices" :form="noticeForm"
          :extra-params="scoped" :remove-handler="(row) => imAdminApi.group.noticeRemove(String(row.id))" />
      </el-tab-pane>

      <el-tab-pane label="申请" name="requests" lazy>
        <AdminCrudPanel title="入群申请" :columns="requestColumns" :loader="imAdminApi.group.requests"
          :extra-params="scoped" :row-actions="requestActions" />
      </el-tab-pane>

      <el-tab-pane label="禁言" name="forbids" lazy>
        <AdminCrudPanel title="禁言记录" :columns="forbidColumns" :loader="imAdminApi.group.forbids" :form="forbidForm"
          :extra-params="scoped" :remove-handler="(row) => imAdminApi.group.forbidRemove(String(row.id))" />
      </el-tab-pane>

      <el-tab-pane label="策略" name="policies" lazy>
        <AdminCrudPanel title="成员策略" :columns="policyColumns" :loader="imAdminApi.group.memberPolicies" :form="policyForm"
          :extra-params="scoped" :remove-handler="(row) => imAdminApi.group.memberPolicyRemove(String(row.id))" />
      </el-tab-pane>

      <el-tab-pane label="日志" name="logs" lazy>
        <AdminCrudPanel title="成员日志" :columns="logColumns" :loader="imAdminApi.group.memberLogs" :extra-params="scoped" />
      </el-tab-pane>

      <el-tab-pane label="设置" name="settings" lazy>
        <el-form ref="settingsFormRef" :model="settings" label-position="top" class="group-settings" @submit.prevent>
          <el-divider content-position="left">基础资料</el-divider>
          <el-form-item label="群名称" prop="groupName" :rules="[{ required: true, message: '请输入群名称', trigger: 'blur' }]">
            <el-input v-model="settings.groupName" maxlength="64" show-word-limit />
          </el-form-item>
          <el-form-item label="群头像">
            <ImageUploadField v-model="settings.groupAvatar" placeholder="头像 URL 或上传图片" />
          </el-form-item>
          <el-form-item label="群主" prop="ownerId" :rules="[{ required: true, message: '请选择群主', trigger: 'change' }]">
            <el-select
              v-model="settings.ownerId"
              filterable
              remote
              reserve-keyword
              style="width: 100%"
              placeholder="搜索用户"
              :loading="ownerOptionsLoading"
              :remote-method="searchOwnerOptions"
              @visible-change="handleOwnerSelectVisible"
            >
              <el-option v-for="opt in ownerOptions" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="群类型">
            <el-select v-model="settings.groupType" style="width: 100%">
              <el-option v-for="opt in groupTypeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-radio-group v-model="settings.groupStatus">
              <el-radio :value="1">正常</el-radio>
              <el-radio :value="0">停用</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="人数上限">
            <el-input-number v-model="settings.maxMemberCount" :min="1" :max="100000" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="群备注">
            <el-input v-model="settings.groupRemark" type="textarea" :rows="2" maxlength="500" show-word-limit />
          </el-form-item>

          <el-divider content-position="left">入群与发现</el-divider>
          <el-form-item label="入群方式">
            <el-select v-model="settings.joinType" style="width: 100%">
              <el-option v-for="opt in joinTypeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="邀请方式">
            <el-select v-model="settings.inviteType" style="width: 100%">
              <el-option v-for="opt in inviteTypeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="搜索权限">
            <el-select v-model="settings.searchType" style="width: 100%">
              <el-option v-for="opt in searchTypeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
            </el-select>
          </el-form-item>

          <el-divider content-position="left">消息权限</el-divider>
          <el-form-item label="可发言">
            <el-radio-group v-model="settings.allowMute">
              <el-radio :value="1">允许</el-radio>
              <el-radio :value="0">禁止</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="可图片">
            <el-radio-group v-model="settings.allowImage">
              <el-radio :value="1">允许</el-radio>
              <el-radio :value="0">禁止</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="可语音">
            <el-radio-group v-model="settings.allowVoice">
              <el-radio :value="1">允许</el-radio>
              <el-radio :value="0">禁止</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="可@全体">
            <el-radio-group v-model="settings.allowAtAll">
              <el-radio :value="1">允许</el-radio>
              <el-radio :value="0">禁止</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="允许撤回">
            <el-radio-group v-model="settings.allowRecall">
              <el-radio :value="1">允许</el-radio>
              <el-radio :value="0">禁止</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="撤回时限">
            <el-input-number v-model="settings.recallTimeoutSec" :min="0" :max="86400" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="发言频控">
            <el-input-number v-model="settings.maxStatement" :min="0" :max="100000" controls-position="right" style="width: 100%" />
          </el-form-item>

          <el-divider content-position="left">全员禁言</el-divider>
          <el-form-item label="全员禁言">
            <el-radio-group v-model="settings.isMuteAll">
              <el-radio :value="1">开启</el-radio>
              <el-radio :value="0">关闭</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="禁言至">
            <el-date-picker
              v-model="settings.muteAllUntil"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ss"
              format="YYYY-MM-DD HH:mm:ss"
              placeholder="为空表示长期生效"
              style="width: 100%"
            />
          </el-form-item>

          <el-form-item class="group-settings__actions">
            <el-button type="primary" :loading="settings.saving" @click="saveSettings">保存设置</el-button>
          </el-form-item>
        </el-form>
      </el-tab-pane>
    </el-tabs>

    <UserProfileDialog v-model="userProfileVisible" :user-id="selectedUserId" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance } from 'element-plus'
import AdminCrudPanel, { type CrudColumn, type CrudForm, type CrudRowAction } from '@/components/common/AdminCrudPanel.vue'
import ImageUploadField from '@/components/common/ImageUploadField.vue'
import UserProfileDialog from '@/components/common/UserProfileDialog.vue'
import { imAdminApi, type LookupOption } from '@/api'
import { useUserNames } from '@/composables/useUserNames'
import { formatDateTime } from '@/utils/format'
import { APPLY_STATUS, type EnumMap } from '../im-field-maps'

type Row = Record<string, any>
const props = defineProps<{ group: Row }>()

const userNames = useUserNames()
const loading = ref(false)
const activeTab = ref('overview')
const groupInfo = ref<Row | null>(null)
const profile = ref<Row | null>(null)
const managers = ref<Row[]>([])
const userProfileVisible = ref(false)
const selectedUserId = ref<string | number | null>(null)
const settingsFormRef = ref<FormInstance>()
const ownerOptions = ref<LookupOption[]>([])
const ownerOptionsLoading = ref(false)
let ownerSearchTimer: ReturnType<typeof setTimeout> | undefined

const scoped = computed(() => ({ groupId: props.group.groupId }))
const groupName = computed(() => groupInfo.value?.groupName ?? props.group.groupName)
const ownerId = computed(() => groupInfo.value?.ownerId ?? props.group.ownerId)
const ownerLabel = computed(() => userNames.label(ownerId.value))

const settings = reactive({
  groupName: '',
  groupAvatar: '',
  ownerId: undefined as string | number | undefined,
  groupType: 1,
  groupStatus: 1,
  maxMemberCount: 500,
  groupRemark: '',
  allowMute: 1,
  allowImage: 1,
  allowVoice: 1,
  joinType: 1,
  inviteType: 1,
  searchType: 1,
  allowAtAll: 0,
  allowRecall: 1,
  recallTimeoutSec: 120,
  isMuteAll: 0,
  muteAllUntil: '',
  maxStatement: 0,
  saving: false
})

const GROUP_ROLE: EnumMap = {
  0: { label: '普通成员', type: 'info' },
  1: { label: '群主', type: 'warning' },
  2: { label: '群管理员', type: 'primary' }
}
const MEMBER_STATUS: EnumMap = {
  1: { label: '正常', type: 'success' },
  2: { label: '已退出', type: 'info' },
  3: { label: '已踢出', type: 'warning' },
  4: { label: '后台移除', type: 'danger' },
  5: { label: '已封禁', type: 'danger' }
}
const groupRoleOptions = [{ label: '普通成员', value: 0 }, { label: '群主', value: 1 }, { label: '群管理员', value: 2 }]
const memberStatusOptions = [
  { label: '正常', value: 1 },
  { label: '已退出', value: 2 },
  { label: '已踢出', value: 3 },
  { label: '后台移除', value: 4 },
  { label: '已封禁', value: 5 }
]
const forbidStatusOptions = [{ label: '禁言中', value: 1 }, { label: '已解除', value: 0 }]
const groupTypeOptions = [{ label: '群聊', value: 1 }, { label: '聊天室', value: 2 }, { label: '频道', value: 3 }]
const joinTypeOptions = [{ label: '允许直接加入', value: 1 }, { label: '需要审核', value: 2 }, { label: '禁止加入', value: 0 }]
const inviteTypeOptions = [{ label: '成员可邀请', value: 1 }, { label: '仅管理员邀请', value: 2 }, { label: '禁止邀请', value: 0 }]
const searchTypeOptions = [{ label: '允许搜索', value: 1 }, { label: '仅成员可见', value: 2 }, { label: '不可搜索', value: 0 }]

const memberColumns: CrudColumn[] = [
  { prop: 'userId', label: '用户', type: 'user' },
  { prop: 'groupRole', label: '角色', type: 'enum', map: GROUP_ROLE, width: 110 },
  { prop: 'memberStatus', label: '状态', type: 'enum', map: MEMBER_STATUS, width: 100 },
  { prop: 'joinTime', label: '加入时间', type: 'datetime', width: 170 }
]
const memberForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '添加成员',
  fields: [
    { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
    { prop: 'groupRole', label: '角色', type: 'select', default: 0, options: groupRoleOptions },
    { prop: 'memberStatus', label: '状态', type: 'select', default: 1, options: memberStatusOptions }
  ],
  save: (payload) => imAdminApi.group.memberSave({ ...payload, groupId: props.group.groupId })
}

const noticeColumns: CrudColumn[] = [
  { prop: 'noticeContent', label: '公告内容' },
  { prop: 'publisherId', label: '发布人', type: 'user', width: 160 },
  { prop: 'createTime', label: '发布时间', type: 'datetime', width: 170 }
]
const noticeForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '发布公告',
  fields: [
    { prop: 'noticeContent', label: '公告内容', type: 'textarea', required: true },
    { prop: 'isTop', label: '置顶', type: 'switch', default: false }
  ],
  save: (payload) => imAdminApi.group.noticeSave({ ...payload, groupId: props.group.groupId })
}

const requestColumns: CrudColumn[] = [
  { prop: 'applyUserId', label: '申请人', type: 'user', width: 160 },
  { prop: 'inviteStatus', label: '状态', type: 'enum', map: APPLY_STATUS, width: 100 },
  { prop: 'createTime', label: '申请时间', type: 'datetime', width: 170 }
]
const requestActions: CrudRowAction[] = [
  { key: 'approve', label: '通过', confirm: '确认通过申请？', handler: (row) => imAdminApi.group.handleRequest({ id: row.id, status: 1 }) },
  { key: 'reject', label: '拒绝', confirm: '确认拒绝申请？', handler: (row) => imAdminApi.group.handleRequest({ id: row.id, status: 2 }) }
]

const forbidColumns: CrudColumn[] = [
  { prop: 'forbidStatus', label: '状态', type: 'switch', width: 90, toggle: (row, enabled) => saveForbidSwitch(row, enabled) },
  { prop: 'forbidId', label: '禁言对象', type: 'user', width: 160 },
  { prop: 'forbidCause', label: '原因' },
  { prop: 'forbidTime', label: '禁言时间', type: 'datetime', width: 170 },
  { prop: 'liftTime', label: '解除时间', type: 'datetime', width: 170 }
]
const forbidForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '新增禁言',
  fields: [
    { prop: 'forbidId', label: '禁言对象', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
    { prop: 'forbidStatus', label: '状态', type: 'select', default: 1, options: forbidStatusOptions },
    { prop: 'forbidCause', label: '原因', type: 'textarea' },
    { prop: 'liftTime', label: '解除时间', type: 'datetime' }
  ],
  save: (payload) => imAdminApi.group.forbidSave({ ...payload, groupId: props.group.groupId })
}

const logColumns: CrudColumn[] = [
  { prop: 'userId', label: '用户', type: 'user' },
  { prop: 'changeType', label: '变更类型', width: 110 },
  { prop: 'changeReason', label: '原因' },
  { prop: 'operatorId', label: '操作人', type: 'user', width: 160 },
  { prop: 'createTime', label: '时间', type: 'datetime', width: 170 }
]

const speakLevelOptions = [
  { label: '默认', value: 0 },
  { label: '普通', value: 1 },
  { label: '受限', value: 2 },
  { label: '仅管理员', value: 3 }
]
const allowOptions = [{ label: '允许', value: 1 }, { label: '禁止', value: 0 }]

const policyColumns: CrudColumn[] = [
  { prop: 'userId', label: '用户', type: 'user' },
  { prop: 'speakLevel', label: '发言等级', width: 90 },
  { prop: 'muteUntil', label: '禁言至', type: 'datetime', width: 170 },
  { prop: 'allowMute', label: '可发言', type: 'switch', width: 80, toggle: (row, enabled) => savePolicySwitch(row, 'allowMute', enabled) },
  { prop: 'allowImage', label: '可图片', type: 'switch', width: 80, toggle: (row, enabled) => savePolicySwitch(row, 'allowImage', enabled) },
  { prop: 'allowVoice', label: '可语音', type: 'switch', width: 80, toggle: (row, enabled) => savePolicySwitch(row, 'allowVoice', enabled) },
  { prop: 'allowAtAll', label: '可@全体', type: 'switch', width: 90, toggle: (row, enabled) => savePolicySwitch(row, 'allowAtAll', enabled) },
  { prop: 'allowInvite', label: '可邀请', type: 'switch', width: 80, toggle: (row, enabled) => savePolicySwitch(row, 'allowInvite', enabled) }
]
const policyForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '新增策略',
  fields: [
    { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
    { prop: 'speakLevel', label: '发言等级', type: 'select', default: 0, options: speakLevelOptions },
    { prop: 'muteUntil', label: '禁言至', type: 'datetime' },
    { prop: 'allowMute', label: '可发言', type: 'select', default: 1, options: allowOptions },
    { prop: 'allowImage', label: '可图片', type: 'select', default: 1, options: allowOptions },
    { prop: 'allowVoice', label: '可语音', type: 'select', default: 1, options: allowOptions },
    { prop: 'allowAtAll', label: '可@全体', type: 'select', default: 1, options: allowOptions },
    { prop: 'allowInvite', label: '可邀请', type: 'select', default: 1, options: allowOptions }
  ],
  save: (payload) => imAdminApi.group.memberPolicySave(normalizePolicyPayload({ ...payload, groupId: props.group.groupId }))
}

function saveForbidSwitch(row: Row, enabled: boolean) {
  return imAdminApi.group.forbidSave({ ...row, groupId: props.group.groupId, forbidStatus: enabled ? 1 : 0 })
}

function normalizePolicyPayload(payload: Row) {
  return {
    ...payload,
    allowMute: Number(payload.allowMute ? 1 : 0),
    allowImage: Number(payload.allowImage ? 1 : 0),
    allowVoice: Number(payload.allowVoice ? 1 : 0),
    allowAtAll: Number(payload.allowAtAll ? 1 : 0),
    allowInvite: Number(payload.allowInvite ? 1 : 0)
  }
}

function savePolicySwitch(row: Row, prop: string, enabled: boolean) {
  return imAdminApi.group.memberPolicySave(normalizePolicyPayload({ ...row, groupId: props.group.groupId, [prop]: enabled ? 1 : 0 }))
}

function roleText(value: unknown) {
  return GROUP_ROLE[value as string | number]?.label || '未知角色'
}

function num(value: unknown, fallback: number) {
  return value === null || value === undefined || value === '' ? fallback : Number(value)
}

async function loadOwnerOptions(keyword = '') {
  ownerOptionsLoading.value = true
  try {
    ownerOptions.value = await imAdminApi.user.options(keyword)
  } finally {
    ownerOptionsLoading.value = false
  }
}

function searchOwnerOptions(keyword = '') {
  if (ownerSearchTimer) clearTimeout(ownerSearchTimer)
  ownerSearchTimer = setTimeout(() => {
    void loadOwnerOptions(keyword)
  }, keyword ? 320 : 0)
}

function handleOwnerSelectVisible(visible: boolean) {
  if (visible && !ownerOptions.value.length) {
    searchOwnerOptions('')
  }
}

function fillSettings(group: Row, ext: Row | null) {
  settings.groupName = group.groupName ?? ''
  settings.groupAvatar = group.groupAvatar ?? ''
  settings.ownerId = group.ownerId
  settings.groupType = num(group.groupType, 1)
  settings.groupStatus = num(group.groupStatus, 1)
  settings.maxMemberCount = num(group.maxMemberCount, 500)
  settings.groupRemark = group.groupRemark ?? ''
  settings.allowMute = num(ext?.allowMute, 1)
  settings.allowImage = num(ext?.allowImage, 1)
  settings.allowVoice = num(ext?.allowVoice, 1)
  settings.joinType = num(ext?.joinType, 1)
  settings.inviteType = num(ext?.inviteType, 1)
  settings.searchType = num(ext?.searchType, 1)
  settings.allowAtAll = num(ext?.allowAtAll, 0)
  settings.allowRecall = num(ext?.allowRecall, 1)
  settings.recallTimeoutSec = num(ext?.recallTimeoutSec, 120)
  settings.isMuteAll = num(ext?.isMuteAll, 0)
  settings.muteAllUntil = ext?.muteAllUntil ?? ''
  settings.maxStatement = num(ext?.maxStatement, 0)
  if (group.ownerId) {
    ownerOptions.value = [{ value: group.ownerId, label: ownerLabel.value }]
  }
}

async function load() {
  loading.value = true
  try {
    const detail = (await imAdminApi.group.detail(props.group.groupId)) as Row
    groupInfo.value = detail?.group ?? props.group
    profile.value = detail?.profile ?? null
    managers.value = (detail?.managers as Row[]) ?? []
    userNames.ensure([groupInfo.value?.ownerId, ...managers.value.map((m) => m.userId)])
    fillSettings(groupInfo.value || props.group, profile.value)
  } finally {
    loading.value = false
  }
}

async function saveSettings() {
  const valid = await settingsFormRef.value?.validate().catch(() => false)
  if (!valid) return
  settings.saving = true
  try {
    await imAdminApi.group.update({
      groupId: props.group.groupId,
      groupName: settings.groupName,
      groupAvatar: settings.groupAvatar,
      ownerId: settings.ownerId,
      groupType: settings.groupType,
      groupStatus: settings.groupStatus,
      maxMemberCount: settings.maxMemberCount,
      groupRemark: settings.groupRemark
    })
    await imAdminApi.group.profile({
      groupId: props.group.groupId,
      allowMute: settings.allowMute,
      allowImage: settings.allowImage,
      allowVoice: settings.allowVoice,
      joinType: settings.joinType,
      inviteType: settings.inviteType,
      searchType: settings.searchType,
      allowAtAll: settings.allowAtAll,
      allowRecall: settings.allowRecall,
      recallTimeoutSec: settings.recallTimeoutSec,
      isMuteAll: settings.isMuteAll,
      muteAllUntil: settings.muteAllUntil || null,
      maxStatement: settings.maxStatement
    })
    ElMessage.success('已保存')
    await load()
  } finally {
    settings.saving = false
  }
}

function openOwnerProfile() {
  if (ownerId.value === null || ownerId.value === undefined || ownerId.value === '') return
  selectedUserId.value = ownerId.value
  userProfileVisible.value = true
}

watch(() => props.group?.groupId, load, { immediate: true })
onBeforeUnmount(() => {
  if (ownerSearchTimer) clearTimeout(ownerSearchTimer)
})
</script>

<style scoped>
.group-detail {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  background: var(--app-bg-card, var(--el-bg-color));
}

.gd-header {
  flex-shrink: 0;
  padding: 12px 14px 10px;
  border-bottom: 1px solid var(--app-border-light, var(--el-border-color-lighter));
}

.gd-header__top {
  display: flex;
  align-items: center;
  gap: 10px;
}

.gd-header__title {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--app-text, var(--el-text-color-primary));
}

.gd-header__title > span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.gd-header__metrics {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.gd-header__metrics b {
  margin-left: 3px;
  font-size: 14px;
  color: var(--app-text, var(--el-text-color-primary));
}

.gd-header__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 18px;
  margin-top: 7px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.gd-owner-link {
  border: 0;
  padding: 0;
  margin: 0;
  background: transparent;
  color: var(--el-color-primary);
  font: inherit;
  cursor: pointer;
}

.gd-owner-link:hover {
  text-decoration: underline;
}

.gd-desc {
  flex-shrink: 0;
}

.group-detail__tabs {
  display: flex;
  flex-direction: column;
  flex: 1 1 0;
  min-height: 0;
  height: 0;
  overflow: hidden;
  box-sizing: border-box;
  padding: 0 14px 14px;
}

.group-detail__tabs :deep(.el-tabs__header) {
  flex-shrink: 0;
  margin-bottom: 12px;
}

.group-detail__tabs :deep(.el-tabs__content) {
  display: flex;
  box-sizing: border-box;
  flex: 1 1 0;
  height: 0;
  min-height: 0;
  overflow: hidden;
}

.group-detail__tabs :deep(.el-tab-pane) {
  box-sizing: border-box;
  flex: 1 1 0;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.group-detail__tabs :deep(.admin-crud-panel),
.group-detail__tabs :deep(.admin-table-section) {
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.gd-fill-table {
  flex: 1 1 auto;
  min-height: 0;
}

.group-settings {
  box-sizing: border-box;
  height: 100%;
  max-width: 720px;
  margin-top: 0;
  padding-right: 8px;
  overflow: auto;
}

.group-settings :deep(.el-divider--horizontal) {
  margin: 40px 0 24px;
}

.group-settings :deep(.el-divider--horizontal:first-child) {
  margin-top: 6px;
}

.group-settings :deep(.el-form-item) {
  margin-bottom: 16px;
}

.group-settings :deep(.el-form-item__label) {
  padding-bottom: 6px;
  line-height: 18px;
}

.group-settings :deep(.el-radio-group) {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 20px;
}

.group-settings :deep(.el-radio) {
  margin-right: 0;
}

.group-settings__actions {
  margin-top: 34px;
  margin-bottom: 0;
}

</style>
