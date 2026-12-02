<template>
  <div class="sms-stats" v-loading="loading">
    <div class="stat-row">
      <div class="stat-card"><div class="stat-label">任务总数</div><div class="stat-value">{{ d.taskTotal }}</div></div>
      <div class="stat-card ok"><div class="stat-label">运行中</div><div class="stat-value">{{ d.runningTasks }}</div></div>
      <div class="stat-card warn"><div class="stat-label">暂停</div><div class="stat-value">{{ d.pausedTasks }}</div></div>
      <div class="stat-card"><div class="stat-label">停止</div><div class="stat-value">{{ d.stoppedTasks }}</div></div>
      <div class="stat-card"><div class="stat-label">执行器</div><div class="stat-value">{{ d.executorTotal }}</div></div>
      <div class="stat-card primary"><div class="stat-label">调度节点在线</div><div class="stat-value">{{ d.schedulerNodes }}</div></div>
      <div class="stat-card"><div class="stat-label">今日调度</div><div class="stat-value">{{ d.todayTriggers }}</div></div>
      <div class="stat-card ok"><div class="stat-label">今日成功</div><div class="stat-value">{{ d.todaySuccess }}</div></div>
      <div class="stat-card danger"><div class="stat-label">今日失败</div><div class="stat-value">{{ d.todayFailed }}</div></div>
      <div class="stat-card primary"><div class="stat-label">今日成功率</div><div class="stat-value">{{ d.todaySuccessRate }}<small>%</small></div></div>
    </div>

    <div class="stat-panels two">
      <section class="panel trend">
        <h4>日趋势（成功 / 总量，近 {{ days }} 天）</h4>
        <div v-if="d.trend.length" class="trend-chart">
          <div v-for="t in d.trend" :key="t.date" class="trend-col" :title="`${t.date}: 成功 ${t.success} / 失败 ${t.failed} / 总 ${t.total}`">
            <div class="trend-bar">
              <div class="trend-total" :style="{ height: pct(t.total, maxTrend) }"></div>
              <div class="trend-sent" :style="{ height: pct(t.success, maxTrend) }"></div>
            </div>
            <span class="trend-date">{{ t.date.slice(5) }}</span>
          </div>
        </div>
        <p v-else class="empty">暂无数据</p>
      </section>
      <section class="panel">
        <h4>失败最多的任务 Top</h4>
        <div v-if="d.topFailedTasks.length" class="bar-list">
          <div v-for="f in d.topFailedTasks" :key="f.taskId" class="bar-item">
            <span class="bar-name" :title="`${f.jobGroup}/${f.jobName}`">{{ f.jobGroup }}/{{ f.jobName }}</span>
            <div class="bar-track"><div class="bar-fill danger" :style="{ width: pct(f.failed, maxFailed) }"></div></div>
            <span class="bar-meta">{{ f.failed }}</span>
          </div>
        </div>
        <p v-else class="empty">近 {{ days }} 天无失败</p>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { imAdminApi } from '@/api'

/** 结构镜像 SchedulerDashboardVo。 */
interface TrendPoint { date: string; total: number; success: number; failed: number }
interface TaskFailStat { taskId: number; jobName: string; jobGroup: string; failed: number }
interface Dashboard {
  taskTotal: number; runningTasks: number; pausedTasks: number; stoppedTasks: number
  executorTotal: number; schedulerNodes: number
  todayTriggers: number; todaySuccess: number; todayFailed: number; todaySuccessRate: number
  trend: TrendPoint[]; topFailedTasks: TaskFailStat[]
}
const EMPTY: Dashboard = {
  taskTotal: 0, runningTasks: 0, pausedTasks: 0, stoppedTasks: 0, executorTotal: 0, schedulerNodes: 0,
  todayTriggers: 0, todaySuccess: 0, todayFailed: 0, todaySuccessRate: 0, trend: [], topFailedTasks: []
}
const days = 7
const loading = ref(false)
const d = ref<Dashboard>({ ...EMPTY })
const maxTrend = computed(() => Math.max(1, ...d.value.trend.map((t) => t.total)))
const maxFailed = computed(() => Math.max(1, ...d.value.topFailedTasks.map((t) => t.failed)))
function pct(v: number, max: number) { return `${Math.round((v / max) * 100)}%` }
async function load() {
  loading.value = true
  try {
    const data = (await imAdminApi.quartz.dashboard(days)) as unknown as Partial<Dashboard>
    d.value = { ...EMPTY, ...data, trend: data.trend ?? [], topFailedTasks: data.topFailedTasks ?? [] }
  } finally {
    loading.value = false
  }
}
defineExpose({ reload: load })
onMounted(load)
</script>

<style scoped src="../stats-panel.css"></style>
