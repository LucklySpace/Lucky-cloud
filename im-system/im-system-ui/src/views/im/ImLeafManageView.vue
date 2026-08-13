<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'

const config: ImAdminPageConfig = {
  title: 'Leaf 发号管理',
  description: '管理业务号段、当前值、步长和发号重置。',
  tabs: [
    {
      key: 'segments',
      label: '号段',
      filters: [{ key: 'keyword', label: '业务标识' }],
      columns: [
        { prop: 'id', label: '业务标识', width: 220 },
        { prop: 'maxId', label: '当前最大ID' },
        { prop: 'step', label: '步长', width: 120 },
        { prop: 'version', label: '版本', width: 100 },
        { prop: 'updateTime', label: '更新时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.leaf.segments,
      detailLoader: (row) => imAdminApi.leaf.detail(String(row.id)),
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '新增号段',
        fields: [
          { prop: 'id', label: '业务标识', required: true, disabledOnEdit: true },
          { prop: 'maxId', label: '当前最大ID', type: 'number', default: 0, min: 0 },
          { prop: 'step', label: '步长', type: 'number', default: 1000, min: 1 }
        ],
        save: imAdminApi.leaf.save
      },
      removeHandler: (row) => imAdminApi.leaf.remove(String(row.id)),
      rowActions: [
        {
          key: 'reset',
          label: '重置号段',
          formTitle: '重置号段',
          form: [{ prop: 'maxId', label: '重置到最大ID', type: 'number', required: true, min: 0 }],
          prefill: (row) => ({ maxId: row.maxId }),
          handler: (row, payload) => imAdminApi.leaf.reset({ id: row.id, ...(payload || {}) })
        }
      ]
    },
    {
      key: 'bizKeys',
      label: '业务标识',
      filters: [],
      columns: [
        { prop: 'key', label: '业务标识', width: 220 },
        { prop: 'name', label: '名称' },
        { prop: 'strategy', label: '发号策略' }
      ],
      loader: async () => imAdminApi.leaf.bizKeys()
    }
  ]
}
</script>
