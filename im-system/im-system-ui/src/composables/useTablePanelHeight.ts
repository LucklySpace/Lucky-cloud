import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'

const TABLE_MIN_HEIGHT = 160

/**
 * 根据表格容器实际高度，为 el-table 提供可滚动高度。
 */
export function useTablePanelHeight() {
  const panelRef = ref<HTMLElement | null>(null)
  const tableHeight = ref(TABLE_MIN_HEIGHT)
  let observer: ResizeObserver | null = null

  function updateHeight() {
    const el = panelRef.value
    if (!el) {
      return
    }
    const height = Math.floor(el.getBoundingClientRect().height)
    tableHeight.value = height > 0 ? height : TABLE_MIN_HEIGHT
  }

  onMounted(async () => {
    await nextTick()
    updateHeight()
    observer = new ResizeObserver(() => updateHeight())
    if (panelRef.value) {
      observer.observe(panelRef.value)
    }
    window.addEventListener('resize', updateHeight)
  })

  onBeforeUnmount(() => {
    observer?.disconnect()
    window.removeEventListener('resize', updateHeight)
  })

  return { panelRef, tableHeight, updateHeight }
}
