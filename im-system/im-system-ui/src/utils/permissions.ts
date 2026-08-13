/**
 * 控制台权限点，与后端 permission-catalog.json / sys_role.permissions 对齐。
 */
export const CONSOLE_PERMISSIONS = [
  'im:user',
  'im:group',
  'im:message',
  'im:relationship',
  'im:notice',
  'im:sticker',
  'im:user-sticker',
  'im:sensitive',
  'im:review',
  'im:security',
  'im:risk',
  'im:monitor',
  'im:livekit',
  'im:analytics',
  'im:release',
  'im:i18n',
  'im:push',
  'im:call',
  'im:oss',
  'im:leaf',
  'system:user',
  'system:role',
  'system:menu',
  'system:organization',
  'system:dictionary',
  'system:config',
  'system:audit'
] as const

/**
 * 将后端通配权限展开为控制台细粒度权限（如 im:* → im:user）。
 */
export function expandPermissions(granted: string[]): Set<string> {
  const set = new Set(granted.filter(Boolean))

  if (set.has('*') || set.has('*:*')) {
    CONSOLE_PERMISSIONS.forEach((p) => set.add(p))
    return set
  }

  if (set.has('im:*')) {
    CONSOLE_PERMISSIONS.filter((p) => p.startsWith('im:')).forEach((p) => set.add(p))
  }

  if (set.has('system:*')) {
    CONSOLE_PERMISSIONS.filter((p) => p.startsWith('system:')).forEach((p) => set.add(p))
  }

  return set
}

export function matchPermission(required: string | undefined, granted: Set<string>): boolean {
  if (!required) {
    return true
  }
  if (granted.has(required) || granted.has('*') || granted.has('*:*')) {
    return true
  }

  const [resource] = required.split(':')
  if (granted.has(`${resource}:*`)) {
    return true
  }

  for (const entry of granted) {
    if (!entry.includes('*')) {
      continue
    }
    const prefix = entry.replace('*', '')
    if (required.startsWith(prefix)) {
      return true
    }
  }

  return false
}
