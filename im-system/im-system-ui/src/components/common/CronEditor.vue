<template>
  <div class="cron-editor">
    <el-radio-group v-model="mode" class="cron-editor__modes" size="small" @change="onModeChange">
      <el-radio-button value="everyMinutes">{{ t('page.schedulerManage.cronMode.everyMinutes') }}</el-radio-button>
      <el-radio-button value="hourly">{{ t('page.schedulerManage.cronMode.hourly') }}</el-radio-button>
      <el-radio-button value="daily">{{ t('page.schedulerManage.cronMode.daily') }}</el-radio-button>
      <el-radio-button value="weekly">{{ t('page.schedulerManage.cronMode.weekly') }}</el-radio-button>
      <el-radio-button value="custom">{{ t('page.schedulerManage.cronMode.custom') }}</el-radio-button>
    </el-radio-group>

    <div v-if="mode === 'everyMinutes'" class="cron-editor__row">
      <span class="cron-editor__label">{{ t('page.schedulerManage.cronEveryMinutes') }}</span>
      <el-input-number v-model="everyMinutes" size="small" :min="1" :max="59" @change="emitExpression" />
    </div>

    <div v-else-if="mode === 'hourly'" class="cron-editor__row">
      <span class="cron-editor__label">{{ t('page.schedulerManage.cronAtMinute') }}</span>
      <el-input-number v-model="hourlyMinute" size="small" :min="0" :max="59" @change="emitExpression" />
    </div>

    <div v-else-if="mode === 'daily'" class="cron-editor__row">
      <span class="cron-editor__label">{{ t('page.schedulerManage.cronDailyTime') }}</span>
      <el-time-picker
        v-model="dailyTime"
        size="small"
        format="HH:mm"
        value-format="HH:mm"
        :clearable="false"
        :teleported="false"
        @change="emitExpression"
      />
    </div>

    <div v-else-if="mode === 'weekly'" class="cron-editor__row cron-editor__row--wrap">
      <span class="cron-editor__label">{{ t('page.schedulerManage.cronWeekday') }}</span>
      <el-select v-model="weekday" size="small" :teleported="false" style="width: 120px" @change="emitExpression">
        <el-option v-for="item in weekdayOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <span class="cron-editor__label">{{ t('page.schedulerManage.cronDailyTime') }}</span>
      <el-time-picker
        v-model="weeklyTime"
        size="small"
        format="HH:mm"
        value-format="HH:mm"
        :clearable="false"
        :teleported="false"
        @change="emitExpression"
      />
    </div>

    <div v-else class="cron-editor__custom">
      <el-input
        v-model="customExpression"
        size="small"
        :placeholder="t('page.schedulerManage.cronCustomPlaceholder')"
        @input="emitCustom"
        @blur="emitCustom"
      />
      <p class="cron-editor__hint">{{ t('page.schedulerManage.cronCustomHint') }}</p>
    </div>

    <div class="cron-editor__preview">
      <span class="cron-editor__label">{{ t('page.schedulerManage.cronPreview') }}</span>
      <code class="cron-editor__expr">{{ displayExpression }}</code>
    </div>

    <ul v-if="nextRuns.length" class="cron-editor__next">
      <li v-for="(item, index) in nextRuns" :key="index">
        {{ t('page.schedulerManage.cronNextRun', { n: index + 1 }) }}：{{ item }}
      </li>
    </ul>
    <p v-else-if="previewError" class="cron-editor__error">{{ previewError }}</p>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { isValidQuartzCron } from '@/utils/cron'

type CronMode = 'everyMinutes' | 'hourly' | 'daily' | 'weekly' | 'custom'

const props = withDefaults(
  defineProps<{
    modelValue?: string
  }>(),
  {
    modelValue: '0 0/15 * * * ?'
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const { t } = useI18n()

const mode = ref<CronMode>('everyMinutes')
const everyMinutes = ref(15)
const hourlyMinute = ref(0)
const dailyTime = ref('09:00')
const weeklyTime = ref('09:00')
const weekday = ref('MON')
const customExpression = ref('')

const weekdayOrder = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'] as const

const weekdayOptions = computed(() => [
  { value: 'MON', label: t('page.schedulerManage.weekday.MON') },
  { value: 'TUE', label: t('page.schedulerManage.weekday.TUE') },
  { value: 'WED', label: t('page.schedulerManage.weekday.WED') },
  { value: 'THU', label: t('page.schedulerManage.weekday.THU') },
  { value: 'FRI', label: t('page.schedulerManage.weekday.FRI') },
  { value: 'SAT', label: t('page.schedulerManage.weekday.SAT') },
  { value: 'SUN', label: t('page.schedulerManage.weekday.SUN') }
])

const displayExpression = computed(() => props.modelValue || '')

const previewError = computed(() => {
  if (mode.value === 'custom' && customExpression.value.trim() && !isValidQuartzCron(customExpression.value)) {
    return t('page.schedulerManage.cronInvalid')
  }
  return ''
})

const nextRuns = computed(() => {
  if (mode.value === 'custom') return []
  return computeNextRuns(mode.value).map(formatDate)
})

function formatDate(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function parseTime(value: string): { hour: number; minute: number } {
  const [hourText, minuteText] = value.split(':')
  return { hour: Number(hourText) || 0, minute: Number(minuteText) || 0 }
}

function buildExpression(): string {
  if (mode.value === 'everyMinutes') {
    return `0 0/${everyMinutes.value} * * * ?`
  }
  if (mode.value === 'hourly') {
    return `0 ${hourlyMinute.value} * * * ?`
  }
  if (mode.value === 'daily') {
    const { hour, minute } = parseTime(dailyTime.value)
    return `0 ${minute} ${hour} * * ?`
  }
  if (mode.value === 'weekly') {
    const { hour, minute } = parseTime(weeklyTime.value)
    return `0 ${minute} ${hour} ? * ${weekday.value}`
  }
  return customExpression.value.trim()
}

function computeNextRuns(currentMode: Exclude<CronMode, 'custom'>): Date[] {
  const now = new Date()
  const runs: Date[] = []
  let cursor = new Date(now)

  for (let i = 0; i < 3; i++) {
    const next = nextRunAt(currentMode, cursor)
    runs.push(next)
    cursor = new Date(next.getTime() + 1000)
  }
  return runs
}

function nextRunAt(currentMode: Exclude<CronMode, 'custom'>, after: Date): Date {
  const base = new Date(after)
  base.setMilliseconds(0)

  if (currentMode === 'everyMinutes') {
    const interval = everyMinutes.value
    const next = new Date(base)
    next.setSeconds(0)
    const minute = next.getMinutes()
    const remainder = minute % interval
    if (remainder === 0 && next.getTime() > after.getTime()) {
      return next
    }
    next.setMinutes(minute + (remainder === 0 ? interval : interval - remainder))
    next.setSeconds(0)
    return next
  }

  if (currentMode === 'hourly') {
    const next = new Date(base)
    next.setSeconds(0)
    next.setMinutes(hourlyMinute.value)
    if (next.getTime() <= after.getTime()) {
      next.setHours(next.getHours() + 1)
    }
    return next
  }

  if (currentMode === 'daily') {
    const { hour, minute } = parseTime(dailyTime.value)
    const next = new Date(base)
    next.setSeconds(0)
    next.setHours(hour, minute, 0, 0)
    if (next.getTime() <= after.getTime()) {
      next.setDate(next.getDate() + 1)
    }
    return next
  }

  const { hour, minute } = parseTime(weeklyTime.value)
  const targetDow = weekdayOrder.indexOf(weekday.value as (typeof weekdayOrder)[number])
  const next = new Date(base)
  next.setSeconds(0)
  next.setHours(hour, minute, 0, 0)
  for (let i = 0; i < 8; i++) {
    if (next.getDay() === targetDow && next.getTime() > after.getTime()) {
      return next
    }
    next.setDate(next.getDate() + 1)
    next.setHours(hour, minute, 0, 0)
  }
  return next
}

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function syncFromExpression(expr?: string) {
  const trimmed = expr?.trim()
  if (!trimmed) return

  const everyMinMatch = trimmed.match(/^0 0\/(\d+) \* \* \* \?$/)
  if (everyMinMatch) {
    mode.value = 'everyMinutes'
    everyMinutes.value = Number(everyMinMatch[1]) || 15
    return
  }

  const hourlyMatch = trimmed.match(/^0 (\d+) \* \* \* \?$/)
  if (hourlyMatch) {
    mode.value = 'hourly'
    hourlyMinute.value = Number(hourlyMatch[1]) || 0
    return
  }

  const dailyMatch = trimmed.match(/^0 (\d+) (\d+) \* \* \?$/)
  if (dailyMatch) {
    mode.value = 'daily'
    dailyTime.value = `${pad2(Number(dailyMatch[2]))}:${pad2(Number(dailyMatch[1]))}`
    return
  }

  const weeklyMatch = trimmed.match(/^0 (\d+) (\d+) \? \* ([A-Z]{3})$/i)
  if (weeklyMatch) {
    mode.value = 'weekly'
    weeklyTime.value = `${pad2(Number(weeklyMatch[2]))}:${pad2(Number(weeklyMatch[1]))}`
    weekday.value = weeklyMatch[3].toUpperCase()
    return
  }

  mode.value = 'custom'
  customExpression.value = trimmed
}

function emitExpression() {
  emit('update:modelValue', buildExpression())
}

function emitCustom() {
  emit('update:modelValue', customExpression.value.trim())
}

function onModeChange() {
  if (mode.value === 'custom') {
    customExpression.value = props.modelValue || ''
    return
  }
  emitExpression()
}

watch(
  () => props.modelValue,
  (value) => {
    syncFromExpression(value)
  },
  { immediate: true }
)

onMounted(() => {
  syncFromExpression(props.modelValue)
  if (!props.modelValue?.trim()) {
    emitExpression()
  }
})
</script>

<style scoped lang="scss">
.cron-editor {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 100%;
}

.cron-editor__modes {
  flex-wrap: wrap;
}

.cron-editor__modes :deep(.el-radio-button__inner) {
  height: 32px;
  padding: 0 14px;
  font-size: 14px;
  font-weight: 500;
  line-height: 30px;
}

.cron-editor :deep(.el-input-number) {
  width: 136px;
}

.cron-editor :deep(.el-input__wrapper),
.cron-editor :deep(.el-input-number__decrease),
.cron-editor :deep(.el-input-number__increase) {
  min-height: 32px;
  font-size: 14px;
}

.cron-editor :deep(.el-input-number__decrease),
.cron-editor :deep(.el-input-number__increase) {
  width: 32px;
}

.cron-editor :deep(.el-input__inner) {
  font-size: 14px;
}

.cron-editor__row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.cron-editor__row--wrap {
  align-items: center;
}

.cron-editor__label {
  color: var(--app-text-secondary);
  font-size: 13px;
  white-space: nowrap;
}

.cron-editor__custom {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.cron-editor__hint {
  margin: 0;
  color: var(--app-text-tertiary);
  font-size: 12px;
  line-height: 1.5;
}

.cron-editor__preview {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 10px 12px;
  border-radius: var(--app-radius-md);
  background: var(--el-fill-color-light);
}

.cron-editor__expr {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  color: var(--app-text);
  word-break: break-all;
}

.cron-editor__next {
  margin: 0;
  padding-left: 18px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.7;
}

.cron-editor__error {
  margin: 0;
  color: var(--el-color-danger);
  font-size: 12px;
}
</style>
