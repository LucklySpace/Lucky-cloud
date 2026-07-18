/** 分页请求（与后端 pageNum / pageSize 查询参数一致） */
export interface PageQuery {
  pageNum: number
  pageSize: number
}

/**
 * 分页响应（与后端 PageResult 一致，字段名为 records）。
 * list 由 normalizePageResult 填充，供表格直接使用。
 */
export interface PageResult<T> {
  records: T[]
  list: T[]
  total: number
  pageNum: number
  pageSize: number
}

export interface OptionItem {
  label: string
  value: string | number
}

export interface ApiErrorPayload {
  message?: string
  error?: string
  code?: string | number
}

export interface RouteMetaConfig {
  title: string
  icon?: string
  keepAlive?: boolean
  requiresAuth?: boolean
  permission?: string
  hidden?: boolean
}

export interface StatusEntity {
  id?: string | number
  status?: number
}
