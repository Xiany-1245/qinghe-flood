import { request } from './index'
import { query } from './observations'

export const statuses = {
  QUEUED: '待计算', RUNNING: '计算中', FAILED: '计算失败', READY: '待提交',
  REVIEW: '待审核', REJECTED: '已驳回', ISSUED: '已签发',
}
export const kinds = { BUSINESS: '业务预报', REPLAY: '原样重算', COMPARE: '方案对比' }
export const levels = { NORMAL: '正常', ALERT: '达到警戒流量', GUARANTEE: '达到保证流量' }
const labels = { MISSING: '缺测', FORMAT: '格式错误', NEGATIVE: '负值', TIME: '时间轴异常', P: '面雨量', EM: '蒸发量', Q: '实测流量' }
export const qualityNote = text => text.split(' ').map(word => labels[word] || word).join(' · ')
export const pending = task => ['QUEUED', 'RUNNING'].includes(task?.status)
export const schemeName = (schemes, id) => {
  const scheme = schemes.find(s => s.schemeId === id)
  return scheme ? scheme.name + ' · R' + scheme.revision : '方案 #' + id
}

// 下拉选项按接口的分页上限分批读取。
export async function options(path, filters = {}) {
  const data = await query(path, { ...filters, size: 100 })
  for (let page = 2; page <= Math.ceil(data.total / 100); page++) {
    const next = await query(path, { ...filters, page, size: 100 })
    data.items.push(...next.items)
  }
  return data.items
}

export async function exportErrors(id) {
  const file = await request('/forecasts/' + id + '/errors.csv', { download: true })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(file)
  link.download = '预报任务-' + id + '-误差分析.csv'
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}
