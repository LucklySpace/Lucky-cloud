import { request, secureRequest } from '@/utils/http'
import type { DictionaryItem, DictionaryItemSave, DictionaryType, DictionaryTypeSave } from './types'

const BASE_URL = '/api/v1/system/dictionaries'

export const dictionaryApi = {
  types(params?: { keyword?: string; status?: number }) {
    return request<DictionaryType[]>({ url: `${BASE_URL}/types`, method: 'get', params })
  },
  createType(data: DictionaryTypeSave) {
    return secureRequest<DictionaryType>({ url: `${BASE_URL}/types`, method: 'post', data })
  },
  updateType(data: DictionaryTypeSave & { id: number }) {
    return secureRequest<DictionaryType>({ url: `${BASE_URL}/types`, method: 'put', data })
  },
  removeType(id: number) {
    return request<boolean>({ url: `${BASE_URL}/types/${id}`, method: 'delete' })
  },
  items(params: { typeId: number; keyword?: string; status?: number }) {
    return request<DictionaryItem[]>({ url: `${BASE_URL}/items`, method: 'get', params })
  },
  createItem(data: DictionaryItemSave) {
    return secureRequest<DictionaryItem>({ url: `${BASE_URL}/items`, method: 'post', data })
  },
  updateItem(data: DictionaryItemSave & { id: number }) {
    return secureRequest<DictionaryItem>({ url: `${BASE_URL}/items`, method: 'put', data })
  },
  removeItem(id: number) {
    return request<boolean>({ url: `${BASE_URL}/items/${id}`, method: 'delete' })
  }
}
