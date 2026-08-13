<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type AdminRecord } from '@/api'
import {
  LIVEKIT_RECORDING_STATUS,
  LIVEKIT_ROOM_STATUS,
  LIVEKIT_ROOM_TYPE,
  type EnumMap
} from './im-field-maps'

function enumOptions(map: EnumMap) {
  return Object.entries(map).map(([value, item]) => ({ label: item.label, value: Number.isNaN(Number(value)) ? value : Number(value) }))
}

function nowText() {
  const date = new Date()
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function roomPatch(row: AdminRecord, payload: AdminRecord) {
  return imAdminApi.livekit.roomSave({ id: row.id, ...payload })
}

const roomTypes = enumOptions(LIVEKIT_ROOM_TYPE)
const roomStatuses = enumOptions(LIVEKIT_ROOM_STATUS)
const recordingStatuses = enumOptions(LIVEKIT_RECORDING_STATUS)

const config: ImAdminPageConfig = {
  title: 'LiveKit 房间',
  description: '管理音视频房间、参与人数、录制状态与房间元数据。',
  tabs: [{
    key: 'rooms',
    label: '房间',
    filters: [
      { key: 'keyword', label: '房间名 / SID' },
      { key: 'roomType', label: '类型', type: 'select', options: roomTypes },
      { key: 'roomStatus', label: '状态', type: 'select', options: roomStatuses },
      { key: 'recordingStatus', label: '录制', type: 'select', options: recordingStatuses }
    ],
    columns: [
      { prop: 'roomName', label: '房间名' },
      { prop: 'roomSid', label: 'Room SID', width: 180 },
      { prop: 'roomType', label: '类型', type: 'enum', map: LIVEKIT_ROOM_TYPE, width: 90 },
      { prop: 'roomStatus', label: '状态', type: 'enum', map: LIVEKIT_ROOM_STATUS, width: 90 },
      { prop: 'participantCount', label: '人数', width: 80 },
      { prop: 'maxParticipants', label: '上限', width: 80 },
      { prop: 'recordingStatus', label: '录制', type: 'enum', map: LIVEKIT_RECORDING_STATUS, width: 90 },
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
        { prop: 'startedAt', label: '开始时间', type: 'datetime' },
        { prop: 'endedAt', label: '结束时间', type: 'datetime' },
        { prop: 'metadata', label: '元数据', type: 'textarea', placeholder: '{"region":"ap-southeast","quality":"hd"}' }
      ],
      save: imAdminApi.livekit.roomSave
    },
    rowActions: [
      { key: 'start', label: '标记开始', confirm: '确认标记该房间为进行中？', handler: (row: AdminRecord) => roomPatch(row, { roomStatus: 1, startedAt: row.startedAt || nowText() }) },
      { key: 'end', label: '标记结束', confirm: '确认标记该房间为已结束？', handler: (row: AdminRecord) => roomPatch(row, { roomStatus: 2, endedAt: nowText() }) },
      { key: 'error', label: '标记异常', confirm: '确认标记该房间异常？', handler: (row: AdminRecord) => roomPatch(row, { roomStatus: 3 }) },
      { key: 'recording', label: '录制中', confirm: '确认标记为录制中？', handler: (row: AdminRecord) => roomPatch(row, { recordingStatus: 1 }) },
      { key: 'recorded', label: '录制完成', confirm: '确认标记录制完成？', handler: (row: AdminRecord) => roomPatch(row, { recordingStatus: 2 }) },
      { key: 'recordFailed', label: '录制失败', confirm: '确认标记录制失败？', handler: (row: AdminRecord) => roomPatch(row, { recordingStatus: 3 }) }
    ],
    removeHandler: (row) => imAdminApi.livekit.roomRemove(String(row.id)),
    batchRemoveHandler: (rows) => imAdminApi.livekit.roomBatchRemove(rows.map((row) => String(row.id)))
  }]
}
</script>
