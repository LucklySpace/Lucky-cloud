import type { RouteMeta, RouteRecordRaw } from 'vue-router'
import { DASHBOARD_ROUTE_NAME } from '@/router/routes'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'

export function metaAllowsAccess(meta: RouteMeta): boolean {
  const authStore = useAuthStore()
  const permissions = meta.permissions
  if (Array.isArray(permissions) && permissions.length > 0) {
    return permissions.some((code) => authStore.hasPermission(String(code)))
  }
  const permission = typeof meta.permission === 'string' ? meta.permission : undefined
  return authStore.hasPermission(permission)
}

/** 当前权限下第一个可访问的侧栏菜单路由 */
export function firstAllowedMenuRoute(): RouteRecordRaw | undefined {
  return useRouteStore().firstAllowedMenuRoute
}

/** 登录后默认落地页 */
export function resolveHomeRouteTarget() {
  return { name: DASHBOARD_ROUTE_NAME }
}
