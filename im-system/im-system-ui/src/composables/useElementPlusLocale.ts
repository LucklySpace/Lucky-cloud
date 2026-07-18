import { computed } from 'vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import en from 'element-plus/es/locale/lang/en'
import fr from 'element-plus/es/locale/lang/fr'
import ko from 'element-plus/es/locale/lang/ko'
import ja from 'element-plus/es/locale/lang/ja'
import es from 'element-plus/es/locale/lang/es'
import it from 'element-plus/es/locale/lang/it'
import de from 'element-plus/es/locale/lang/de'
import { useAppStore } from '@/stores/app'
import type { AppLocale } from '@/config/app'

const elementLocaleMap = {
  'zh-CN': zhCn,
  'en-US': en,
  'fr-FR': fr,
  'ko-KR': ko,
  'ja-JP': ja,
  'es-ES': es,
  'it-IT': it,
  'de-DE': de
} as const

export function useElementPlusLocale() {
  const appStore = useAppStore()

  const elementLocale = computed(() => elementLocaleMap[appStore.locale] || zhCn)

  function resolveElementLocale(locale: AppLocale) {
    return elementLocaleMap[locale] || zhCn
  }

  return { elementLocale, resolveElementLocale }
}
