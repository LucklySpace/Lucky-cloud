import type { ApiResponse } from '@/types/api'
import { i18n } from '@/i18n'

export function unwrapApiResponse<T>(payload: ApiResponse<T> | T): T {
  if (payload && typeof payload === 'object' && 'success' in payload && 'data' in payload) {
    const response = payload as ApiResponse<T>
    if (!response.success) {
      throw new Error(response.message || i18n.global.t('common.requestFailed'))
    }
    return response.data as T
  }
  return payload as T
}
