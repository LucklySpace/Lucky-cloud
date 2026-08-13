<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { APPLY_STATUS, FORBID_STATUS, GROUP_ALLOW_FLAG, GROUP_MEMBER_STATUS, GROUP_ROLE, GROUP_STATUS } from './im-field-maps'

const statusOptions = [
  { label: '正常', value: 1 },
  { label: '禁用', value: 0 }
]

const forbidStatusOptions = [
  { label: '禁言中', value: 1 },
  { label: '已解除', value: 0 }
]

const groupRoleOptions = [
  { label: '普通成员', value: 0 },
  { label: '群主', value: 1 },
  { label: '群管理员', value: 2 }
]

const memberStatusOptions = [
  { label: '正常', value: 1 },
  { label: '已退出', value: 2 },
  { label: '已踢出', value: 3 },
  { label: '后台移除', value: 4 },
  { label: '已封禁', value: 5 }
]

const speakLevelOptions = [
  { label: '默认', value: 0 },
  { label: '普通', value: 1 },
  { label: '受限', value: 2 },
  { label: '仅管理员', value: 3 }
]

const config: ImAdminPageConfig = {
  title: '群管理',
  description: '管理群资料、成员、入群申请和群公告。',
  tabs: [
    {
      key: 'groups',
      label: '群列表',
      filters: [
        { key: 'keyword', label: '群ID / 群名' },
        { key: 'ownerId', label: '群主ID' },
        { key: 'status', label: '状态', type: 'select', options: statusOptions }
      ],
      columns: [
        { prop: 'groupId', label: '群ID', width: 160 },
        { prop: 'groupName', label: '群名称' },
        { prop: 'ownerId', label: '群主ID', width: 160, type: 'user' },
        { prop: 'memberCount', label: '成员数', width: 100 },
        { prop: 'groupStatus', label: '状态', type: 'enum', map: GROUP_STATUS },
        { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.group.page,
      form: {
        idProp: 'groupId',
        fields: [
          { prop: 'groupName', label: '群名称', required: true },
          { prop: 'ownerId', label: '群主', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'groupStatus', label: '状态', type: 'select', required: true, default: 1, options: statusOptions }
        ],
        save: imAdminApi.group.update
      },
      rowActions: [
        { key: 'disable', label: '停用群', confirm: '确认停用该群？', handler: (row) => imAdminApi.group.status({ id: row.groupId, status: 0 }) },
        { key: 'enable', label: '启用群', confirm: '确认启用该群？', handler: (row) => imAdminApi.group.status({ id: row.groupId, status: 1 }) }
      ]
    },
    {
      key: 'members',
      label: '群成员',
      filters: [{ key: 'groupId', label: '群ID' }, { key: 'userId', label: '用户ID' }],
      columns: [
        { prop: 'groupId', label: '群ID' },
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'groupRole', label: '角色', type: 'enum', map: GROUP_ROLE, width: 110 },
        { prop: 'memberStatus', label: '状态', type: 'enum', map: GROUP_MEMBER_STATUS },
        { prop: 'joinTime', label: '加入时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.group.members,
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '添加成员',
        fields: [
          { prop: 'groupId', label: '群', type: 'remote-select', required: true, optionLoader: imAdminApi.group.options },
          { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'groupRole', label: '角色', type: 'select', default: 0, options: groupRoleOptions },
          { prop: 'memberStatus', label: '状态', type: 'select', required: true, default: 1, options: memberStatusOptions }
        ],
        save: imAdminApi.group.memberSave
      },
      rowActions: [
        { key: 'mute', label: '封禁成员', confirm: '确认封禁该成员？', handler: (row) => imAdminApi.group.memberStatus({ id: row.id, status: 5 }) },
        { key: 'active', label: '启用成员', confirm: '确认启用该成员？', handler: (row) => imAdminApi.group.memberStatus({ id: row.id, status: 1 }) }
      ]
    },
    {
      key: 'requests',
      label: '入群申请',
      filters: [{ key: 'groupId', label: '群ID' }, { key: 'applyUserId', label: '申请人ID' }],
      columns: [
        { prop: 'groupId', label: '群ID' },
        { prop: 'applyUserId', label: '申请人', type: 'user' },
        { prop: 'inviteStatus', label: '状态', type: 'enum', map: APPLY_STATUS },
        { prop: 'createTime', label: '申请时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.group.requests,
      rowActions: [
        { key: 'approve', label: '通过', confirm: '确认通过申请？', handler: (row) => imAdminApi.group.handleRequest({ id: row.id, status: 1 }) },
        { key: 'reject', label: '拒绝', confirm: '确认拒绝申请？', handler: (row) => imAdminApi.group.handleRequest({ id: row.id, status: 2 }) }
      ]
    },
    {
      key: 'notices',
      label: '群公告',
      filters: [{ key: 'groupId', label: '群ID' }],
      columns: [
        { prop: 'groupId', label: '群ID' },
        { prop: 'noticeContent', label: '公告内容' },
        { prop: 'publisherId', label: '发布人' },
        { prop: 'createTime', label: '发布时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.group.notices,
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '发布公告',
        fields: [
          { prop: 'groupId', label: '群', type: 'remote-select', required: true, optionLoader: imAdminApi.group.options },
          { prop: 'noticeContent', label: '公告内容', type: 'textarea', required: true },
          { prop: 'isTop', label: '置顶', type: 'switch', default: false }
        ],
        save: imAdminApi.group.noticeSave
      },
      removeHandler: (row) => imAdminApi.group.noticeRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.group.noticeBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'forbids',
      label: '禁言记录',
      filters: [{ key: 'groupId', label: '群ID' }],
      columns: [
        { prop: 'groupId', label: '群ID' },
        { prop: 'forbidStatus', label: '状态', type: 'enum', map: FORBID_STATUS, width: 90 },
        { prop: 'forbidId', label: '操作人' },
        { prop: 'forbidCause', label: '原因' },
        { prop: 'forbidTime', label: '禁言时间', type: 'datetime', width: 180 },
        { prop: 'liftTime', label: '解除时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.group.forbids,
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '新增禁言',
        fields: [
          { prop: 'groupId', label: '群', type: 'remote-select', required: true, optionLoader: imAdminApi.group.options },
          { prop: 'forbidId', label: '禁言对象', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'forbidStatus', label: '状态', type: 'select', required: true, default: 1, options: forbidStatusOptions },
          { prop: 'forbidCause', label: '原因', type: 'textarea' },
          { prop: 'liftTime', label: '解除时间', type: 'datetime' }
        ],
        save: imAdminApi.group.forbidSave
      },
      removeHandler: (row) => imAdminApi.group.forbidRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.group.forbidBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'memberLogs',
      label: '成员日志',
      filters: [{ key: 'groupId', label: '群ID' }, { key: 'userId', label: '用户ID' }],
      columns: [
        { prop: 'groupId', label: '群ID' },
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'changeType', label: '变更类型', width: 100 },
        { prop: 'changeReason', label: '原因' },
        { prop: 'operatorId', label: '操作人', type: 'user' },
        { prop: 'createTime', label: '时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.group.memberLogs,
      batchRemoveHandler: (rows) => imAdminApi.group.memberLogBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'memberPolicies',
      label: '成员策略',
      filters: [{ key: 'groupId', label: '群ID' }, { key: 'userId', label: '用户ID' }],
      columns: [
        { prop: 'groupId', label: '群ID' },
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'speakLevel', label: '发言等级', width: 100 },
        { prop: 'muteUntil', label: '禁言至', type: 'datetime', width: 180 },
        { prop: 'allowMute', label: '可发言', type: 'enum', map: GROUP_ALLOW_FLAG, width: 90 },
        { prop: 'allowImage', label: '可图片', type: 'enum', map: GROUP_ALLOW_FLAG, width: 90 },
        { prop: 'allowVoice', label: '可语音', type: 'enum', map: GROUP_ALLOW_FLAG, width: 90 }
      ],
      loader: imAdminApi.group.memberPolicies,
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '新增策略',
        fields: [
          { prop: 'groupId', label: '群', type: 'remote-select', required: true, optionLoader: imAdminApi.group.options },
          { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'speakLevel', label: '发言等级', type: 'select', default: 0, options: speakLevelOptions },
          { prop: 'muteUntil', label: '禁言至', type: 'datetime' },
          { prop: 'allowMute', label: '可发言', type: 'select', default: 1, options: [{ label: '允许', value: 1 }, { label: '禁止', value: 0 }] },
          { prop: 'allowImage', label: '可图片', type: 'select', default: 1, options: [{ label: '允许', value: 1 }, { label: '禁止', value: 0 }] },
          { prop: 'allowVoice', label: '可语音', type: 'select', default: 1, options: [{ label: '允许', value: 1 }, { label: '禁止', value: 0 }] },
          { prop: 'allowAtAll', label: '可@全体', type: 'select', default: 1, options: [{ label: '允许', value: 1 }, { label: '禁止', value: 0 }] },
          { prop: 'allowInvite', label: '可邀请', type: 'select', default: 1, options: [{ label: '允许', value: 1 }, { label: '禁止', value: 0 }] }
        ],
        save: imAdminApi.group.memberPolicySave
      },
      removeHandler: (row) => imAdminApi.group.memberPolicyRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.group.memberPolicyBatchRemove(rows.map((row) => String(row.id)))
    }
  ]
}
</script>
