<template>
  <div class="admin-page notify-page">
    <header class="notify-header">
      <div>
        <h1>短信管理</h1>
        <p>发送方：im-push 通知中心 SMS 渠道（登录验证码亦经此）。手机号仅存哈希+脱敏，验证码不落库；渠道凭证/路由在「渠道配置」热生效，验证码限流策略在 im-auth 配置。</p>
      </div>
      <el-button type="primary" @click="openTestSend()">测试发送</el-button>
    </header>

    <el-tabs v-model="activeTab" class="notify-tabs">
      <el-tab-pane label="概览" name="overview">
        <SmsStatsPanel />
      </el-tab-pane>
      <el-tab-pane label="发送记录" name="records" lazy>
        <ImAdminDataView :config="recordsConfig" compact />
      </el-tab-pane>
      <el-tab-pane label="渠道配置" name="channels" lazy>
        <SmsChannelConfigPanel />
      </el-tab-pane>
      <el-tab-pane label="模板" name="templates" lazy>
        <ImAdminDataView :config="templatesConfig" compact />
      </el-tab-pane>
    </el-tabs>

    <NotifyTestSendDialog v-model="testSend.visible" lock-channel="SMS" :template-code="testSend.templateCode" :locale="testSend.locale" />
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import ImAdminDataView from './components/ImAdminDataView.vue'
import SmsStatsPanel from './components/SmsStatsPanel.vue'
import SmsChannelConfigPanel from './components/notify/SmsChannelConfigPanel.vue'
import NotifyTestSendDialog from './components/notify/NotifyTestSendDialog.vue'
import { buildTemplateTab } from './components/notify/notify-templates'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type AdminRecord } from '@/api'
import { SMS_LANE, SMS_SEND_STATUS } from './im-field-maps'

/**
 * 短信管理（对齐主流短信控制台）：概览统计 / 发送记录 / 渠道配置（服务商凭证·路由·厂商模板映射，热生效）/ 模板 / 测试发送。
 * 渠道配置本体在 im_config sms.channels，由 im-push 消费；验证码限流策略在 im-auth 配置。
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
  { label: '已受理', value: 'ACCEPTED' },
  { label: '已发出', value: 'SENT' },
  { label: '重试中', value: 'FAILED' },
  { label: '失败', value: 'DEAD' },
  { label: '已过期', value: 'EXPIRED' }
]
const CHANNEL_OPTIONS = [
  { label: '阿里云', value: 'aliyun' },
  { label: '腾讯云', value: 'tencent' },
  { label: 'Twilio', value: 'twilio' },
  { label: 'Vonage', value: 'vonage' },
  { label: '通用 HTTP 网关', value: 'generic-http' },
  { label: 'Console', value: 'console' }
]

const recordsConfig: ImAdminPageConfig = {
  title: '发送记录',
  description: '',
  tabs: [
    {
      key: 'records',
      label: '发送记录',
      filters: [
        { key: 'phone', label: '手机号' },
        { key: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS },
        { key: 'channel', label: '渠道', type: 'select', options: CHANNEL_OPTIONS },
        { key: 'scene', label: '场景' },
        { key: 'taskId', label: '任务ID' }
      ],
      columns: [
        { prop: 'phoneMasked', label: '手机号', width: 140 },
        { prop: 'scene', label: '场景', width: 90 },
        { prop: 'lane', label: '泳道', type: 'enum', map: SMS_LANE, width: 90 },
        { prop: 'channel', label: '渠道', type: 'tag', width: 110 },
        { prop: 'status', label: '状态', type: 'enum', map: SMS_SEND_STATUS, width: 100 },
        { prop: 'attempts', label: '尝试', width: 70 },
        { prop: 'errorCode', label: '错误码', width: 110 },
        { prop: 'errorMsg', label: '错误详情' },
        { prop: 'acceptedAt', label: '受理时间', type: 'datetime', width: 170 },
        { prop: 'sentAt', label: '发出时间', type: 'datetime', width: 170 },
        { prop: 'taskId', label: '任务ID', width: 280 }
      ],
      loader: imAdminApi.sms.records
    }
  ]
}

const templatesConfig: ImAdminPageConfig = {
  title: '短信模板',
  description: '',
  tabs: [
    buildTemplateTab('SMS', {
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
