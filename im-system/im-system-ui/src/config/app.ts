export const SUPPORTED_LOCALES = [
  'zh-CN',
  'en-US',
  'fr-FR',
  'ko-KR',
  'ja-JP',
  'es-ES',
  'it-IT',
  'de-DE'
] as const

export type AppLocale = (typeof SUPPORTED_LOCALES)[number]

export const LOCALE_OPTIONS: Array<{ value: AppLocale; labelKey: string }> = [
  { value: 'zh-CN', labelKey: 'app.localeZh' },
  { value: 'en-US', labelKey: 'app.localeEn' }
]

const localeAliases: Record<string, AppLocale> = {
  zh: 'zh-CN',
  'zh-cn': 'zh-CN',
  'zh-hans': 'zh-CN',
  en: 'en-US',
  'en-us': 'en-US'
}

export function resolveAppLocale(locale?: string | null): AppLocale | undefined {
  if (!locale) return undefined
  const normalized = locale.toLowerCase()
  if (normalized in localeAliases) {
    return localeAliases[normalized]
  }
  const language = normalized.split('-')[0]
  return localeAliases[language]
}

function resolveBrowserLocale(): AppLocale {
  if (typeof navigator === 'undefined') {
    return 'zh-CN'
  }
  for (const locale of navigator.languages || [navigator.language]) {
    const matched = resolveAppLocale(locale)
    if (matched) {
      return matched
    }
  }
  return 'zh-CN'
}

function resolveDefaultLocale(configured?: string): AppLocale {
  if (!configured || configured.toLowerCase() === 'auto') {
    return resolveBrowserLocale()
  }
  return resolveAppLocale(configured) || resolveBrowserLocale()
}

function isWeakSecret(secret: string): boolean {
  const normalized = secret.trim().toLowerCase()
  return (
    normalized.length < 32 ||
    normalized.includes('change-in-production') ||
    normalized === 'changeme' ||
    normalized === 'change_me' ||
    normalized === 'default' ||
    normalized === 'placeholder'
  )
}

/**
 * 前端运行时配置统一出口。
 * 这样做的目的，是避免在业务代码中到处直接读取 import.meta.env，
 * 便于后续做测试替换、运行时兜底和配置审计。
 */
export const appConfig = {
  title: import.meta.env.VITE_APP_TITLE || 'IM System Console',
  /** 开发默认走同源 + Vite proxy；生产由 .env.production 注入网关地址 */
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL ?? '',
  /** OSS 对象访问基址（指向 MinIO/S3 公网读地址或网关路径），用于图片预览与文件下载 */
  ossBaseUrl: import.meta.env.VITE_OSS_BASE_URL || '',
  /** 图片上传端点（im-oss 媒体上传，经网关），用于表情等图片上传；空则用 apiBaseUrl + /api/media/image/upload */
  ossUploadUrl: import.meta.env.VITE_OSS_UPLOAD_URL || '',
  httpTimeout: Number(import.meta.env.VITE_HTTP_TIMEOUT || 20000),
  enableMockAuth: String(import.meta.env.VITE_APP_ENABLE_MOCK_AUTH).toLowerCase() === 'true',
  defaultLocale: resolveDefaultLocale(import.meta.env.VITE_APP_DEFAULT_LOCALE),
  routeBase: import.meta.env.VITE_APP_ROUTE_BASE || '/',
  /** 接口签名开关，需与网关 api-sign.enabled 同步 */
  apiSignEnabled: String(import.meta.env.VITE_API_SIGN_ENABLED).toLowerCase() === 'true',
  /** 接口签名密钥，需与网关 api-sign.secret 一致 */
  apiSignSecret: import.meta.env.VITE_API_SIGN_SECRET || '',
  /** 接口签名密钥 ID，需与网关 api-sign.active-kid 一致 */
  apiSignKeyId: import.meta.env.VITE_API_SIGN_KEY_ID || 'v1'
}

if (import.meta.env.PROD) {
  if (appConfig.enableMockAuth) {
    throw new Error('生产构建禁止启用 VITE_APP_ENABLE_MOCK_AUTH')
  }
  if (appConfig.apiSignEnabled && isWeakSecret(appConfig.apiSignSecret)) {
    throw new Error('生产构建开启接口签名时必须配置强 VITE_API_SIGN_SECRET')
  }
}
