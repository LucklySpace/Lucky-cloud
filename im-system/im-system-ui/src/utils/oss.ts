import { appConfig } from '@/config/app'
import { downloadBlob } from '@/utils/helpers'
import { request } from '@/utils/http'

/**
 * 由 bucket + objectKey 拼出对象访问 URL。
 * base 由 VITE_OSS_BASE_URL 配置（指向 OSS/MinIO 公网读地址或网关路径）；
 * 未配置时退化为相对路径，仅在同源可直读时有效。
 */
export function buildOssObjectUrl(bucketName?: string | null, objectKey?: string | null): string {
  if (!bucketName || !objectKey) return ''
  const base = appConfig.ossBaseUrl.replace(/\/+$/, '')
  const key = String(objectKey).replace(/^\/+/, '')
  return `${base}/${encodeURIComponent(bucketName)}/${key.split('/').map(encodeURIComponent).join('/')}`
}

async function sha256Hex(file: File): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', await file.arrayBuffer())
  return Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('')
}

/**
 * 上传图片到 OSS（经 im-oss 媒体上传端点），返回可访问 URL。
 * 端点默认 `/api/media/image/upload`（同网关）；identifier 用内容哈希。
 * 注意：不同 OSS 部署返回的可能是临时预签名 URL，私有桶下需自行改为稳定地址。
 */
export async function uploadImageFile(file: File, prefix?: string): Promise<string> {
  const identifier = await sha256Hex(file)
  const form = new FormData()
  form.append('file', file)
  const url = appConfig.ossUploadUrl || '/api/media/image/upload'
  const vo = await request<{ path?: string; url?: string }>({
    url,
    method: 'post',
    params: prefix ? { identifier, prefix } : { identifier },
    data: form
  })
  return vo?.path || vo?.url || ''
}

/** 下载对象：优先 fetch 成 blob 触发下载；跨域失败时回退为新标签打开。 */
export async function downloadObjectUrl(url: string, filename: string): Promise<void> {
  if (!url) return
  try {
    const response = await fetch(url)
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    downloadBlob(await response.blob(), filename || 'download')
  } catch {
    window.open(url, '_blank', 'noopener')
  }
}
