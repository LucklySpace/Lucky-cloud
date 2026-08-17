<template>
  <section class="risk-page">
    <header class="page-heading">
      <div>
        <h2>风控中心</h2>
        <p>实时监测风险决策，管理策略、画像、举报案件、处罚与申诉闭环。</p>
      </div>
      <el-button :loading="reloading" type="primary" @click="reloadRuntime">重载规则</el-button>
    </header>
    <nav class="work-area-nav" aria-label="风控工作域">
      <button
        v-for="area in workAreas"
        :key="area.key"
        type="button"
        :class="{ active: activeWorkArea === area.key }"
        @click="activeWorkArea = area.key"
      >{{ area.label }}</button>
    </nav>
    <div class="runtime-bar">
      <div class="runtime-heading">
        <span class="runtime-title">决策引擎</span>
        <span class="runtime-status-dot" :class="{ online: snapshot }" aria-hidden="true" />
        <el-tag :type="snapshot ? 'success' : 'info'" effect="light" size="small">
          {{ snapshot ? '运行中' : '未连接' }}
        </el-tag>
      </div>
      <div class="runtime-metrics">
        <span>快照 <strong>{{ snapshot?.version ?? '--' }}</strong></span>
        <span>频控规则 <strong>{{ snapshot?.rateRuleCount ?? '--' }}</strong></span>
        <span>特征规则 <strong>{{ snapshot?.featureRuleCount ?? '--' }}</strong></span>
        <span>风险画像 <strong>{{ snapshot?.profileCount ?? '--' }}</strong></span>
        <span>生效处罚 <strong>{{ snapshot?.punishmentCount ?? '--' }}</strong></span>
        <span>更新 <strong>{{ loadedAt }}</strong></span>
      </div>
    </div>
    <RiskOverviewPanel v-if="activeWorkArea === 'monitor'" />
    <ImAdminDataView :key="activeWorkArea" class="risk-data-view" :config="config" compact />
  </section>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import ImAdminDataView from './components/ImAdminDataView.vue'
import RiskOverviewPanel from './components/RiskOverviewPanel.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type RiskSnapshot } from '@/api'
import {
  RISK_ACTION_TYPE,
  RISK_BAN_TYPE,
  RISK_DECISION_ACTION,
  RISK_APPEAL_STATUS,
  RISK_CASE_STATUS,
  RISK_DIMENSION,
  RISK_IP_TYPE,
  RISK_LEVEL,
  RISK_PROFILE_TYPE,
  RISK_REPORT_STATUS,
  RISK_SCENE,
  STATUS_ON_OFF,
  type EnumMap
} from './im-field-maps'

const statusOptions = [{ label: '启用', value: 1 }, { label: '停用', value: 0 }]
const actionOptions = enumOptions(RISK_ACTION_TYPE)
const ipTypeOptions = enumOptions(RISK_IP_TYPE)
const banTypes = enumOptions(RISK_BAN_TYPE)
const sceneOptions = enumOptions(RISK_SCENE)
const decisionOptions = enumOptions(RISK_DECISION_ACTION)
const sceneStringOptions = enumOptions(RISK_SCENE)
const dimensionOptions = enumOptions(RISK_DIMENSION)
const profileTypeOptions = enumOptions(RISK_PROFILE_TYPE)
const decisionStringOptions = enumOptions(RISK_DECISION_ACTION)
const punishmentActionOptions = decisionStringOptions.filter((option) => option.value !== 'ALLOW')
// 结案即处置：与后端 HandleCase.disposition 取值严格一致
const dispositionOptions = [
  { label: '仅结案，不处置', value: 'NONE' },
  { label: '警告', value: 'WARN' },
  { label: '禁言', value: 'MUTE' },
  { label: '限制发消息', value: 'LIMIT_MESSAGE' },
  { label: '限制陌生人消息', value: 'LIMIT_STRANGER' },
  { label: '限制加好友', value: 'LIMIT_FRIEND' },
  { label: '限制群功能', value: 'LIMIT_GROUP' },
  { label: '限制上传', value: 'LIMIT_UPLOAD' },
  { label: '强制验证', value: 'FORCE_VERIFY' },
  { label: '临时封禁', value: 'TEMP_BAN' },
  { label: '永久封禁账号', value: 'PERM_BAN' }
]
const snapshot = ref<RiskSnapshot>()
const reloading = ref(false)
const loadedAt = computed(() => formatSnapshotTime(snapshot.value?.loadedAtEpochMillis))

function formatSnapshotTime(value?: number | string) {
  if (value === undefined || value === null || value === '') {
    return '--'
  }
  const epochMillis = Number(value)
  const date = new Date(epochMillis)
  return Number.isFinite(epochMillis) && !Number.isNaN(date.getTime())
    ? date.toLocaleString()
    : '--'
}

function enumOptions(map: EnumMap) {
  return Object.entries(map).map(([value, item]) => ({ label: item.label, value: Number.isNaN(Number(value)) ? value : Number(value) }))
}

const workAreas = [
  { key: 'monitor', label: '监测总览', tabs: ['events'] },
  { key: 'strategy', label: '策略中心', tabs: ['featureRules', 'loginRules', 'rateLimitRules', 'ipRules'] },
  { key: 'profile', label: '风险画像', tabs: ['profiles', 'associations'] },
  { key: 'disposition', label: '处置中心', tabs: ['cases', 'reports', 'appeals', 'punishments', 'userBans'] }
] as const
type WorkArea = typeof workAreas[number]['key']
const route = useRoute()
const routeTab = typeof route.meta?.tab === 'string' ? route.meta.tab : undefined
const initialArea = workAreas.find((area) => routeTab && (area.tabs as readonly string[]).includes(routeTab))?.key
const activeWorkArea = ref<WorkArea>(initialArea ?? 'monitor')

const allConfig: ImAdminPageConfig = {
  title: '风控中心',
  description: '统一管理实时决策、风险画像、举报证据、案件、分级处罚与申诉复核。',
  tabs: [
    {
      key: 'events',
      label: '决策事件',
      filters: [
        { key: 'keyword', label: '事件 / 设备 / IP' },
        { key: 'scene', label: '场景', type: 'select', options: sceneOptions },
        { key: 'action', label: '动作', type: 'select', options: decisionOptions }
      ],
      columns: [
        { prop: 'eventId', label: '事件 ID', width: 210 },
        { prop: 'scene', label: '场景', type: 'enum', map: RISK_SCENE, width: 110 },
        { prop: 'userId', label: '用户', type: 'user', width: 120 },
        { prop: 'ip', label: 'IP', width: 130 },
        { prop: 'action', label: '决策', type: 'enum', map: RISK_DECISION_ACTION, width: 100 },
        { prop: 'riskLevel', label: '等级', type: 'enum', map: RISK_LEVEL, width: 90 },
        { prop: 'reasonCode', label: '原因码', width: 170 },
        { prop: 'riskTags', label: '风险标签', width: 180 },
        { prop: 'decisionMicros', label: '耗时(μs)', width: 100 },
        { prop: 'createTime', label: '决策时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.risk.events
    },
    {
      key: 'cases',
      label: '举报案件',
      filters: [
        { key: 'keyword', label: '案件号 / 目标 / 结论' },
        { key: 'status', label: '状态', type: 'select', options: enumOptions(RISK_CASE_STATUS) }
      ],
      columns: [
        { prop: 'caseNo', label: '案件号', width: 210 },
        { prop: 'targetType', label: '目标类型', width: 130 },
        { prop: 'targetId', label: '目标 ID', width: 140 },
        { prop: 'priority', label: '优先级', width: 80 },
        { prop: 'reportCount', label: '举报数', width: 80 },
        { prop: 'status', label: '状态', type: 'enum', map: RISK_CASE_STATUS, width: 100 },
        { prop: 'assigneeId', label: '处理人', width: 110 },
        { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.risk.cases,
      rowActions: [
        {
          key: 'claim', label: '认领处理', confirm: '确认认领该案件？',
          visible: (row) => row.status === 'OPEN',
          handler: (row) => imAdminApi.risk.caseHandle({ id: row.id, status: 'PROCESSING' })
        },
        {
          key: 'resolve', label: '结案处置', formTitle: '案件结论与一体化处置',
          visible: (row) => row.status === 'PROCESSING',
          form: [
            { prop: 'verdict', label: '审核结论', type: 'select', required: true, span: 24, options: [
              { label: '违规成立', value: 'VIOLATION' }, { label: '举报不成立', value: 'NO_VIOLATION' }
            ] },
            { prop: 'disposition', label: '对违规者的处置', type: 'select', default: 'NONE', span: 24,
              options: dispositionOptions },
            { prop: 'durationHours', label: '处置时长（小时）', type: 'number', min: 1, max: 8760,
              placeholder: '限时处置必填；永久封禁 / 警告可留空' },
            { prop: 'resolution', label: '结案说明', type: 'textarea', required: true, span: 24 }
          ],
          handler: (row, payload) => imAdminApi.risk.caseHandle({ id: row.id, status: 'RESOLVED', ...payload })
        }
      ]
    },
    {
      key: 'reports',
      label: '举报记录',
      filters: [
        { key: 'keyword', label: '目标 / 原因 / 说明' },
        { key: 'status', label: '状态', type: 'select', options: enumOptions(RISK_REPORT_STATUS) }
      ],
      columns: [
        { prop: 'id', label: '举报 ID', width: 100 },
        { prop: 'reporterId', label: '举报人', type: 'user', width: 120 },
        { prop: 'targetType', label: '目标类型', width: 140 },
        { prop: 'targetId', label: '目标 ID', width: 140 },
        { prop: 'reasonCode', label: '举报原因', width: 140 },
        { prop: 'caseId', label: '案件 ID', width: 100 },
        { prop: 'status', label: '状态', type: 'enum', map: RISK_REPORT_STATUS, width: 110 },
        { prop: 'createTime', label: '举报时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.risk.reports,
      detailLoader: (row) => imAdminApi.risk.evidence(String(row.id))
    },
    {
      key: 'appeals',
      label: '处罚申诉',
      filters: [
        { key: 'userId', label: '申诉用户 ID' },
        { key: 'status', label: '状态', type: 'select', options: enumOptions(RISK_APPEAL_STATUS) }
      ],
      columns: [
        { prop: 'id', label: '申诉 ID', width: 100 },
        { prop: 'punishmentId', label: '处罚 ID', width: 100 },
        { prop: 'appellantId', label: '申诉用户', type: 'user', width: 130 },
        { prop: 'reason', label: '申诉理由', width: 220 },
        { prop: 'status', label: '状态', type: 'enum', map: RISK_APPEAL_STATUS, width: 110 },
        { prop: 'reviewerId', label: '复核人', width: 100 },
        { prop: 'createTime', label: '申诉时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.risk.appeals,
      rowActions: [
        {
          key: 'approve', label: '通过申诉', formTitle: '通过申诉并解除处罚',
          visible: (row) => row.status === 'PENDING',
          form: [{ prop: 'reviewComment', label: '复核意见', type: 'textarea', required: true }],
          handler: (row, payload) => imAdminApi.risk.appealReview({ id: row.id, status: 'APPROVED', ...payload })
        },
        {
          key: 'reject', label: '驳回申诉', formTitle: '驳回申诉',
          visible: (row) => row.status === 'PENDING',
          form: [{ prop: 'reviewComment', label: '复核意见', type: 'textarea', required: true }],
          handler: (row, payload) => imAdminApi.risk.appealReview({ id: row.id, status: 'REJECTED', ...payload })
        }
      ]
    },
    {
      key: 'loginRules',
      label: '登录风控',
      filters: [{ key: 'keyword', label: '规则名 / 说明' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'ruleName', label: '规则名' },
        { prop: 'ruleType', label: '类型', width: 90 },
        { prop: 'dimension', label: '维度', type: 'enum', map: RISK_DIMENSION, width: 110 },
        { prop: 'threshold', label: '阈值', width: 80 },
        { prop: 'windowSeconds', label: '窗口秒', width: 100 },
        { prop: 'score', label: '风险分', width: 80 },
        { prop: 'actionType', label: '动作', type: 'enum', map: RISK_ACTION_TYPE, width: 90 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF }
      ],
      loader: imAdminApi.risk.loginRules,
      form: { idProp: 'id', creatable: true, createLabel: '新增规则', fields: [
        { prop: 'ruleName', label: '规则名', required: true },
        { prop: 'ruleType', label: '规则类型', type: 'number', default: 1, min: 1 },
        { prop: 'dimension', label: '计数维度', type: 'select', required: true, default: 'ACCOUNT', options: dimensionOptions },
        { prop: 'threshold', label: '阈值', type: 'number', default: 5, min: 1 },
        { prop: 'windowSeconds', label: '统计窗口秒', type: 'number', default: 300, min: 1 },
        { prop: 'score', label: '命中风险分', type: 'number', default: 30, min: 0, max: 100 },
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
        { prop: 'dimension', label: '维度', type: 'enum', map: RISK_DIMENSION, width: 130 },
        { prop: 'threshold', label: '阈值', width: 80 },
        { prop: 'windowSeconds', label: '窗口秒', width: 100 },
        { prop: 'score', label: '风险分', width: 80 },
        { prop: 'actionType', label: '动作', type: 'enum', map: RISK_ACTION_TYPE, width: 90 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF }
      ],
      loader: imAdminApi.risk.rateLimitRules,
      form: { idProp: 'id', creatable: true, createLabel: '新增规则', fields: [
        { prop: 'ruleName', label: '规则名', required: true },
        { prop: 'bizScene', label: '业务场景', required: true },
        { prop: 'dimension', label: '计数维度', type: 'select', required: true, default: 'USER', options: dimensionOptions },
        { prop: 'threshold', label: '阈值', type: 'number', default: 20, min: 1 },
        { prop: 'windowSeconds', label: '统计窗口秒', type: 'number', default: 60, min: 1 },
        { prop: 'score', label: '命中风险分', type: 'number', default: 50, min: 0, max: 100 },
        { prop: 'actionType', label: '处置动作', type: 'select', default: 3, options: actionOptions },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions }
      ], save: imAdminApi.risk.rateLimitRuleSave },
      removeHandler: (row) => imAdminApi.risk.rateLimitRuleRemove(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.risk.rateLimitRuleBatchRemove(rows.map((row) => String(row.id)))
    },
    {
      key: 'featureRules',
      label: '特征规则',
      filters: [{ key: 'keyword', label: '编码 / 名称 / 说明' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'ruleCode', label: '规则编码', width: 180 },
        { prop: 'ruleName', label: '规则名称', width: 160 },
        { prop: 'bizScene', label: '场景', type: 'enum', map: RISK_SCENE, width: 120 },
        { prop: 'score', label: '风险分', width: 80 },
        { prop: 'action', label: '动作', type: 'enum', map: RISK_DECISION_ACTION, width: 110 },
        { prop: 'priority', label: '优先级', width: 80 },
        { prop: 'ruleVersion', label: '版本', width: 80 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF, width: 90 }
      ],
      loader: imAdminApi.risk.featureRules,
      form: { idProp: 'id', creatable: true, createLabel: '新增特征规则', fields: [
        { prop: 'ruleCode', label: '规则编码', required: true, disabledOnEdit: true },
        { prop: 'ruleName', label: '规则名称', required: true },
        { prop: 'bizScene', label: '业务场景', type: 'select', required: true, options: sceneStringOptions },
        { prop: 'conditions', label: '命中条件', type: 'risk-conditions', required: true, span: 24,
          default: [{ feature: '', operator: 'EQ', value: '' }] },
        { prop: 'score', label: '风险分', type: 'number', default: 20, min: 0, max: 100 },
        { prop: 'action', label: '建议动作', type: 'select', required: true, default: 'RECORD', options: decisionStringOptions },
        { prop: 'riskTags', label: '风险标签', type: 'tag-list', placeholder: '输入标签后按回车，例如 URL_PRESENT' },
        { prop: 'priority', label: '优先级', type: 'number', default: 0, min: 0 },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions },
        { prop: 'description', label: '说明', type: 'textarea' }
      ], save: imAdminApi.risk.featureRuleSave }
    },
    {
      key: 'profiles',
      label: '风险画像',
      filters: [{ key: 'keyword', label: '主体标识' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'subjectType', label: '主体类型', type: 'enum', map: RISK_PROFILE_TYPE, width: 110 },
        { prop: 'subjectKey', label: '主体标识', width: 180 },
        { prop: 'riskScore', label: '风险分', width: 90 },
        { prop: 'riskTags', label: '风险标签', width: 220 },
        { prop: 'expireAt', label: '过期时间', type: 'datetime', width: 180 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF, width: 90 },
        { prop: 'updateTime', label: '更新时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.risk.profiles,
      form: { idProp: 'id', creatable: true, createLabel: '新增风险画像', fields: [
        { prop: 'subjectType', label: '主体类型', type: 'select', required: true, options: profileTypeOptions, disabledOnEdit: true },
        { prop: 'subjectKey', label: '主体标识', required: true, disabledOnEdit: true },
        { prop: 'riskScore', label: '风险分', type: 'number', required: true, default: 20, min: 0, max: 100 },
        { prop: 'riskTags', label: '风险标签', type: 'tag-list', placeholder: '输入标签后按回车，例如 DEVICE_CLUSTER' },
        { prop: 'featureData', label: '特征 JSON', type: 'textarea', default: '{}', span: 24 },
        { prop: 'expireAt', label: '过期时间', type: 'datetime' },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions }
      ], save: imAdminApi.risk.profileSave }
    },
    {
      key: 'associations',
      label: '关联网络',
      filters: [{ key: 'keyword', label: '设备 / IP / 用户 / 群标识' }],
      columns: [
        { prop: 'sourceType', label: '源类型', width: 90 },
        { prop: 'sourceKey', label: '源主体', width: 180 },
        { prop: 'targetType', label: '目标类型', width: 90 },
        { prop: 'targetKey', label: '目标主体', width: 180 },
        { prop: 'eventCount', label: '关联事件数', width: 110 },
        { prop: 'firstSeen', label: '首次发现', type: 'datetime', width: 180 },
        { prop: 'lastSeen', label: '最近发现', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.risk.associations
    },
    {
      key: 'punishments',
      label: '分级处罚',
      filters: [{ key: 'userId', label: '用户 ID' }, { key: 'status', label: '状态', type: 'select', options: statusOptions }],
      columns: [
        { prop: 'userId', label: '用户', type: 'user', width: 120 },
        { prop: 'punishmentType', label: '处罚类型', width: 140 },
        { prop: 'action', label: '决策动作', type: 'enum', map: RISK_DECISION_ACTION, width: 110 },
        { prop: 'expireTime', label: '处罚至', type: 'datetime', width: 180 },
        { prop: 'caseId', label: '来源案件', width: 100 },
        { prop: 'appealStatus', label: '申诉状态', type: 'enum', map: RISK_APPEAL_STATUS, width: 110 },
        { prop: 'status', label: '状态', type: 'enum', map: STATUS_ON_OFF, width: 90 },
        { prop: 'reason', label: '原因', width: 200 }
      ],
      loader: imAdminApi.risk.punishments,
      form: { idProp: 'id', creatable: true, createLabel: '新增处罚', fields: [
        { prop: 'userId', label: '用户', type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
        { prop: 'punishmentType', label: '处罚类型', type: 'select', required: true, options: [
          { label: '警告', value: 'WARN' }, { label: '禁言', value: 'MUTE' },
          { label: '限制消息', value: 'LIMIT_MESSAGE' }, { label: '限制陌生人消息', value: 'LIMIT_STRANGER' },
          { label: '限制加好友', value: 'LIMIT_FRIEND' }, { label: '限制群功能', value: 'LIMIT_GROUP' },
          { label: '限制上传', value: 'LIMIT_UPLOAD' }, { label: '强制验证', value: 'FORCE_VERIFY' },
          { label: '临时封禁', value: 'TEMP_BAN' }, { label: '永久封禁', value: 'PERM_BAN' }
        ] },
        { prop: 'action', label: '决策动作', type: 'select', required: true, default: 'REJECT', options: punishmentActionOptions },
        { prop: 'startTime', label: '开始时间', type: 'datetime' },
        { prop: 'expireTime', label: '结束时间', type: 'datetime' },
        { prop: 'reason', label: '处罚原因', type: 'textarea', required: true, span: 24 },
        { prop: 'evidence', label: '证据 JSON', type: 'textarea', default: '{}', span: 24 },
        { prop: 'status', label: '状态', type: 'select', default: 1, options: statusOptions }
      ], save: imAdminApi.risk.punishmentSave }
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

const config = computed<ImAdminPageConfig>(() => {
  const area = workAreas.find((item) => item.key === activeWorkArea.value) ?? workAreas[0]
  const tabs = allConfig.tabs.filter((tab) => (area.tabs as readonly string[]).includes(tab.key))
  return { ...allConfig, title: area.label, tabs }
})

async function loadSnapshot() {
  try {
    snapshot.value = await imAdminApi.risk.snapshot()
  } catch {
    snapshot.value = undefined
  }
}

async function reloadRuntime() {
  reloading.value = true
  try {
    snapshot.value = await imAdminApi.risk.reload()
    ElMessage.success('规则快照已重载')
  } catch {
    snapshot.value = undefined
  } finally {
    reloading.value = false
  }
}

onMounted(() => {
  void loadSnapshot()
})
</script>

<style scoped>
.risk-page {
  display: flex;
  flex: 1;
  align-self: stretch;
  flex-direction: column;
  box-sizing: border-box;
  min-height: 100%;
  padding: 22px 24px 24px;
  overflow: auto;
  border: 1px solid var(--app-border-light);
  border-radius: 8px;
  background: var(--app-panel-bg);
}

.page-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
}

.page-heading { flex-shrink: 0; }
.page-heading h2 { margin: 0 0 5px; color: var(--el-text-color-primary); font-size: 24px; font-weight: 700; line-height: 1.35; }
.page-heading p { margin: 0; color: var(--el-text-color-secondary); font-size: 14px; line-height: 1.5; }

.work-area-nav {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
  margin-top: 18px;
  border-bottom: 1px solid var(--app-border-light);
}
.work-area-nav button {
  position: relative;
  min-width: 96px;
  height: 42px;
  padding: 0 14px;
  border: 0;
  color: var(--el-text-color-secondary);
  background: transparent;
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: color .18s ease;
}
.work-area-nav button::after { content: ''; position: absolute; inset: auto 0 -1px; height: 2px; background: transparent; }
.work-area-nav button.active { color: var(--el-color-primary); font-weight: 600; }
.work-area-nav button.active::after { background: var(--el-color-primary); }
.work-area-nav button:hover { color: var(--el-color-primary); }
.work-area-nav button:focus { outline: none; }
.work-area-nav button:focus-visible {
  border-radius: 4px;
  box-shadow: 0 0 0 2px var(--el-color-primary-light-8) inset;
}

.runtime-bar {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  flex-shrink: 0;
  align-items: center;
  gap: 18px;
  min-height: 64px;
  margin: 14px 0 10px;
  padding: 0 18px;
  border: 1px solid var(--app-border-light);
  border-radius: 7px;
  background: var(--el-bg-color);
}

.runtime-heading,
.runtime-metrics {
  display: flex;
  align-items: center;
}

.runtime-heading { gap: 8px; white-space: nowrap; }

.runtime-title {
  margin-right: 4px;
  font-size: 15px;
  font-weight: 700;
}

.runtime-status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--el-color-info-light-3);
}

.runtime-status-dot.online { background: var(--el-color-success); }

.runtime-metrics {
  justify-content: stretch;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.runtime-metrics span {
  display: flex;
  flex: 1 1 110px;
  align-items: center;
  justify-content: center;
  min-width: 0;
  min-height: 30px;
  padding: 0 14px;
  border-left: 1px solid var(--app-border-light);
  white-space: nowrap;
}

.runtime-metrics span:last-child { flex-grow: 1.5; }

.runtime-metrics strong {
  margin-left: 4px;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.risk-data-view {
  flex: none;
  height: auto;
  min-height: 0;
  gap: 0;
}

.risk-page :deep(.risk-data-view .admin-table-section) {
  overflow: visible;
  border-radius: 7px;
}

.risk-page :deep(.risk-data-view .el-tabs__header) {
  margin: 0 0 14px;
}

.risk-page :deep(.risk-data-view .el-tabs__item) {
  height: 48px;
  padding: 0 20px;
  font-size: 14px;
  font-weight: 500;
}

.risk-page :deep(.risk-data-view .el-tabs__item.is-active) { font-weight: 600; }

@media (max-width: 1200px) {
  .runtime-bar {
    grid-template-columns: 1fr;
    gap: 8px;
    padding: 14px 16px;
  }

  .runtime-metrics {
    flex-wrap: wrap;
    margin-left: -14px;
  }

  .runtime-metrics span {
    flex-basis: 30%;
    justify-content: flex-start;
  }
}

@media (max-width: 768px) {
  .risk-page { padding: 16px; }
  .page-heading { align-items: flex-start; }
  .page-heading h2 { font-size: 21px; }
  .page-heading p { max-width: 70%; font-size: 13px; }
  .work-area-nav { gap: 0; overflow-x: auto; }
  .work-area-nav button { min-width: 88px; padding: 0 10px; }
  .runtime-bar { padding: 12px; }

  .runtime-metrics {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    width: 100%;
    margin-left: 0;
  }

  .runtime-metrics span {
    box-sizing: border-box;
    min-height: 34px;
    padding: 0 8px;
    border-top: 1px solid var(--app-border-light);
    border-left: 0;
    justify-content: flex-start;
  }

  .runtime-metrics span:not(:nth-child(3n)) {
    border-right: 1px solid var(--app-border-light);
  }

  .runtime-metrics span:last-child {
    border-right: 0;
  }
}
</style>
