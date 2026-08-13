<template>
  <div v-if="isOverview" class="admin-page analytics-page">
    <section class="analytics-header">
      <div>
        <h1>{{ t('page.im.analytics.overviewTitle') }}</h1>
      </div>
      <div class="analytics-header__actions">
        <span>{{ t('page.im.analytics.updatedAt') }} {{ lastUpdated || '-' }}</span>
        <el-button :icon="Refresh" :loading="overviewLoading" @click="loadOverview">{{ t('common.refresh') }}</el-button>
      </div>
    </section>

    <section v-loading="overviewLoading" class="analytics-kpis">
      <article v-for="item in kpis" :key="item.key" class="analytics-kpi">
        <span class="analytics-kpi__icon">
          <el-icon><component :is="item.icon" /></el-icon>
        </span>
        <div class="analytics-kpi__main">
          <span>{{ item.label }}</span>
          <strong>{{ item.value }}</strong>
          <em>{{ item.hint }}</em>
        </div>
      </article>
    </section>

    <section class="analytics-grid">
      <article class="analytics-panel analytics-panel--wide">
        <header>
          <h2>{{ t('page.im.analytics.messageMix') }}</h2>
          <strong>{{ formatInteger(current.messageTotal) }}</strong>
        </header>
        <div class="analytics-bars">
          <div class="analytics-bar-row">
            <div>
              <span>{{ t('page.im.analytics.privateMessages') }}</span>
              <b>{{ formatInteger(current.privateMessages) }}</b>
            </div>
            <el-progress :percentage="messagePercent(current.privateMessages)" :show-text="false" :stroke-width="10" />
            <em>{{ messagePercent(current.privateMessages) }}%</em>
          </div>
          <div class="analytics-bar-row">
            <div>
              <span>{{ t('page.im.analytics.groupMessages') }}</span>
              <b>{{ formatInteger(current.groupMessages) }}</b>
            </div>
            <el-progress :percentage="messagePercent(current.groupMessages)" :show-text="false" :stroke-width="10" color="#67c23a" />
            <em>{{ messagePercent(current.groupMessages) }}%</em>
          </div>
        </div>
      </article>

      <article class="analytics-panel">
        <header>
          <h2>{{ t('page.im.analytics.groupOps') }}</h2>
        </header>
        <dl class="analytics-facts">
          <div>
            <dt>{{ t('page.im.analytics.activeGroups') }}</dt>
            <dd>{{ formatInteger(current.activeGroups) }}</dd>
          </div>
          <div>
            <dt>{{ t('page.im.analytics.groupGrowth') }}</dt>
            <dd>{{ formatInteger(current.groupGrowth) }}</dd>
          </div>
          <div>
            <dt>{{ t('page.im.analytics.messagesPerGroup') }}</dt>
            <dd>{{ messagesPerGroup }}</dd>
          </div>
        </dl>
      </article>

      <article class="analytics-panel">
        <header>
          <h2>{{ t('page.im.analytics.resources') }}</h2>
        </header>
        <dl class="analytics-facts">
          <div>
            <dt>{{ t('page.im.analytics.fileUploads') }}</dt>
            <dd>{{ formatInteger(current.fileUploads) }}</dd>
          </div>
          <div>
            <dt>{{ t('page.im.analytics.dau') }}</dt>
            <dd>{{ formatInteger(current.dau) }}</dd>
          </div>
          <div>
            <dt>{{ t('page.im.analytics.messageTotal') }}</dt>
            <dd>{{ formatInteger(current.messageTotal) }}</dd>
          </div>
        </dl>
      </article>
    </section>
  </div>

  <ImAdminDataView v-else :config="config" />
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ChatDotRound, Files, Refresh, TrendCharts, User, UserFilled } from '@element-plus/icons-vue'
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type AnalyticsOverview } from '@/api'
import { formatInteger } from '@/utils/format'

const { t } = useI18n()
const route = useRoute()

const emptyOverview: AnalyticsOverview = {
  dau: 0,
  messageTotal: 0,
  privateMessages: 0,
  groupMessages: 0,
  groupGrowth: 0,
  activeGroups: 0,
  fileUploads: 0
}

const overview = ref<AnalyticsOverview | null>(null)
const overviewLoading = ref(false)
const lastUpdated = ref('')
const isOverview = computed(() => route.meta?.tab === 'overview')
const current = computed<AnalyticsOverview>(() => ({ ...emptyOverview, ...(overview.value ?? {}) }))

const config: ImAdminPageConfig = {
  title: 'page.im.analytics.title',
  description: 'page.im.analytics.description',
  tabs: [{
    key: 'daily',
    label: 'page.im.analytics.daily',
    filters: [],
    columns: [
      { prop: 'statDate', label: 'page.im.analytics.statDate', width: 140 },
      { prop: 'dau', label: 'page.im.analytics.dau', width: 110 },
      { prop: 'privateMessages', label: 'page.im.analytics.privateMessages', width: 120 },
      { prop: 'groupMessages', label: 'page.im.analytics.groupMessages', width: 120 },
      { prop: 'totalMessages', label: 'page.im.analytics.messageTotal', width: 120 },
      { prop: 'groupGrowth', label: 'page.im.analytics.groupGrowth', width: 120 }
    ],
    loader: imAdminApi.analytics.daily
  }]
}

const kpis = computed(() => [
  {
    key: 'dau',
    label: t('page.im.analytics.dau'),
    value: formatInteger(current.value.dau),
    hint: t('page.im.analytics.todayActiveHint'),
    icon: User
  },
  {
    key: 'messageTotal',
    label: t('page.im.analytics.messageTotal'),
    value: formatInteger(current.value.messageTotal),
    hint: t('page.im.analytics.privateGroupHint'),
    icon: ChatDotRound
  },
  {
    key: 'activeGroups',
    label: t('page.im.analytics.activeGroups'),
    value: formatInteger(current.value.activeGroups),
    hint: t('page.im.analytics.activeGroupHint'),
    icon: UserFilled
  },
  {
    key: 'groupGrowth',
    label: t('page.im.analytics.groupGrowth'),
    value: formatInteger(current.value.groupGrowth),
    hint: t('page.im.analytics.todayGrowthHint'),
    icon: TrendCharts
  },
  {
    key: 'fileUploads',
    label: t('page.im.analytics.fileUploads'),
    value: formatInteger(current.value.fileUploads),
    hint: t('page.im.analytics.fileUploadHint'),
    icon: Files
  }
])

const messagesPerGroup = computed(() => {
  if (!current.value.activeGroups) return '0'
  return Math.round(current.value.messageTotal / current.value.activeGroups).toLocaleString()
})

function messagePercent(value: number) {
  if (!current.value.messageTotal) return 0
  return Math.round((value / current.value.messageTotal) * 100)
}

async function loadOverview() {
  overviewLoading.value = true
  try {
    overview.value = await imAdminApi.analytics.overview()
    lastUpdated.value = new Date().toLocaleTimeString()
  } finally {
    overviewLoading.value = false
  }
}

watch(isOverview, (active) => {
  if (active) {
    void loadOverview()
  }
}, { immediate: true })
</script>

<style scoped>
.analytics-page {
  min-height: 0;
  overflow: auto;
}

.analytics-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 20px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--app-panel-bg);
}

.analytics-header h1 {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 22px;
  font-weight: 700;
  line-height: 1.3;
}

.analytics-header__actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.analytics-kpis {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
}

.analytics-kpi,
.analytics-panel {
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--app-panel-bg);
}

.analytics-kpi {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
  padding: 18px 20px;
}

.analytics-kpi__icon {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 8px;
  background: #ecf5ff;
  color: var(--el-color-primary);
  font-size: 22px;
}

.analytics-kpi__main {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.analytics-kpi__main span,
.analytics-kpi__main em {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  font-style: normal;
  line-height: 1.35;
}

.analytics-kpi__main strong {
  color: var(--el-text-color-primary);
  font-size: 24px;
  font-weight: 700;
  line-height: 1.2;
}

.analytics-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(320px, 0.8fr);
  gap: 12px;
}

.analytics-panel {
  min-width: 0;
  padding: 20px;
}

.analytics-panel--wide {
  grid-row: span 2;
}

.analytics-panel header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.analytics-panel h2 {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 700;
}

.analytics-panel header strong {
  color: var(--el-text-color-primary);
  font-size: 26px;
  font-weight: 700;
}

.analytics-bars {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.analytics-bar-row {
  display: grid;
  grid-template-columns: minmax(120px, 160px) minmax(0, 1fr) 48px;
  align-items: center;
  gap: 14px;
}

.analytics-bar-row div {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 6px;
}

.analytics-bar-row span,
.analytics-bar-row em,
.analytics-facts dt {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  font-style: normal;
}

.analytics-bar-row b {
  color: var(--el-text-color-primary);
  font-size: 22px;
  font-weight: 700;
}

.analytics-facts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin: 0;
}

.analytics-facts div {
  min-width: 0;
  padding: 14px;
  border: 1px solid var(--app-border-light);
  border-radius: 8px;
  background: var(--app-bg);
}

.analytics-facts dt {
  margin-bottom: 8px;
}

.analytics-facts dd {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
}

@media (max-width: 1280px) {
  .analytics-kpis {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .analytics-grid {
    grid-template-columns: 1fr;
  }

  .analytics-panel--wide {
    grid-row: auto;
  }
}

@media (max-width: 768px) {
  .analytics-header,
  .analytics-header__actions {
    align-items: stretch;
    flex-direction: column;
  }

  .analytics-kpis,
  .analytics-facts {
    grid-template-columns: 1fr;
  }

  .analytics-bar-row {
    grid-template-columns: 1fr;
  }
}
</style>
