import type { Router, RouteRecordRaw } from 'vue-router'
import type { MenuTreeNode } from '@/api'
import { MENU_GROUPS, ROOT_LAYOUT_NAME, layoutRoute, type MenuGroupDef } from '@/router/routes'
import { normalizeRoutePath, resolveViewModule } from '@/router/view-modules'
import { menuCodeTitleKey } from '@/utils/i18n-title'

export { ROOT_LAYOUT_NAME }

const MENU_ROUTE_META = {
  keepAlive: true,
  requiresAuth: true
} as const

/** 侧栏菜单树节点：容器有 children，叶子有 routeName（可点击跳转）。 */
export interface SidebarMenuNode {
  id: string
  title: string
  titleKey?: string
  icon?: string
  routeName?: string
  permission?: string
  permissions?: string[]
  children?: SidebarMenuNode[]
}

export interface BuiltMenuRoutes {
  groups: MenuGroupDef[]
  layoutRoutes: RouteRecordRaw[]
  fullScreenRoutes: RouteRecordRaw[]
  /** 侧栏渲染用的层级菜单树（保留 1/2/3 级结构）。 */
  menuTree: SidebarMenuNode[]
}

export function buildMenuRoutesFromTree(tree: MenuTreeNode[]): BuiltMenuRoutes {
  const groupMap = new Map<string, MenuGroupDef>()
  const layoutRoutes: RouteRecordRaw[] = []
  const fullScreenRoutes: RouteRecordRaw[] = []

  const roots = tree
    .filter((node) => node.menuType === 'GROUP' && node.status !== 0)
    .sort(menuSort)

  roots.forEach((groupNode) => {
    const groupId = normalizeGroupId(groupNode.groupCode || groupNode.code)
    const knownTitleKey = localGroupTitleKey(groupId)
    groupMap.set(groupId, {
      id: groupId as MenuGroupDef['id'],
      titleKey: knownTitleKey || (groupNode.code.startsWith('menuGroup.') ? groupNode.code : ''),
      title: groupNode.name,
      icon: groupNode.icon || localGroupIcon(groupId)
    } as MenuGroupDef)

    collectMenuNodes(groupNode.children || [])
      .sort(menuSort)
      .forEach((menuNode) => {
        appendBuiltRoute(menuNode, groupId, layoutRoutes, fullScreenRoutes)
      })
  })

  tree
    .filter((node) => node.menuType === 'MENU' && node.status !== 0)
    .sort(menuSort)
    .forEach((menuNode) => {
      const groupId = normalizeGroupId(menuNode.groupCode || 'system')
      if (!groupMap.has(groupId)) {
        groupMap.set(groupId, {
          id: groupId as MenuGroupDef['id'],
          titleKey: localGroupTitleKey(groupId),
          icon: localGroupIcon(groupId)
        })
      }
      appendBuiltRoute(menuNode, groupId, layoutRoutes, fullScreenRoutes)
    })

  return {
    groups: Array.from(groupMap.values()),
    layoutRoutes,
    fullScreenRoutes,
    menuTree: buildSidebarTree(tree)
  }
}

/** 从后端菜单树构建侧栏层级树（叶子=可解析路由的节点，其余=容器）。 */
export function buildSidebarTree(tree: MenuTreeNode[]): SidebarMenuNode[] {
  return (tree || [])
    .filter((node) => node.status !== 0)
    .slice()
    .sort(menuSort)
    .map((node) => buildSidebarNode(node, true))
    .filter((node): node is SidebarMenuNode => node != null)
}

function buildSidebarNode(node: MenuTreeNode, isRoot: boolean): SidebarMenuNode | null {
  if (node.status === 0) {
    return null
  }
  const path = node.routePath ? normalizeRoutePath(node.routePath) : undefined
  const view = path ? resolveViewModule(path) : undefined
  if (view) {
    return {
      id: `menu-${node.id}`,
      title: node.name,
      titleKey: menuCodeTitleKey(node.code),
      icon: node.icon,
      routeName: view.name,
      permission: node.permission || view.permission,
      permissions: view.permissions
    }
  }
  const children = (node.children || [])
    .filter((child) => child.status !== 0)
    .slice()
    .sort(menuSort)
    .map((child) => buildSidebarNode(child, false))
    .filter((child): child is SidebarMenuNode => child != null)
  if (children.length === 0) {
    return null
  }
  const groupId = isRoot ? normalizeGroupId(node.groupCode || node.code) : ''
  return {
    id: isRoot ? `group-${groupId}` : `menu-${node.id}`,
    title: node.name,
    titleKey: isRoot ? localGroupTitleKey(groupId) || undefined : undefined,
    icon: node.icon || (isRoot ? localGroupIcon(groupId) : undefined),
    children
  }
}

export function cloneLayoutRoute(children: RouteRecordRaw[]): RouteRecordRaw {
  return {
    ...layoutRoute,
    children
  }
}

export function removeDynamicRoutes(router: Router, routeNames: string[]) {
  routeNames.forEach((name) => {
    if (router.hasRoute(name)) {
      router.removeRoute(name)
    }
  })
}

export function applyDynamicRoutes(
  router: Router,
  layoutRoutes: RouteRecordRaw[],
  fullScreenRoutes: RouteRecordRaw[],
  previousRouteNames: string[]
): string[] {
  removeDynamicRoutes(router, previousRouteNames)

  const routeNames: string[] = []
  layoutRoutes.forEach((route) => {
    router.addRoute(ROOT_LAYOUT_NAME, route)
    if (route.name) {
      routeNames.push(String(route.name))
    }
  })
  fullScreenRoutes.forEach((route) => {
    router.addRoute(route)
    if (route.name) {
      routeNames.push(String(route.name))
    }
  })
  return routeNames
}

export function isRegisteredMenuPath(path: string, layoutRoutes: RouteRecordRaw[], fullScreenRoutes: RouteRecordRaw[]) {
  const normalized = normalizeRoutePath(path)
  return (
    layoutRoutes.some((route) => normalizeRoutePath(String(route.path)) === normalized) ||
    fullScreenRoutes.some((route) => normalizeRoutePath(String(route.path)) === normalized)
  )
}

function appendBuiltRoute(
  menuNode: MenuTreeNode,
  groupId: string,
  layoutRoutes: RouteRecordRaw[],
  fullScreenRoutes: RouteRecordRaw[]
) {
  const route = buildRoute(menuNode, groupId)
  if (!route) {
    return
  }
  if (route.meta?.fullscreen) {
    fullScreenRoutes.push(route)
    return
  }
  layoutRoutes.push(route)
}

function buildRoute(node: MenuTreeNode, groupId: string): RouteRecordRaw | null {
  if (!node.routePath) {
    return null
  }
  const path = normalizeRoutePath(node.routePath)
  const view = resolveViewModule(path)
  if (!view) {
    return null
  }

  const route: RouteRecordRaw = {
    path: view.fullscreen ? `/${path}` : path,
    name: view.name,
    component: view.component,
    meta: {
      ...MENU_ROUTE_META,
      title: node.name,
      titleKey: menuCodeTitleKey(node.code),
      icon: node.icon,
      permission: node.permission || view.permission,
      permissions: view.permissions,
      group: groupId,
      hidden: false,
      fullscreen: view.fullscreen === true,
      tabKey: view.tabKey,
      tab: view.tab
    }
  }
  if (view.fullscreen) {
    route.meta = {
      ...route.meta,
      keepAlive: false
    }
  }
  return route
}

function collectMenuNodes(nodes: MenuTreeNode[]): MenuTreeNode[] {
  return nodes.flatMap((node) => {
    if (node.status === 0) {
      return []
    }
    if (node.menuType === 'MENU') {
      return [node]
    }
    return collectMenuNodes(node.children || [])
  })
}

function normalizeGroupId(groupId: string) {
  return groupId.replace(/^menuGroup\./, '')
}

function localGroupTitleKey(groupId: string) {
  return MENU_GROUPS.find((group) => group.id === groupId)?.titleKey || ''
}

function localGroupIcon(groupId: string) {
  return MENU_GROUPS.find((group) => group.id === groupId)?.icon || 'Menu'
}

function menuSort(a: MenuTreeNode, b: MenuTreeNode) {
  return (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.id - b.id
}
