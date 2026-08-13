<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type AdminRecord } from '@/api'
import {
  REVIEW_ACTION_TYPE,
  REVIEW_CONTENT_TYPE,
  REVIEW_RISK_LEVEL,
  REVIEW_STATUS,
  REVIEW_TYPE,
  type EnumMap
} from './im-field-maps'

function enumOptions(map: EnumMap) {
  return Object.entries(map).map(([value, item]) => ({ label: item.label, value: Number.isNaN(Number(value)) ? value : Number(value) }))
}

const reviewStatus = enumOptions(REVIEW_STATUS)
const riskLevel = enumOptions(REVIEW_RISK_LEVEL)
const actionType = enumOptions(REVIEW_ACTION_TYPE)
const reviewTypes = enumOptions(REVIEW_TYPE)
const contentTypes = enumOptions(REVIEW_CONTENT_TYPE)

function reviewPatch(row: AdminRecord, payload: AdminRecord) {
  return imAdminApi.review.taskSave({ id: row.id, ...payload })
}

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
      { prop: 'reviewType', label: '审核类型', type: 'enum', map: REVIEW_TYPE, width: 110 },
      { prop: 'contentType', label: '内容类型', type: 'enum', map: REVIEW_CONTENT_TYPE, width: 100 },
      { prop: 'bizType', label: '业务', width: 120 },
      { prop: 'userId', label: '用户', type: 'user' },
      { prop: 'contentSummary', label: '内容摘要', width: 240 },
      { prop: 'riskLevel', label: '风险', type: 'enum', map: REVIEW_RISK_LEVEL, width: 90 },
      { prop: 'reviewStatus', label: '状态', type: 'enum', map: REVIEW_STATUS, width: 90 },
      { prop: 'actionType', label: '动作', type: 'enum', map: REVIEW_ACTION_TYPE, width: 90 },
      { prop: 'reviewerId', label: '审核人', type: 'user', width: 120 },
      { prop: 'reviewedAt', label: '审核时间', type: 'datetime', width: 180 },
      { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
    ],
    loader: (params: Record<string, unknown>) => imAdminApi.review.tasks({ ...params, reviewType, contentType }),
    form: { idProp: 'id', creatable: true, createLabel: '新增审核任务', fields: [
      { prop: 'reviewType', label: '审核类型', type: 'select', default: reviewType ?? 1, options: reviewTypes },
      { prop: 'contentType', label: '内容类型', type: 'select', default: contentType ?? 1, options: contentTypes },
      { prop: 'bizType', label: '业务类型', required: true },
      { prop: 'targetId', label: '业务ID', type: 'number', min: 0 },
      { prop: 'userId', label: '用户', type: 'remote-select', optionLoader: imAdminApi.user.options },
      { prop: 'contentSummary', label: '内容摘要', type: 'textarea' },
      { prop: 'mediaUrl', label: '媒体地址' },
      { prop: 'riskLevel', label: '风险等级', type: 'select', default: 1, options: riskLevel },
      { prop: 'reviewStatus', label: '审核状态', type: 'select', default: 0, options: reviewStatus },
      { prop: 'actionType', label: '处置动作', type: 'select', default: 1, options: actionType },
      { prop: 'aiResult', label: 'AI 审核结果', type: 'textarea' },
      { prop: 'reviewerId', label: '审核人', type: 'remote-select', optionLoader: imAdminApi.user.options },
      { prop: 'reviewedAt', label: '审核时间', type: 'datetime' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ], save: imAdminApi.review.taskSave },
    rowActions: [
      { key: 'approve', label: '通过', confirm: '确认通过该审核任务？', handler: (row: AdminRecord) => reviewPatch(row, { reviewStatus: 1, actionType: 1 }) },
      { key: 'reject', label: '拒绝', confirm: '确认拒绝并拦截该内容？', handler: (row: AdminRecord) => reviewPatch(row, { reviewStatus: 2, actionType: 2 }) },
      { key: 'ignore', label: '忽略', confirm: '确认忽略该审核任务？', handler: (row: AdminRecord) => reviewPatch(row, { reviewStatus: 3, actionType: 1 }) },
      { key: 'severe', label: '标记严重', confirm: '确认标记为严重风险？', handler: (row: AdminRecord) => reviewPatch(row, { riskLevel: 4 }) },
      {
        key: 'ban',
        label: '封禁处置',
        formTitle: '封禁处置',
        form: [{ prop: 'remark', label: '处置原因', type: 'textarea', required: true }],
        prefill: (row: AdminRecord) => ({ remark: row.remark || '' }),
        handler: (row: AdminRecord, payload?: AdminRecord) => reviewPatch(row, { reviewStatus: 2, actionType: 4, riskLevel: 4, ...(payload || {}) })
      }
    ],
    removeHandler: (row: Record<string, unknown>) => imAdminApi.review.taskRemove(String(row.id)),
    batchRemoveHandler: (rows: Record<string, unknown>[]) => imAdminApi.review.taskBatchRemove(rows.map((row) => String(row.id)))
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
