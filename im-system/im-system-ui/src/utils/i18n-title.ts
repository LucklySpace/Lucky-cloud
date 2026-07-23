type TranslateFn = (key: string) => string

export function menuCodeTitleKey(code?: string) {
  return code?.startsWith('menu.') ? `menuCode.${code.replace(/[.-]/g, '_')}` : undefined
}

export function translateTitle(t: TranslateFn, titleKey?: string, fallback = '') {
  if (titleKey) {
    const resolvedKey = menuCodeTitleKey(titleKey) || titleKey
    const translated = t(resolvedKey)
    if (translated && translated !== resolvedKey && translated !== titleKey) {
      return translated
    }
  }
  return fallback || titleKey || ''
}
