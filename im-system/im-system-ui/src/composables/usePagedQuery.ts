import { reactive, ref } from "vue";
import type { PageQuery, PageResult } from "@/types/common";
import { PAGE_DEFAULTS } from "@/constants/pagination";
import {
  buildPageRequestParams,
  normalizePageQuery,
  normalizePageResult,
} from "@/utils/pagination";
import type { RawPageResult } from "@/utils/pagination";

interface PaginationState extends PageQuery {
  total: number;
}

/**
 * 通用分页查询：统一 pageNum、pageSize、list、total。
 */
export function usePagedQuery<T, P extends Record<string, unknown>>(
  loader: (params: P & PageQuery) => Promise<RawPageResult<T>>,
  initialQuery: P,
  options?: { defaultPageSize?: number },
) {
  const initialQuerySnapshot = { ...initialQuery };
  const loading = ref(false);
  const rows = ref<T[]>([]);
  const query = reactive({ ...initialQuerySnapshot }) as P;
  const defaultPageQuery = normalizePageQuery(
    PAGE_DEFAULTS.pageNum,
    options?.defaultPageSize ?? PAGE_DEFAULTS.pageSize,
  );
  const pagination = reactive<PaginationState>({
    pageNum: defaultPageQuery.pageNum,
    pageSize: defaultPageQuery.pageSize,
    total: 0,
  });

  function syncPagination(response: PageResult<T>) {
    pagination.total = response.total;
    pagination.pageNum = response.pageNum;
    pagination.pageSize = response.pageSize;
  }

  async function fetchData() {
    loading.value = true;
    try {
      let pageQuery = normalizePageQuery(
        pagination.pageNum,
        pagination.pageSize,
      );
      for (;;) {
        const params = buildPageRequestParams(query, pageQuery);
        const response = normalizePageResult(
          await loader(params),
          pageQuery,
        );

        rows.value = response.list;
        syncPagination(response);

        // 删除最后一页数据后，当前页可能超出范围，这里自动回退到最后一个有效页。
        const maxPage = Math.max(
          1,
          Math.ceil(pagination.total / pagination.pageSize) || 1,
        );
        if (pagination.pageNum <= maxPage) {
          break;
        }
        pagination.pageNum = maxPage;
        pageQuery = normalizePageQuery(pagination.pageNum, pagination.pageSize);
      }
    } finally {
      loading.value = false;
    }
  }

  function resetQuery() {
    Object.assign(query, initialQuerySnapshot);
    pagination.pageNum = PAGE_DEFAULTS.pageNum;
    void fetchData();
  }

  /** 翻页（el-pagination current-change） */
  function onPageChange(page: number) {
    pagination.pageNum = page;
    void fetchData();
  }

  /** 改每页条数（el-pagination size-change，重置到第 1 页） */
  function onPageSizeChange(size: number) {
    pagination.pageSize = size;
    pagination.pageNum = PAGE_DEFAULTS.pageNum;
    void fetchData();
  }

  return {
    loading,
    rows,
    query,
    pagination,
    fetchData,
    resetQuery,
    onPageChange,
    onPageSizeChange,
  };
}
