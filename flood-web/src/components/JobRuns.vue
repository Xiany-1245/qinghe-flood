<script setup>
import { ref, watch, onUnmounted } from 'vue'
import { request } from '../api'
import { dateTime } from '../api/observations'
import { dates, useList, errorText } from '../api/work'
import ListFooter from './ListFooter.vue'
import WorkDialog from './WorkDialog.vue'

const props = defineProps({ jobs: Array, jobId: Number, runId: Number })
const { rows, total, page, error, loading, load } = useList('/job-runs', { jobId: props.jobId })
const job = ref(props.jobId), from = ref(''), to = ref(''), detail = ref()
const labels = { WAITING: '待执行', RUNNING: '执行中', SUCCESS: '成功', FAILED: '失败' }
let timer
const running = row => ['WAITING','RUNNING'].includes(row.status)
watch(rows, data => {
  clearTimeout(timer)
  if (data.some(running)) timer = setTimeout(() => load(page.value), 4000)
  if (detail.value) detail.value = data.find(r => r.runId === detail.value.runId) || detail.value
})
onUnmounted(() => clearTimeout(timer))

async function show(id) {
  try { detail.value = await request('/job-runs/' + id) }
  catch (e) { error.value = errorText(e) }
}
</script>

<template>
  <form class="bar controls" @submit.prevent="load(1,{jobId:job,...dates(from,to)})">
    <select aria-label="执行计划" v-model="job"><option :value="undefined">全部计划</option><option v-for="j in jobs" :key="j.jobId" :value="j.jobId">{{ j.code }}</option></select>
    <input type="date" aria-label="开始日期" v-model="from" :max="to" />至<input type="date" aria-label="截止日期" v-model="to" :min="from" />
    <button class="primary">查询</button>
    <button v-if="runId" type="button" @click="show(runId)">本次执行 #{{ runId }}</button>
  </form>
  <div class="table-scroll"><table>
    <thead><tr><th>执行编号</th><th>计划</th><th>计划时间</th><th>状态</th><th>耗时 (ms)</th><th>操作</th></tr></thead>
    <tbody><tr v-for="r in rows" :key="r.runId">
      <td>#{{ r.runId }}</td><td>{{ jobs.find(j=>j.jobId===r.jobId)?.code || r.jobId }}</td><td>{{ dateTime(r.plannedAt) }}</td>
      <td><span class="pill" :class="{good:r.status==='SUCCESS',danger:r.status==='FAILED'}">{{ labels[r.status] || r.status }}</span></td>
      <td>{{ r.elapsedMs ?? '—' }}</td><td><button @click="show(r.runId)">执行详情</button></td>
    </tr></tbody>
  </table></div>
  <ListFooter :page="page" :total="total" :loading="loading" :error="error" @page="load" />
  <WorkDialog v-if="detail" :title="'执行详情 #' + detail.runId" @cancel="detail=null">
    <p>{{ labels[detail.status] }} · 计划 #{{ detail.jobId }}</p>
    <p>计划时间　{{ dateTime(detail.plannedAt) }}</p>
    <p>开始时间　{{ dateTime(detail.startedAt) }}</p>
    <p>结束时间　{{ dateTime(detail.endedAt) }}</p>
    <p>执行耗时　{{ detail.elapsedMs ?? '—' }} ms</p>
    <p v-if="detail.taskId">预报任务 #{{ detail.taskId }}</p>
    <p v-if="detail.error" class="problem">{{ detail.error }}</p>
  </WorkDialog>
</template>
