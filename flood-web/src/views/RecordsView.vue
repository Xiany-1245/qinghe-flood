<script setup>
import { computed, ref, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElIcon, ElPagination } from 'element-plus'
import { Calendar, ArrowDown } from '@element-plus/icons-vue'
import FlowTable from '../components/FlowTable.vue'
import { request, user } from '../api'
import { options, exportErrors, kinds } from '../api/forecasts'
import { dateTime } from '../api/observations'
import { errorText } from '../api/work'

const route = useRoute()
const tasks = ref([]), task = ref(), points = ref([])
const page = ref(1), date = ref(''), range = ref('全部时段')
const busy = ref(true), error = ref('')
const size = 10
onMounted(async () => {
  try {
    tasks.value = (await options('/forecasts')).filter(t => t.peakQ != null)
    task.value = tasks.value.find(t => t.taskId === Number(route.query.task)) || tasks.value[0]
    if (!task.value) busy.value = false
  } catch (e) { error.value = errorText(e) }
})

watch(task, async t => {
  busy.value = true
  error.value = date.value = ''
  range.value = '全部时段'
  points.value = []
  try {
    // 已签发产品采用冻结的面雨量，其他任务按观测时刻关联当前批次。
    const [result, source] = await Promise.all([
      request('/forecasts/' + t.taskId),
      t.productNo ? request('/products/' + t.productNo + '/trace') : options('/batches/' + t.batchId + '/observations'),
    ])
    const rows = t.productNo ? source.modelInput.observations : source
    const rain = new Map(rows.map(r => [dateTime(r.time),r.rainMm]))
    points.value = result.points.map(p => ({
      time: dateTime(p.time), rainfall: rain.get(dateTime(p.time)) ?? null, observed: p.observedQ,
      simulated: p.simulatedQ, error: p.observedQ == null ? null : p.simulatedQ - p.observedQ,
    }))
  } catch (e) { error.value = errorText(e) }
  finally { busy.value = false }
})

const dates = computed(() => [...new Set(points.value.map(p => p.time.slice(0,10)))])
const peak = computed(() => points.value.find(p => p.time === dateTime(task.value?.peakAt)))
const filtered = computed(() => {
  const rows = points.value
  if (date.value) return rows.filter(p => p.time.startsWith(date.value))
  if (range.value === '有降雨') return rows.filter(p => p.rainfall > 0)
  const center = rows.indexOf(peak.value)
  return range.value === '洪峰前后' ? rows.slice(Math.max(0,center-6),center+7) : rows
})
watch(filtered, () => { page.value = 1 })
async function download() {
  try { await exportErrors(task.value.taskId) }
  catch (e) { error.value = errorText(e) }
}
</script>

<template>
  <section class="work panel-title">
    <div class="controls">
      <select v-if="tasks.length" v-model="task" :disabled="busy" aria-label="预报任务">
        <option v-for="t in tasks" :key="t.taskId" :value="t">#{{ t.taskId }} · {{ kinds[t.kind] }} · {{ dateTime(t.forecastAt) }}</option>
      </select>
      <span v-if="error" class="problem">{{ error }}</span><span v-else-if="busy">读取中…</span>
      <RouterLink v-else-if="!task" to="/?view=tasks">暂无计算结果，查看预报任务</RouterLink>
      <template v-else>
        <RouterLink :to="{path:'/',query:{task:task.taskId}}">预报详情</RouterLink>
        <span class="soft">{{ task.productNo ? '面雨量取自签发快照' : '面雨量取自当前批次 #' + task.batchId }}</span>
      </template>
    </div>
    <button v-if="user.role==='FORECASTER' && points.length" @click="download">导出误差分析</button>
  </section>
  <section v-if="points.length">
    <div class="panel-title wrap">
      <div class="heading"><h2>时段明细</h2><span>共 {{ filtered.length }} 条</span></div>
      <div class="filters">
        <div class="segments">
          <button v-for="name in ['全部时段', '有降雨', '洪峰前后']" :key="name"
                  :aria-pressed="!date && name === range" @click="date = ''; range = name">{{ name }}</button>
        </div>
        <label class="choose-date">
          <ElIcon><Calendar /></ElIcon>
          <select v-model="date" aria-label="筛选观测日期" @change="range = '全部时段'">
            <option value="">全部日期</option>
            <option v-for="day in dates" :key="day">{{ day }}</option>
          </select>
          <ElIcon><ArrowDown /></ElIcon>
        </label>
      </div>
    </div>
    <FlowTable :rows="filtered" :peak="peak" :page="page" :size="size" sortable @sort="page = 1" />
    <div class="pagination">
      <span>流量误差 = 模拟流量 − 实测流量</span>
      <ElPagination v-model:current-page="page" :page-size="size" :total="filtered.length" layout="prev, pager, next" />
    </div>
  </section>
</template>
