import { ref, onMounted } from 'vue'
import { request } from './index'
import { query } from './observations'

export const errorText = e => e.status ? e.message : '连接失败，请稍后重试'
export const dates = (from, to) => ({
  from: from && from + 'T00:00:00+08:00', to: to && to + 'T23:59:59.999+08:00',
})

// 翻页时沿用上次查询条件。
export function useList(path, initial = {}) {
  const rows = ref([]), page = ref(1), total = ref(0)
  const loading = ref(false), error = ref('')
  let applied = initial
  let sequence = 0
  async function load(number = 1, filters = applied) {
    applied = { ...filters }
    const id = ++sequence
    loading.value = true
    error.value = ''
    try {
      const data = await query(path, { ...applied, page: number })
      if (sequence !== id) return
      rows.value = data.items
      total.value = data.total
      page.value = number
    } catch (e) {
      if (sequence === id) error.value = errorText(e)
    } finally {
      if (sequence === id) loading.value = false
    }
  }
  onMounted(() => load())
  return { rows, page, total, loading, error, load }
}

// 相同数据重试沿用原请求号。
export function useAction() {
  const saving = ref(false), problem = ref('')
  let key, signature
  async function save(path, body, method = 'POST') {
    if (saving.value) return
    const current = method + path + JSON.stringify(body)
    if (!key || current !== signature || body instanceof FormData) key = crypto.randomUUID()
    signature = current
    saving.value = true
    problem.value = ''
    try {
      const result = await request(path, { body, method, headers: { 'Idempotency-Key': key } })
      key = null
      signature = null
      return result ?? true
    } catch (e) {
      problem.value = errorText(e)
    } finally {
      saving.value = false
    }
  }
  return { saving, problem, save }
}

export async function downloadCsv(path, name) {
  const blob = await request(path, { download: true })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = name + '.csv'
  a.click()
  setTimeout(() => URL.revokeObjectURL(a.href), 1000)
}
