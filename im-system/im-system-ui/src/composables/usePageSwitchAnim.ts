import { computed, ref, watch, type Ref } from 'vue'
import { useAppStore } from '@/stores/app'

export function usePageSwitchAnim(activeTabKey: Ref<string>) {
  const appStore = useAppStore()
  const pageSwitchSeq = ref(0)
  const skipPageSwitchAnim = ref(true)

  const pageTransitionName = computed(() => appStore.pageTransition || 'fade-slide')

  const pageSwitchClass = computed(() => {
    if (skipPageSwitchAnim.value) {
      return 'admin-page-switch-wrap--idle'
    }
    return `admin-page-switch-wrap--${pageTransitionName.value} admin-page-switch-wrap--seq-${pageSwitchSeq.value}`
  })

  watch(
    activeTabKey,
    () => {
      if (skipPageSwitchAnim.value) {
        skipPageSwitchAnim.value = false
        return
      }
      pageSwitchSeq.value += 1
    },
    { immediate: true }
  )

  return { pageSwitchClass }
}
