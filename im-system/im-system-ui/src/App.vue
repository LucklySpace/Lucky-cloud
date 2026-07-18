<template>
  <el-config-provider :locale="elementLocale" size="default">
    <RouterView />
  </el-config-provider>
</template>

<script setup lang="ts">
import { watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useElementPlusLocale } from '@/composables/useElementPlusLocale'
import { ensureAppLocaleMessages, setAppLocale } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import { useAppStore } from '@/stores/app'
import { loadRuntimeMessages } from '@/utils/i18n-runtime'
import { applyThemeMode } from '@/utils/theme'

const appStore = useAppStore()
const authStore = useAuthStore()
const { locale } = useI18n()
const { elementLocale } = useElementPlusLocale()

watch(
  () => appStore.locale,
  (next) => {
    void (async () => {
      await ensureAppLocaleMessages(next)
      setAppLocale(next)
      locale.value = next
      document.documentElement.lang = next
      await loadRuntimeMessages(next)
    })()
  },
  { immediate: true }
)

watch(
  () => [authStore.token, appStore.locale],
  ([token]) => {
    if (token) {
      void loadRuntimeMessages(appStore.locale)
    }
  }
)

watch(
  () => appStore.themeMode,
  (mode) => {
    applyThemeMode(mode)
  },
  { immediate: true }
)
</script>
