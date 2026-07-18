/** 与后端 AdminPage 契约对齐：默认 pageSize=20、硬上限 500（AdminPage.MAX_PAGE_SIZE）。 */
export const PAGE_DEFAULTS = {
  pageNum: 1,
  pageSize: 20,
  maxPageSize: 500
} as const

/** 分页每页条数下拉可选项（与硬上限解耦，保持后台常用档位）。 */
export const PAGE_SIZE_OPTIONS = [10, 20, 50, 100] as const
