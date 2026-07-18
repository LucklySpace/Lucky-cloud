export function safeJsonParse<T>(text: string, fallback: T): T {
  if (!text || !text.trim()) {
    return fallback
  }
  try {
    return JSON.parse(text) as T
  } catch (error) {
    return fallback
  }
}

export function prettyJson(value: unknown): string {
  return JSON.stringify(value ?? {}, null, 2)
}

/** 用全新的默认值重置 reactive 状态，再叠加本次需要回填的字段。 */
export function resetReactiveState<T extends object>(
  target: T,
  createDefaults: () => T,
  overrides: Partial<T> = {}
): void {
  Object.assign(target, createDefaults(), overrides)
}

export function wait(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms))
}

export function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  anchor.click()
  URL.revokeObjectURL(url)
}

export function isBlank(value?: string | null): boolean {
  return !value || !value.trim()
}
