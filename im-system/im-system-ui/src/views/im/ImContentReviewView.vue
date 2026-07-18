<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView, { type ImAdminPageConfig } from './components/ImAdminDataView.vue'
import { imAdminApi } from '@/api'

const reviewStatus = [{ label: '待审核', value: 0 }, { label: '通过', value: 1 }, { label: '拒绝', value: 2 }, { label: '已忽略', value: 3 }]
const riskLevel = [{ label: '低', value: 1 }, { label: '中', value: 2 }, { label: '高', value: 3 }, { label: '严重', value: 4 }]
const actionType = [{ label: '仅记录', value: 1 }, { label: '拦截', value: 2 }, { label: '替换', value: 3 }, { label: '封禁', value: 4 }]

function tab(key: string, label: string, reviewType?: number, contentType?: number) {
  return {
    key,
    label,
    filters: [
      { key: 'keyword', label: '内容 / 业务' },
      { key: 'reviewStatus', label: '状态', type: 'select', options: reviewStatus },
      { key: 'riskLevel', label: '风险', type: 'select', options: riskLevel }
    ],
    columns: [
      { prop: 'id', label: 'ID', width: 90 },
      { prop: 'bizType', label: '业务' },
      { prop: 'userId', label: '用户', type: 'user' },
      { prop: 'contentSummary', label: '内容摘要' },
      { prop: 'riskLevel', label: '风险', width: 90 },
      { prop: 'reviewStatus', label: '状态', width: 90 },
      { prop: 'actionType', label: '动作', width: 90 },
      { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
    ],
    loader: (params: Record<string, unknown>) => imAdminApi.review.tasks({ ...params, reviewType, contentType }),
    form: { idProp: 'id', creatable: true, createLabel: '新增审核任务', fields: [
      { prop: 'reviewType', label: '审核类型', type: 'number', default: reviewType ?? 1, min: 1 },
      { prop: 'contentType', label: '内容类型', type: 'number', default: contentType ?? 1, min: 1 },
      { prop: 'bizType', label: '业务类型', required: true },
      { prop: 'targetId', label: '业务ID', type: 'number', min: 0 },
      { prop: 'userId', label: '用户', type: 'remote-select', optionLoader: imAdminApi.user.options },
      { prop: 'contentSummary', label: '内容摘要', type: 'textarea' },
      { prop: 'mediaUrl', label: '媒体地址' },
      { prop: 'riskLevel', label: '风险等级', type: 'select', default: 1, options: riskLevel },
      { prop: 'reviewStatus', label: '审核状态', type: 'select', default: 0, options: reviewStatus },
      { prop: 'actionType', label: '处置动作', type: 'select', default: 1, options: actionType },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ], save: imAdminApi.review.taskSave },
    removeHandler: (row: Record<string, unknown>) => imAdminApi.review.taskRemove(String(row.id))
  }
}

const config: ImAdminPageConfig = {
  title: '内容审核',
  description: '管理 AI、图片、视频等内容审核任务和人工处置。',
  tabs: [
    tab('ai', 'AI 审核', 1),
    tab('image', '图片审核', 2, 2),
    tab('video', '视频审核', 3, 3)
  ]
}
</script>
