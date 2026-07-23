import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { MAX_VISITED_TABS, type VisitedTab } from '@/layouts/types'
import { translateTitle } from '@/utils/i18n-title'

export function useVisitedTabs() {
  const { t } = useI18n()
  const route = useRoute()
  const router = useRouter()

  const visitedTabs = ref<VisitedTab[]>([])
  const routerViewAlive = ref(true)
  const tabContextMenu = reactive({
    visible: false,
    left: 0,
    top: 0,
    tabFullPath: ''
  })

  const activeTabKey = computed(() => currentTabKey())
  const contextTabIndex = computed(() => visitedTabs.value.findIndex((item) => item.key === tabContextMenu.tabFullPath))
  const contextHasLeftTabs = computed(() => contextTabIndex.value > 0)
  const contextHasRightTabs = computed(() => contextTabIndex.value >= 0 && contextTabIndex.value < visitedTabs.value.length - 1)
  const showTabsBar = computed(() => visitedTabs.value.length > 0 && !route.meta?.hideTabs)

  watch(
    () => route.fullPath,
    () => {
      addVisitedTab()
    },
    { immediate: true }
  )

  function currentTabKey() {
    return typeof route.meta?.tabKey === 'string' && route.meta.tabKey
      ? route.meta.tabKey
      : route.fullPath
  }

  function pageTransitionKey(currentRoute = route) {
    return typeof currentRoute.meta?.tabKey === 'string' && currentRoute.meta.tabKey
      ? currentRoute.meta.tabKey
      : currentRoute.fullPath
  }

  function addVisitedTab() {
    if (!route.name || route.meta?.hidden) {
      return
    }
    const key = currentTabKey()
    const fullPath = route.fullPath
    const existing = visitedTabs.value.find((item) => item.key === key)
    if (existing) {
      existing.fullPath = fullPath
      existing.name = String(route.name)
      existing.path = route.path
      existing.title = String(route.meta?.title || existing.title || route.name)
      existing.titleKey = typeof route.meta?.titleKey === 'string' ? route.meta.titleKey : existing.titleKey
      return
    }
    visitedTabs.value.push({
      key,
      fullPath,
      name: String(route.name),
      path: route.path,
      title: String(route.meta?.title || route.name),
      titleKey: typeof route.meta?.titleKey === 'string' ? route.meta.titleKey : undefined
    })
    trimVisitedTabs(key)
  }

  function tabLabel(item: VisitedTab) {
    return translateTitle(t, item.titleKey, item.title || item.name)
  }

  function trimVisitedTabs(activeKey: string) {
    while (visitedTabs.value.length > MAX_VISITED_TABS) {
      const removableIndex = visitedTabs.value.findIndex((item) => item.key !== activeKey)
      if (removableIndex < 0) {
        break
      }
      visitedTabs.value.splice(removableIndex, 1)
    }
  }

  function onVisitedTabChange(name: string | number) {
    const next = visitedTabs.value.find((item) => item.key === String(name))
    if (next && next.fullPath !== route.fullPath) {
      void router.push(next.fullPath)
    }
  }

  function closeVisitedTab(name: string | number) {
    const key = String(name)
    if (visitedTabs.value.length <= 1) {
      return
    }
    const index = visitedTabs.value.findIndex((item) => item.key === key)
    if (index < 0) {
      return
    }
    const closingActive = key === activeTabKey.value
    visitedTabs.value.splice(index, 1)
    if (closingActive) {
      const next = visitedTabs.value[index] ?? visitedTabs.value[index - 1] ?? visitedTabs.value[0]
      if (next) {
        void router.push(next.fullPath)
      }
    }
  }

  function closeOtherTabsByPath(key: string) {
    const current = visitedTabs.value.find((item) => item.key === key)
    if (current) {
      visitedTabs.value = [current]
      if (route.fullPath !== current.fullPath) {
        void router.push(current.fullPath)
      }
    }
  }

  function closeLeftTabs(key = activeTabKey.value) {
    const index = visitedTabs.value.findIndex((item) => item.key === key)
    if (index > 0) {
      visitedTabs.value = visitedTabs.value.slice(index)
    }
  }

  function closeRightTabs(key = activeTabKey.value) {
    const index = visitedTabs.value.findIndex((item) => item.key === key)
    if (index >= 0 && index < visitedTabs.value.length - 1) {
      visitedTabs.value = visitedTabs.value.slice(0, index + 1)
    }
  }

  function closeAllTabsByPath(key: string) {
    const current = visitedTabs.value.find((item) => item.key === key)
    visitedTabs.value = current ? [current] : visitedTabs.value.slice(0, 1)
    const next = visitedTabs.value[0]
    if (next && next.fullPath !== route.fullPath) {
      void router.push(next.fullPath)
    }
  }

  async function reloadCurrentTab() {
    routerViewAlive.value = false
    await nextTick()
    routerViewAlive.value = true
  }

  function showTabContextMenu(event: MouseEvent, item: VisitedTab) {
    tabContextMenu.visible = true
    tabContextMenu.left = event.clientX
    tabContextMenu.top = event.clientY
    tabContextMenu.tabFullPath = item.key
  }

  function hideTabContextMenu() {
    tabContextMenu.visible = false
  }

  function runTabContextCommand(command: string) {
    const key = tabContextMenu.tabFullPath || activeTabKey.value
    const index = visitedTabs.value.findIndex((item) => item.key === key)
    if (command === 'reload') {
      const target = visitedTabs.value[index]
      if (target && target.fullPath !== route.fullPath) {
        void router.push(target.fullPath)
      } else {
        void reloadCurrentTab()
      }
    } else if (command === 'closeCurrent' && visitedTabs.value.length > 1) {
      closeVisitedTab(key)
    } else if (command === 'closeOthers' && visitedTabs.value.length > 1) {
      closeOtherTabsByPath(key)
    } else if (command === 'closeLeft' && index > 0) {
      closeLeftTabs(key)
    } else if (command === 'closeRight' && index >= 0 && index < visitedTabs.value.length - 1) {
      closeRightTabs(key)
    } else if (command === 'closeAll' && visitedTabs.value.length > 1) {
      closeAllTabsByPath(key)
    }
    hideTabContextMenu()
  }

  return {
    visitedTabs,
    routerViewAlive,
    tabContextMenu,
    activeTabKey,
    contextHasLeftTabs,
    contextHasRightTabs,
    showTabsBar,
    pageTransitionKey,
    tabLabel,
    onVisitedTabChange,
    closeVisitedTab,
    showTabContextMenu,
    hideTabContextMenu,
    runTabContextCommand
  }
}
