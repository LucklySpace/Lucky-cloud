import type { Component } from 'vue'
import {
  Bell,
  Box,
  ChatLineSquare,
  Clock,
  Connection,
  Cpu,
  DataLine,
  Document,
  DocumentChecked,
  Folder,
  Key,
  Link,
  List,
  Menu,
  Monitor,
  Odometer,
  OfficeBuilding,
  Operation,
  Reading,
  Setting,
  Share,
  Tickets,
  Tools,
  UserFilled,
  WarnTriangleFilled
} from '@element-plus/icons-vue'

/** 侧栏/菜单常用图标（显式导入以支持 tree-shaking，避免 `import *` 打进全量图标包）。 */
const MENU_ICON_MAP: Record<string, Component> = {
  Bell,
  Box,
  ChatLineSquare,
  Clock,
  Connection,
  Cpu,
  DataLine,
  Document,
  DocumentChecked,
  Folder,
  Key,
  Link,
  List,
  Menu,
  Monitor,
  Odometer,
  OfficeBuilding,
  Operation,
  Reading,
  Setting,
  Share,
  Tickets,
  Tools,
  UserFilled,
  WarnTriangleFilled
}

export function resolveMenuIcon(iconName?: string): Component {
  if (iconName && iconName in MENU_ICON_MAP) {
    return MENU_ICON_MAP[iconName]
  }
  return Menu
}
