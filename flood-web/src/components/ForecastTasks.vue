<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { user } from '../api'
import { ElPagination } from 'element-plus'
import { statuses, kinds, pending, schemeName } from '../api/forecasts'
import { query, pageSize, dateTime } from '../api/observations'

defineProps({ events: Array, schemes: Array })
const todo = user.value.role === 'LEADER' ? 'REVIEW' : 'READY'
const filters = ref({})
const applied = ref({})
const page = ref(1)
const tasks = ref({ total: 0, items: [] })
const loading = ref(false)
const error = ref('')
let timer
let version = 0

async function load(number = 1, background = false) {
  const current = ++version
  clearTimeout(timer)
  if (!background) loading.value = true
  error.value = ''
  try {
    const data = await query('/forecasts', { ...applied.value, page: number })
    if (current !== version) return
    tasks.value = data
    page.value = number
    if (data.items.some(pending)) timer = setTimeout(() => load(number, true), 5000)
  } catch (e) {
    if (current === version) error.value = e.status ? e.message : '查询任务失败，请重试'
  } finally {
    if (current === version) loading.value = false
  }
}

function showTodo() {
  filters.value = { status: todo, kind: 'BUSINESS' }
  search()
}

function search() {
  const { from, to, ...values } = filters.value
  applied.value = {
    ...values, from: from && from + 'T00:00:00+08:00', to: to && to + 'T23:59:59.999+08:00',
  }
  load()
}

onMounted(() => load())
onUnmounted(() => {
  version++
  clearTimeout(timer)
})
</script>

<template>
  <section class="tasks">
    <div class="panel-title wrap">
      <div class="heading"><h2>任务列表</h2><span>共 {{ tasks.total }} 条</span></div>
      <div class="actions">
        <button class="text-button" :disabled="loading" @click="showTodo">{{ todo === 'REVIEW' ? '待我审核' : '待提交预报' }}</button>
        <button class="text-button" :disabled="loading" @click="load(page)">刷新列表</button>
      </div>
    </div>
    <form class="actions filters-row" @submit.prevent="search">
      <select v-model="filters.eventId" aria-label="洪水场次">
        <option :value="undefined">全部场次</option>
        <option v-for="e in events" :key="e.eventId" :value="e.eventId">{{ e.code }}</option>
      </select>
      <select v-model="filters.schemeId" aria-label="预报方案">
        <option :value="undefined">全部方案</option>
        <option v-for="s in schemes" :key="s.schemeId" :value="s.schemeId">{{ schemeName(schemes, s.schemeId) }}</option>
      </select>
      <select v-model="filters.status" aria-label="任务状态">
        <option :value="undefined">全部状态</option>
        <option v-for="(label, code) in statuses" :key="code" :value="code">{{ label }}</option>
      </select>
      <select v-model="filters.kind" aria-label="任务类型">
        <option :value="undefined">全部类型</option>
        <option v-for="(label, code) in kinds" :key="code" :value="code">{{ label }}</option>
      </select>
      <div class="dates">
        <span>创建时间</span>
        <input v-model="filters.from" type="date" aria-label="开始日期" :max="filters.to" />至
        <input v-model="filters.to" type="date" aria-label="结束日期" :min="filters.from" />
      </div>
      <button class="action" :disabled="loading">查询</button>
      <button type="button" class="text-button" :disabled="loading" @click="filters = {}; search()">重置</button>
    </form>
    <p v-if="error" class="hint alarm" role="alert">{{ error }}</p>
    <div v-else-if="!tasks.total" class="placeholder">{{ loading ? '正在查询…' : '没有符合条件的预报任务' }}</div>
    <div v-else class="table-scroll">
      <table>
        <thead><tr><th>任务 / 场次</th><th>预报方案</th><th>起报时间</th><th>创建时间</th><th>洪峰 (m³/s)</th><th>状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="row in tasks.items" :key="row.taskId">
            <td><RouterLink :to="{ query: { task: row.taskId } }">#{{ row.taskId }} · {{ events.find(e => e.eventId === row.eventId)?.code }}</RouterLink>
              <small>{{ kinds[row.kind] }}{{ row.runId ? ' · 定时' : '' }}</small></td>
            <td data-label="方案">{{ schemeName(schemes, row.schemeId) }}</td>
            <td data-label="起报">{{ dateTime(row.forecastAt) }}</td>
            <td data-label="创建">{{ dateTime(row.createdAt) }}</td>
            <td data-label="洪峰">{{ row.peakQ?.toFixed(2) ?? '—' }}</td>
            <td><span class="tag" :class="row.status">{{ row.kind !== 'BUSINESS' && row.status === 'READY' ? '已完成' : statuses[row.status] }}</span></td>
            <td><RouterLink :to="{ query: { task: row.taskId } }">
              {{ row.kind === 'BUSINESS' && row.status === todo ? (todo === 'REVIEW' ? '去审核' : '核对结果') : '查看详情' }}
            </RouterLink></td>
          </tr>
        </tbody>
      </table>
    </div>
    <div class="pagination" v-if="tasks.total > pageSize">
      <ElPagination :current-page="page" :page-size="pageSize" :total="tasks.total" layout="prev, pager, next" :disabled="loading" @current-change="load" />
    </div>
  </section>
</template>
