/** Quartz 6 段 Cron 单段合法字符 */
const CRON_PART = /^[\d*/,\-?A-Z#LW]+$/i

/** 校验 Quartz 6 段 Cron 表达式（按段校验，允许空格分隔） */
export function isValidQuartzCron(expr?: string | null): boolean {
  const trimmed = expr?.trim()
  if (!trimmed) return false
  const parts = trimmed.split(/\s+/)
  if (parts.length !== 6) return false
  return parts.every((part) => CRON_PART.test(part))
}
