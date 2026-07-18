import type { App } from 'vue'
import { registerPermissionDirective } from './permission'

export function registerDirectives(app: App) {
  registerPermissionDirective(app)
}
