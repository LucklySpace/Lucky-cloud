import type { PageQuery } from '@/types/api'

/** 下拉/关联选择等场景拉取全量（后端单页上限 200） */
export const LIST_ALL_PAGE_SIZE = 200

export type PagedRecords<T> = {
  records?: T[]
  list?: T[]
}

export function listPageParams(params?: Partial<PageQuery>): PageQuery {
  return {
    pageNum: 1,
    pageSize: LIST_ALL_PAGE_SIZE,
    ...params
  }
}

export function extractRecords<T>(page: PagedRecords<T>): T[] {
  return page.list ?? page.records ?? []
}

export async function fetchAllRecords<T>(
  pageLoader: (params: PageQuery) => Promise<PagedRecords<T>>,
  params?: Partial<PageQuery>
): Promise<T[]> {
  const page = await pageLoader(listPageParams(params))
  return extractRecords(page)
}
