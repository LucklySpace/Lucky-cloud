<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { DEVICE_STATUS } from './im-field-maps'

const deviceStatusOptions = [
  { label: '正常', value: 1 },
  { label: '禁用', value: 0 }
]

const config: ImAdminPageConfig = {
  title: '安全风控',
  description: '管理用户登录设备与好友黑名单风控。',
  tabs: [
    {
      key: 'devices',
      label: '登录设备',
      filters: [
        { key: 'userId', label: '用户ID' },
        { key: 'deviceId', label: '设备ID' },
        { key: 'appVersion', label: 'App 版本' },
        { key: 'status', label: '状态', type: 'select', options: deviceStatusOptions }
      ],
      columns: [
        { prop: 'deviceId', label: '设备ID', width: 160 },
        { prop: 'userId', label: '用户ID', width: 160, type: 'user' },
        { prop: 'deviceName', label: '设备名' },
        { prop: 'osName', label: '系统' },
        { prop: 'appVersion', label: 'App 版本', width: 110 },
        { prop: 'lastIp', label: '最近IP' },
        { prop: 'lastActiveTime', label: '最近活跃', type: 'datetime', width: 180 },
        { prop: 'status', label: '状态', type: 'enum', map: DEVICE_STATUS, width: 80 }
      ],
      loader: imAdminApi.security.devices,
      removeHandler: (row) => imAdminApi.security.deviceRemove(String(row.deviceId)),
      batchRemoveHandler: (rows) => imAdminApi.security.deviceBatchRemove(rows.map((row) => String(row.deviceId))),
      rowActions: [
        { key: 'disable', label: '禁用设备', confirm: '确认禁用该设备？', handler: (row) => imAdminApi.security.deviceStatus({ deviceId: row.deviceId, status: 0 }) },
        { key: 'enable', label: '启用设备', confirm: '确认启用该设备？', handler: (row) => imAdminApi.security.deviceStatus({ deviceId: row.deviceId, status: 1 }) }
      ]
    },
    {
      key: 'blacklist',
      label: '黑名单',
      filters: [{ key: 'userId', label: '用户ID' }, { key: 'targetId', label: '拉黑对象ID' }],
      columns: [
        { prop: 'userId', label: '用户ID', width: 160, type: 'user' },
        { prop: 'targetId', label: '拉黑对象', width: 160, type: 'user' },
        { prop: 'blackReason', label: '原因' },
        { prop: 'blackSource', label: '来源', width: 90 },
        { prop: 'blackUntil', label: '有效期至', type: 'datetime', width: 180 },
        { prop: 'createTime', label: '拉黑时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.security.blacklist,
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '新增黑名单',
        fields: [
          { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'targetId', label: '拉黑对象', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'blackReason', label: '原因', type: 'textarea' },
          { prop: 'blackSource', label: '来源', type: 'number', default: 2, min: 0 },
          { prop: 'blackUntil', label: '有效期至', type: 'datetime', placeholder: '空为永久' }
        ],
        save: imAdminApi.security.blacklistSave
      },
      removeHandler: (row) => imAdminApi.security.blacklistRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.security.blacklistBatchRemove(rows.map((row) => String(row.id)))
    }
  ]
}
</script>
