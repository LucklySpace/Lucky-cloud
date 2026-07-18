/// <reference types="vite/client" />

import type { PermissionBinding } from './directives/permission'

declare module 'vue' {
  interface GlobalDirectives {
    permission: PermissionBinding
  }
}

interface ImportMetaEnv {
  readonly VITE_APP_TITLE: string
  readonly VITE_API_BASE_URL: string
  readonly VITE_HTTP_TIMEOUT: string
  readonly VITE_APP_ENABLE_MOCK_AUTH: string
  readonly VITE_APP_DEFAULT_LOCALE: string
  readonly VITE_APP_ROUTE_BASE: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
