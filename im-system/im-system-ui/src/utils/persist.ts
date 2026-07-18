/**
 * 带过期能力的 LocalStorage 封装。
 * pinia-plugin-persistedstate 默认只负责“存/取”，
 * 这里补一层 TTL 能力，解决旧缓存长期污染新版本状态的问题。
 */
export interface PersistEnvelope<T> {
  expiresAt: number
  value: T
}

export function createExpirableStorage(ttlMs: number): Storage {
  return {
    getItem(key: string) {
      const raw = window.localStorage.getItem(key)
      if (!raw) {
        return null
      }
      try {
        const parsed = JSON.parse(raw) as PersistEnvelope<unknown>
        if (parsed.expiresAt < Date.now()) {
          window.localStorage.removeItem(key)
          return null
        }
        return JSON.stringify(parsed.value)
      } catch (error) {
        window.localStorage.removeItem(key)
        return null
      }
    },
    setItem(key: string, value: string) {
      const envelope: PersistEnvelope<unknown> = {
        expiresAt: Date.now() + ttlMs,
        value: JSON.parse(value)
      }
      window.localStorage.setItem(key, JSON.stringify(envelope))
    },
    removeItem(key: string) {
      window.localStorage.removeItem(key)
    },
    clear() {
      window.localStorage.clear()
    },
    key(index: number) {
      return window.localStorage.key(index)
    },
    get length() {
      return window.localStorage.length
    }
  }
}
