import { request, secureRequest } from '@/utils/http'
import type { PageQuery, PageResult } from '@/types/common'

export interface UserVO {
  id: number
  username: string
  email: string
  nickname: string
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
}

export interface UserCreate {
  username: string
  email: string
  password: string
  nickname?: string
  status?: number
}

export interface UserUpdate {
  id: number
  username?: string
  email?: string
  nickname?: string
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
  status?: number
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
