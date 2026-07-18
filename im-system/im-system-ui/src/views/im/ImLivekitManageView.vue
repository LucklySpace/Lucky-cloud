<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView, { type ImAdminPageConfig } from './components/ImAdminDataView.vue'
import { imAdminApi } from '@/api'
import { STATUS_ON_OFF } from './im-field-maps'

const roomTypes = [{ label: '会议', value: 1 }, { label: '直播', value: 2 }, { label: '屏幕共享', value: 3 }]
const roomStatuses = [{ label: '未开始', value: 0 }, { label: '进行中', value: 1 }, { label: '已结束', value: 2 }, { label: '异常', value: 3 }]
const recordingStatuses = [{ label: '未录制', value: 0 }, { label: '录制中', value: 1 }, { label: '已完成', value: 2 }, { label: '失败', value: 3 }]

const config: ImAdminPageConfig = {
  title: 'LiveKit 房间',
  description: '管理音视频房间、参与人数、录制状态与房间元数据。',
  tabs: [{
    key: 'rooms',
    label: '房间',
    filters: [
      { key: 'keyword', label: '房间名 / SID' },
      { key: 'roomStatus', label: '状态', type: 'select', options: roomStatuses },
      { key: 'recordingStatus', label: '录制', type: 'select', options: recordingStatuses }
    ],
    columns: [
      { prop: 'roomName', label: '房间名' },
      { prop: 'roomSid', label: 'Room SID', width: 180 },
      { prop: 'roomType', label: '类型', width: 90 },
      { prop: 'roomStatus', label: '状态', width: 90 },
      { prop: 'participantCount', label: '人数', width: 80 },
      { prop: 'maxParticipants', label: '上限', width: 80 },
      { prop: 'recordingStatus', label: '录制', width: 90 },
      { prop: 'startedAt', label: '开始时间', type: 'datetime', width: 180 },
      { prop: 'endedAt', label: '结束时间', type: 'datetime', width: 180 }
    ],
    loader: imAdminApi.livekit.rooms,
    form: {
      idProp: 'id',
      creatable: true,
      createLabel: '新增房间',
      fields: [
        { prop: 'roomName', label: '房间名', required: true },
        { prop: 'roomSid', label: 'Room SID' },
        { prop: 'roomType', label: '类型', type: 'select', default: 1, options: roomTypes },
        { prop: 'roomStatus', label: '状态', type: 'select', default: 0, options: roomStatuses },
        { prop: 'participantCount', label: '参与人数', type: 'number', default: 0, min: 0 },
        { prop: 'maxParticipants', label: '人数上限', type: 'number', default: 0, min: 0 },
        { prop: 'recordingStatus', label: '录制状态', type: 'select', default: 0, options: recordingStatuses },
        { prop: 'metadata', label: '元数据', type: 'textarea' }
      ],
      save: imAdminApi.livekit.roomSave
    },
    removeHandler: (row) => imAdminApi.livekit.roomRemove(String(row.id))
  }]
}
</script>
