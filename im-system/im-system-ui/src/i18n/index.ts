import { createI18n } from 'vue-i18n'
import zhCN from './locales/zh-CN'
import { appConfig, type AppLocale } from '@/config/app'

export type MessageSchema = typeof zhCN
type MessageTree = Record<string, unknown>

const localeModuleLoaders: Partial<Record<AppLocale, () => Promise<{ default: MessageTree }>>> = {
  'en-US': () => import('./locales/en-US')
}

const staticMessages: Partial<Record<AppLocale, MessageTree>> = {
  'zh-CN': zhCN
}

const loadedStaticLocales = new Set<AppLocale>(['zh-CN'])
const loadingStaticLocales = new Map<AppLocale, Promise<void>>()

export const i18n = createI18n<[MessageSchema], AppLocale>({
  legacy: false,
  locale: appConfig.defaultLocale,
  fallbackLocale: 'zh-CN',
  messages: {
    'zh-CN': zhCN
  }
})

/** 按需加载静态语言包（默认仅打包 zh-CN，切换英文时再拉 en-US chunk）。 */
export async function ensureAppLocaleMessages(locale: AppLocale) {
  if (loadedStaticLocales.has(locale)) {
    return
  }
  const loader = localeModuleLoaders[locale]
  if (!loader) {
    return
  }
  const pending = loadingStaticLocales.get(locale)
  if (pending) {
    await pending
    return
  }
  const task = loader()
    .then((mod) => {
      staticMessages[locale] = mod.default
      i18n.global.setLocaleMessage(locale, mod.default as MessageSchema)
      loadedStaticLocales.add(locale)
    })
    .finally(() => {
      loadingStaticLocales.delete(locale)
    })
  loadingStaticLocales.set(locale, task)
  await task
}

export function setAppLocale(locale: AppLocale) {
  ;(i18n.global.locale as unknown as { value: AppLocale }).value = locale
}

export function mergeAppLocaleMessages(locale: AppLocale, flatMessages: Record<string, string>) {
  const base = staticMessages[locale] ?? staticMessages['zh-CN'] ?? zhCN
  const merged = deepMerge(cloneMessageTree(base), inflateMessages(flatMessages))
  i18n.global.setLocaleMessage(locale, merged as MessageSchema)
}

function inflateMessages(flatMessages: Record<string, string>) {
  const root: MessageTree = {}
  Object.entries(flatMessages).forEach(([key, value]) => {
    const segments = key.split('.').filter(Boolean)
    if (segments.length === 0) {
      return
    }
    let cursor = root
    segments.slice(0, -1).forEach((segment) => {
      const next = cursor[segment]
      if (!next || typeof next !== 'object' || Array.isArray(next)) {
        cursor[segment] = {}
      }
      cursor = cursor[segment] as MessageTree
    })
    cursor[segments[segments.length - 1]] = value
  })
  return root
}

function deepMerge(base: MessageTree, override: MessageTree) {
  Object.entries(override).forEach(([key, value]) => {
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      const baseValue = base[key]
      base[key] = deepMerge(
        baseValue && typeof baseValue === 'object' && !Array.isArray(baseValue) ? (baseValue as MessageTree) : {},
        value as MessageTree
      )
      return
    }
    base[key] = value
  })
  return base
}

function cloneMessageTree(tree: MessageTree) {
  return JSON.parse(JSON.stringify(tree)) as MessageTree
}
