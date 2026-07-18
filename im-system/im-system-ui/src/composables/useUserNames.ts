import { reactive } from 'vue'
import { imAdminApi } from '@/api'

/**
 * 用户 id→用户名 的全局缓存 + 批量解析。
 * 表格里散落的用户 id 列统一走这里：收集未知 id、合批请求、命中后响应式回填，避免每个单元格各发一次请求。
 */

// id(string) -> 用户名（空串表示后端查无此用户，占位以避免反复请求）
const cache = reactive(new Map<string, string>())
// 已请求过（含在途），不再重复入队
const requested = new Set<string>()
let queue = new Set<string>()
let timer: ReturnType<typeof setTimeout> | undefined

async function flush() {
  timer = undefined
  const ids = Array.from(queue)
  queue = new Set()
  if (!ids.length) return
  try {
    const options = await imAdminApi.user.names(ids)
    const seen = new Set<string>()
    for (const opt of options || []) {
      const key = String(opt.value)
      cache.set(key, opt.label)
      seen.add(key)
    }
    // 后端未返回的 id：占位空串，避免下次再查
    for (const id of ids) if (!seen.has(id)) cache.set(id, '')
  } catch {
    // 失败允许后续重试
    for (const id of ids) requested.delete(id)
  }
}

export function useUserNames() {
  function ensure(ids: Array<string | number | null | undefined>) {
    for (const raw of ids) {
      if (raw === null || raw === undefined || raw === '') continue
      const id = String(raw)
      if (requested.has(id)) continue
      requested.add(id)
      queue.add(id)
    }
    if (queue.size && !timer) {
      timer = setTimeout(flush, 30)
    }
  }

  function nameOf(id: string | number | null | undefined): string {
    if (id === null || id === undefined || id === '') return ''
    return cache.get(String(id)) ?? ''
  }

  /** 展示文案：有名字→「名字（id）」，否则回退纯 id。 */
  function label(id: string | number | null | undefined): string {
    if (id === null || id === undefined || id === '') return '-'
    const name = nameOf(id)
    return name ? `${name}（${id}）` : String(id)
  }

  return { ensure, nameOf, label }
}
