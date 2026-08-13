<template>
  <div class="sms-manage">
    <SmsStatsPanel />
    <ImAdminDataView :config="config" />
  </div>
</template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import SmsStatsPanel from './components/SmsStatsPanel.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { SMS_LANE, SMS_SEND_STATUS } from './im-field-maps'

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
  { label: 'Console', value: 'console' }
]

const config: ImAdminPageConfig = {
  title: '短信管理',
  description: '短信发送记录与投递状态。手机号仅存哈希+脱敏，验证码不落库；渠道/限流配置见「IM 配置」。',
  tabs: [
    {
      key: 'records',
      label: '发送记录',
      filters: [
        { key: 'phone', label: '手机号' },
        { key: 'status', label: '状态', type: 'select', options: STATUS_OPTIONS },
        { key: 'channel', label: '渠道', type: 'select', options: CHANNEL_OPTIONS },
        { key: 'taskId', label: '任务ID' }
      ],
      columns: [
        { prop: 'phoneMasked', label: '手机号', width: 140 },
        { prop: 'scene', label: '场景', width: 90 },
        { prop: 'lane', label: '泳道', type: 'enum', map: SMS_LANE, width: 90 },
        { prop: 'channel', label: '渠道', type: 'tag', width: 100 },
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
</script>

<style scoped>
.sms-manage { display: flex; flex-direction: column; }
</style>
