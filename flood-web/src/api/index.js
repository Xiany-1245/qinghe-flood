import { shallowRef } from 'vue'

export const user = shallowRef(null)
export const notice = shallowRef('')
let expiryTimer

// 登录状态只保留在当前标签页。
export function logout(message = '') {
  clearTimeout(expiryTimer)
  sessionStorage.removeItem('accessToken')
  sessionStorage.removeItem('expiresAt')
  notice.value = message
  user.value = null
}

function startSession(account) {
  const remaining = Number(sessionStorage.getItem('expiresAt')) - Date.now()
  if (remaining <= 0) return logout('登录已过期，请重新登录')
  user.value = account
  expiryTimer = setTimeout(() => logout('登录已过期，请重新登录'), remaining)
}

export async function login(username, password) {
  const result = await request('/auth/login', {
    method: 'POST', body: { username, password }, signal: AbortSignal.timeout(10000),
  })
  sessionStorage.setItem('accessToken', result.accessToken)
  sessionStorage.setItem('expiresAt', Date.now() + result.expiresIn * 1000)
  notice.value = ''
  startSession(result.user)
}

// 刷新页面时从业务服务重新获取身份和角色。
export async function restoreUser() {
  if (!sessionStorage.getItem('accessToken')) return
  try {
    startSession(await request('/auth/me', { signal: AbortSignal.timeout(8000) }))
  } catch (error) {
    if (error.status !== 401) notice.value = '暂时无法确认登录状态，请稍后重试'
  }
}

export async function request(path, { body, headers, download, ...options } = {}) {
  const token = path === '/auth/login' ? null : sessionStorage.getItem('accessToken')
  const multipart = body instanceof FormData
  const response = await fetch('/api/v1' + path, {
    ...options,
    headers: {
      ...(token && { Authorization: 'Bearer ' + token }),
      ...(body && !multipart && { 'Content-Type': 'application/json' }),
      ...headers,
    },
    body: multipart || body == null ? body : JSON.stringify(body),
  })
  if (!response.ok) {
    if (response.status === 401 && token && token === sessionStorage.getItem('accessToken')) {
      logout('登录已失效，请重新登录')
    }
    const error = await response.json().catch(() => ({}))
    throw Object.assign(new Error(error.message || '业务服务暂不可用'), { status: response.status, code: error.code, batchId: error.batchId })
  }
  if (download) return response.blob()
  return response.status === 204 ? null : response.json()
}

export async function getHealth() {
  const response = await fetch('/health', { cache: 'no-store', signal: AbortSignal.timeout(7000) })
  return response.ok && (await response.json()).status === 'UP'
}

export function messageUrl() {
  const url = new URL('/ws/v1/messages', location.origin)
  url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
  return url.href
}
