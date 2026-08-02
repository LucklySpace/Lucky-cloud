<template>
  <div class="cron-editor">
    <el-radio-group v-model="mode" class="cron-editor__modes" size="small" @change="onModeChange">
      <el-radio-button value="everyMinutes">{{ t('page.schedulerManage.cronMode.everyMinutes') }}</el-radio-button>
      <el-radio-button value="hourly">{{ t('page.schedulerManage.cronMode.hourly') }}</el-radio-button>
      <el-radio-button value="daily">{{ t('page.schedulerManage.cronMode.daily') }}</el-radio-button>
      <el-radio-button value="weekly">{{ t('page.schedulerManage.cronMode.weekly') }}</el-radio-button>
      <el-radio-button value="monthly">{{ t('page.schedulerManage.cronMode.monthly') }}</el-radio-button>
      <el-radio-button value="custom">{{ t('page.schedulerManage.cronMode.custom') }}</el-radio-button>
    </el-radio-group>

    <div v-if="mode !== 'custom'" class="cron-editor__rule">
      <template v-if="mode === 'everyMinutes'">
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronEvery') }}</span>
        <el-input-number v-model="everyMinutes" size="small" :min="1" :max="59" @change="emitExpression" />
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronMinuteUnit') }}</span>
      </template>

      <template v-else-if="mode === 'hourly'">
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronEveryHourAt') }}</span>
        <el-input-number v-model="hourlyMinute" size="small" :min="0" :max="59" @change="emitExpression" />
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronMinute') }}</span>
      </template>

      <template v-else-if="mode === 'daily'">
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronEveryDayAt') }}</span>
        <el-time-picker
          v-model="dailyTime"
          size="small"
          format="HH:mm"
          value-format="HH:mm"
          :clearable="false"
          :teleported="false"
          @change="emitExpression"
        />
      </template>

      <template v-else-if="mode === 'weekly'">
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronEveryWeek') }}</span>
        <el-select v-model="weekday" size="small" :teleported="false" class="cron-editor__select" @change="emitExpression">
          <el-option v-for="item in weekdayOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronAt') }}</span>
        <el-time-picker
          v-model="weeklyTime"
          size="small"
          format="HH:mm"
          value-format="HH:mm"
          :clearable="false"
          :teleported="false"
          @change="emitExpression"
        />
      </template>

      <template v-else-if="mode === 'monthly'">
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronEveryMonthDay') }}</span>
        <el-input-number v-model="monthDay" size="small" :min="1" :max="31" @change="emitExpression" />
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronDayAt') }}</span>
        <el-time-picker
          v-model="monthlyTime"
          size="small"
          format="HH:mm"
          value-format="HH:mm"
          :clearable="false"
          :teleported="false"
          @change="emitExpression"
        />
      </template>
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
      <div class="cron-editor__preview-main">
        <span class="cron-editor__label">{{ t('page.schedulerManage.cronPreview') }}</span>
        <code class="cron-editor__expr">{{ displayExpression }}</code>
      </div>
      <el-tag v-if="previewError" type="danger" size="small">{{ previewError }}</el-tag>
    </div>

    <div v-if="nextRuns.length" class="cron-editor__next">
      <span class="cron-editor__next-title">{{ t('page.schedulerManage.cronNextRuns') }}</span>
      <ul class="cron-editor__next-list">
        <li v-for="(item, index) in nextRuns" :key="index">
          <span class="cron-editor__next-index">{{ index + 1 }}</span>
          <strong>{{ item }}</strong>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { isValidQuartzCron } from '@/utils/cron'

type CronMode = 'everyMinutes' | 'hourly' | 'daily' | 'weekly' | 'monthly' | 'custom'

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
const monthlyTime = ref('09:00')
const weekday = ref('MON')
const monthDay = ref(1)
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
  if (mode.value === 'monthly') {
    const { hour, minute } = parseTime(monthlyTime.value)
    return `0 ${minute} ${hour} ${monthDay.value} * ?`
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

  if (currentMode === 'weekly') {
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

  const { hour, minute } = parseTime(monthlyTime.value)
  const next = new Date(base)
  next.setSeconds(0)
  next.setDate(Math.min(monthDay.value, daysInMonth(next.getFullYear(), next.getMonth())))
  next.setHours(hour, minute, 0, 0)
  if (next.getTime() <= after.getTime()) {
    next.setMonth(next.getMonth() + 1, 1)
    next.setDate(Math.min(monthDay.value, daysInMonth(next.getFullYear(), next.getMonth())))
    next.setHours(hour, minute, 0, 0)
  }
  return next
}

function daysInMonth(year: number, month: number): number {
  return new Date(year, month + 1, 0).getDate()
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

  const monthlyMatch = trimmed.match(/^0 (\d+) (\d+) (\d+) \* \?$/)
  if (monthlyMatch) {
    mode.value = 'monthly'
    monthlyTime.value = `${pad2(Number(monthlyMatch[2]))}:${pad2(Number(monthlyMatch[1]))}`
    monthDay.value = Number(monthlyMatch[3]) || 1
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
  --cron-control-h: 36px;
  --cron-control-w: 180px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  width: 100%;
}

.cron-editor__modes {
  flex-wrap: wrap;
}

.cron-editor__modes :deep(.el-radio-button__inner) {
  height: 34px;
  padding: 0 14px;
  font-size: 14px;
  font-weight: 500;
  line-height: 32px;
}

.cron-editor :deep(.el-input),
.cron-editor :deep(.el-select),
.cron-editor :deep(.el-date-editor.el-input),
.cron-editor :deep(.el-input-number) {
  height: var(--cron-control-h);
}

.cron-editor :deep(.el-input-number) {
  width: var(--cron-control-w);
}

.cron-editor__select {
  width: var(--cron-control-w);
}

.cron-editor :deep(.el-date-editor.el-input) {
  width: var(--cron-control-w);
}

.cron-editor :deep(.el-input__wrapper) {
  box-sizing: border-box;
  min-height: var(--cron-control-h);
  height: var(--cron-control-h);
  font-size: 14px;
}

.cron-editor :deep(.el-input-number__decrease),
.cron-editor :deep(.el-input-number__increase) {
  top: 1px;
  width: 36px;
  height: calc(var(--cron-control-h) - 2px);
  font-size: 14px;
  line-height: calc(var(--cron-control-h) - 2px);
}

.cron-editor :deep(.el-input__inner) {
  height: 100%;
  font-size: 14px;
  line-height: var(--cron-control-h);
}

.cron-editor :deep(.el-date-editor .el-input__prefix),
.cron-editor :deep(.el-date-editor .el-input__suffix) {
  height: 100%;
  align-items: center;
}

.cron-editor__rule {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  min-height: 42px;
  padding: 12px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-md);
  background: var(--el-fill-color-extra-light);
}

.cron-editor__label {
  color: var(--app-text-secondary);
  font-size: 14px;
  line-height: var(--cron-control-h);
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
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  padding: 10px 12px;
  border-radius: var(--app-radius-md);
  background: var(--el-fill-color-light);
}

.cron-editor__preview-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.cron-editor__expr {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  color: var(--app-text);
  word-break: break-all;
}

.cron-editor__next {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  padding: 8px 10px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-md);
  background: var(--el-fill-color-extra-light);
}

.cron-editor__next-title {
  flex: 0 0 auto;
  color: var(--app-text-secondary);
  font-size: 12px;
  font-weight: 500;
}

.cron-editor__next-list {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  list-style: none;
  margin: 0;
  padding: 0;
}

.cron-editor__next-list li {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  padding: 5px 8px;
  border-radius: 999px;
  background: var(--app-bg);
}

.cron-editor__next-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: rgba(64, 158, 255, 0.1);
  color: var(--el-color-primary);
  font-size: 11px;
  font-weight: 600;
}

.cron-editor__next-list strong {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--app-text);
  font-weight: 500;
  font-size: 12px;
}

@media (max-width: 720px) {
  .cron-editor__next {
    align-items: flex-start;
    flex-direction: column;
  }

  .cron-editor__next-list {
    flex-direction: column;
    align-items: stretch;
    width: 100%;
  }
}
</style>
