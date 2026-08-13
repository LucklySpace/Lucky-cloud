<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { APPLY_STATUS, RELATION_STATUS } from './im-field-maps'

const relationStatusOptions = [
  { label: '正常', value: 1 },
  { label: '已解除', value: 0 },
  { label: '已拉黑', value: 2 }
]

const config: ImAdminPageConfig = {
  title: '关系链管理',
  description: '管理好友关系、拉黑状态和好友申请。',
  tabs: [
    {
      key: 'friends',
      label: '好友关系',
      filters: [{ key: 'userId', label: '用户ID' }, { key: 'friendId', label: '好友ID' }],
      columns: [
        { prop: 'userId', label: '用户ID', type: 'user' },
        { prop: 'friendId', label: '好友ID', type: 'user' },
        { prop: 'relationStatus', label: '状态', type: 'enum', map: RELATION_STATUS, width: 90 },
        { prop: 'friendSinceTime', label: '建立时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.relationship.page,
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '添加关系',
        fields: [
          { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'friendId', label: '好友', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
          { prop: 'relationStatus', label: '状态', type: 'select', default: 1, options: relationStatusOptions }
        ],
        save: imAdminApi.relationship.update
      },
      removeHandler: (row) => imAdminApi.relationship.remove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.relationship.batchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'requests',
      label: '好友申请',
      filters: [{ key: 'userId', label: '申请人ID' }, { key: 'targetId', label: '目标用户ID' }],
      columns: [
        { prop: 'userId', label: '申请人', type: 'user' },
        { prop: 'targetId', label: '目标用户', type: 'user' },
        { prop: 'applyStatus', label: '状态', type: 'enum', map: APPLY_STATUS },
        { prop: 'createTime', label: '申请时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.relationship.requests,
      rowActions: [
        { key: 'approve', label: '通过', confirm: '确认通过好友申请？', handler: (row) => imAdminApi.relationship.handleRequest({ id: row.id, status: 1 }) },
        { key: 'reject', label: '拒绝', confirm: '确认拒绝好友申请？', handler: (row) => imAdminApi.relationship.handleRequest({ id: row.id, status: 2 }) }
      ],
      removeHandler: (row) => imAdminApi.relationship.removeRequest(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.relationship.batchRemoveRequests(rows.map((row) => String(row.id)))
    }
  ]
}
</script>
