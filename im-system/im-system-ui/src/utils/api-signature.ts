import { appConfig } from '@/config/app'
import { randomUuid } from '@/utils/random'

/**
 * 接口请求签名（与网关 ApiSignGatewayFilterFactory / ApiSignatureService 一致）。
 * 规范串：METHOD\nPATH\nTIMESTAMP\nNONCE，算法 HMAC-SHA256(规范串, secret) 小写十六进制。
 *
 * 说明：SPA 的密钥随包下发，签名作为防重放 / 防篡改 / 防御纵深，身份与授权仍以 JWT 为准。
 */
export interface ApiSignatureHeaders {
  'X-Ca-Timestamp': string
  'X-Ca-Nonce': string
  'X-Ca-Key-Id': string
  'X-Ca-Signature': string
}

/** 取 URL 的纯路径部分（去查询串），与网关 getRawPath() 对齐。 */
function pathOf(url: string): string {
  const q = url.indexOf('?')
  return q >= 0 ? url.slice(0, q) : url
}

async function hmacSha256Hex(message: string, secret: string): Promise<string> {
  const enc = new TextEncoder()
  const key = await crypto.subtle.importKey(
    'raw',
    enc.encode(secret),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  )
  const buf = await crypto.subtle.sign('HMAC', key, enc.encode(message))
  return Array.from(new Uint8Array(buf))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')
}

/** 是否启用接口签名（与网关开关同步）。 */
export function isApiSignEnabled(): boolean {
  return appConfig.apiSignEnabled && !!appConfig.apiSignSecret
}

/**
 * 为请求计算签名头。method 大写，url 取路径部分。
 * 未启用或缺密钥时返回 null（调用方跳过附加）。
 */
export async function buildApiSignatureHeaders(
  method: string,
  url: string
): Promise<ApiSignatureHeaders | null> {
  if (!isApiSignEnabled()) {
    return null
  }
  const timestamp = String(Date.now())
  const nonce = randomUuid()
  const canonical = `${method.toUpperCase()}\n${pathOf(url)}\n${timestamp}\n${nonce}`
  const signature = await hmacSha256Hex(canonical, appConfig.apiSignSecret)
  return {
    'X-Ca-Timestamp': timestamp,
    'X-Ca-Nonce': nonce,
    'X-Ca-Key-Id': appConfig.apiSignKeyId,
    'X-Ca-Signature': signature
  }
}
