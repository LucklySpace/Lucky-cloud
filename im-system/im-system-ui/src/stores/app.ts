import { defineStore } from 'pinia'
import { appConfig, type AppLocale } from '@/config/app'
import { persistPresets } from '@/plugins/persist'
import { applyThemeMode, applyBranding, runThemeTransition, type ThemeMode } from '@/utils/theme'
import { storageKeys } from '@/utils/storage'

export interface AppBranding {
  productName?: string
  slogan?: string
  logoUrl?: string
  loginBgUrl?: string
  copyright?: string
  primaryColor?: string
}

export const useAppStore = defineStore('app', {
  state: () => ({
    locale: appConfig.defaultLocale as AppLocale,
    sidebarCollapsed: false,
    themeMode: 'light' as ThemeMode,
    pageTransition: 'fade-slide',
    branding: null as AppBranding | null
  }),
  actions: {
    setLocale(locale: AppLocale) {
      this.locale = locale
    },
    toggleSidebar() {
      this.sidebarCollapsed = !this.sidebarCollapsed
    },
    setThemeMode(mode: ThemeMode, event?: MouseEvent) {
      runThemeTransition(() => {
        this.themeMode = mode
        applyThemeMode(mode)
      }, event)
    },
    /** 应用管理台品牌（主题色 + 标题），并存入 store 供布局/登录页读取。 */
    setBranding(branding: AppBranding | null) {
      this.branding = branding
      applyBranding(branding)
    }
  },
  persist: {
    key: storageKeys.app,
    ...persistPresets.ui,
    serializer: {
      serialize: JSON.stringify,
      deserialize: JSON.parse
    }
  }
})
