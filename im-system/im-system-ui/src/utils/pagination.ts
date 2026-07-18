import type { PageQuery, PageResult } from '@/types/common'
import { PAGE_DEFAULTS } from '@/constants/pagination'

/**
 * 后端分页响应的宽松形态：兼容 MyBatis-Plus Page（current / size / records）
 * 与自定义 PageResult（pageNum / pageSize / list）两种字段命名。
 */
export interface RawPageResult<T> {
  records?: T[]
  list?: T[]
  total?: number
  pageNum?: number
  pageSize?: number
  current?: number
  size?: number
}

/** 归一化分页参数（与后端 AdminPage.current()/size() 兜底口径一致） */
export function normalizePageQuery(pageNum?: number, pageSize?: number): PageQuery {
  const pn = pageNum == null || pageNum < 1 ? PAGE_DEFAULTS.pageNum : Math.floor(pageNum)
  const ps =
    pageSize == null || pageSize < 1
      ? PAGE_DEFAULTS.pageSize
      : Math.min(Math.floor(pageSize), PAGE_DEFAULTS.maxPageSize)
  return { pageNum: pn, pageSize: ps }
}

/** 组装 GET 查询参数：分页字段 + 过滤条件（忽略 null / undefined / 空字符串） */
export function buildPageRequestParams<T extends Record<string, unknown>>(
  query: T,
  pagination: PageQuery
): T & PageQuery {
  const merged = {
    ...query,
    pageNum: pagination.pageNum,
    pageSize: pagination.pageSize
  } as T & PageQuery

  const params = { ...merged } as Record<string, unknown>
  for (const key of Object.keys(params)) {
    const value = params[key]
    if (value === undefined || value === null) {
      delete params[key]
    } else if (typeof value === 'string' && value.trim() === '') {
      delete params[key]
    }
  }
  return params as T & PageQuery
}

/** 归一化分页响应（兼容 list / records、pageNum / current、pageSize / size 字段） */
export function normalizePageResult<T>(
  raw: RawPageResult<T> | null | undefined,
  fallback: PageQuery
): PageResult<T> {
  const page = normalizePageQuery(
    raw?.pageNum ?? raw?.current ?? fallback.pageNum,
    raw?.pageSize ?? raw?.size ?? fallback.pageSize
  )
  const records: T[] = raw?.records ?? raw?.list ?? []
  return {
    records,
    list: records,
    total: Number(raw?.total ?? 0),
    pageNum: page.pageNum,
    pageSize: page.pageSize
  }
}
