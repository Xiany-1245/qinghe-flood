import { request } from './index'

export const states = {
  READY: '可用', DEGRADED: '降级可用', BLOCKED: '阻止起报', REJECTED: '已拒收',
}

export const pageSize = 10

export function query(path, filters) {
  const params = new URLSearchParams({ size: pageSize })
  for (const [name, value] of Object.entries(filters)) {
    if (value !== '' && value != null) params.set(name, value)
  }
  return request(path + '?' + params)
}

export function submitBatch(path, body, key = crypto.randomUUID()) {
  return request('/batches' + path, {
    method: 'POST', body, headers: { 'Idempotency-Key': key },
  })
}

// 查询、修正和 CSV 模板统一使用北京时间。
const clock = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Shanghai', dateStyle: 'short', timeStyle: 'short',
})
export const dateTime = time => time == null ? '—' : clock.format(new Date(time))
export const localTime = input => input ? input + ':00+08:00' : undefined

export function downloadTemplate(event, basin) {
  const stations = basin.stations.filter(s => s.kind === 'RAIN')
  const columns = ['时间', ...stations.map(s => 'P_' + s.name + '(mm)'), '面雨量P(mm)', '蒸发皿EM(mm)', '实测流量Q(m3/s)']
  const lines = [columns.join(',')]
  for (let i = 0; i < event.periodCount; i++) {
    const time = Date.parse(event.startAt) + i * basin.stepHours * 3600000
    lines.push(dateTime(time) + ','.repeat(columns.length - 1))
  }
  const link = document.createElement('a')
  link.href = URL.createObjectURL(new Blob(['\uFEFF', lines.join('\r\n')], { type: 'text/csv;charset=utf-8' }))
  link.download = event.code + '-观测模板.csv'
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}
