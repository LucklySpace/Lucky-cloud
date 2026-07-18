import 'vue-router'

declare module 'vue-router' {
  interface RouteMeta {
    /** i18n 文案 key，用于菜单与 document.title */
    titleKey?: string
    title?: string
    icon?: string
    keepAlive?: boolean
    requiresAuth?: boolean
    permission?: string
    /** 满足任一权限即可访问 */
    permissions?: string[]
    hidden?: boolean
    /** 外层访问页签去重 key；未配置时使用 route.fullPath。 */
    tabKey?: string
  }
}
