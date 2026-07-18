<template>
  <AuthPageBackdrop :background-style="loginPageStyle">
    <el-card class="auth-glass-card" shadow="never">
      <img v-if="branding?.logoUrl" class="login-logo" :src="branding.logoUrl" alt="logo" />
      <h1 class="login-title">{{ branding?.productName || t('page.login.title') }}</h1>
      <p class="login-desc">{{ branding?.slogan || t('page.login.description') }}</p>
      <el-alert v-if="reasonMessage" class="login-alert" :title="reasonMessage" type="warning" show-icon :closable="false" />
      <el-form label-position="top" @submit.prevent="onSubmit" name="login">
        <el-form-item :label="t('page.login.email')">
          <el-input v-model="form.email" type="email" autocomplete="username" />
        </el-form-item>
        <el-form-item :label="t('page.login.password')">
          <el-input v-model="form.password" type="password" show-password autocomplete="current-password" />
        </el-form-item>
      <el-button type="primary" class="login-btn" :loading="loading" native-type="submit">
        {{ t('page.login.submit') }}
      </el-button>
      </el-form>
    </el-card>
    <p v-if="branding?.copyright" class="login-copyright">{{ branding.copyright }}</p>
  </AuthPageBackdrop>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AuthPageBackdrop from '@/components/auth/AuthPageBackdrop.vue'
import { DASHBOARD_ROUTE_NAME } from '@/router/routes'
import { useAuthStore } from '@/stores/auth'
import { useAppStore } from '@/stores/app'
import { isAccountDisabledMessage } from '@/utils/auth-session'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const appStore = useAppStore()
const loading = ref(false)

const branding = computed(() => appStore.branding)
const loginPageStyle = computed(() =>
  branding.value?.loginBgUrl
    ? { backgroundImage: `url(${branding.value.loginBgUrl})` }
    : undefined
)

const reasonMessage = computed(() => {
  if (route.query.reason === 'account_disabled') {
    return t('page.login.accountDisabled')
  }
  if (route.query.reason === 'session_expired') {
    return t('page.login.sessionExpired')
  }
  return ''
})

const form = reactive({
  email: '',
  password: ''
})

async function onSubmit() {
  loading.value = true
  try {
    await authStore.login(form.email.trim(), form.password)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    await router.replace(redirect || { name: DASHBOARD_ROUTE_NAME })
    ElMessage.success(t('page.login.success'))
  } catch (error: unknown) {
    const message = error instanceof Error ? error.message : t('page.login.failed')
    if (isAccountDisabledMessage(message)) {
      await router.replace({ name: 'Login', query: { reason: 'account_disabled' } })
      return
    }
    ElMessage.error(message)
  } finally {
    loading.value = false
  }
}
</script>

<style lang="scss" scoped>
.login-logo {
  display: block;
  height: 44px;
  margin: 0 auto 12px;
  object-fit: contain;
}

.login-copyright {
  margin-top: 16px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.login-title {
  margin: 0 0 8px;
  font-size: 1.5rem;
  font-weight: 600;
  color: var(--app-text);
}

.login-desc {
  margin: 0 0 24px;
  color: var(--el-text-color-secondary);
  font-size: 0.9rem;
}

.login-alert {
  margin-bottom: 16px;
}

.login-btn {
  width: 100%;
  margin-top: 8px;
}

</style>
