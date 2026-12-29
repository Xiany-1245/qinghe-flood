import { ref } from 'vue'
import { messageUrl, user } from './index'
import { query } from './observations'

export const unread = ref(0)
export const online = ref(false)
export const latest = ref(null)
export const revision = ref(0)
let version = 0

export async function countUnread() {
  const id = ++version
  try {
    const data = await query('/messages', { unread: true, size: 1 })
    if (version === id) unread.value = data.total
  } catch {
    // 下次连接成功时重新同步未读数。
  }
}

// 首帧认证，重连后从业务库补齐断线期间的消息。
export function connectMessages() {
  let socket, retry, delay = 2000, stopped = false
  function connect() {
    socket = new WebSocket(messageUrl())
    socket.onopen = () => socket.send(JSON.stringify({ type: 'AUTH', accessToken: sessionStorage.getItem('accessToken') }))
    socket.onmessage = event => {
      const frame = JSON.parse(event.data)
      if (frame.type === 'AUTH_OK') {
        online.value = true
        delay = 2000
      } else if (frame.type === 'MESSAGE') latest.value = frame.data
      else return
      revision.value++
      countUnread()
    }
    socket.onclose = () => {
      online.value = false
      if (stopped || !user.value) return
      retry = setTimeout(connect, delay)
      delay = Math.min(30000, delay * 2)
    }
  }
  connect()
  return () => {
    stopped = true
    clearTimeout(retry)
    socket.onmessage = socket.onopen = socket.onclose = null
    socket.close()
    version++
    online.value = false
    latest.value = null
    unread.value = 0
  }
}
