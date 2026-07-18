import { createApp } from 'vue'
import { createPinia } from 'pinia'
import piniaPluginPersistedstate from 'pinia-plugin-persistedstate'
import App from './App.vue'
import router from './router'
import { ensureAppLocaleMessages, i18n } from './i18n'
import { useAppStore } from './stores/app'
import { loadRuntimeMessages } from './utils/i18n-runtime'
import { applyThemeMode, applyBranding } from './utils/theme'

import 'element-plus/dist/index.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import './assets/styles/index.scss'
import { registerDirectives } from './directives'

async function bootstrap() {
  const app = createApp(App)
  registerDirectives(app)
  const pinia = createPinia()
  pinia.use(piniaPluginPersistedstate)

  app.use(pinia)
  app.use(router)
  app.use(i18n)

  const appStore = useAppStore(pinia)
  await ensureAppLocaleMessages(appStore.locale)
  ;(i18n.global.locale as unknown as { value: string }).value = appStore.locale
  await loadRuntimeMessages(appStore.locale)
  applyThemeMode(appStore.themeMode)
  // 已持久化的品牌先即时上色，避免刷新闪烁。
  if (appStore.branding) applyBranding(appStore.branding)

  app.mount('#app')
}

void bootstrap()
