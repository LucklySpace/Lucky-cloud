<!--
  列表底部分页：与后端 AdminPage(pageNum / pageSize) 对齐，翻页与改每页条数行为统一。
-->
<template>
  <div class="admin-table-footer" :class="`admin-table-footer--${justify}`">
    <el-pagination
      :current-page="pageNum"
      :page-size="pageSize"
      :page-sizes="pageSizes"
      :total="total"
      :layout="layout"
      :background="background"
      :size="small ? 'small' : 'default'"
      @current-change="emit('page-change', $event)"
      @size-change="emit('size-change', $event)"
    />
  </div>
</template>

<script setup lang="ts">
import { PAGE_SIZE_OPTIONS } from '@/constants/pagination'

withDefaults(
  defineProps<{
    pageNum: number
    pageSize: number
    total: number
    pageSizes?: number[]
    layout?: string
    justify?: 'start' | 'center' | 'end' | 'between'
    small?: boolean
    background?: boolean
  }>(),
  {
    pageSizes: () => [...PAGE_SIZE_OPTIONS],
    layout: 'total, sizes, prev, pager, next, jumper',
    justify: 'end',
    small: false,
    background: true
  }
)

const emit = defineEmits<{
  'page-change': [page: number]
  'size-change': [size: number]
}>()
</script>

<style scoped>
.admin-table-footer {
  min-width: 0;
}

.admin-table-footer--start {
  justify-content: flex-start;
}

.admin-table-footer--center {
  justify-content: center;
}

.admin-table-footer--end {
  justify-content: flex-end;
}

.admin-table-footer--between {
  justify-content: space-between;
}

.admin-table-footer :deep(.el-pagination) {
  min-width: 0;
  max-width: 100%;
  flex-wrap: wrap;
  row-gap: 8px;
}

@media (max-width: 768px) {
  .admin-table-footer {
    justify-content: center;
    margin-top: 12px;
  }

  .admin-table-footer :deep(.el-pagination__total),
  .admin-table-footer :deep(.el-pagination__sizes),
  .admin-table-footer :deep(.el-pagination__jump) {
    display: none;
  }
}
</style>
