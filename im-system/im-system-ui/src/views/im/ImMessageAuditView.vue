<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { CHAT_TYPE, OFFLINE_DELIVERY_STATUS, OUTBOX_STATUS, SESSION_STATUS } from './im-field-maps'

const sessionStatusOptions = [
  { label: '正常', value: 1 },
  { label: '已关闭', value: 0 },
  { label: '异常', value: 2 }
]

const offlineDeliveryOptions = [
  { label: '待投递', value: 0 },
  { label: '已投递', value: 1 },
  { label: '投递失败', value: 2 },
  { label: '已过期', value: 3 }
]

const outboxStatusOptions = [
  { label: '待投递', value: 0 },
  { label: '已确认', value: 1 },
  { label: '失败', value: 2 },
  { label: '死信', value: 3 }
]

const config: ImAdminPageConfig = {
  title: '消息审计',
  description: '查询私聊、群聊、会话、离线和投递出箱消息。',
  tabs: [
    {
      key: 'private',
      label: '私聊消息',
      filters: [{ key: 'messageId', label: '消息ID' }, { key: 'fromUserId', label: '发送人ID' }, { key: 'toUserId', label: '接收人ID' }],
      columns: [
        { prop: 'messageId', label: '消息ID', width: 180 },
        { prop: 'fromId', label: '发送人', type: 'user' },
        { prop: 'toId', label: '接收人', type: 'user' },
        { prop: 'messageContentType', label: '类型', width: 90 },
        { prop: 'message', label: '内容' },
        { prop: 'messageTime', label: '发送时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.message.privatePage,
      removeHandler: (row) => imAdminApi.message.removePrivate(String(row.messageId)),
      batchRemoveHandler: (rows) => imAdminApi.message.batchRemovePrivate(rows.map((row) => String(row.messageId)))
    },
    {
      key: 'group',
      label: '群聊消息',
      filters: [{ key: 'messageId', label: '消息ID' }, { key: 'fromUserId', label: '发送人ID' }, { key: 'groupId', label: '群ID' }],
      columns: [
        { prop: 'messageId', label: '消息ID', width: 180 },
        { prop: 'fromId', label: '发送人', type: 'user' },
        { prop: 'groupId', label: '群ID' },
        { prop: 'messageContentType', label: '类型', width: 90 },
        { prop: 'message', label: '内容' },
        { prop: 'messageTime', label: '发送时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.message.groupPage,
      removeHandler: (row) => imAdminApi.message.removeGroup(String(row.messageId)),
      batchRemoveHandler: (rows) => imAdminApi.message.batchRemoveGroup(rows.map((row) => String(row.messageId)))
    },
    {
      key: 'sessions',
      label: '会话',
      filters: [
        { key: 'userId', label: '用户ID' },
        { key: 'groupId', label: '群ID' },
        { key: 'status', label: '状态', type: 'select', options: sessionStatusOptions }
      ],
      columns: [
        { prop: 'sessionId', label: '会话ID', width: 180 },
        { prop: 'chatType', label: '类型', type: 'enum', map: CHAT_TYPE },
        { prop: 'userAId', label: '用户A', type: 'user' },
        { prop: 'userBId', label: '用户B', type: 'user' },
        { prop: 'groupId', label: '群ID' },
        { prop: 'sessionStatus', label: '状态', type: 'enum', map: SESSION_STATUS, width: 90 }
      ],
      loader: imAdminApi.message.sessions,
      removeHandler: (row) => imAdminApi.message.removeSession(String(row.sessionId)),
      batchRemoveHandler: (rows) => imAdminApi.message.batchRemoveSessions(rows.map((row) => String(row.sessionId)))
    },
    {
      key: 'offline',
      label: '离线消息',
      filters: [
        { key: 'toUserId', label: '用户ID' },
        { key: 'messageId', label: '消息ID' },
        { key: 'deliveryStatus', label: '投递状态', type: 'select', options: offlineDeliveryOptions }
      ],
      columns: [
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'messageId', label: '消息ID', width: 180 },
        { prop: 'deliveryStatus', label: '投递状态', type: 'enum', map: OFFLINE_DELIVERY_STATUS, width: 110 },
        { prop: 'attempts', label: '尝试次数', width: 90 },
        { prop: 'createdTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.message.offline,
      removeHandler: (row) => imAdminApi.message.removeOffline(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.message.batchRemoveOffline(rows.map((row) => String(row.id)))
    },
    {
      key: 'outbox',
      label: '投递出箱',
      filters: [
        { key: 'messageId', label: '消息ID' },
        { key: 'outboxStatus', label: '状态', type: 'select', options: outboxStatusOptions }
      ],
      columns: [
        { prop: 'messageId', label: '消息ID', width: 180 },
        { prop: 'outboxStatus', label: '状态', type: 'enum', map: OUTBOX_STATUS, width: 100 },
        { prop: 'attempts', label: '重试次数', width: 90 },
        { prop: 'routingKey', label: '路由键' },
        { prop: 'nextTryTime', label: '下次重试', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.message.outbox,
      removeHandler: (row) => imAdminApi.message.removeOutbox(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.message.batchRemoveOutbox(rows.map((row) => String(row.id)))
    }
  ]
}
</script>
