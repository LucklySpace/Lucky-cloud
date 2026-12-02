<template>
  <div class="channel-config" v-loading="loading">
    <section class="status-card">
      <div class="status-head">
        <h4>im-push 生效状态</h4>
        <el-button size="small" circle :icon="Refresh" @click="load" />
      </div>
      <template v-if="view?.statusAvailable && view.status">
        <div class="status-row">
          <span>渠道</span>
          <el-tag :type="view.status.ready ? 'success' : 'info'" size="small">{{ view.status.ready ? '可用' : view.status.enabled ? '已启用但配置不全' : '未启用' }}</el-tag>
          <span>SMTP</span><b>{{ view.status.host || '-' }}:{{ view.status.port ?? '-' }}</b>
          <span>{{ view.status.ssl ? 'SMTPS' : 'STARTTLS' }}</span>
          <span>发件人</span><b>{{ view.status.from || '-' }}</b>
          <span>用户名</span><b>{{ view.status.username || '-' }}</b>
          <span>密码</span><b>{{ view.status.passwordSet ? '已配置' : '未配置' }}</b>
        </div>
      </template>
      <el-alert v-else type="warning" :closable="false" show-icon title="im-push 不可达，无法读取实时状态；下方配置仍可保存，im-push 上线后 30s 内生效" />
    </section>

    <el-form :model="form" label-width="110px" size="default" class="config-form">
      <el-form-item label="启用">
        <el-switch v-model="form.enabled" />
        <span class="hint">留空/关闭 = 沿用 im-push yml；这里的字段逐项覆盖 yml 同名字段。</span>
      </el-form-item>
      <el-row :gutter="12">
        <el-col :span="10"><el-form-item label="SMTP 主机"><el-input v-model="form.host" placeholder="smtp.example.com" /></el-form-item></el-col>
        <el-col :span="6"><el-form-item label="端口"><el-input-number v-model="form.port" :min="1" :max="65535" controls-position="right" style="width: 100%" /></el-form-item></el-col>
        <el-col :span="8"><el-form-item label="加密"><el-radio-group v-model="form.ssl"><el-radio-button :value="false">STARTTLS(587)</el-radio-button><el-radio-button :value="true">SSL(465)</el-radio-button></el-radio-group></el-form-item></el-col>
        <el-col :span="10"><el-form-item label="用户名"><el-input v-model="form.username" placeholder="留空 = 免鉴权中继" /></el-form-item></el-col>
        <el-col :span="14"><el-form-item label="密码"><el-input v-model="form.password" type="password" show-password placeholder="留空保持不变" /></el-form-item></el-col>
        <el-col :span="24"><el-form-item label="发件人"><el-input v-model="form.from" placeholder="Lucky <noreply@example.com>" /></el-form-item></el-col>
      </el-row>
      <div class="form-actions">
        <el-button type="primary" :loading="saving" @click="save">保存并发布</el-button>
        <el-button @click="load">重置</el-button>
        <el-button @click="$emit('test-send')">测试发送</el-button>
        <span class="hint">保存即写入 im_config notify.email 并发布快照，im-push 30s 内生效；先保存再测试发送。</span>
      </div>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { imAdminApi, type AdminRecord } from '@/api'

interface EmailStatus { enabled: boolean; ready: boolean; host?: string; port?: number; ssl: boolean; from?: string; username?: string; passwordSet: boolean }
interface View { config: Record<string, unknown>; status: EmailStatus | null; statusAvailable: boolean }

defineEmits<{ 'test-send': [] }>()
const loading = ref(false)
const saving = ref(false)
const view = ref<View | null>(null)
const form = reactive({ enabled: false, host: '', port: 587 as number | null, ssl: false, username: '', password: '', from: '' })

async function load() {
  loading.value = true
  try {
    const res = (await imAdminApi.email.channel()) as unknown as View
    view.value = res
    const c = res.config || {}
    form.enabled = !!c.enabled
    form.host = (c.host as string) || ''
    form.port = (c.port as number) ?? 587
    form.ssl = !!c.ssl
    form.username = (c.username as string) || ''
    form.password = (c.password as string) || ''
    form.from = (c.from as string) || ''
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    view.value = (await imAdminApi.email.channelSave({
      enabled: form.enabled,
      host: form.host.trim() || null,
      port: form.port,
      ssl: form.ssl,
      username: form.username.trim() || null,
      password: form.password || null,
      from: form.from.trim() || null
    } as AdminRecord)) as unknown as View
    ElMessage.success('已保存并发布，im-push 30s 内生效')
    await load()
  } finally {
    saving.value = false
  }
}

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
.hint { font-size: 12px; color: var(--el-text-color-secondary); margin-left: 8px; }
.form-actions { display: flex; align-items: center; gap: 10px; margin-left: 110px; }
</style>
