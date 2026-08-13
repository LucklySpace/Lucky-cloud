<template>
  <div class="sms-stats" v-loading="loading">
    <!-- 概览：字段严格对齐后端 SmsAdminVo.Overview -->
    <div class="stat-row">
      <div class="stat-card">
        <div class="stat-label">总量</div>
        <div class="stat-value">{{ overview.total }}</div>
      </div>
      <div class="stat-card ok">
        <div class="stat-label">已发出</div>
        <div class="stat-value">{{ overview.sent }}</div>
      </div>
      <div class="stat-card warn">
        <div class="stat-label">重试中</div>
        <div class="stat-value">{{ overview.failed }}</div>
      </div>
      <div class="stat-card danger">
        <div class="stat-label">失败</div>
        <div class="stat-value">{{ overview.dead }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">过期</div>
        <div class="stat-value">{{ overview.expired }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">待投递</div>
        <div class="stat-value">{{ overview.pending }}</div>
      </div>
      <div class="stat-card primary">
        <div class="stat-label">成功率</div>
        <div class="stat-value">{{ overview.successRate }}<small>%</small></div>
      </div>
    </div>

    <div class="stat-panels">
      <!-- 渠道分布 -->
      <section class="panel">
        <h4>渠道分布</h4>
        <div v-if="channels.length" class="bar-list">
          <div v-for="c in channels" :key="c.channel" class="bar-item">
            <span class="bar-name">{{ c.channel }}</span>
            <div class="bar-track">
              <div class="bar-fill" :style="{ width: pct(c.total, maxChannel) }"></div>
            </div>
            <span class="bar-meta">{{ c.total }} · {{ c.successRate }}%</span>
          </div>
        </div>
        <p v-else class="empty">暂无数据</p>
      </section>

      <!-- 错误码 Top -->
      <section class="panel">
        <h4>错误码 Top</h4>
        <div v-if="topErrors.length" class="bar-list">
          <div v-for="e in topErrors" :key="e.errorCode" class="bar-item">
            <span class="bar-name">{{ e.errorCode }}</span>
            <div class="bar-track">
              <div class="bar-fill danger" :style="{ width: pct(e.count, maxError) }"></div>
            </div>
            <span class="bar-meta">{{ e.count }}</span>
          </div>
        </div>
        <p v-else class="empty">暂无错误</p>
      </section>

      <!-- 日趋势 -->
      <section class="panel trend">
        <h4>日趋势（发出 / 总量）</h4>
        <div v-if="trend.length" class="trend-chart">
          <div v-for="t in trend" :key="t.date" class="trend-col" :title="`${t.date}: 发出 ${t.sent} / 总 ${t.total}`">
            <div class="trend-bar">
              <div class="trend-total" :style="{ height: pct(t.total, maxTrend) }"></div>
              <div class="trend-sent" :style="{ height: pct(t.sent, maxTrend) }"></div>
            </div>
            <span class="trend-date">{{ shortDate(t.date) }}</span>
          </div>
        </div>
        <p v-else class="empty">暂无数据</p>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { imAdminApi } from '@/api'

// 前后端契约对齐：结构镜像 SmsAdminVo.Dashboard
interface Overview {
  total: number
  sent: number
  failed: number
  dead: number
  expired: number
  pending: number
  successRate: number
}
interface ChannelStat { channel: string; total: number; sent: number; successRate: number }
interface ErrorStat { errorCode: string; count: number }
interface TrendPoint { date: string; total: number; sent: number }
interface Dashboard {
  overview: Overview
  channels: ChannelStat[]
  topErrors: ErrorStat[]
  trend: TrendPoint[]
}

const EMPTY_OVERVIEW: Overview = { total: 0, sent: 0, failed: 0, dead: 0, expired: 0, pending: 0, successRate: 0 }

const loading = ref(false)
const overview = ref<Overview>({ ...EMPTY_OVERVIEW })
const channels = ref<ChannelStat[]>([])
const topErrors = ref<ErrorStat[]>([])
const trend = ref<TrendPoint[]>([])

const maxChannel = computed(() => Math.max(1, ...channels.value.map((c) => c.total)))
const maxError = computed(() => Math.max(1, ...topErrors.value.map((e) => e.count)))
const maxTrend = computed(() => Math.max(1, ...trend.value.map((t) => t.total)))

function pct(v: number, max: number): string {
  return `${Math.round((v / max) * 100)}%`
}
function shortDate(d: string): string {
  return d.length >= 10 ? d.slice(5) : d
}

async function load() {
  loading.value = true
  try {
    const data = (await imAdminApi.sms.dashboard()) as unknown as Dashboard
    overview.value = { ...EMPTY_OVERVIEW, ...(data?.overview ?? {}) }
    channels.value = data?.channels ?? []
    topErrors.value = data?.topErrors ?? []
    trend.value = data?.trend ?? []
  } finally {
    loading.value = false
  }
}

defineExpose({ reload: load })
onMounted(load)
</script>

<style scoped>
.sms-stats { margin-bottom: 16px; }
.stat-row { display: grid; grid-template-columns: repeat(auto-fit, minmax(110px, 1fr)); gap: 12px; margin-bottom: 16px; }
.stat-card {
  background: var(--el-bg-color-overlay); border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px; padding: 14px 16px;
}
.stat-label { font-size: 12px; color: var(--el-text-color-secondary); margin-bottom: 6px; }
.stat-value { font-size: 24px; font-weight: 700; color: var(--el-text-color-primary); line-height: 1.1; }
.stat-value small { font-size: 13px; font-weight: 600; margin-left: 2px; }
.stat-card.ok .stat-value { color: var(--el-color-success); }
.stat-card.warn .stat-value { color: var(--el-color-warning); }
.stat-card.danger .stat-value { color: var(--el-color-danger); }
.stat-card.primary .stat-value { color: var(--el-color-primary); }

.stat-panels { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 16px; }
@media (max-width: 1100px) { .stat-panels { grid-template-columns: 1fr; } }
.panel {
  background: var(--el-bg-color-overlay); border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px; padding: 14px 16px;
}
.panel h4 { margin: 0 0 12px; font-size: 13px; color: var(--el-text-color-primary); }
.empty { color: var(--el-text-color-secondary); font-size: 13px; text-align: center; padding: 16px 0; }

.bar-list { display: flex; flex-direction: column; gap: 10px; }
.bar-item { display: grid; grid-template-columns: 84px 1fr auto; align-items: center; gap: 10px; }
.bar-name { font-size: 12px; color: var(--el-text-color-regular); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bar-track { height: 8px; background: var(--el-fill-color-light); border-radius: 4px; overflow: hidden; }
.bar-fill { height: 100%; background: var(--el-color-primary); border-radius: 4px; }
.bar-fill.danger { background: var(--el-color-danger); }
.bar-meta { font-size: 12px; color: var(--el-text-color-secondary); white-space: nowrap; }

.trend-chart { display: flex; align-items: flex-end; gap: 6px; height: 120px; }
.trend-col { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; height: 100%; }
.trend-bar { position: relative; width: 100%; max-width: 26px; height: 100%; display: flex; align-items: flex-end; }
.trend-total { position: absolute; bottom: 0; width: 100%; background: var(--el-fill-color-dark); border-radius: 3px 3px 0 0; }
.trend-sent { position: relative; width: 100%; background: var(--el-color-success); border-radius: 3px 3px 0 0; }
.trend-date { font-size: 11px; color: var(--el-text-color-secondary); }
</style>
