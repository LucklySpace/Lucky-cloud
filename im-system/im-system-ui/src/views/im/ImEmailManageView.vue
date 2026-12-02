<template>
  <div class="admin-page notify-page">
    <header class="notify-header">
      <div>
        <h1>邮件管理</h1>
        <p>发送方：im-push 通知中心 EMAIL 渠道。邮箱仅存哈希+脱敏、正文不落库；SMTP 在「渠道配置」热生效（覆盖 im-push yml）。</p>
      </div>
      <el-button type="primary" @click="openTestSend()">测试发送</el-button>
    </header>

    <el-tabs v-model="activeTab" class="notify-tabs">
      <el-tab-pane label="概览" name="overview">
        <EmailStatsPanel />
      </el-tab-pane>
      <el-tab-pane label="发送记录" name="records" lazy>
        <ImAdminDataView :config="recordsConfig" compact />
      </el-tab-pane>
      <el-tab-pane label="渠道配置" name="channels" lazy>
        <EmailChannelConfigPanel @test-send="openTestSend()" />
      </el-tab-pane>
      <el-tab-pane label="模板" name="templates" lazy>
        <ImAdminDataView :config="templatesConfig" compact />
      </el-tab-pane>
    </el-tabs>

    <NotifyTestSendDialog v-model="testSend.visible" lock-channel="EMAIL" :template-code="testSend.templateCode" :locale="testSend.locale" />
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import ImAdminDataView from './components/ImAdminDataView.vue'
import EmailStatsPanel from './components/notify/EmailStatsPanel.vue'
import EmailChannelConfigPanel from './components/notify/EmailChannelConfigPanel.vue'
import NotifyTestSendDialog from './components/notify/NotifyTestSendDialog.vue'
import { buildTemplateTab } from './components/notify/notify-templates'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type AdminRecord } from '@/api'
import { EMAIL_SEND_STATUS } from './im-field-maps'

/**
 * 邮件管理（对齐主流短信控制台）：概览统计 / 发送记录 / 渠道配置（服务商凭证·路由·厂商模板映射，热生效）/ 模板 / 测试发送。
 * 渠道配置本体在 im_config notify.email，由 im-push 消费。
 */
const TABS = ['overview', 'records', 'channels', 'templates'] as const
type Tab = (typeof TABS)[number]

const route = useRoute()
const activeTab = ref<Tab>(resolveTab(route.meta?.tab))
watch(() => route.meta?.tab, (tab) => { activeTab.value = resolveTab(tab) })
function resolveTab(tab: unknown): Tab {
  return TABS.includes(tab as Tab) ? (tab as Tab) : 'overview'
}

const testSend = reactive({ visible: false, templateCode: '', locale: 'zh-CN' })
function openTestSend(row?: AdminRecord) {
  testSend.templateCode = row ? String(row.templateCode) : ''
  testSend.locale = row?.locale ? String(row.locale) : 'zh-CN'
  testSend.visible = true
}

const STATUS_OPTIONS = [
  { label: '已发出', value: 'SENT' },
  { label: '失败', value: 'FAILED' }
]

const recordsConfig: ImAdminPageConfig = {
  title: '发送记录',
  description: '',
  tabs: [
    {
      key: 'records',
      label: '发送记录',
      filters: [
        { key: 'email', label: '邮箱' },
        { key: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS },
        { key: 'templateCode', label: '模板' },
        { key: 'scene', label: '场景' },
        { key: 'taskId', label: '任务ID' }
      ],
      columns: [
        { prop: 'emailMasked', label: '邮箱', width: 200 },
        { prop: 'templateCode', label: '模板', width: 140 },
        { prop: 'scene', label: '场景', width: 90 },
        { prop: 'subject', label: '主题', width: 220 },
        { prop: 'status', label: '状态', type: 'enum', map: EMAIL_SEND_STATUS, width: 90 },
        { prop: 'errorMsg', label: '错误详情' },
        { prop: 'sentAt', label: '发出时间', type: 'datetime', width: 170 },
        { prop: 'createTime', label: '记录时间', type: 'datetime', width: 170 },
        { prop: 'taskId', label: '任务ID', width: 280 }
      ],
      loader: imAdminApi.email.records
    }
  ]
}

const templatesConfig: ImAdminPageConfig = {
  title: '邮件模板',
  description: '',
  tabs: [
    buildTemplateTab('EMAIL', {
      onPreview: (row) => openTestSend(row),
      onTestSend: (row) => openTestSend(row)
    })
  ]
}
</script>

<style scoped>
.notify-page { display: flex; flex-direction: column; gap: 12px; }
.notify-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.notify-header h1 { margin: 0 0 4px; font-size: 20px; }
.notify-header p { margin: 0; font-size: 13px; color: var(--el-text-color-secondary); }
</style>
