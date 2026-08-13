<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { CALL_STATUS, CHAT_TYPE } from './im-field-maps'

const chatTypeOptions = [
  { label: '单聊', value: 1 },
  { label: '群聊', value: 2 }
]
const statusOptions = [
  { label: '已完成', value: 0 },
  { label: '未接通', value: 1 },
  { label: '异常结束', value: 2 }
]

const config: ImAdminPageConfig = {
  title: '通话管理',
  description: '查询音视频通话记录、参与人和通话状态。',
  tabs: [
    {
      key: 'calls',
      label: '通话记录',
      filters: [
        { key: 'roomId', label: '房间号' },
        { key: 'userId', label: '参与用户ID' },
        { key: 'chatType', label: '类型', type: 'select', options: chatTypeOptions },
        { key: 'status', label: '状态', type: 'select', options: statusOptions }
      ],
      columns: [
        { prop: 'id', label: '通话ID', width: 120 },
        { prop: 'roomId', label: '房间号', width: 200 },
        { prop: 'chatType', label: '类型', type: 'enum', map: CHAT_TYPE },
        { prop: 'initiatorId', label: '发起人' },
        { prop: 'participantCount', label: '人数', width: 90 },
        { prop: 'durationSec', label: '时长(秒)', width: 100 },
        { prop: 'status', label: '状态', type: 'enum', map: CALL_STATUS },
        { prop: 'startTime', label: '发起时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.call.page,
      removeHandler: (row) => imAdminApi.call.remove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.call.batchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'participants',
      label: '参与人',
      filters: [{ key: 'roomId', label: '房间号' }, { key: 'userId', label: '用户ID' }],
      columns: [
        { prop: 'callRecordId', label: '通话ID', width: 120 },
        { prop: 'roomId', label: '房间号', width: 200 },
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'joinTime', label: '加入时间', type: 'datetime', width: 180 },
        { prop: 'leaveTime', label: '离开时间', type: 'datetime', width: 180 },
        { prop: 'durationSec', label: '时长(秒)', width: 100 },
        { prop: 'leaveReason', label: '离开原因' }
      ],
      loader: imAdminApi.call.participants,
      removeHandler: (row) => imAdminApi.call.removeParticipant(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.call.batchRemoveParticipants(rows.map((row) => String(row.id)))
    }
  ]
}
</script>
