export interface VisitedTab {
  key: string
  fullPath: string
  name: string
  path: string
  title?: string
  titleKey?: string
}

export const MAX_VISITED_TABS = 15
