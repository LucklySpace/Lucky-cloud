<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { RISK_ACTION_TYPE, RISK_BAN_TYPE, RISK_IP_TYPE, STATUS_ON_OFF, type EnumMap } from './im-field-maps'

const statusOptions = [{ label: '启用', value: 1 }, { label: '停用', value: 0 }]
const actionOptions = enumOptions(RISK_ACTION_TYPE)
const ipTypeOptions = enumOptions(RISK_IP_TYPE)
const banTypes = enumOptions(RISK_BAN_TYPE)

function enumOptions(map: EnumMap) {
  return Object.entries(map).map(([value, item]) => ({ label: item.label, value: Number.isNaN(Number(value)) ? value : Number(value) }))
}

const config: ImAdminPageConfig = {
  title: '风控中心',
  description: '管理登录风控、反刷规则、IP 规则和用户封禁。',
  tabs: [
    {
      key: 'loginRules',
      label: '登录风控',
      filters: [{ key: 'keyword', label: '规则名 / 说明' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'ruleName', label: '规则名' },
        { prop: 'ruleType', label: '类型', width: 90 },
        { prop: 'threshold', label: '阈值', width: 80 },
        { prop: 'windowSeconds', label: '窗口秒', width: 100 },
        { prop: 'actionType', label: '动作', type: 'enum', map: RISK_ACTION_TYPE, width: 90 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF }
      ],
      loader: imAdminApi.risk.loginRules,
      form: { idProp: 'id', creatable: true, createLabel: '新增规则', fields: [
        { prop: 'ruleName', label: '规则名', required: true },
        { prop: 'ruleType', label: '规则类型', type: 'number', default: 1, min: 1 },
        { prop: 'threshold', label: '阈值', type: 'number', default: 5, min: 1 },
        { prop: 'windowSeconds', label: '统计窗口秒', type: 'number', default: 300, min: 1 },
        { prop: 'actionType', label: '处置动作', type: 'select', default: 1, options: actionOptions },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions },
        { prop: 'description', label: '说明', type: 'textarea' }
      ], save: imAdminApi.risk.loginRuleSave },
      removeHandler: (row) => imAdminApi.risk.loginRuleRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.risk.loginRuleBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'rateLimitRules',
      label: '反刷规则',
      filters: [{ key: 'keyword', label: '规则名 / 场景' }],
      columns: [
        { prop: 'ruleName', label: '规则名' },
        { prop: 'bizScene', label: '业务场景' },
        { prop: 'threshold', label: '阈值', width: 80 },
        { prop: 'windowSeconds', label: '窗口秒', width: 100 },
        { prop: 'actionType', label: '动作', type: 'enum', map: RISK_ACTION_TYPE, width: 90 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF }
      ],
      loader: imAdminApi.risk.rateLimitRules,
      form: { idProp: 'id', creatable: true, createLabel: '新增规则', fields: [
        { prop: 'ruleName', label: '规则名', required: true },
        { prop: 'bizScene', label: '业务场景', required: true },
        { prop: 'threshold', label: '阈值', type: 'number', default: 20, min: 1 },
        { prop: 'windowSeconds', label: '统计窗口秒', type: 'number', default: 60, min: 1 },
        { prop: 'actionType', label: '处置动作', type: 'select', default: 3, options: actionOptions },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions }
      ], save: imAdminApi.risk.rateLimitRuleSave },
      removeHandler: (row) => imAdminApi.risk.rateLimitRuleRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.risk.rateLimitRuleBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'ipRules',
      label: 'IP 规则',
      filters: [{ key: 'keyword', label: 'IP / 原因' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'ipValue', label: 'IP / CIDR' },
        { prop: 'ipType', label: '类型', type: 'enum', map: RISK_IP_TYPE, width: 90 },
        { prop: 'actionType', label: '动作', type: 'enum', map: RISK_ACTION_TYPE, width: 90 },
        { prop: 'expireAt', label: '过期时间', type: 'datetime', width: 180 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF },
        { prop: 'reason', label: '原因' }
      ],
      loader: imAdminApi.risk.ipRules,
      form: { idProp: 'id', creatable: true, createLabel: '新增 IP 规则', fields: [
        { prop: 'ipValue', label: 'IP / CIDR', required: true },
        { prop: 'ipType', label: '类型', type: 'select', default: 1, options: ipTypeOptions },
        { prop: 'actionType', label: '处置动作', type: 'select', default: 4, options: actionOptions },
        { prop: 'expireAt', label: '过期时间', type: 'datetime' },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions },
        { prop: 'reason', label: '原因', type: 'textarea' }
      ], save: imAdminApi.risk.ipRuleSave },
      removeHandler: (row) => imAdminApi.risk.ipRuleRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.risk.ipRuleBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'userBans',
      label: '用户封禁',
      filters: [{ key: 'userId', label: '用户ID' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'userId', label: '用户', type: 'user' },
        { prop: 'banType', label: '封禁类型', type: 'enum', map: RISK_BAN_TYPE, width: 100 },
        { prop: 'banScope', label: '范围', width: 90 },
        { prop: 'banUntil', label: '封禁至', type: 'datetime', width: 180 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF },
        { prop: 'reason', label: '原因' }
      ],
      loader: imAdminApi.risk.userBans,
      form: { idProp: 'id', creatable: true, createLabel: '新增封禁', fields: [
        { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
        { prop: 'banType', label: '封禁类型', type: 'select', default: 1, options: banTypes },
        { prop: 'banScope', label: '封禁范围', type: 'number', default: 1, min: 1 },
        { prop: 'banUntil', label: '封禁至', type: 'datetime' },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions },
        { prop: 'reason', label: '原因', type: 'textarea' }
      ], save: imAdminApi.risk.userBanSave },
      removeHandler: (row) => imAdminApi.risk.userBanRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.risk.userBanBatchRemove(rows.map((row) => String(row.id)))
    }
  ]
}
</script>
