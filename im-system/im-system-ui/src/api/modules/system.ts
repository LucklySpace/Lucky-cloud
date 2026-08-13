import { request, secureRequest } from '@/utils/http'
import type { PageQuery, PageResult } from '@/types/common'

function batchRemove(url: string, ids: Array<string | number>) {
  return secureRequest<boolean>({ url, method: 'post', data: { ids } })
}

export interface UserVO {
  id: number
  username: string
  email: string
  nickname: string
  departmentId?: number
  status: number
  createdAt?: string
  updatedAt?: string
}

export interface LoginDeviceVO {
  id: number
  userId: number
  deviceKey: string
  deviceFingerprint: string
  deviceType: string
  osName: string
  browserName: string
  clientIp: string
  userAgent: string
  firstLoginAt?: string
  lastLoginAt?: string
  loginCount: number
  createdAt?: string
  updatedAt?: string
}

export interface UserDetailVO {
  user: UserVO
  roles: RoleVO[]
  permissions: string[]
  menus: MenuTreeNode[]
  organization: {
    departmentId?: number
    postIds: number[]
  }
}

export interface UserCreate {
  username: string
  email: string
  password: string
  nickname?: string
  departmentId?: number
  postIds: number[]
  status?: number
}

export interface UserUpdate {
  id: number
  username?: string
  email?: string
  nickname?: string
  departmentId?: number
  postIds: number[]
  status?: number
}

export interface AssignRolesPayload {
  userId: number
  roleIds: number[]
}

export interface RoleVO {
  id: number
  code: string
  name: string
  permissions: string[]
  builtIn?: boolean
  status?: number
  createdAt?: string
  updatedAt?: string
}

export interface RoleUpsert {
  id?: number
  code?: string
  name: string
  permissions: string[]
}

export interface MenuVO {
  id: number
  parentId?: number
  code: string
  name: string
  menuType: string
  permission?: string
  routePath?: string
  icon?: string
  groupCode?: string
  scope?: string
  sortOrder: number
  status: number
  createdAt?: string
  updatedAt?: string
}

export interface MenuUpsert {
  id?: number
  parentId?: number
  code?: string
  name: string
  menuType?: string
  permission?: string
  routePath?: string
  icon?: string
  groupCode?: string
  scope?: string
  sortOrder?: number
  status?: number
}

export interface MenuTreeNode {
  id: number
  parentId?: number
  code: string
  name: string
  menuType: string
  permission?: string
  routePath?: string
  icon?: string
  groupCode?: string
  scope?: string
  sortOrder: number
  status: number
  children: MenuTreeNode[]
}

interface RawMenuTreeNode {
  menu?: MenuVO
  children?: RawMenuTreeNode[]
}

export interface I18nRuntimeMessages {
  locale: string
  version: string
  gray: boolean
  messages: Record<string, string>
}

export interface SystemConfigVO {
  id: number
  configKey: string
  configName: string
  category: string
  scope: 'admin' | 'server' | 'client' | 'shared' | string
  clientVisible: number
  valueType: 'string' | 'number' | 'boolean' | 'json' | string
  configValue?: string
  defaultValue?: string
  options?: string
  status: number
  builtIn: number
  description?: string
  createdBy?: number
  updatedBy?: number
  createdAt?: string
  updatedAt?: string
}

export interface SystemConfigSave {
  id?: number
  configKey: string
  configName: string
  category: string
  scope?: string
  clientVisible?: number
  valueType: string
  configValue?: string
  defaultValue?: string
  options?: string
  status?: number
  builtIn?: number
  description?: string
}

export interface SystemAuditLogVO {
  id: number
  adminUserId?: number
  adminUsername?: string
  actionModule?: string
  actionType?: string
  permission?: string
  requestMethod?: string
  requestUri?: string
  clientIp?: string
  userAgent?: string
  status: number
  httpStatus?: number
  costMs?: number
  errorMessage?: string
  traceId?: string
  createdAt?: string
}

export interface AuditCleanupResult {
  beforeAt?: string
  dryRun: boolean
  matched: number
  deleted: number
}

export const userApi = {
  page(params: PageQuery & { keyword?: string; status?: number }) {
    return secureRequest<PageResult<UserVO>>({ url: '/api/v1/system/users/page', method: 'post', data: params })
  },
  detail(id: number) {
    return request<UserDetailVO>({ url: `/api/v1/system/users/${id}`, method: 'get' }).then((detail) => ({
      ...detail,
      menus: normalizeMenuTree(detail.menus as unknown as RawMenuTreeNode[])
    }))
  },
  create(data: UserCreate) {
    return secureRequest<UserVO>({ url: '/api/v1/system/users', method: 'post', data })
  },
  update(data: UserUpdate) {
    return secureRequest<UserVO>({ url: '/api/v1/system/users', method: 'put', data })
  },
  remove(id: number) {
    return request<boolean>({ url: `/api/v1/system/users/${id}`, method: 'delete' })
  },
  assignRoles(payload: AssignRolesPayload) {
    return secureRequest<boolean>({ url: '/api/v1/system/users/roles', method: 'put', data: payload })
  },
  loginDevices(params: PageQuery & { keyword?: string }) {
    return secureRequest<PageResult<LoginDeviceVO>>({ url: '/api/v1/system/users/login-devices/page', method: 'post', data: params })
  },
  batchRemoveLoginDevices(ids: Array<string | number>) {
    return batchRemove('/api/v1/system/users/login-devices/batch-delete', ids)
  }
}

export const roleApi = {
  page(params: PageQuery & { keyword?: string; status?: number }) {
    return secureRequest<PageResult<RoleVO>>({ url: '/api/v1/system/roles/page', method: 'post', data: params })
  },
  create(data: RoleUpsert & { code: string }) {
    return secureRequest<RoleVO>({ url: '/api/v1/system/roles', method: 'post', data })
  },
  update(data: RoleUpsert & { id: number }) {
    return secureRequest<RoleVO>({ url: '/api/v1/system/roles', method: 'put', data })
  },
  remove(id: number) {
    return request<boolean>({ url: `/api/v1/system/roles/${id}`, method: 'delete' })
  }
}

export const menuApi = {
  current() {
    return request<RawMenuTreeNode[]>({ url: '/api/v1/system/menus/tree', method: 'get', silentError: true }).then(normalizeMenuTree)
  },
  list(params?: { keyword?: string }) {
    return request<MenuVO[]>({ url: '/api/v1/system/menus', method: 'get', params })
  },
  tree() {
    return request<RawMenuTreeNode[]>({ url: '/api/v1/system/menus/tree', method: 'get' }).then(normalizeMenuTree)
  },
  create(data: MenuUpsert & { code: string; name: string }) {
    return secureRequest<MenuVO>({ url: '/api/v1/system/menus', method: 'post', data })
  },
  update(data: MenuUpsert & { id: number }) {
    return secureRequest<MenuVO>({ url: '/api/v1/system/menus', method: 'put', data })
  },
  remove(id: number) {
    return request<boolean>({ url: `/api/v1/system/menus/${id}`, method: 'delete' })
  }
}

function normalizeMenuTree(nodes: RawMenuTreeNode[] | MenuTreeNode[] | undefined): MenuTreeNode[] {
  return (nodes || []).map((node) => {
    const raw = 'menu' in node && node.menu ? node.menu : (node as MenuTreeNode)
    return {
      ...raw,
      children: normalizeMenuTree(node.children || [])
    } as MenuTreeNode
  })
}

export const i18nAdminApi = {
  runtime(locale: string, modules?: string[]) {
    return request<I18nRuntimeMessages>({
      url: '/api/v1/system/i18n/runtime',
      method: 'get',
      params: { locale, modules: modules?.join(',') },
      silentError: true
    })
  }
}

export const systemConfigApi = {
  page(params: PageQuery & { keyword?: string; category?: string; scope?: string; clientVisible?: number; valueType?: string; status?: number }) {
    return secureRequest<PageResult<SystemConfigVO>>({ url: '/api/v1/system/configs/page', method: 'post', data: params })
  },
  detail(id: number) {
    return request<SystemConfigVO>({ url: `/api/v1/system/configs/${id}`, method: 'get' })
  },
  getByKey(key: string) {
    return request<SystemConfigVO>({ url: `/api/v1/system/configs/key/${encodeURIComponent(key)}`, method: 'get' })
  },
  batch(keys: string[]) {
    return secureRequest<SystemConfigVO[]>({ url: '/api/v1/system/configs/batch', method: 'post', data: { keys } })
  },
  categories() {
    return request<string[]>({ url: '/api/v1/system/configs/categories', method: 'get' })
  },
  create(data: SystemConfigSave) {
    return secureRequest<SystemConfigVO>({ url: '/api/v1/system/configs', method: 'post', data })
  },
  update(data: SystemConfigSave & { id: number }) {
    return secureRequest<SystemConfigVO>({ url: '/api/v1/system/configs', method: 'put', data })
  },
  updateStatus(id: number, status: number) {
    return secureRequest<SystemConfigVO>({ url: `/api/v1/system/configs/${id}/status`, method: 'put', data: { status } })
  },
  restoreDefault(id: number) {
    return secureRequest<SystemConfigVO>({ url: `/api/v1/system/configs/${id}/restore-default`, method: 'post' })
  },
  remove(id: number) {
    return request<boolean>({ url: `/api/v1/system/configs/${id}`, method: 'delete' })
  }
}

export const systemAuditApi = {
  page(params: PageQuery & {
    keyword?: string
    adminUserId?: number
    actionModule?: string
    actionType?: string
    requestMethod?: string
    status?: number
    startAt?: string
    endAt?: string
  }) {
    return secureRequest<PageResult<SystemAuditLogVO>>({ url: '/api/v1/system/audit-logs/page', method: 'post', data: params })
  },
  detail(id: number) {
    return request<SystemAuditLogVO>({ url: `/api/v1/system/audit-logs/${id}`, method: 'get' })
  },
  cleanup(data: { beforeAt?: string; keepDays?: number; dryRun?: boolean }) {
    return secureRequest<AuditCleanupResult>({ url: '/api/v1/system/audit-logs/cleanup', method: 'post', data })
  },
  batchRemove(ids: Array<string | number>) {
    return batchRemove('/api/v1/system/audit-logs/batch-delete', ids)
  }
}
