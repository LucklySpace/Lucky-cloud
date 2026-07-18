import type { RouteRecordRaw } from 'vue-router'

export const ROOT_LAYOUT_NAME = 'RootLayout'
export const DASHBOARD_ROUTE_NAME = 'Dashboard'

/** 一级菜单分组（按 IM 后台用途）。二级菜单页通过 meta.group 归入对应分组。 */
export type MenuGroupId =
  | 'overview'
  | 'user'
  | 'social'
  | 'group'
  | 'message'
  | 'notice'
  | 'content'
  | 'review'
  | 'av'
  | 'file'
  | 'risk'
  | 'ops'
  | 'analytics'
  | 'system'

export interface MenuGroupDef {
  id: MenuGroupId | string
  titleKey?: string
  title?: string
  icon: string
}

/** 一级菜单顺序与展示元信息（后端未返回分组时的兜底） */
export const MENU_GROUPS: readonly MenuGroupDef[] = [
  { id: 'overview', titleKey: 'menuGroup.overview', icon: 'DataBoard' },
  { id: 'user', titleKey: 'menuGroup.user', icon: 'UserFilled' },
  { id: 'social', titleKey: 'menuGroup.social', icon: 'Connection' },
  { id: 'group', titleKey: 'menuGroup.group', icon: 'User' },
  { id: 'message', titleKey: 'menuGroup.message', icon: 'ChatDotRound' },
  { id: 'notice', titleKey: 'menuGroup.notice', icon: 'Bell' },
  { id: 'content', titleKey: 'menuGroup.content', icon: 'Files' },
  { id: 'review', titleKey: 'menuGroup.review', icon: 'WarnTriangleFilled' },
  { id: 'av', titleKey: 'menuGroup.av', icon: 'Phone' },
  { id: 'file', titleKey: 'menuGroup.file', icon: 'FolderOpened' },
  { id: 'risk', titleKey: 'menuGroup.risk', icon: 'Key' },
  { id: 'ops', titleKey: 'menuGroup.ops', icon: 'Monitor' },
  { id: 'analytics', titleKey: 'menuGroup.analytics', icon: 'TrendCharts' },
  { id: 'system', titleKey: 'menuGroup.system', icon: 'Setting' }
]

export const dashboardRoute: RouteRecordRaw = {
  path: 'dashboard',
  name: DASHBOARD_ROUTE_NAME,
  component: () => import('@/views/dashboard/DashboardView.vue'),
  meta: {
    titleKey: 'page.dashboard.title',
    requiresAuth: true,
    keepAlive: true,
    hidden: true,
    hideTabs: true
  }
}

/** 业务布局壳（子路由由后端菜单动态注入） */
export const layoutRoute: RouteRecordRaw = {
  path: '/',
  name: ROOT_LAYOUT_NAME,
  component: () => import('@/layouts/AdminLayout.vue'),
  meta: {
    requiresAuth: true,
    hidden: true
  },
  children: [dashboardRoute]
}

/** 404 须放在最后 */
export const notFoundRoute: RouteRecordRaw = {
  path: '/:pathMatch(.*)*',
  name: 'NotFound',
  component: () => import('@/views/run/NotFoundView.vue'),
  meta: {
    titleKey: 'notFound.title',
    hidden: true
  }
}

export const loginRoute: RouteRecordRaw = {
  path: '/login',
  name: 'Login',
  component: () => import('@/views/auth/LoginView.vue'),
  meta: {
    titleKey: 'page.login.title',
    hidden: true,
    requiresAuth: false
  }
}

/** 启动时仅注册公共路由；业务菜单页登录后按系统菜单动态 addRoute */
export const routes: RouteRecordRaw[] = [loginRoute, layoutRoute, notFoundRoute]
