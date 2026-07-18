<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView, { type ImAdminPageConfig } from './components/ImAdminDataView.vue'
import { imAdminApi } from '@/api'

const config: ImAdminPageConfig = {
  title: '数据分析',
  description: '按天统计 DAU、消息量和群增长。',
  tabs: [{
    key: 'daily',
    label: '日报',
    filters: [],
    columns: [
      { prop: 'statDate', label: '日期', width: 140 },
      { prop: 'dau', label: 'DAU', width: 100 },
      { prop: 'privateMessages', label: '私聊消息', width: 120 },
      { prop: 'groupMessages', label: '群聊消息', width: 120 },
      { prop: 'totalMessages', label: '消息总量', width: 120 },
      { prop: 'groupGrowth', label: '新增群', width: 100 }
    ],
    loader: imAdminApi.analytics.daily
  }]
}
</script>
