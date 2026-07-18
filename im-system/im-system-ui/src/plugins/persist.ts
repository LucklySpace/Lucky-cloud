import type { PersistedStateFactoryOptions } from 'pinia-plugin-persistedstate'
import { createExpirableStorage } from '@/utils/persist'

/**
 * 统一定义各类状态的持久化时长：
 * - UI 偏好类缓存时间可以长一点
 * - 登录态需要更保守，防止浏览器长时间保留旧 token
 */
export const persistPresets = {
  ui: {
    storage: createExpirableStorage(1000 * 60 * 60 * 24 * 30)
  },
  auth: {
    storage: createExpirableStorage(1000 * 60 * 60 * 12)
  }
} satisfies Record<string, Pick<PersistedStateFactoryOptions, 'storage'>>
