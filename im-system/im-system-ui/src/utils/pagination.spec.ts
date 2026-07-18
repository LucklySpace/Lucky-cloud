import { describe, expect, it } from 'vitest'
import { PAGE_DEFAULTS } from '@/constants/pagination'
import {
  buildPageRequestParams,
  normalizePageQuery,
  normalizePageResult
} from '@/utils/pagination'

describe('normalizePageQuery', () => {
  it('回退到默认值（非法/缺省入参）', () => {
    expect(normalizePageQuery()).toEqual({ pageNum: 1, pageSize: PAGE_DEFAULTS.pageSize })
    expect(normalizePageQuery(0, 0)).toEqual({ pageNum: 1, pageSize: PAGE_DEFAULTS.pageSize })
    expect(normalizePageQuery(-5, -5)).toEqual({ pageNum: 1, pageSize: PAGE_DEFAULTS.pageSize })
  })

  it('向下取整并按硬上限裁剪 pageSize', () => {
    expect(normalizePageQuery(2.9, 50.7)).toEqual({ pageNum: 2, pageSize: 50 })
    expect(normalizePageQuery(3, 9999)).toEqual({ pageNum: 3, pageSize: PAGE_DEFAULTS.maxPageSize })
  })
})

describe('buildPageRequestParams', () => {
  it('输出后端契约字段 pageNum / pageSize', () => {
    const params = buildPageRequestParams({ keyword: 'a' }, { pageNum: 2, pageSize: 20 })
    expect(params).toMatchObject({ pageNum: 2, pageSize: 20, keyword: 'a' })
    expect('pageNo' in params).toBe(false)
  })

  it('剔除 null / undefined / 空字符串过滤条件', () => {
    const params = buildPageRequestParams(
      { keyword: '', status: undefined as unknown as number, groupId: null as unknown as number, ok: 1 },
      { pageNum: 1, pageSize: 20 }
    ) as Record<string, unknown>
    expect(params).toEqual({ pageNum: 1, pageSize: 20, ok: 1 })
  })
})

describe('normalizePageResult', () => {
  const fallback = { pageNum: 3, pageSize: 20 }

  it('兼容自定义 PageResult（records / pageNum / pageSize）', () => {
    const result = normalizePageResult({ records: [1, 2], total: 2, pageNum: 3, pageSize: 20 }, fallback)
    expect(result).toMatchObject({ records: [1, 2], list: [1, 2], total: 2, pageNum: 3, pageSize: 20 })
  })

  it('兼容 MyBatis-Plus Page（records / current / size）', () => {
    const result = normalizePageResult({ records: ['x'], total: 1, current: 4, size: 50 }, fallback)
    expect(result).toMatchObject({ records: ['x'], total: 1, pageNum: 4, pageSize: 50 })
  })

  it('兼容 list 字段并对空响应兜底', () => {
    expect(normalizePageResult({ list: ['y'], total: 1 }, fallback).records).toEqual(['y'])
    expect(normalizePageResult(null, fallback)).toMatchObject({ records: [], total: 0, pageNum: 3 })
  })
})
