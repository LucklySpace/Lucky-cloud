/** 后端统一响应结构 */
export interface ApiResponse<T> {
  success: boolean
  code: string
  message: string
  data: T
  traceId?: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  pageNum: number
  pageSize: number
}

export interface PageQuery {
  keyword?: string
  status?: number
  pageNum?: number
  pageSize?: number
}
