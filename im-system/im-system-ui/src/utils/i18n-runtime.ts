import { mergeAppLocaleMessages, ensureAppLocaleMessages } from '@/i18n'
import { i18nAdminApi } from '@/api/modules/system'
import type { AppLocale } from '@/config/app'
import { useAuthStore } from '@/stores/auth'
import { storageKeys } from '@/utils/storage'

/**
 * 运行时国际化文案加载器。
 *
 * 负责从后端拉取指定语言、指定模块的翻译文案，并做两件事：
 * 1. 将文案合并进 i18n 实例（让页面立即生效）。
 * 2. 把文案缓存到 localStorage，下次进入时先合并缓存（秒开），再按 TTL 决定是否静默刷新。
 *
 * 缓存按「语言 + 模块 + 用户」隔离，避免不同用户文案串数据。
 */

/** 正在进行中的加载任务，用于同一 key 的请求去重，避免并发重复请求。 */
const loadingLocales = new Map<string, Promise<void>>()

/** 缓存有效期：10 分钟内直接用缓存，不发起请求。 */
const CACHE_TTL_MS = 10 * 60 * 1000

/** localStorage 中最多保留的缓存条数，超出则按时间淘汰最旧的。 */
const MAX_CACHE_ENTRIES = 80

/** 单条缓存的内容。 */
interface RuntimeMessageCacheEntry {
  locale: AppLocale
  moduleKey: string
  userId: string
  version: string
  gray: boolean
  cachedAt: number
  messages: Record<string, string>
}

/** localStorage 中存储的缓存整体结构。 */
interface RuntimeMessageCache {
  entries: Record<string, RuntimeMessageCacheEntry>
}

/**
 * 加载运行时国际化文案。
 *
 * 流程：
 * 1. 确保该语言的本地静态文案已加载（作为兜底）。
 * 2. 优先合并 localStorage 缓存——让页面先渲染出来（秒开体验）。
 * 3. 若缓存仍在 TTL 有效期内且未强制刷新，直接返回，不再请求后端。
 * 4. 否则发请求拉取最新文案，合并并写入缓存；并发请求做去重。
 *
 * @param locale   目标语言
 * @param modules  需要加载的模块列表（不传表示全部模块）
 * @param options  force=true 时绕过 TTL，强制拉取最新文案
 */
export async function loadRuntimeMessages(locale: AppLocale, modules?: string[], options?: { force?: boolean }) {
  // 1. 确保本地静态文案已就绪，作为运行时文案缺失时的兜底
  await ensureAppLocaleMessages(locale)

  // 将模块数组归一化为稳定的缓存 key（排序后拼接，不传则用 '*' 代表全部）
  const moduleKey = modules?.slice().sort().join(',') || '*'
  const cacheKey = runtimeCacheKey(locale, moduleKey)
  const cached = readRuntimeCache().entries[cacheKey]

  // 2. 命中缓存：先把缓存文案合并进去，让页面立即显示翻译
  if (cached) {
    mergeAppLocaleMessages(locale, cached.messages || {})
    // 缓存未过期且未强制刷新，直接返回，不再请求后端
    if (!options?.force && Date.now() - cached.cachedAt < CACHE_TTL_MS) {
      return Promise.resolve()
    }
  }

  // 3. 请求去重：若已有相同 key 的请求在进行中，复用该 Promise
  const existing = loadingLocales.get(cacheKey)
  if (existing) {
    return existing
  }

  // 4. 发起后端请求拉取最新文案
  const task = i18nAdminApi
    .runtime(locale, modules)
    .then((runtime) => {
      const messages = runtime.messages || {}
      // 合并到 i18n 实例，使新文案立即生效
      mergeAppLocaleMessages(locale, messages)
      // 写入缓存（包含版本、灰度标记、用户隔离信息）
      writeRuntimeCache(cacheKey, {
        locale,
        moduleKey,
        ...runtimeCacheScope(),
        version: runtime.version || '',
        gray: !!runtime.gray,
        cachedAt: Date.now(),
        messages
      })
    })
    .catch(() => {
      // 请求失败时：若之前没有缓存兜底，则合并空对象（清掉可能残留的脏数据）
      if (!cached) {
        mergeAppLocaleMessages(locale, {})
      }
      // 若已有缓存，则保留缓存不动，不影响页面展示
    })
    .finally(() => {
      // 无论成功失败，都清理进行中标记，允许后续重新请求
      loadingLocales.delete(cacheKey)
    })

  // 登记进行中的任务，供并发请求去重
  loadingLocales.set(cacheKey, task)
  return task
}

/**
 * 生成缓存 key：按「语言:模块:用户」隔离。
 */
function runtimeCacheKey(locale: AppLocale, moduleKey: string) {
  const scope = runtimeCacheScope()
  return `${locale}:${moduleKey}:${scope.userId}`
}

/**
 * 获取当前请求的隔离范围（用户 ID）。
 * 从 authStore 读取登录信息，缺失时用 '0' 占位，保证 key 始终合法。
 */
function runtimeCacheScope() {
  const authStore = useAuthStore()
  return {
    userId: authStore.profile.userId == null ? '0' : String(authStore.profile.userId)
  }
}

/**
 * 从 localStorage 读取缓存。
 * 解析失败或结构异常时返回空缓存，保证不会因脏数据导致崩溃。
 */
function readRuntimeCache(): RuntimeMessageCache {
  try {
    const raw = window.localStorage.getItem(storageKeys.i18nRuntime)
    if (!raw) {
      return { entries: {} }
    }
    const parsed = JSON.parse(raw) as RuntimeMessageCache
    return parsed && parsed.entries ? parsed : { entries: {} }
  } catch {
    return { entries: {} }
  }
}

/**
 * 写入缓存条目。
 * 写入后按 cachedAt 倒序排列，仅保留最新的 MAX_CACHE_ENTRIES 条，
 * 防止 localStorage 无限膨胀。
 */
function writeRuntimeCache(key: string, entry: RuntimeMessageCacheEntry) {
  const cache = readRuntimeCache()
  cache.entries[key] = entry
  const entries = Object.entries(cache.entries)
    .sort((a, b) => b[1].cachedAt - a[1].cachedAt)
    .slice(0, MAX_CACHE_ENTRIES)
  window.localStorage.setItem(storageKeys.i18nRuntime, JSON.stringify({ entries: Object.fromEntries(entries) }))
}
