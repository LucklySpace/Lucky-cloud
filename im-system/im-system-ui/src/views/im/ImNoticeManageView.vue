<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { NOTICE_STATUS, READ_STATUS } from './im-field-maps'

const statusOptions = [
  { label: '已发布', value: 1 },
  { label: '已下线', value: 0 }
]

const config: ImAdminPageConfig = {
  title: '通知公告',
  description: '管理系统公告、送达回执和系统消息。',
  tabs: [
    {
      key: 'notices',
      label: '公告',
      filters: [
        { key: 'keyword', label: '标题 / 内容' },
        { key: 'status', label: '状态', type: 'select', options: statusOptions }
      ],
      columns: [
        { prop: 'noticeId', label: '公告ID', width: 180 },
        { prop: 'title', label: '标题' },
        { prop: 'noticeType', label: '类型', width: 90 },
        { prop: 'noticeStatus', label: '状态', type: 'enum', map: NOTICE_STATUS },
        { prop: 'publishTime', label: '发布时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.notice.page,
      form: {
        idProp: 'noticeId',
        creatable: true,
        createLabel: '发布公告',
        fields: [
          { prop: 'title', label: '标题', required: true },
          { prop: 'content', label: '内容', type: 'textarea', required: true },
          { prop: 'noticeType', label: '类型', type: 'number', default: 1, min: 0 },
          { prop: 'noticeStatus', label: '状态', type: 'select', required: true, default: 1, options: statusOptions }
        ],
        save: imAdminApi.notice.update
      },
      removeHandler: (row) => imAdminApi.notice.remove(String(row.noticeId)),
      batchRemoveHandler: (rows) => imAdminApi.notice.batchRemove(rows.map((row) => String(row.noticeId))),
      rowActions: [
        { key: 'publish', label: '发布', confirm: '确认发布公告？', handler: (row) => imAdminApi.notice.status({ id: row.noticeId, status: 1 }) },
        { key: 'offline', label: '下线', confirm: '确认下线公告？', handler: (row) => imAdminApi.notice.status({ id: row.noticeId, status: 0 }) }
      ]
    },
    {
      key: 'receipts',
      label: '送达回执',
      filters: [{ key: 'noticeId', label: '公告ID' }, { key: 'userId', label: '用户ID' }],
      columns: [
        { prop: 'noticeId', label: '公告ID', width: 180 },
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'readStatus', label: '状态', type: 'enum', map: READ_STATUS },
        { prop: 'readTime', label: '读取时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.notice.receipts,
      batchRemoveHandler: (rows) => imAdminApi.notice.receiptBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'systemMessages',
      label: '系统消息',
      filters: [{ key: 'keyword', label: '内容关键字' }],
      columns: [
        { prop: 'messageId', label: '消息ID', width: 180 },
        { prop: 'toId', label: '接收人' },
        { prop: 'messageContentType', label: '类型', width: 90 },
        { prop: 'message', label: '内容' },
        { prop: 'messageTime', label: '发送时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.notice.systemMessages,
      form: {
        idProp: 'messageId',
        creatable: true,
        createLabel: '发送系统消息',
        fields: [
          { prop: 'toId', label: '接收人', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'messageContentType', label: '类型', type: 'number', default: 1, min: 0 },
          { prop: 'message', label: '内容', type: 'textarea', required: true },
          { prop: 'messageTempId', label: '客户端临时ID' },
          { prop: 'extra', label: '扩展信息', type: 'textarea' }
        ],
        save: imAdminApi.notice.systemMessageSave
      },
      removeHandler: (row) => imAdminApi.notice.systemMessageRemove(String(row.messageId)),
      batchRemoveHandler: (rows) => imAdminApi.notice.systemMessageBatchRemove(rows.map((row) => String(row.messageId)))
    }
  ]
}
</script>
