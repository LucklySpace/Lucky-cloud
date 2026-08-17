import type { AdminQuery, AdminRecord } from '@/api'
import type { EnumMap } from '@/views/im/im-field-maps'

export interface SelectOption {
  label: string
  value: string | number | boolean
}

export interface FilterField {
  key: string
  label: string
  type?: 'input' | 'select'
  options?: SelectOption[]
}

export interface ColumnDef {
  prop: string
  label: string
  width?: number
  type?: 'text' | 'datetime' | 'bytes' | 'tag' | 'enum' | 'user'
  map?: EnumMap
  /** @deprecated Use type='tag' or type='enum'. */
  tag?: boolean
}

export interface FormField {
  prop: string
  label: string
  type?: 'input' | 'number' | 'textarea' | 'select' | 'remote-select' | 'tag-list' | 'datetime' | 'switch' | 'cron' | 'risk-conditions'
  required?: boolean
  placeholder?: string
  options?: SelectOption[]
  optionLoader?: (keyword?: string) => Promise<SelectOption[]>
  disabledOnEdit?: boolean
  default?: unknown
  min?: number
  max?: number
  span?: 12 | 24
}

export interface FormConfig {
  idProp?: string
  fields: FormField[]
  save: (payload: AdminRecord) => Promise<unknown>
  creatable?: boolean
  createLabel?: string
}

export interface RowAction {
  key: string
  label: string
  confirm?: string
  form?: FormField[]
  formTitle?: string
  prefill?: (row: AdminRecord) => AdminRecord
  visible?: (row: AdminRecord) => boolean
  handler: (row: AdminRecord, payload?: AdminRecord) => Promise<unknown>
}

export interface MediaConfig {
  image?: boolean
  cardView?: boolean
  download?: boolean
  url?: (row: AdminRecord) => string
  name?: (row: AdminRecord) => string
}

export interface TabConfig {
  key: string
  label: string
  filters: FilterField[]
  columns: ColumnDef[]
  loader: (query: AdminQuery) => Promise<unknown>
  form?: FormConfig
  removeHandler?: (row: AdminRecord) => Promise<unknown>
  batchRemoveHandler?: (rows: AdminRecord[]) => Promise<unknown>
  detailLoader?: (row: AdminRecord) => Promise<AdminRecord>
  rowActions?: RowAction[]
  media?: MediaConfig
}

export interface ImAdminPageConfig {
  title: string
  description: string
  tabs: TabConfig[]
}
