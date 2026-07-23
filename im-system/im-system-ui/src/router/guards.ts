import type { Router } from 'vue-router'
import { ElMessage } from 'element-plus'
import { appConfig } from '@/config/app'
import { i18n } from '@/i18n'
import { DASHBOARD_ROUTE_NAME } from '@/router/routes'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'
import { forceLogoutToLogin } from '@/utils/auth-session'
import { translateTitle } from '@/utils/i18n-title'
import { firstAllowedMenuRoute, metaAllowsAccess } from '@/utils/route-permission'

/**
 * 路由守卫：页面标题、鉴权与权限点。
 * 业务路由在登录后按后端菜单树动态 addRoute，刷新时守卫会先注入再重试导航。
 */
export function setupRouterGuards(router: Router) {
  router.beforeEach(async (to, _from, next) => {
    const authStore = useAuthStore()
    const routeStore = useRouteStore()

    const appTitle = i18n.global.t('app.title')
    const titleKey = typeof to.meta.titleKey === 'string' ? to.meta.titleKey : 'app.title'
    const fallbackTitle = typeof to.meta.title === 'string' ? to.meta.title : appTitle
    const pageTitle = translateTitle(i18n.global.t, titleKey, fallbackTitle)
    document.title = pageTitle === appTitle ? appTitle : `${pageTitle} - ${appTitle}`
    document.documentElement.lang = i18n.global.locale.value

    if (appConfig.enableMockAuth) {
      authStore.ensureMockSession()
    }

    if (to.name === 'AuthCallback') {
      return next()
    }

    if (to.path === '/' && !authStore.isAuthenticated) {
      return next({ name: 'Login', replace: true })
    }

    if (to.meta.requiresAuth && !authStore.isAuthenticated) {
      return next({ name: 'Login', query: { redirect: to.fullPath }, replace: true })
    }

    if (to.meta.requiresAuth && authStore.profile.status != null && authStore.profile.status !== 1) {
      void forceLogoutToLogin('account_disabled')
      return next({ name: 'Login', query: { reason: 'account_disabled' }, replace: true })
    }

    if (authStore.isAuthenticated && to.name === 'Login') {
      const sessionKey = `im-system:${authStore.sessionVersion}`
      await routeStore.ensureMenusLoaded(sessionKey, router)
      return next({ name: DASHBOARD_ROUTE_NAME, replace: true })
    }

    const shouldLoadMenus =
      authStore.isAuthenticated && to.name !== 'Login' && to.name !== 'AuthCallback'

    if (shouldLoadMenus) {
      const sessionKey = `im-system:${authStore.sessionVersion}`
      const installed = await routeStore.ensureMenusLoaded(sessionKey, router)
      const resolved = router.resolve(to.fullPath)
      const needsRetry =
        installed ||
        (to.matched.length === 0 && resolved.matched.length > 0) ||
        (to.name === 'NotFound' && resolved.name !== 'NotFound') ||
        (to.name === 'NotFound' && routeStore.isKnownMenuPath(to.path))

      if (needsRetry && (resolved.name !== 'NotFound' || routeStore.isKnownMenuPath(to.path))) {
        return next({ path: to.fullPath, query: to.query, hash: to.hash, replace: true })
      }
    }

    if (to.path === '/' && authStore.isAuthenticated) {
      return next({ name: DASHBOARD_ROUTE_NAME, replace: true })
    }

    if (to.meta.requiresAuth && !metaAllowsAccess(to.meta)) {
      const fallback = firstAllowedMenuRoute()
      if (fallback?.name && to.name !== fallback.name) {
        ElMessage.warning(i18n.global.t('common.accessDenied'))
        return next({ name: fallback.name as string, replace: true })
      }
      ElMessage.warning(i18n.global.t('common.accessDenied'))
      return next(false)
    }

    next()
  })
}
