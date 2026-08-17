<template>
  <aside class="admin-sidebar" :class="{ 'is-collapsed': menuCollapsed, 'is-mobile-open': mobileOpen }">
    <div class="admin-sidebar__brand">
      <img v-if="appStore.branding?.logoUrl" class="admin-sidebar__logo-img" :src="appStore.branding.logoUrl" alt="logo" />
      <div v-else class="admin-sidebar__logo">IM</div>
      <div v-show="!menuCollapsed" class="admin-sidebar__brand-text">
        <strong>{{ appStore.branding?.productName || t('layout.brandTitle') }}</strong>
        <span>{{ appStore.branding?.slogan || t('layout.brandSub') }}</span>
      </div>
    </div>

    <el-scrollbar class="admin-sidebar__menu-wrap">
      <el-menu
        :key="`${authStore.sessionVersion}-${menuOpenKey}`"
        :collapse="menuCollapsed"
        :default-active="String(route.name || route.path)"
        :default-openeds="defaultOpeneds"
        class="admin-sidebar__menu"
      >
        <el-menu-item
          class="admin-sidebar__workbench"
          :index="DASHBOARD_ROUTE_NAME"
          @click="navigateDashboard"
        >
          <el-icon><component :is="resolveIcon('Monitor')" /></el-icon>
          <template #title>{{ t('menu.dashboard') }}</template>
        </el-menu-item>

        <SidebarMenuItem
          v-for="node in menuTree"
          :key="node.id"
          :node="node"
          @navigate="navigateNode"
        />
      </el-menu>
    </el-scrollbar>
  </aside>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { DASHBOARD_ROUTE_NAME } from '@/router/routes'
import type { SidebarMenuNode } from '@/router/dynamic-routes'
import { useAppStore } from '@/stores/app'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'
import { resolveMenuIcon } from '@/utils/menu-icons'
import SidebarMenuItem from './SidebarMenuItem.vue'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const authStore = useAuthStore()
const routeStore = useRouteStore()
const props = withDefaults(defineProps<{ mobileOpen?: boolean }>(), { mobileOpen: false })
const emit = defineEmits<{ navigate: [] }>()
const menuCollapsed = computed(() => appStore.sidebarCollapsed && !props.mobileOpen)

const menuTree = computed(() => routeStore.visibleMenuTree)

/** 当前激活叶子到根的容器 id 链，用于自动展开所在分支。 */
function pathToActive(nodes: SidebarMenuNode[], activeName: string): string[] | null {
  for (const node of nodes) {
    if (node.routeName && node.routeName === activeName) {
      return []
    }
    if (node.children && node.children.length) {
      const sub = pathToActive(node.children, activeName)
      if (sub) {
        return [node.id, ...sub]
      }
    }
  }
  return null
}

const activePath = computed(() => pathToActive(menuTree.value, String(route.name || '')) || [])

const defaultOpeneds = computed(() => activePath.value)

const menuOpenKey = computed(() => {
  if (route.name === DASHBOARD_ROUTE_NAME) {
    return 'dashboard'
  }
  return activePath.value[0] || 'page'
})

function navigateNode(node: SidebarMenuNode) {
  if (node.routeName) {
    void router.push({ name: node.routeName })
    emit('navigate')
  }
}

function navigateDashboard() {
  void router.push({ name: DASHBOARD_ROUTE_NAME })
  emit('navigate')
}

function resolveIcon(iconName?: string) {
  return resolveMenuIcon(iconName) as never
}
</script>

<style lang="scss" scoped>
.admin-sidebar {
  display: flex;
  flex-shrink: 0;
  flex-direction: column;
  width: var(--app-sidebar-width);
  background: var(--app-sidebar-bg);
  border-right: 1px solid var(--app-border);
  transition: width 0.2s ease;
}

.admin-sidebar.is-collapsed {
  width: var(--app-sidebar-collapse-width);
}

.admin-sidebar__brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: var(--app-header-height);
  padding: 0 16px;
  border-bottom: 1px solid var(--app-border-light);
  overflow: hidden;
}

.admin-sidebar__logo {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 6px;
  background: var(--app-primary);
  color: #fff;
  font-size: 13px;
  font-weight: 700;
}

.admin-sidebar__logo-img {
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  border-radius: 6px;
  object-fit: contain;
}

.admin-sidebar__brand-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  white-space: nowrap;
}

.admin-sidebar__brand-text strong {
  font-size: 15px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--app-text);
}

.admin-sidebar__brand-text span {
  font-size: 12px;
  color: var(--app-text-tertiary);
}

.admin-sidebar__menu-wrap {
  flex: 1;
  min-height: 0;
}

.admin-sidebar__menu {
  border-right: none;
  background: transparent;
}

.admin-sidebar__menu:not(.el-menu--collapse) {
  width: 100%;
}

:deep(.admin-sidebar__menu .el-menu-item) {
  height: 44px;
  margin: 2px 8px;
  border-radius: 4px;
  color: var(--app-text-secondary);
}

:deep(.admin-sidebar__menu .el-menu-item:hover) {
  color: var(--app-primary);
  background: var(--app-primary-soft);
}

:deep(.admin-sidebar__menu .el-menu-item.is-active) {
  color: var(--app-primary);
  font-weight: 600;
  background: var(--app-sidebar-active);
}

:deep(.admin-sidebar__workbench.el-menu-item) {
  position: relative;
  margin-bottom: 6px;
}

:deep(.admin-sidebar__workbench.el-menu-item::after) {
  content: '';
  position: absolute;
  right: 12px;
  bottom: -4px;
  left: 12px;
  height: 1px;
  background: var(--app-border-light);
  pointer-events: none;
}

:deep(.el-menu--collapse .admin-sidebar__workbench.el-menu-item::after) {
  right: 8px;
  left: 8px;
}

@media (max-width: 768px) {
  .admin-sidebar,
  .admin-sidebar.is-collapsed {
    position: fixed;
    z-index: 1100;
    inset: 0 auto 0 0;
    width: min(82vw, 300px);
    transform: translateX(-102%);
    box-shadow: 10px 0 32px rgba(15, 23, 42, 0.16);
    transition: transform .2s ease;
  }

  .admin-sidebar.is-mobile-open { transform: translateX(0); }
  .admin-sidebar__brand { height: 48px; }
}
</style>
