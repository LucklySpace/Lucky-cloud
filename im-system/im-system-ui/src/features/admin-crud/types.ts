import type { AdminRecord, LookupOption } from '@/api'
import type { EnumMap } from '@/views/im/im-field-maps'

export type CrudRecord = AdminRecord

export interface CrudColumn {
  prop: string
  label: string
  width?: number
  type?: 'text' | 'datetime' | 'bytes' | 'enum' | 'image' | 'switch' | 'user'
  map?: EnumMap
  toggle?: (row: CrudRecord, value: boolean) => Promise<unknown>
}

export interface CrudFormField {
  prop: string
  label: string
  type?: 'input' | 'number' | 'textarea' | 'select' | 'remote-select' | 'datetime' | 'switch' | 'image' | 'cron'
  required?: boolean
  options?: Array<{ label: string; value: string | number | boolean }>
  optionLoader?: (keyword?: string) => Promise<LookupOption[]>
  placeholder?: string
  default?: string | number | boolean
  disabledOnEdit?: boolean
  hideOnCreate?: boolean
  min?: number
  max?: number
}

export interface CrudForm {
  idProp?: string
  fields: CrudFormField[]
  save: (payload: CrudRecord) => Promise<unknown>
  creatable?: boolean
  editable?: boolean
  createLabel?: string
}

export interface CrudRowAction {
  key: string
  label: string
  confirm?: string
  success?: boolean
  reload?: boolean
  handler: (row: CrudRecord) => Promise<unknown>
}
