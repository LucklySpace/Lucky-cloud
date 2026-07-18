export type ThemeMode = 'light' | 'dark'

/** Sync app theme to DOM: data-theme for app tokens, .dark for Element Plus. */
export function applyThemeMode(mode: ThemeMode) {
  const root = document.documentElement
  root.dataset.theme = mode
  root.classList.toggle('dark', mode === 'dark')
}

/** 带圆形扩散动画切换主题（从点击位置展开）；不支持时回退为直接切换。 */
export function runThemeTransition(apply: () => void, event?: MouseEvent) {
  if (typeof document.startViewTransition !== 'function') {
    apply()
    return
  }

  const root = document.documentElement
  if (event) {
    const x = event.clientX
    const y = event.clientY
    const r = Math.hypot(
      Math.max(x, window.innerWidth - x),
      Math.max(y, window.innerHeight - y)
    )
    root.style.setProperty('--theme-transition-x', `${x}px`)
    root.style.setProperty('--theme-transition-y', `${y}px`)
    root.style.setProperty('--theme-transition-r', `${r}px`)
    root.classList.add('theme-transition-circle')
  }

  const transition = document.startViewTransition(apply)
  void transition.finished.finally(() => {
    root.classList.remove('theme-transition-circle')
  })
}

export interface BrandingTheme {
  productName?: string | null
  primaryColor?: string | null
}

/** 将十六进制色按比例向白/黑混合，生成 Element Plus 所需的 light-N / dark-2 衍生色。 */
function mix(hex: string, weight: number, toWhite: boolean): string {
  const m = /^#?([0-9a-fA-F]{6})$/.exec(hex.trim())
  if (!m) return hex
  const n = parseInt(m[1], 16)
  const target = toWhite ? 255 : 0
  const ch = (shift: number) => {
    const c = (n >> shift) & 0xff
    return Math.round(c * (1 - weight) + target * weight)
  }
  return `#${[ch(16), ch(8), ch(0)].map((v) => v.toString(16).padStart(2, '0')).join('')}`
}

/**
 * 注入管理台品牌主题：覆盖 --el-color-primary 及其 light-3/5/7/8/9 与 dark-2 衍生色，
 * 以及应用自有 --app-primary。空值则清除（回退默认）。
 */
export function applyBranding(branding: BrandingTheme | null | undefined) {
  const root = document.documentElement
  const color = branding?.primaryColor?.trim()
  if (!color) {
    root.style.removeProperty('--el-color-primary')
    root.style.removeProperty('--app-primary')
    for (const lvl of [3, 5, 7, 8, 9]) root.style.removeProperty(`--el-color-primary-light-${lvl}`)
    root.style.removeProperty('--el-color-primary-dark-2')
    return
  }
  root.style.setProperty('--el-color-primary', color)
  root.style.setProperty('--app-primary', color)
  for (const lvl of [3, 5, 7, 8, 9]) {
    root.style.setProperty(`--el-color-primary-light-${lvl}`, mix(color, lvl / 10, true))
  }
  root.style.setProperty('--el-color-primary-dark-2', mix(color, 0.2, false))
  if (branding?.productName) {
    document.title = branding.productName
  }
}
