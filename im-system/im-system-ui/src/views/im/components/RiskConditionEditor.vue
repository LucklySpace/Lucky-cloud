<template>
  <div class="condition-editor">
    <div v-for="(condition, index) in model" :key="index" class="condition-row">
      <el-select
        v-model="condition.feature"
        :disabled="!scene"
        :placeholder="scene ? '选择特征' : '请先选择业务场景'"
        filterable
      >
        <el-option v-for="option in featureOptions" :key="option.value" :label="option.label" :value="option.value" />
      </el-select>
      <el-select v-model="condition.operator" placeholder="操作符">
        <el-option v-for="option in operatorsFor(condition.feature)" :key="option.value" :label="option.label" :value="option.value" />
      </el-select>
      <el-input v-if="condition.operator !== 'EXISTS'" v-model="condition.value" placeholder="比较值" />
      <span v-else class="condition-placeholder">无需比较值</span>
      <el-button :icon="Delete" circle plain type="danger" aria-label="删除条件" @click="remove(index)" />
    </div>
    <el-button :icon="Plus" plain type="primary" @click="add">添加条件</el-button>
    <p class="condition-hint">同一规则内的条件全部满足时命中；这里只展示当前场景允许的标准特征，服务端会再次校验。</p>
  </div>
</template>

<script setup lang="ts">
import { computed, watch } from 'vue'
import { Delete, Plus } from '@element-plus/icons-vue'

export interface RiskCondition {
  feature: string
  operator: string
  value?: string
}

const model = defineModel<RiskCondition[]>({ default: () => [] })

const props = defineProps<{ scene?: string }>()

type FeatureKind = 'text' | 'number' | 'boolean'
type FeatureOption = { label: string; value: string; kind: FeatureKind }

const features: FeatureOption[] = [
  { label: '认证方式 authType', value: 'authType', kind: 'text' },
  { label: '账号天数 accountAgeDays', value: 'accountAgeDays', kind: 'number' },
  { label: '登录失败数 loginFailureCount', value: 'loginFailureCount', kind: 'number' },
  { label: '是否新设备 newDevice', value: 'newDevice', kind: 'boolean' },
  { label: '是否新国家 newCountry', value: 'newCountry', kind: 'boolean' },
  { label: '设备账号数 deviceAccountCount', value: 'deviceAccountCount', kind: 'number' },
  { label: '高风险 ASN highRiskAsn', value: 'highRiskAsn', kind: 'boolean' },
  { label: '内容类型 contentType', value: 'contentType', kind: 'text' },
  { label: '会话类型 conversationType', value: 'conversationType', kind: 'text' },
  { label: '接收人数 recipientCount', value: 'recipientCount', kind: 'number' },
  { label: '内容长度 contentLength', value: 'contentLength', kind: 'number' },
  { label: '内容指纹 contentHash', value: 'contentHash', kind: 'text' },
  { label: '是否含链接 hasUrl', value: 'hasUrl', kind: 'boolean' },
  { label: '内容风险分 contentRiskScore', value: 'contentRiskScore', kind: 'number' },
  { label: '是否陌生人 isStranger', value: 'isStranger', kind: 'boolean' },
  { label: '成员数量 memberCount', value: 'memberCount', kind: 'number' },
  { label: '举报数量 reportCount', value: 'reportCount', kind: 'number' },
  { label: '回复率 replyRate', value: 'replyRate', kind: 'number' }
]

const sceneFeatures: Record<string, string[]> = {
  LOGIN: ['authType', 'accountAgeDays', 'loginFailureCount', 'newDevice', 'newCountry', 'deviceAccountCount', 'highRiskAsn'],
  SMS_SEND: ['accountAgeDays', 'deviceAccountCount', 'highRiskAsn'],
  MESSAGE_SEND: ['contentType', 'conversationType', 'recipientCount', 'contentLength', 'contentHash', 'hasUrl', 'contentRiskScore', 'isStranger', 'accountAgeDays', 'replyRate'],
  FRIEND_REQUEST: ['accountAgeDays', 'deviceAccountCount', 'replyRate', 'reportCount'],
  GROUP_CREATE: ['memberCount', 'accountAgeDays', 'reportCount'],
  GROUP_INVITE: ['memberCount', 'accountAgeDays', 'reportCount'],
  FILE_UPLOAD: ['contentType', 'contentRiskScore', 'accountAgeDays'],
  CALL_START: ['isStranger', 'accountAgeDays', 'reportCount'],
  REPORT_SUBMIT: ['accountAgeDays', 'reportCount']
}

const scene = computed(() => props.scene?.trim().toUpperCase() || '')
const featureOptions = computed(() => {
  const allowed = new Set(sceneFeatures[scene.value] || [])
  return features.filter((feature) => allowed.has(feature.value))
})

const operatorOptions = [
  { label: '存在', value: 'EXISTS' },
  { label: '等于', value: 'EQ' },
  { label: '不等于', value: 'NE' },
  { label: '大于', value: 'GT' },
  { label: '大于等于', value: 'GTE' },
  { label: '小于', value: 'LT' },
  { label: '小于等于', value: 'LTE' },
  { label: '包含', value: 'CONTAINS' }
]

const numericOperators = new Set(['EXISTS', 'EQ', 'NE', 'GT', 'GTE', 'LT', 'LTE'])
const booleanOperators = new Set(['EXISTS', 'EQ', 'NE'])

function operatorsFor(feature: string) {
  const kind = features.find((item) => item.value === feature)?.kind
  const allowed = kind === 'number' ? numericOperators : kind === 'boolean' ? booleanOperators : undefined
  return allowed ? operatorOptions.filter((operator) => allowed.has(operator.value)) : operatorOptions
}

watch(scene, () => {
  const allowed = new Set(sceneFeatures[scene.value] || [])
  model.value = model.value.map((condition) => allowed.has(condition.feature)
    ? condition
    : { feature: '', operator: 'EQ', value: '' })
})

function add() {
  model.value = [...model.value, { feature: '', operator: 'EQ', value: '' }]
}

function remove(index: number) {
  model.value = model.value.filter((_, current) => current !== index)
}
</script>

<style scoped>
.condition-editor { width: 100%; }
.condition-row { display: grid; grid-template-columns: 1.25fr .85fr 1fr auto; gap: 10px; margin-bottom: 10px; }
.condition-placeholder { display: flex; align-items: center; padding: 0 12px; color: var(--el-text-color-placeholder); background: var(--el-fill-color-light); border-radius: 4px; }
.condition-hint { margin: 8px 0 0; color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
@media (max-width: 760px) { .condition-row { grid-template-columns: 1fr; } }
</style>
