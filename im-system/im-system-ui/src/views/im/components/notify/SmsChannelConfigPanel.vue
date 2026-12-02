<template>
  <div class="channel-config" v-loading="loading">
    <!-- 实时生效状态（来自 im-push；不可达时降级提示，配置读写不受影响） -->
    <section class="status-card">
      <div class="status-head">
        <h4>im-push 生效状态</h4>
        <el-button size="small" circle :icon="Refresh" @click="load" />
      </div>
      <template v-if="view?.statusAvailable && view.status">
        <div class="status-row">
          <span>渠道总开关</span>
          <el-tag :type="view.status.enabled ? 'success' : 'info'" size="small">{{ view.status.enabled ? '已启用' : '未启用' }}</el-tag>
          <span class="hint">总开关由 im-push 部署配置控制（lucky.im.notify.sms.enabled）</span>
        </div>
        <div class="status-row">
          <span>默认国家码</span><b>{{ view.status.defaultCountryCode }}</b>
          <span>国内链</span><b>{{ (view.status.domesticRoute || []).join(' → ') || '-' }}</b>
          <span>国际链</span><b>{{ (view.status.internationalRoute || []).join(' → ') || '-' }}</b>
          <span>outbox 积压</span><b>{{ view.status.outboxPending }}</b>
        </div>
        <div class="status-row providers">
          <span>服务商</span>
          <el-tag
            v-for="p in view.status.providers"
            :key="p.name"
            size="small"
            :type="p.configured ? 'success' : 'info'"
            effect="plain"
          >
            {{ p.name }} · {{ p.configured ? '凭证齐全' : '未配置' }}
          </el-tag>
        </div>
      </template>
      <el-alert v-else type="warning" :closable="false" show-icon title="im-push 不可达，无法读取实时状态；下方配置仍可保存，im-push 上线后 30s 内生效" />
    </section>

    <el-form :model="form" label-width="120px" size="default" class="config-form">
      <el-divider content-position="left">路由</el-divider>
      <el-form-item label="默认国家码">
        <el-input v-model="form.defaultCountryCode" placeholder="86（裸号按此补 +国家码；留空走 im-push yml）" style="width: 320px" />
      </el-form-item>
      <el-form-item label="国内链">
        <el-select v-model="form.routes.domestic" multiple placeholder="按顺序选择服务商（按序故障转移）" style="width: 100%">
          <el-option v-for="p in routeProviders" :key="p" :label="p" :value="p" />
        </el-select>
      </el-form-item>
      <el-form-item label="国际链">
        <el-select v-model="form.routes.international" multiple placeholder="按顺序选择服务商（按序故障转移）" style="width: 100%">
          <el-option v-for="p in routeProviders" :key="p" :label="p" :value="p" />
        </el-select>
      </el-form-item>
      <p class="form-hint">链上未配置凭证的服务商自动跳过；console 只在真实服务商全不可用且显式开启时兜底，不能进链。密钥字段留空 = 沿用已存值。</p>

      <el-divider content-position="left">阿里云（国内 · 厂商模板）</el-divider>
      <el-row :gutter="12">
        <el-col :span="8"><el-form-item label="AccessKeyId"><el-input v-model="form.aliyun.accessKeyId" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="AccessKeySecret"><el-input v-model="form.aliyun.accessKeySecret" type="password" show-password placeholder="留空保持不变" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="签名"><el-input v-model="form.aliyun.signName" placeholder="Lucky" /></el-form-item></el-col>
      </el-row>
      <el-form-item label="模板映射">
        <TemplateMapEditor v-model="aliyunTemplates" value-label="阿里云模板 code" value-placeholder="SMS_123456" />
      </el-form-item>

      <el-divider content-position="left">腾讯云（国内 · 厂商模板）</el-divider>
      <el-row :gutter="12">
        <el-col :span="8"><el-form-item label="SecretId"><el-input v-model="form.tencent.secretId" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="SecretKey"><el-input v-model="form.tencent.secretKey" type="password" show-password placeholder="留空保持不变" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="SdkAppId"><el-input v-model="form.tencent.sdkAppId" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="签名"><el-input v-model="form.tencent.signName" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="地域"><el-input v-model="form.tencent.region" placeholder="ap-guangzhou" /></el-form-item></el-col>
      </el-row>
      <el-form-item label="模板映射">
        <TemplateMapEditor v-model="tencentTemplates" value-label="腾讯云模板 ID" value-placeholder="123456" with-params />
      </el-form-item>

      <el-divider content-position="left">Twilio（国际 · 发渲染正文）</el-divider>
      <el-row :gutter="12">
        <el-col :span="8"><el-form-item label="Account SID"><el-input v-model="form.twilio.accountSid" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="Auth Token"><el-input v-model="form.twilio.authToken" type="password" show-password placeholder="留空保持不变" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="From"><el-input v-model="form.twilio.from" placeholder="+15005550006" /></el-form-item></el-col>
      </el-row>

      <el-divider content-position="left">Vonage（国际 · 发渲染正文）</el-divider>
      <el-row :gutter="12">
        <el-col :span="8"><el-form-item label="API Key"><el-input v-model="form.vonage.apiKey" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="API Secret"><el-input v-model="form.vonage.apiSecret" type="password" show-password placeholder="留空保持不变" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="From"><el-input v-model="form.vonage.from" placeholder="Lucky" /></el-form-item></el-col>
      </el-row>

      <el-divider content-position="left">通用 HTTP 网关（自建 / 三方）</el-divider>
      <el-row :gutter="12">
        <el-col :span="8"><el-form-item label="Endpoint"><el-input v-model="form.genericHttp.endpoint" placeholder="https://sms-gw.example.com/send" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="API Key"><el-input v-model="form.genericHttp.apiKey" type="password" show-password placeholder="留空保持不变（Bearer）" /></el-form-item></el-col>
        <el-col :span="4"><el-form-item label="手机号字段"><el-input v-model="form.genericHttp.phoneField" placeholder="phone" /></el-form-item></el-col>
        <el-col :span="4"><el-form-item label="正文字段"><el-input v-model="form.genericHttp.textField" placeholder="text" /></el-form-item></el-col>
      </el-row>

      <el-divider content-position="left">Console（仅联调）</el-divider>
      <el-form-item label="开启">
        <el-switch v-model="form.console.enabled" />
        <span class="hint">开启后仅在真实服务商全不可用时把正文打到 im-push 日志；生产勿开。</span>
      </el-form-item>

      <div class="form-actions">
        <el-button type="primary" :loading="saving" @click="save">保存并发布</el-button>
        <el-button @click="load">重置</el-button>
        <span class="hint">保存即写入 im_config sms.channels 并发布快照，im-push 30s 内生效。</span>
      </div>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { imAdminApi, type AdminRecord } from '@/api'
import TemplateMapEditor from './TemplateMapEditor.vue'

/** 与后端 SmsChannelConfigDto.Config 同形（密钥 write-only：回显掩码，留空/掩码沿用）。 */
interface SmsStatus {
  enabled: boolean
  defaultCountryCode: string
  domesticRoute: string[]
  internationalRoute: string[]
  providers: Array<{ name: string; configured: boolean }>
  outboxPending: number
}
interface View {
  config: AdminRecord
  status: SmsStatus | null
  statusAvailable: boolean
  knownProviders: string[]
}
type TemplateRow = { code: string; value: string; params?: string }

const loading = ref(false)
const saving = ref(false)
const view = ref<View | null>(null)
const form = reactive({
  defaultCountryCode: '',
  routes: { domestic: [] as string[], international: [] as string[] },
  aliyun: { accessKeyId: '', accessKeySecret: '', signName: '' },
  tencent: { secretId: '', secretKey: '', sdkAppId: '', signName: '', region: '' },
  twilio: { accountSid: '', authToken: '', from: '' },
  vonage: { apiKey: '', apiSecret: '', from: '' },
  genericHttp: { endpoint: '', apiKey: '', phoneField: '', textField: '' },
  console: { enabled: false }
})
const aliyunTemplates = ref<TemplateRow[]>([])
const tencentTemplates = ref<TemplateRow[]>([])
const routeProviders = computed(() => (view.value?.knownProviders || []).filter((p) => p !== 'console'))

async function load() {
  loading.value = true
  try {
    const res = (await imAdminApi.sms.channels()) as unknown as View
    view.value = res
    const c = (res.config || {}) as Record<string, any>
    form.defaultCountryCode = c.defaultCountryCode || ''
    form.routes.domestic = c.routes?.domestic || []
    form.routes.international = c.routes?.international || []
    Object.assign(form.aliyun, { accessKeyId: '', accessKeySecret: '', signName: '' }, pick(c.aliyun, ['accessKeyId', 'accessKeySecret', 'signName']))
    Object.assign(form.tencent, { secretId: '', secretKey: '', sdkAppId: '', signName: '', region: '' }, pick(c.tencent, ['secretId', 'secretKey', 'sdkAppId', 'signName', 'region']))
    Object.assign(form.twilio, { accountSid: '', authToken: '', from: '' }, pick(c.twilio, ['accountSid', 'authToken', 'from']))
    Object.assign(form.vonage, { apiKey: '', apiSecret: '', from: '' }, pick(c.vonage, ['apiKey', 'apiSecret', 'from']))
    Object.assign(form.genericHttp, { endpoint: '', apiKey: '', phoneField: '', textField: '' }, pick(c.genericHttp, ['endpoint', 'apiKey', 'phoneField', 'textField']))
    form.console.enabled = !!c.console?.enabled
    aliyunTemplates.value = Object.entries((c.aliyun?.templates || {}) as Record<string, string>).map(([code, value]) => ({ code, value }))
    tencentTemplates.value = Object.entries((c.tencent?.templates || {}) as Record<string, { id: string; params?: string[] }>).map(
      ([code, t]) => ({ code, value: t?.id || '', params: (t?.params || []).join(',') })
    )
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    const payload = {
      defaultCountryCode: blankToNull(form.defaultCountryCode),
      routes: { domestic: form.routes.domestic, international: form.routes.international },
      aliyun: section(form.aliyun, { templates: toMap(aliyunTemplates.value) }),
      tencent: section(form.tencent, { templates: toTencentMap(tencentTemplates.value) }),
      twilio: section(form.twilio),
      vonage: section(form.vonage),
      genericHttp: section(form.genericHttp),
      console: { enabled: form.console.enabled }
    }
    view.value = (await imAdminApi.sms.channelsSave(payload as AdminRecord)) as unknown as View
    ElMessage.success('已保存并发布，im-push 30s 内生效')
    await load()
  } finally {
    saving.value = false
  }
}

/** 段内全部为空（且无模板映射）→ 不下发该段（= 不覆盖 im-push yml）。 */
function section(obj: Record<string, string>, extra: Record<string, unknown> = {}) {
  const cleaned: Record<string, unknown> = {}
  Object.entries(obj).forEach(([k, v]) => { if (v && v.trim()) cleaned[k] = v.trim() })
  Object.entries(extra).forEach(([k, v]) => { if (v && Object.keys(v as object).length) cleaned[k] = v })
  return Object.keys(cleaned).length ? cleaned : null
}
function toMap(rows: TemplateRow[]) {
  const out: Record<string, string> = {}
  rows.forEach((r) => { if (r.code.trim() && r.value.trim()) out[r.code.trim()] = r.value.trim() })
  return out
}
function toTencentMap(rows: TemplateRow[]) {
  const out: Record<string, { id: string; params: string[] }> = {}
  rows.forEach((r) => {
    if (r.code.trim() && r.value.trim()) {
      out[r.code.trim()] = { id: r.value.trim(), params: (r.params || '').split(',').map((s) => s.trim()).filter(Boolean) }
    }
  })
  return out
}
function pick(src: Record<string, unknown> | undefined, keys: string[]) {
  const out: Record<string, string> = {}
  keys.forEach((k) => { if (src && src[k] != null) out[k] = String(src[k]) })
  return out
}
function blankToNull(v: string) { return v && v.trim() ? v.trim() : null }

onMounted(load)
defineExpose({ reload: load })
</script>

<style scoped>
.channel-config { display: flex; flex-direction: column; gap: 14px; }
.status-card { border: 1px solid var(--el-border-color-lighter); border-radius: 8px; padding: 12px 16px; background: var(--el-fill-color-lighter); display: flex; flex-direction: column; gap: 8px; }
.status-head { display: flex; align-items: center; justify-content: space-between; }
.status-head h4 { margin: 0; font-size: 14px; }
.status-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 14px; font-size: 13px; color: var(--el-text-color-regular); }
.status-row b { color: var(--el-text-color-primary); font-weight: 600; }
.status-row.providers { gap: 6px; }
.hint { font-size: 12px; color: var(--el-text-color-secondary); margin-left: 8px; }
.form-hint { margin: -6px 0 6px 120px; font-size: 12px; color: var(--el-text-color-secondary); }
.form-actions { display: flex; align-items: center; gap: 10px; margin-left: 120px; }
</style>
