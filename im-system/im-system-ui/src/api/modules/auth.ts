import { request, secureRequest } from '@/utils/http'

const SYSTEM_AUTH_API = '/system/auth/api/v1/auth'

export interface LoginRequest {
  email: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  userId: number
  permissions: string[]
  roles?: string[]
}

export interface MeResponse {
  userId: number
  email: string
  nickname: string
  status?: number
  roles: string[]
  permissions: string[]
}

export interface PermissionCatalogEntry {
  code: string
  name: string
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
  confirmPassword: string
}

export const authApi = {
  login(payload: LoginRequest) {
    return secureRequest<LoginResponse>({
      url: `${SYSTEM_AUTH_API}/login`,
      method: 'post',
      data: payload,
      silentError: false
    })
  },
  me() {
    return request<MeResponse>({
      url: `${SYSTEM_AUTH_API}/me`,
      method: 'get'
    })
  },
  permissionCatalog() {
    return request<PermissionCatalogEntry[]>({
      url: `${SYSTEM_AUTH_API}/permissions/catalog`,
      method: 'get'
    })
  },
  changePassword(payload: ChangePasswordRequest) {
    return secureRequest<void>({
      url: `${SYSTEM_AUTH_API}/change-password`,
      method: 'post',
      data: payload
    })
  }
}
