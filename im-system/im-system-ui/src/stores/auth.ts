import { defineStore } from 'pinia'
import { authApi } from '@/api/modules/auth'
import { appConfig } from '@/config/app'
import { persistPresets } from '@/plugins/persist'
import { forceLogoutToLogin } from '@/utils/auth-session'
import { expandPermissions, matchPermission } from '@/utils/permissions'
import { storageKeys } from '@/utils/storage'

export interface AuthProfile {
  userId: string
  nickname: string
  email?: string
  status?: number
  permissions: string[]
  roles: string[]
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: '',
    /** 权限上下文变更时递增，用于强制刷新侧栏菜单 */
    sessionVersion: 0,
    profile: {
      userId: 'guest',
      nickname: 'Guest',
      permissions: [] as string[],
      roles: [] as string[]
    } as AuthProfile
  }),
  getters: {
    isAuthenticated: (state) => appConfig.enableMockAuth || Boolean(state.token),
    permissionSet: (state) => expandPermissions(state.profile.permissions)
  },
  actions: {
    bumpSessionVersion() {
      this.sessionVersion += 1
    },
    setToken(token: string) {
      this.token = token
    },
    setProfile(profile: AuthProfile) {
      this.profile = profile
    },
    clearAuth() {
      this.token = ''
      this.sessionVersion = 0
      this.profile = {
        userId: 'guest',
        nickname: 'Guest',
        permissions: [],
        roles: []
      }
    },
    ensureMockSession() {
      if (appConfig.enableMockAuth && !this.token) {
        this.token = 'mock-token'
        this.profile = {
          userId: 'mock-admin',
          nickname: 'Admin',
          roles: ['ADMIN'],
          permissions: [
            'im:user',
            'im:group',
            'im:message',
            'im:push',
            'im:relationship',
            'im:notice',
            'im:sticker',
            'im:user-sticker',
            'im:sensitive',
            'im:review',
            'im:security',
            'im:risk',
            'im:call',
            'im:livekit',
            'im:oss',
            'im:leaf',
            'im:monitor',
            'im:analytics',
            'im:release',
            'im:i18n',
            'im:logging',
            'im:quartz',
            'system:user',
            'system:role',
            'system:menu',
            'system:organization',
            'system:dictionary',
            'system:config',
            'system:audit'
          ]
        }
      }
    },
    async login(email: string, password: string) {
      const result = await authApi.login({ email, password })
      this.token = result.accessToken
      this.profile = {
        userId: String(result.userId),
        nickname: email.split('@')[0] || 'User',
        email,
        permissions: result.permissions ?? [],
        roles: result.roles ?? []
      }
      await this.refreshProfile()
    },
    async refreshProfile() {
      if (!this.token || appConfig.enableMockAuth) {
        return
      }
      try {
        const me = await authApi.me()
        if (me.status != null && me.status !== 1) {
          await forceLogoutToLogin('account_disabled')
          return
        }
        this.profile = {
          userId: String(me.userId),
          nickname: me.nickname || me.email.split('@')[0] || 'User',
          email: me.email,
          status: me.status,
          permissions: me.permissions ?? [],
          roles: me.roles ?? []
        }
        this.bumpSessionVersion()
      } catch (error) {
        const message = error instanceof Error ? error.message : ''
        if (message.includes('用户已禁用')) {
          await forceLogoutToLogin('account_disabled')
        }
        throw error
      }
    },
    logout() {
      this.clearAuth()
    },
    hasPermission(permission?: string) {
      return matchPermission(permission, this.permissionSet)
    },
    hasAnyPermission(permissions: string[]) {
      return permissions.some((p) => this.hasPermission(p))
    }
  },
  persist: {
    key: storageKeys.auth,
    ...persistPresets.auth,
    serializer: {
      serialize: JSON.stringify,
      deserialize: JSON.parse
    }
  }
})
