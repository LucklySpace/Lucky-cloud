import router from '@/router'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'
import { firstAllowedMenuRoute } from '@/utils/route-permission'

let handlingForcedLogout = false

export function isAccountDisabledMessage(message: string, code?: string): boolean {
  if (code === 'AUTH_FAILED' && message.includes('用户已禁用')) {
    return true
  }
  const lower = message.toLowerCase()
  return message.includes('用户已禁用') || (lower.includes('account') && lower.includes('disabled'))
}

export async function forceLogoutToLogin(reason: 'account_disabled' | 'session_expired' = 'session_expired') {
  if (handlingForcedLogout) {
    return
  }
  handlingForcedLogout = true
  try {
    const authStore = useAuthStore()
    const routeStore = useRouteStore()
    authStore.logout()
    routeStore.resetMenus(router)
    await router.replace({ name: 'Login', query: { reason } })
  } finally {
    handlingForcedLogout = false
  }
}

/** 角色权限变更后，同步 JWT 权限并刷新侧栏菜单。 */
export async function syncAuthSession() {
  const authStore = useAuthStore()
  await authStore.refreshProfile()
  authStore.bumpSessionVersion()

  const next = firstAllowedMenuRoute()
  const href = next?.name ? router.resolve({ name: next.name as string }).href : '/'
  // 硬刷新：清空 KeepAlive / 路由缓存，按最新权限重建侧栏
  window.location.assign(href)
}
