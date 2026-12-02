<template>
  <el-dialog v-model="visible" :title="title" width="640px" destroy-on-close @closed="reset">
    <el-form ref="formRef" :model="form" label-width="96px" size="default">
      <el-form-item label="渠道">
        <el-radio-group v-model="form.channel" :disabled="!!lockChannel">
          <el-radio-button v-for="c in CHANNELS" :key="c" :value="c">{{ c }}</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="模板" prop="templateCode" :rules="[{ required: true, message: '请选择模板' }]">
        <el-select v-model="form.templateCode" filterable placeholder="选择通知模板" style="width: 100%" @change="onTemplateChange">
          <el-option v-for="code in templateCodes" :key="code" :label="code" :value="code" />
        </el-select>
      </el-form-item>
      <el-form-item label="语言">
        <el-select v-model="form.locale" style="width: 200px">
          <el-option v-for="l in locales" :key="l" :label="l" :value="l" />
        </el-select>
      </el-form-item>

      <el-form-item v-if="form.channel === 'SMS'" label="手机号" prop="phone" :rules="[{ required: true, message: '请输入手机号' }]">
        <el-input v-model="form.phone" placeholder="13800138000 或 +8613800138000" />
      </el-form-item>
      <el-form-item v-else-if="form.channel === 'EMAIL'" label="邮箱" prop="email" :rules="[{ required: true, message: '请输入邮箱' }]">
        <el-input v-model="form.email" placeholder="user@example.com" />
      </el-form-item>
      <el-form-item v-else label="用户ID" prop="userId" :rules="[{ required: true, message: '请输入用户 ID' }]">
        <el-input v-model="form.userId" placeholder="收件用户 ID（PUSH 走其已注册设备，INBOX 落站内信）" />
      </el-form-item>

      <el-form-item label="模板变量">
        <div class="var-rows">
          <div v-for="(row, index) in vars" :key="index" class="var-row">
            <el-input v-model="row.key" placeholder="变量名，如 code" style="width: 180px" />
            <el-input v-model="row.value" placeholder="值" />
            <el-button link type="danger" @click="vars.splice(index, 1)">删除</el-button>
          </div>
          <el-button link type="primary" @click="vars.push({ key: '', value: '' })">+ 添加变量</el-button>
        </div>
      </el-form-item>

      <el-form-item label="预览">
        <div class="preview-box">
          <div class="preview-actions">
            <el-button size="small" :loading="previewing" @click="preview">渲染预览</el-button>
            <span v-if="previewResult" class="preview-meta">{{ previewResult.contentType }}</span>
          </div>
          <template v-if="previewResult">
            <div v-if="previewResult.title" class="preview-title">{{ previewResult.title }}</div>
            <div v-if="previewResult.contentType === 'HTML'" class="preview-body" v-html="previewResult.body"></div>
            <pre v-else class="preview-body">{{ previewResult.body }}</pre>
          </template>
          <p v-else class="preview-empty">按当前变量渲染库中文案（不经 im-push、不真发）</p>
        </div>
      </el-form-item>

      <el-alert v-if="sendResult" :type="sendResult.accepted ? 'success' : 'error'" :closable="false" show-icon class="send-result">
        <template #title>
          {{ sendResult.accepted ? '通知中心已受理' : '未受理' }}
          <span v-if="sendResult.duplicated">（幂等命中：同一请求已发过）</span>
        </template>
        {{ sendResult.message }}
      </el-alert>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button type="primary" :loading="sending" @click="send">真实发送</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import type { FormInstance } from 'element-plus'
import { ElMessage } from 'element-plus'
import { imAdminApi, type AdminRecord } from '@/api'
import type { NotifyChannel } from './notify-templates'

/**
 * 通知模板「预览 / 测试发送」弹层：SMS / EMAIL / PUSH / INBOX 共用。
 * 预览走 im-system 本地渲染（不经 im-push、不真发）；发送经 Dubbo 调 im-push 通知中心，走真实渠道。
 */
const CHANNELS: NotifyChannel[] = ['SMS', 'EMAIL', 'PUSH', 'INBOX']

const props = defineProps<{
  modelValue: boolean
  /** 固定渠道（页面级入口）；不传则可切换。 */
  lockChannel?: NotifyChannel
  /** 预填模板（行操作入口）。 */
  templateCode?: string
  locale?: string
}>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})
const title = computed(() => `测试发送 · ${form.channel}`)

const formRef = ref<FormInstance>()
const form = reactive({
  channel: (props.lockChannel || 'SMS') as NotifyChannel,
  templateCode: '',
  locale: 'zh-CN',
  phone: '',
  email: '',
  userId: ''
})
const vars = ref<Array<{ key: string; value: string }>>([])
const templates = ref<Array<{ key: string; templateCode: string; locale: string; variables?: string }>>([])
/** 模板按 code 去重（同 code 多语言由「语言」下拉选择）。 */
const templateCodes = computed(() => Array.from(new Set(templates.value.map((t) => t.templateCode))))
const locales = computed(() => {
  const set = new Set(templates.value.filter((t) => t.templateCode === form.templateCode).map((t) => t.locale))
  return set.size ? Array.from(set) : ['zh-CN', 'en-US']
})
const previewing = ref(false)
const previewResult = ref<{ title?: string; body?: string; contentType?: string } | null>(null)
const sending = ref(false)
const sendResult = ref<{ accepted: boolean; duplicated: boolean; message: string } | null>(null)

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return
    form.channel = props.lockChannel || form.channel
    form.templateCode = props.templateCode || ''
    form.locale = props.locale || 'zh-CN'
    await loadTemplates()
    if (form.templateCode) prefillVars()
  }
)
watch(() => form.channel, () => { form.templateCode = ''; vars.value = []; previewResult.value = null; loadTemplates() })

async function loadTemplates() {
  const res = (await imAdminApi.push.templates({ pageNum: 1, pageSize: 200, channel: form.channel })) as {
    records?: AdminRecord[]
    list?: AdminRecord[]
  }
  const rows = (res.records || res.list || []) as AdminRecord[]
  templates.value = rows.map((r) => ({
    key: `${r.templateCode}-${r.locale}`,
    templateCode: String(r.templateCode),
    locale: String(r.locale),
    variables: r.variables ? String(r.variables) : undefined
  }))
}

function onTemplateChange() {
  if (!locales.value.includes(form.locale)) form.locale = locales.value[0]
  prefillVars()
  previewResult.value = null
}

/** 按模板声明的变量清单（JSON 数组）预置变量行，减少手输。 */
function prefillVars() {
  const tpl = templates.value.find((t) => t.templateCode === form.templateCode && t.locale === form.locale)
    || templates.value.find((t) => t.templateCode === form.templateCode)
  const declared: string[] = []
  try {
    const parsed = tpl?.variables ? JSON.parse(tpl.variables) : []
    if (Array.isArray(parsed)) parsed.forEach((v) => typeof v === 'string' && declared.push(v))
  } catch { /* 变量清单非法 JSON 时按空处理 */ }
  vars.value = declared.map((key) => ({ key, value: key === 'code' ? '123456' : key === 'minutes' ? '5' : '' }))
}

function variables(): Record<string, string> {
  const out: Record<string, string> = {}
  vars.value.forEach((v) => { if (v.key.trim()) out[v.key.trim()] = v.value })
  return out
}

async function preview() {
  if (!form.templateCode) return ElMessage.warning('请先选择模板')
  previewing.value = true
  try {
    previewResult.value = (await imAdminApi.push.templatePreview({
      templateCode: form.templateCode, channel: form.channel, locale: form.locale, variables: variables()
    })) as { title?: string; body?: string; contentType?: string }
  } finally {
    previewing.value = false
  }
}

async function send() {
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok) return
  sending.value = true
  sendResult.value = null
  try {
    sendResult.value = (await imAdminApi.push.templateTestSend({
      templateCode: form.templateCode,
      channel: form.channel,
      locale: form.locale,
      phone: form.channel === 'SMS' ? form.phone : undefined,
      email: form.channel === 'EMAIL' ? form.email : undefined,
      userId: form.channel === 'PUSH' || form.channel === 'INBOX' ? form.userId : undefined,
      variables: variables()
    })) as { accepted: boolean; duplicated: boolean; message: string }
  } finally {
    sending.value = false
  }
}

function reset() {
  previewResult.value = null
  sendResult.value = null
}
</script>

<style scoped>
.var-rows { display: flex; flex-direction: column; gap: 6px; width: 100%; }
.var-row { display: flex; gap: 8px; align-items: center; }
.preview-box { width: 100%; border: 1px solid var(--el-border-color-lighter); border-radius: 6px; padding: 8px 12px; background: var(--el-fill-color-lighter); }
.preview-actions { display: flex; align-items: center; gap: 10px; margin-bottom: 6px; }
.preview-meta { font-size: 12px; color: var(--el-text-color-secondary); }
.preview-title { font-weight: 600; margin-bottom: 4px; }
.preview-body { margin: 0; white-space: pre-wrap; word-break: break-all; font-family: inherit; }
.preview-empty { margin: 0; font-size: 12px; color: var(--el-text-color-secondary); }
.send-result { margin-top: 4px; }
</style>
