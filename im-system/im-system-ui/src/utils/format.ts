/** 格式化 ISO 时间戳为本地可读字符串 */
export function formatDateTime(value?: string | null): string {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString()
}

/** 千分位数字 */
export function formatInteger(value?: number | string | null): string {
  const n = Number(value ?? 0)
  if (!Number.isFinite(n)) return '0'
  return Math.round(n).toLocaleString()
}

/** 字节数格式化为可读大小（B/KB/MB/GB…） */
export function formatBytes(value?: number | string | null): string {
  const n = Number(value ?? 0)
  if (!Number.isFinite(n) || n <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB', 'PB']
  const i = Math.min(Math.floor(Math.log(n) / Math.log(1024)), units.length - 1)
  const size = n / 1024 ** i
  return `${size.toFixed(i === 0 ? 0 : 2)} ${units[i]}`
}

/** USD 费用（最多 6 位小数，去掉尾随零） */
export function formatUsd(value?: number | string | null): string {
  const n = Number(value ?? 0)
  if (!Number.isFinite(n)) return '0'
  return n.toLocaleString(undefined, { minimumFractionDigits: 0, maximumFractionDigits: 6 })
}
