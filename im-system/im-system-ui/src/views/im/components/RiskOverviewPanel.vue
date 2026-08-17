<template>
  <section class="risk-overview" v-loading="loading">
    <el-alert v-if="loadFailed" type="warning" :closable="false" show-icon class="overview-alert">
      <template #title>总览数据暂不可用</template>
      <el-button link type="primary" @click="load">重新加载</el-button>
    </el-alert>

    <div class="summary-rail">
      <div v-for="item in summaries" :key="item.label" class="summary-card" :class="`tone-${item.tone}`">
        <span class="summary-label">{{ item.label }}</span>
        <strong class="summary-value">{{ item.value }}</strong>
        <small class="summary-note">{{ item.note }}</small>
      </div>
    </div>

    <div class="analytics-row">
      <article class="panel trend-panel">
        <header class="panel-header">
          <strong>近 24 小时决策趋势</strong><span>按小时聚合</span>
        </header>
        <div v-if="dashboard?.trend.length" class="trend-chart">
          <div v-for="point in dashboard.trend" :key="point.bucket" class="trend-column" :title="trendTitle(point)">
            <i class="bar rejected" :style="barStyle(point.rejected)" />
            <i class="bar reviewed" :style="barStyle(point.reviewed)" />
            <i class="bar allowed" :style="barStyle(point.allowed)" />
          </div>
        </div>
        <el-empty v-else :image-size="54" description="暂无决策数据" />
        <footer class="legend">
          <span class="allow">放行</span><span class="review">复核 / 限流</span><span class="reject">拒绝 / 封禁</span>
        </footer>
      </article>

      <article class="panel scene-panel">
        <header class="panel-header">
          <strong>风险场景分布</strong><span>命中率</span>
        </header>
        <div v-if="dashboard?.scenes.length" class="scene-list">
          <div v-for="scene in dashboard.scenes" :key="scene.scene" class="scene-row">
            <div class="scene-meta"><span>{{ sceneLabel(scene.scene) }}</span><strong>{{ number(scene.total) }}</strong></div>
            <div class="scene-track"><i :style="{ width: `${sceneWidth(scene.total)}%` }" /></div>
            <small>{{ hitRate(scene) }}%</small>
          </div>
        </div>
        <el-empty v-else :image-size="54" description="暂无场景数据" />
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { imAdminApi, type RiskDashboard } from '@/api'
import { RISK_SCENE } from '../im-field-maps'

const dashboard = ref<RiskDashboard>()
const loading = ref(false)
const loadFailed = ref(false)

type Tone = 'primary' | 'danger' | 'warning' | 'info' | 'neutral'
const summaries = computed<Array<{ label: string; value: string; note: string; tone: Tone }>>(() => [
  { label: '今日决策', value: number(dashboard.value?.decisionTotal), note: '最近 24 小时', tone: 'primary' },
  { label: '拦截率', value: `${dashboard.value?.interceptionRate ?? 0}%`, note: `${number(dashboard.value?.interceptedTotal)} 次干预`, tone: 'danger' },
  { label: '待处理案件', value: number(dashboard.value?.pendingCaseTotal), note: '开放与处理中', tone: 'warning' },
  { label: '待复核申诉', value: number(dashboard.value?.pendingAppealTotal), note: '需要人工复核', tone: 'info' },
  { label: '决策 P95', value: micros(dashboard.value?.decisionP95Micros), note: '服务端决策耗时', tone: 'neutral' }
])

const trendMax = computed(() => Math.max(1, ...(dashboard.value?.trend.map((item) => item.allowed + item.reviewed + item.rejected) ?? [1])))
const sceneMax = computed(() => Math.max(1, ...(dashboard.value?.scenes.map((item) => item.total) ?? [1])))

function number(value?: number) { return new Intl.NumberFormat('zh-CN').format(value ?? 0) }
function micros(value?: number) { return value && value >= 1000 ? `${(value / 1000).toFixed(1)} ms` : `${value ?? 0} μs` }
function sceneLabel(scene: string) { return RISK_SCENE[scene]?.label ?? scene }
function sceneWidth(total: number) { return Math.max(3, total * 100 / sceneMax.value) }
function hitRate(scene: { total: number; intercepted: number }) { return scene.total ? (scene.intercepted * 100 / scene.total).toFixed(1) : '0.0' }
function barStyle(value: number) { return { height: `${Math.max(value ? 2 : 0, value * 100 / trendMax.value)}%` } }
function trendTitle(point: RiskDashboard['trend'][number]) {
  return `${new Date(point.bucket).toLocaleString()} · 放行 ${point.allowed} · 复核 ${point.reviewed} · 拒绝 ${point.rejected}`
}

async function load() {
  loading.value = true
  loadFailed.value = false
  try {
    dashboard.value = await imAdminApi.risk.dashboard()
  } catch {
    dashboard.value = undefined
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

defineExpose({ load })
onMounted(() => void load())
</script>

<style scoped>
.risk-overview { display: grid; gap: 16px; }
.overview-alert { border-radius: 8px; }

/* KPI 卡片：左侧色条 + 分层排版，替代扁平的分割条 */
.summary-rail {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
}
.summary-card {
  position: relative;
  display: grid;
  gap: 6px;
  padding: 16px 18px 15px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background: var(--el-bg-color);
  transition: border-color .18s ease, box-shadow .18s ease, transform .18s ease;
}
.summary-card::before {
  content: '';
  position: absolute;
  inset: 0 auto 0 0;
  width: 3px;
  background: var(--accent);
}
.summary-card:hover {
  transform: translateY(-1px);
  border-color: var(--accent-soft);
  box-shadow: 0 6px 18px -12px var(--accent);
}
.summary-label { color: var(--el-text-color-secondary); font-size: 12px; letter-spacing: .2px; }
.summary-value { color: var(--el-text-color-primary); font-size: 26px; font-weight: 700; line-height: 1.15; font-variant-numeric: tabular-nums; }
.summary-note { color: var(--el-text-color-placeholder); font-size: 12px; }
.tone-primary  { --accent: var(--el-color-primary); --accent-soft: var(--el-color-primary-light-5); }
.tone-danger   { --accent: var(--el-color-danger);  --accent-soft: var(--el-color-danger-light-5); }
.tone-warning  { --accent: var(--el-color-warning); --accent-soft: var(--el-color-warning-light-5); }
.tone-info     { --accent: var(--el-color-info);    --accent-soft: var(--el-color-info-light-5); }
.tone-neutral  { --accent: var(--el-text-color-secondary); --accent-soft: var(--el-border-color); }

.analytics-row { display: grid; grid-template-columns: minmax(0, 2fr) minmax(300px, 1fr); gap: 16px; }
.panel {
  min-height: 264px;
  padding: 18px 20px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background: var(--el-bg-color);
}
.panel-header { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 4px; }
.panel-header strong { font-size: 14px; color: var(--el-text-color-primary); }
.panel-header span { color: var(--el-text-color-secondary); font-size: 12px; }

.trend-chart {
  display: flex;
  align-items: end;
  height: 168px;
  gap: 5px;
  padding: 22px 4px 8px;
  border-bottom: 1px solid var(--el-border-color);
}
.trend-column { display: flex; align-items: end; flex: 1; height: 100%; gap: 1px; cursor: crosshair; }
.bar { display: block; flex: 1; min-height: 0; border-radius: 3px 3px 0 0; transition: opacity .2s; }
.trend-column:hover .bar { opacity: .68; }
.bar.allowed { background: var(--el-color-success); }
.bar.reviewed { background: var(--el-color-warning); }
.bar.rejected { background: var(--el-color-danger); }
.legend { display: flex; justify-content: center; gap: 22px; padding-top: 14px; font-size: 12px; color: var(--el-text-color-secondary); }
.legend span { display: inline-flex; align-items: center; }
.legend span::before { content: ''; display: inline-block; width: 8px; height: 8px; margin-right: 6px; border-radius: 3px; }
.legend .allow::before { background: var(--el-color-success); }
.legend .review::before { background: var(--el-color-warning); }
.legend .reject::before { background: var(--el-color-danger); }

.scene-list { display: grid; gap: 15px; padding-top: 20px; }
.scene-row { display: grid; grid-template-columns: minmax(120px, 1fr) 1.2fr 48px; align-items: center; gap: 12px; }
.scene-meta { display: flex; justify-content: space-between; gap: 10px; font-size: 13px; }
.scene-meta strong { font-variant-numeric: tabular-nums; }
.scene-row small { text-align: right; color: var(--el-text-color-secondary); font-variant-numeric: tabular-nums; }
.scene-track { height: 8px; overflow: hidden; border-radius: 5px; background: var(--el-fill-color-light); }
.scene-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, var(--el-color-primary-light-3), var(--el-color-primary)); }

@media (max-width: 1100px) {
  .summary-rail { grid-template-columns: repeat(2, 1fr); }
  .analytics-row { grid-template-columns: 1fr; }
}
</style>
