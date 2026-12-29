<script setup>
import { computed, ref } from 'vue'
import { ElIcon } from 'element-plus'
import { ArrowRight } from '@element-plus/icons-vue'
import ChartPanel from '../components/ChartPanel.vue'
import { points, stations } from '../data/sample'

const metric = ref('累计雨量')
const data = stations.map((name, i) => {
  const values = points.map(p => p.stations[i])
  const max = Math.max(...values)
  return { name, total: values.reduce((a, b) => a + b, 0), max, time: points[values.indexOf(max)].time }
})
const option = computed(() => ({
  color: ['#2773ed'], animationDuration: 350,
  grid: { left: 45, top: 46, right: 12, bottom: 38 },
  tooltip: { trigger: 'axis', confine: true, axisPointer: { type: 'shadow' }, valueFormatter: value => value + ' mm' },
  xAxis: { type: 'category', data: stations, axisTick: { show: false }, axisLine: { lineStyle: { color: '#d5dfed' } } },
  yAxis: { type: 'value', name: '雨量 (mm)', boundaryGap: [0, '12%'], splitLine: { lineStyle: { type: 'dashed', color: '#e3ebef' } } },
  series: [{
    type: 'bar', name: metric.value, barMaxWidth: 42,
    itemStyle: { borderRadius: [5, 5, 0, 0], color: {
      type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
      colorStops: [{ offset: 0, color: '#2467ef' }, { offset: 1, color: '#93c8fc' }],
    } },
    label: { show: true, position: 'top', color: '#244755', fontSize: 13 },
    data: data.map(s => +(metric.value === '累计雨量' ? s.total : s.max).toFixed(2)),
  }],
}))
</script>

<template>
  <div class="rain-layout">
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
        <RouterLink to="/records">面雨量明细 <ElIcon><ArrowRight /></ElIcon></RouterLink>
      </div>
      <div class="table-scroll">
        <table>
          <thead><tr><th>雨量站</th><th>累计 (mm)</th><th>最大 (mm)</th><th>峰值时间</th></tr></thead>
          <tbody>
            <tr v-for="row in data" :key="row.name">
              <td>{{ row.name }}</td><td class="sim">{{ row.total.toFixed(1) }}</td><td>{{ row.max.toFixed(1) }}</td><td :title="row.time">{{ row.time.slice(5) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
