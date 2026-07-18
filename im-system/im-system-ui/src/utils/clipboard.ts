/** 写入系统剪贴板；失败时抛出 Error */
export async function copyTextToClipboard(text: string): Promise<void> {
  if (!text) {
    throw new Error('empty')
  }
  if (navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(text)
    return
  }
  const textarea = document.createElement('textarea')
  textarea.value = text
  textarea.setAttribute('readonly', '')
  textarea.style.position = 'fixed'
  textarea.style.left = '-9999px'
  document.body.appendChild(textarea)
  textarea.select()
  const ok = document.execCommand('copy')
  document.body.removeChild(textarea)
  if (!ok) {
    throw new Error('copy failed')
  }
}

/** 供 v-html 代码块 data-copy 属性安全存储原文 */
export function encodeCopyPayload(text: string): string {
  return btoa(unescape(encodeURIComponent(text)))
}

export function decodeCopyPayload(payload: string): string {
  return decodeURIComponent(escape(atob(payload)))
}
