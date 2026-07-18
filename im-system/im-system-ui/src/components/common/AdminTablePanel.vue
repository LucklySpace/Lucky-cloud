<template>
  <div
    ref="panelRef"
    class="admin-table-panel"
    :class="{
      'admin-table-panel--fill': fill,
      'admin-table-panel--card': card,
      'admin-table-panel--compact': compact
    }"
  >
    <el-table
      v-bind="$attrs"
      :height="fill ? tableHeight : undefined"
      :table-layout="tableLayout"
      :show-overflow-tooltip="showOverflowTooltip"
      :scrollbar-always-on="scrollbarAlwaysOn"
    >
      <slot />
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { useTablePanelHeight } from '@/composables/useTablePanelHeight'

defineOptions({ inheritAttrs: false })

withDefaults(
  defineProps<{
    /** 为 true 时占满列表页剩余高度并在表格内滚动 */
    fill?: boolean
    /** 表格自身作为卡片使用；列表页优先用 AdminTableSection 包裹 */
    card?: boolean
    /** 弹窗/分栏中的紧凑密度 */
    compact?: boolean
    /** 默认固定布局，避免长内容把列撑乱 */
    tableLayout?: 'fixed' | 'auto'
    /** 默认所有普通单元格溢出省略并用 Element Tooltip 展示 */
    showOverflowTooltip?: boolean
    /** 横向溢出时始终保留滚动提示 */
    scrollbarAlwaysOn?: boolean
  }>(),
  {
    fill: true,
    card: false,
    compact: false,
    tableLayout: 'fixed',
    showOverflowTooltip: true,
    scrollbarAlwaysOn: true
  }
)

const { panelRef, tableHeight } = useTablePanelHeight()
</script>

<style lang="scss" scoped>
.admin-table-panel {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow: hidden;
}

.admin-table-panel--card {
  padding: 12px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--app-panel-bg);
}

.admin-table-panel--compact {
  font-size: 13px;
}

.admin-table-panel :deep(.el-table) {
  width: 100%;
  max-width: 100%;
}

.admin-table-panel :deep(.el-table__body),
.admin-table-panel :deep(.el-table__header) {
  min-width: 100%;
}

.admin-table-panel :deep(.el-table__inner-wrapper),
.admin-table-panel :deep(.el-table__body-wrapper),
.admin-table-panel :deep(.el-table__header-wrapper) {
  min-width: 0;
}

.admin-table-panel :deep(.el-table th.el-table__cell),
.admin-table-panel :deep(.el-table td.el-table__cell) {
  text-align: center;
}

.admin-table-panel :deep(.el-table th.el-table__cell > .cell),
.admin-table-panel :deep(.el-table td.el-table__cell > .cell) {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.admin-table-panel :deep(.el-table-fixed-column--right) {
  background-color: var(--el-bg-color);
}

.admin-table-panel :deep(.el-table__cell.is-right) {
  background-color: var(--el-bg-color);
}

.admin-table-panel :deep(.el-table__fixed-right-patch) {
  background-color: var(--el-bg-color);
}
</style>
