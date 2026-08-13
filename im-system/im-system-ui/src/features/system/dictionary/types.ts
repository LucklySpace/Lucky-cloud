export interface DictionaryType {
  id: number
  code: string
  name: string
  description?: string
  status: number
  builtIn: number
  createdAt?: string
  updatedAt?: string
}

export interface DictionaryTypeSave {
  id?: number
  code: string
  name: string
  description?: string
  status: number
}

export interface DictionaryItem {
  id: number
  typeId: number
  label: string
  value: string
  description?: string
  tagType?: string
  sortOrder: number
  defaultItem: number
  status: number
  createdAt?: string
  updatedAt?: string
}

export interface DictionaryItemSave {
  id?: number
  typeId: number
  label: string
  value: string
  description?: string
  tagType?: string
  sortOrder: number
  defaultItem: number
  status: number
}
