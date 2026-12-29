// 业务请求统一走同源代理，登录后传入访问令牌。
export async function request(path, { token, body, headers, ...options } = {}) {
  const response = await fetch('/api/v1' + path, {
    ...options,
    headers: {
      ...(token && { Authorization: 'Bearer ' + token }),
      ...(body && { 'Content-Type': 'application/json' }),
      ...headers,
    },
    body: body == null ? undefined : JSON.stringify(body),
  })
  if (!response.ok) {
    const error = await response.json().catch(() => ({}))
    throw Object.assign(new Error(error.message || '请求失败'), { status: response.status, code: error.code })
  }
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
