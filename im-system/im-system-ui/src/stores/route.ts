import { defineStore } from 'pinia'
import type { Router, RouteRecordRaw } from 'vue-router'
import { menuApi, type MenuTreeNode } from '@/api'
import {
  applyDynamicRoutes,
  buildMenuRoutesFromTree,
  cloneLayoutRoute,
  isRegisteredMenuPath,
  removeDynamicRoutes,
  type SidebarMenuNode
} from '@/router/dynamic-routes'
import type { MenuGroupDef } from '@/router/routes'
import { useAuthStore } from '@/stores/auth'

export interface MenuGroupWithItems extends MenuGroupDef {
  items: RouteRecordRaw[]
}

// 后端菜单不可用时的本地兜底菜单树（两级：模块=分组 > 列表页），结构与 system-data.sql 一致。
let localNid = 0
function leaf(name: string, routePath: string, permission: string, groupCode: string): MenuTreeNode {
  const id = ++localNid
  return { id, code: `local.menu.${id}`, name, menuType: 'MENU', routePath, permission, groupCode, sortOrder: id, status: 1, children: [] }
}
function group(name: string, groupCode: string, icon: string, children: MenuTreeNode[]): MenuTreeNode {
  const id = ++localNid
  return { id, code: `local.group.${groupCode}`, name, menuType: 'GROUP', icon, groupCode, sortOrder: id, status: 1, children }
}

const LOCAL_MENU_TREE: MenuTreeNode[] = [
  group('用户中心', 'user', 'UserFilled', [
    leaf('用户', 'im/user/list', 'im:user', 'user'),
    leaf('登录记录', 'system/login-devices', 'system:user', 'user'),
    leaf('登录令牌', 'im/user/tokens', 'im:user', 'user'),
    leaf('用户表情', 'im/user/stickers', 'im:user-sticker', 'user')
  ]),
  group('社交关系', 'social', 'Connection', [
    leaf('好友', 'im/relationship/friends', 'im:relationship', 'social'),
    leaf('好友申请', 'im/relationship/requests', 'im:relationship', 'social')
  ]),
  group('群管理', 'group', 'User', [
    leaf('群列表', 'im/group/list', 'im:group', 'group')
  ]),
  group('消息中心', 'message', 'ChatDotRound', [
    leaf('私聊消息', 'im/message/private', 'im:message', 'message'),
    leaf('群聊消息', 'im/message/group', 'im:message', 'message'),
    leaf('会话', 'im/message/sessions', 'im:message', 'message'),
    leaf('离线消息', 'im/message/offline', 'im:message', 'message'),
    leaf('投递出箱', 'im/message/outbox', 'im:message', 'message'),
    leaf('系统消息', 'im/notice/system', 'im:notice', 'message'),
    leaf('推送管理', 'im/push/manage', 'im:push', 'message')
  ]),
  group('通知中心', 'notice', 'Bell', [
    leaf('系统公告', 'im/notice/list', 'im:notice', 'notice'),
    leaf('公告回执', 'im/notice/receipts', 'im:notice', 'notice')
  ]),
  group('内容管理', 'content', 'Files', [
    leaf('敏感词', 'im/sensitive/manage', 'im:sensitive', 'content'),
    leaf('敏感词分类', 'im/sensitive/types', 'im:sensitive', 'content'),
    leaf('表情管理', 'im/sticker/manage', 'im:sticker', 'content')
  ]),
  group('内容审核', 'review', 'WarnTriangleFilled', [
    leaf('AI 审核', 'im/review/ai', 'im:review', 'review'),
    leaf('图片审核', 'im/review/images', 'im:review', 'review'),
    leaf('视频审核', 'im/review/videos', 'im:review', 'review')
  ]),
  group('音视频', 'av', 'Phone', [
    leaf('通话记录', 'im/call/records', 'im:call', 'av'),
    leaf('通话参与人', 'im/call/participants', 'im:call', 'av'),
    leaf('LiveKit 房间', 'im/livekit/rooms', 'im:livekit', 'av')
  ]),
  group('文件中心', 'file', 'FolderOpened', [
    leaf('文件', 'im/oss/files', 'im:oss', 'file'),
    leaf('未完成上传', 'im/oss/uploads', 'im:oss', 'file'),
    leaf('图片', 'im/oss/images', 'im:oss', 'file'),
    leaf('Bucket 统计', 'im/oss/buckets', 'im:oss', 'file')
  ]),
  group('风控中心', 'risk', 'Key', [
    leaf('举报案件', 'im/risk/cases', 'im:risk', 'risk'),
    leaf('举报记录', 'im/risk/reports', 'im:risk', 'risk'),
    leaf('处罚申诉', 'im/risk/appeals', 'im:risk', 'risk'),
    leaf('决策事件', 'im/risk/events', 'im:risk', 'risk'),
    leaf('特征规则', 'im/risk/features', 'im:risk', 'risk'),
    leaf('风险画像', 'im/risk/profiles', 'im:risk', 'risk'),
    leaf('分级处罚', 'im/risk/punishments', 'im:risk', 'risk'),
    leaf('登录风控', 'im/risk/login', 'im:risk', 'risk'),
    leaf('反刷规则', 'im/risk/rate-limit', 'im:risk', 'risk'),
    leaf('设备管理', 'im/security/devices', 'im:security', 'risk'),
    leaf('IP 规则', 'im/risk/ip', 'im:risk', 'risk'),
    leaf('用户封禁', 'im/risk/bans', 'im:risk', 'risk'),
    leaf('黑名单', 'im/security/blacklist', 'im:security', 'risk')
  ]),
  group('运维中心', 'ops', 'Monitor', [
    leaf('服务监控', 'im/monitor/services', 'im:monitor', 'ops'),
    leaf('Leaf 号段', 'im/leaf/segments', 'im:leaf', 'ops'),
    leaf('Leaf 业务标识', 'im/leaf/bizkeys', 'im:leaf', 'ops'),
    leaf('应用发布', 'im/release/manage', 'im:release', 'ops'),
    leaf('日志检索', 'im/logging/logs', 'im:logging', 'ops'),
    leaf('日志分析', 'im/logging/analysis', 'im:logging', 'ops'),
    leaf('日志清理', 'im/logging/cleanup', 'im:logging', 'ops')
  ]),
  group('数据分析', 'analytics', 'TrendCharts', [
    leaf('运营日报', 'im/analytics/daily', 'im:analytics', 'analytics')
  ]),
  group('系统配置', 'system', 'Setting', [
    leaf('国际化配置', 'im/i18n/manage', 'im:i18n', 'system'),
    leaf('后台账号', 'system/user/manage', 'system:user', 'system'),
    leaf('角色权限', 'system/role/manage', 'system:role', 'system'),
    leaf('菜单配置', 'system/menu/manage', 'system:menu', 'system'),
    leaf('组织架构', 'system/organization/manage', 'system:organization', 'system'),
    leaf('数据字典', 'system/dictionary/manage', 'system:dictionary', 'system'),
    leaf('系统参数', 'system/config/manage', 'system:config', 'system'),
    leaf('审计日志', 'system/audit/logs', 'system:audit', 'system')
  ])
]

/** 按当前权限递归过滤侧栏菜单树：叶子看权限点，容器看是否还有可见子节点。 */
function filterSidebarTree(nodes: SidebarMenuNode[]): SidebarMenuNode[] {
  const authStore = useAuthStore()
  const visit = (node: SidebarMenuNode): SidebarMenuNode | null => {
    if (node.routeName) {
      const permissions = node.permissions
      const allowed = Array.isArray(permissions) && permissions.length > 0
        ? permissions.some((code) => authStore.hasPermission(String(code)))
        : authStore.hasPermission(node.permission)
      return allowed ? node : null
    }
    const children = (node.children || [])
      .map(visit)
      .filter((child): child is SidebarMenuNode => child != null)
    return children.length ? { ...node, children } : null
  }
  return nodes.map(visit).filter((node): node is SidebarMenuNode => node != null)
}

function isVisibleMenuRoute(route: RouteRecordRaw) {
  if (route.meta?.hidden) {
    return false
  }
  const authStore = useAuthStore()
  const meta = route.meta ?? {}
  const permissions = meta.permissions
  if (Array.isArray(permissions) && permissions.length > 0) {
    return permissions.some((code) => authStore.hasPermission(String(code)))
  }
  const permission = typeof meta.permission === 'string' ? meta.permission : undefined
  return authStore.hasPermission(permission)
}

function uniqueMenuRoutes(routes: RouteRecordRaw[]) {
  const seen = new Set<string>()
  return routes.filter((route) => {
    const key = route.path || String(route.name || '')
    if (!key || seen.has(key)) {
      return false
    }
    seen.add(key)
    return true
  })
}

export const useRouteStore = defineStore('route', {
  state: () => ({
    loadedKey: '',
    loading: false,
    routesRegistered: false,
    dynamicRouteNames: [] as string[],
    /** 布局内子路由（侧栏菜单页） */
    layoutRoutes: [] as RouteRecordRaw[],
    /** 全屏菜单页（布局外渲染） */
    fullScreenRoutes: [] as RouteRecordRaw[],
    /** 一级菜单分组 */
    menuGroups: [] as MenuGroupDef[],
    /** 侧栏层级菜单树（1/2/3 级） */
    menuTree: [] as SidebarMenuNode[]
  }),
  getters: {
    /** 供 vue-router 注册用的布局路由树 */
    menuRoutes(state): RouteRecordRaw[] {
      return [cloneLayoutRoute(state.layoutRoutes)]
    },
    /** 当前权限下可见的布局内菜单 */
    visibleLayoutRoutes(state): RouteRecordRaw[] {
      return state.layoutRoutes.filter(isVisibleMenuRoute)
    },
    /** 当前权限下可见的全屏菜单 */
    visibleFullScreenRoutes(state): RouteRecordRaw[] {
      return state.fullScreenRoutes.filter(isVisibleMenuRoute)
    },
    /** 侧栏展示的全部可见菜单项 */
    visibleMenus(): RouteRecordRaw[] {
      return uniqueMenuRoutes([...this.visibleLayoutRoutes, ...this.visibleFullScreenRoutes])
    },
    /** 侧栏层级菜单树（按权限过滤，供递归渲染） */
    visibleMenuTree(): SidebarMenuNode[] {
      return filterSidebarTree(this.menuTree)
    },
    /** 侧栏分组 + 可见子项（扁平，保留给面包屑等） */
    visibleMenuGroups(): MenuGroupWithItems[] {
      return this.menuGroups
        .map((group) => ({
          ...group,
          items: this.visibleMenus.filter((item) => item.meta?.group === group.id)
        }))
        .filter((group) => group.items.length > 0)
    },
    keepAliveRouteNames(): string[] {
      return this.visibleMenus
        .filter((item) => item.meta?.keepAlive)
        .map((item) => String(item.name))
    },
    firstAllowedMenuRoute(): RouteRecordRaw | undefined {
      return this.visibleMenus[0]
    }
  },
  actions: {
    resetMenus(router?: Router) {
      if (router) {
        removeDynamicRoutes(router, this.dynamicRouteNames)
      }
      this.loadedKey = ''
      this.loading = false
      this.routesRegistered = false
      this.dynamicRouteNames = []
      this.layoutRoutes = []
      this.fullScreenRoutes = []
      this.menuGroups = []
      this.menuTree = []
    },
    async ensureMenusLoaded(sessionKey: string, router: Router) {
      if (this.loadedKey === sessionKey && this.routesRegistered) {
        return false
      }
      if (this.loading) {
        return false
      }

      this.loading = true
      try {
        const tree = await menuApi.current()
        const built = buildMenuRoutesFromTree(tree || [])
        if (built.layoutRoutes.length > 0 || built.fullScreenRoutes.length > 0) {
          this.applyBuiltMenus(router, built.layoutRoutes, built.fullScreenRoutes, built.groups, built.menuTree)
        } else {
          this.applyLocalMenus(router)
        }
        this.loadedKey = sessionKey
        this.routesRegistered = true
        return true
      } catch {
        this.applyLocalMenus(router)
        this.loadedKey = sessionKey
        this.routesRegistered = true
        return true
      } finally {
        this.loading = false
      }
    },
    applyLocalMenus(router: Router) {
      const local = buildMenuRoutesFromTree(LOCAL_MENU_TREE)
      this.applyBuiltMenus(router, local.layoutRoutes, local.fullScreenRoutes, local.groups, local.menuTree)
    },
    applyBuiltMenus(
      router: Router,
      layoutRoutes: RouteRecordRaw[],
      fullScreenRoutes: RouteRecordRaw[],
      menuGroups: MenuGroupDef[],
      menuTree: SidebarMenuNode[]
    ) {
      this.layoutRoutes = layoutRoutes
      this.fullScreenRoutes = fullScreenRoutes
      this.menuGroups = menuGroups
      this.menuTree = menuTree
      this.dynamicRouteNames = applyDynamicRoutes(
        router,
        layoutRoutes,
        fullScreenRoutes,
        this.dynamicRouteNames
      )
    },
    isKnownMenuPath(path: string) {
      return isRegisteredMenuPath(path, this.layoutRoutes, this.fullScreenRoutes)
    },
    findVisibleMenuByName(name?: string | null) {
      if (!name) {
        return undefined
      }
      return this.visibleMenus.find((item) => String(item.name) === String(name))
    }
  }
})
