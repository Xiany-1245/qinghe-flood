<script setup>
import { computed, ref, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElIcon } from 'element-plus'
import { ArrowRight } from '@element-plus/icons-vue'
import ChartPanel from '../components/ChartPanel.vue'
import { request, user } from '../api'
import { options } from '../api/forecasts'
import { dateTime } from '../api/observations'
import { errorText } from '../api/work'

const route = useRoute()
const batches = ref([]), batch = ref(), stations = ref([]), points = ref([])
const busy = ref(true), error = ref('')
const metric = ref('累计雨量')
let events, basins
onMounted(async () => {
  try {
    const lists = await Promise.all([options('/events'), request('/basins'), options('/batches')])
    events = lists[0]
    basins = lists[1]
    batches.value = lists[2].filter(b => b.rowCount)
    batch.value = batches.value.find(b => b.batchId === Number(route.query.batch)) || batches.value[0]
    if (!batch.value) busy.value = false
  } catch (e) { error.value = errorText(e) }
})

watch(batch, async b => {
  busy.value = true
  error.value = ''
  points.value = []
  try {
    const event = events.find(e => e.eventId === b.eventId)
    stations.value = basins.find(v => v.basinId === event.basinId).stations.filter(s => s.kind === 'RAIN')
    points.value = await options('/batches/' + b.batchId + '/observations')
  } catch (e) { error.value = errorText(e) }
  finally { busy.value = false }
})

const rain = (row, station) => row.stationRain.find(s => s.stationId === station.stationId)?.rainMm
// 缺测时仅汇总有效记录，并单独显示缺测数。
const data = computed(() => stations.value.map(station => {
  const values = points.value.map(p => rain(p, station))
  const valid = values.filter(v => v != null)
  const max = valid.length ? Math.max(...valid) : null
  return {
    name: station.name, max, missing: values.length - valid.length,
    total: valid.length ? valid.reduce((sum,v) => sum + v, 0) : null,
    time: dateTime(points.value[values.indexOf(max)]?.time),
  }
}))

function download() {
  const lines = [['时间', ...stations.value.map(s => 'P_' + s.name + '(mm)'), '面雨量P(mm)', '蒸发皿EM(mm)', '实测流量Q(m3/s)']]
  for (const p of points.value) lines.push([dateTime(p.time), ...stations.value.map(s=>rain(p,s)), p.rainMm, p.emMm, p.observedQ])
  const link = document.createElement('a')
  link.href = URL.createObjectURL(new Blob(['\uFEFF',lines.map(line=>line.join(',')).join('\r\n')], {type:'text/csv;charset=utf-8'}))
  link.download = '批次-' + batch.value.batchId + '-观测数据.csv'
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href),1000)
}

const option = computed(() => ({
  color: ['#2773ed'], animationDuration: 350,
  grid: { left: 45, top: 46, right: 12, bottom: 38 },
  tooltip: { trigger: 'axis', confine: true, axisPointer: { type: 'shadow' }, valueFormatter: value => value + ' mm' },
  xAxis: { type: 'category', data: data.value.map(s=>s.name), axisTick: { show: false }, axisLine: { lineStyle: { color: '#d5dfed' } } },
  yAxis: { type: 'value', name: '雨量 (mm)', boundaryGap: [0, '12%'], splitLine: { lineStyle: { type: 'dashed', color: '#e3ebef' } } },
  series: [{
    type: 'bar', name: metric.value, barMaxWidth: 42,
    itemStyle: { borderRadius: [5, 5, 0, 0], color: {
      type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
      colorStops: [{ offset: 0, color: '#2467ef' }, { offset: 1, color: '#93c8fc' }],
    } },
    label: { show: true, position: 'top', color: '#244755', fontSize: 13 },
    data: data.value.map(s => s.max == null ? null : +(metric.value === '累计雨量' ? s.total : s.max).toFixed(2)),
  }],
}))
</script>

<template>
  <section class="work panel-title">
    <div class="controls"><h2>观测批次</h2>
      <select v-if="batches.length" v-model="batch" :disabled="busy" aria-label="观测批次">
        <option v-for="b in batches" :key="b.batchId" :value="b">#{{ b.batchId }} · {{ b.fileName }}</option>
      </select>
      <span v-if="error" class="problem">{{ error }}</span>
      <span v-else-if="busy">读取中…</span><RouterLink v-else-if="!batch" to="/observations">暂无数据，查看观测批次</RouterLink>
    </div>
    <button v-if="user.role==='FORECASTER' && points.length" @click="download">导出全场数据</button>
  </section>
  <div v-if="points.length" class="rain-layout" style="margin-top:20px">
    <section>
      <div class="panel-title">
        <h2>雨量站对比</h2>
        <div class="segments">
          <button v-for="name in ['累计雨量', '最大时段雨量']" :key="name" :aria-pressed="metric === name" @click="metric = name">{{ name }}</button>
        </div>
      </div>
      <ChartPanel :option="option" aria-label="六个雨量站降雨量对比" />
    </section>
    <section>
      <div class="panel-title">
        <h2>站点统计</h2>
        <RouterLink :to="{path:'/observations',query:{batch:batch.batchId}}">观测明细 <ElIcon><ArrowRight /></ElIcon></RouterLink>
      </div>
      <div class="table-scroll">
        <table>
          <thead><tr><th>雨量站</th><th>累计 (mm)</th><th>最大 (mm)</th><th>峰值时间</th><th>缺测</th></tr></thead>
          <tbody>
            <tr v-for="row in data" :key="row.name">
              <td>{{ row.name }}</td><td class="sim">{{ row.total?.toFixed(1) ?? '—' }}</td><td>{{ row.max?.toFixed(1) ?? '—' }}</td><td :title="row.time">{{ row.time.slice(5) || '—' }}</td><td>{{ row.missing }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
