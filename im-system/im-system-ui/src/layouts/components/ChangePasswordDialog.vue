<template>
  <el-dialog
    :model-value="visible"
    :title="t('layout.changePassword')"
    width="420px"
    @update:model-value="emit('update:visible', $event)"
    @closed="resetForm"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item :label="t('layout.oldPassword')" prop="oldPassword">
        <el-input v-model="form.oldPassword" type="password" show-password autocomplete="current-password" />
      </el-form-item>
      <el-form-item :label="t('layout.newPassword')" prop="newPassword">
        <el-input
          v-model="form.newPassword"
          type="password"
          show-password
          autocomplete="new-password"
          @blur="validateConfirmPassword"
        />
      </el-form-item>
      <el-form-item :label="t('layout.confirmPassword')" prop="confirmPassword">
        <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:visible', false)">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">{{ t('common.confirm') }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { authApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'
import { minLengthRule, requiredRule } from '@/utils/form-rules'
import { validateForm } from '@/utils/validate-form'

defineProps<{
  visible: boolean
}>()

const emit = defineEmits<{
  'update:visible': [value: boolean]
}>()

const { t } = useI18n()
const router = useRouter()
const authStore = useAuthStore()
const routeStore = useRouteStore()

const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const rules = computed<FormRules>(() => ({
  oldPassword: [requiredRule(t('layout.oldPassword'))],
  newPassword: [
    requiredRule(t('layout.newPassword')),
    minLengthRule(t('layout.newPassword'), 6)
  ],
  confirmPassword: [
    requiredRule(t('layout.confirmPassword')),
    {
      validator: (_rule, value, callback) => {
        if (value && value !== form.newPassword) {
          callback(new Error(t('validation.passwordMismatch')))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}))

function resetForm() {
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate()
}

function validateConfirmPassword() {
  if (form.confirmPassword) {
    void formRef.value?.validateField('confirmPassword')
  }
}

async function submit() {
  if (!(await validateForm(formRef.value))) {
    return
  }
  submitting.value = true
  try {
    await authApi.changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword,
      confirmPassword: form.confirmPassword
    })
    emit('update:visible', false)
    ElMessage.success(t('layout.changePasswordSuccess'))
    authStore.logout()
    routeStore.resetMenus(router)
    void router.replace({ name: 'Login', query: { reason: 'password_changed' } })
  } catch {
    // http interceptor handles error toast
  } finally {
    submitting.value = false
  }
}

defineExpose({ resetForm })
</script>
