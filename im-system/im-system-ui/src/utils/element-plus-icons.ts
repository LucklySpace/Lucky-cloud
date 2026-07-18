import * as Icons from '@element-plus/icons-vue'

export const ELEMENT_PLUS_ICON_NAMES = Object.keys(Icons).sort() as (keyof typeof Icons)[]

export function resolveElementPlusIcon(name?: string) {
  if (!name || !(name in Icons)) {
    return Icons.Menu
  }
  return Icons[name as keyof typeof Icons]
}
