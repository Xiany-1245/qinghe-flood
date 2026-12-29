<script setup>
import { computed, ref } from 'vue'
import { ElIcon, ElPagination } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { user } from '../api'
import { dateTime } from '../api/observations'
import { levels, exportErrors } from '../api/forecasts'
import ChartPanel from './ChartPanel.vue'
import FlowTable from './FlowTable.vue'
import MetricStrip from './MetricStrip.vue'

const { task, warning } = defineProps({ task: Object, warning: Number })
const range = ref('全场')
const page = ref(1)
const labels = { MISSING: '缺测', FORMAT: '格式错误', NEGATIVE: '负值', TIME: '时间轴异常', P: '面雨量', EM: '蒸发量', Q: '实测流量' }
const qualityNote = text => text.split(' ').map(word => labels[word] || word).join(' · ')
const downloadError = ref('')
const points = task.points.map(p => ({
  time: dateTime(p.time), simulated: p.simulatedQ, observed: p.observedQ ?? null,
  error: p.observedQ == null ? null : p.simulatedQ - p.observedQ,
}))
const center = points.findIndex(p => p.time === dateTime(task.peakAt))
const rows = computed(() => range.value === '全场' ? points : points.slice(Math.max(0, center - 6), center + 7))

async function download() {
  downloadError.value = ''
  try {
    await exportErrors(task.taskId)
  } catch (e) {
    downloadError.value = e.status ? e.message : '导出失败，请重试'
  }
}

// 保留各时段原始数值，悬停查看同一时刻的模拟值和实测值。
const option = computed(() => ({
  animationDuration: 360,
  textStyle: { fontFamily: 'Segoe UI, Microsoft YaHei, sans-serif', color: '#6b7c91' },
  tooltip: {
    trigger: 'axis', confine: true, borderWidth: 0, padding: [12, 16],
    valueFormatter: value => value == null ? '缺测' : value.toFixed(2) + ' m³/s',
    axisPointer: { lineStyle: { color: '#91a3bc', type: 'dashed' } },
  },
  legend: { top: 2, right: 10, itemGap: 22, itemWidth: 24, itemHeight: 8, textStyle: { color: '#445773', fontSize: 13 } },
  grid: { top: 51, bottom: 34, left: 48, right: 32 },
  xAxis: {
    type: 'category', data: rows.value.map(p => p.time), boundaryGap: false,
    axisTick: { show: false }, axisLine: { lineStyle: { color: '#dae2ee' } },
    axisLabel: {
      margin: 14, hideOverlap: true,
      interval: range.value === '全场' ? 3 : 1,
      formatter: time => time.slice(5, range.value === '全场' ? 10 : 16),
    },
  },
  yAxis: {
    type: 'value', name: '流量 (m³/s)', nameGap: 25, nameTextStyle: { align: 'left', padding: [0, 0, 0, -32] },
    min: 0, max: ({ max }) => Math.max(warning || 0, Math.ceil(max * 1.15 / 10) * 10), axisLabel: { margin: 12 },
    splitLine: { lineStyle: { color: '#dfe7f1', type: 'dashed' } },
  },
  series: [
    {
      name: '模拟流量', type: 'line', data: rows.value.map(p => p.simulated),
      color: '#2164eb', symbol: 'none', lineStyle: { width: 3 },
      areaStyle: { color: {
        type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
        colorStops: [{ offset: 0, color: 'rgba(39,117,250,.4)' }, { offset: 1, color: 'rgba(39,117,250,.025)' }],
      } },
      markLine: {
        silent: true, symbol: 'none', lineStyle: { type: [6, 5], color: '#e8993c' },
        label: { position: 'insideEndBottom', formatter: '当前警戒流量 ' + warning, color: '#bc6d1d', distance: 8 },
        data: warning ? [{ yAxis: warning }] : [],
      },
      markPoint: {
        symbol: 'circle', symbolSize: 12, itemStyle: { color: '#2164eb', borderColor: 'white', borderWidth: 2 },
        label: { position: 'top', distance: 6, formatter: task.peakQ.toFixed(2),
          color: '#fff', fontWeight: 600, backgroundColor: '#2164eb', borderRadius: 5, padding: [5, 8] },
        data: [{ type: 'max' }],
      },
    },
    {
      name: '实测流量', type: 'line', data: rows.value.map(p => p.observed),
      color: '#08a28d', symbol: 'emptyCircle', symbolSize: 6, lineStyle: { type: 'dashed', width: 2 },
    },
  ],
}))
</script>

<template>
  <MetricStrip :points="points" :task="task" />
  <section v-if="task.qualityNotes?.length || task.metrics.unavailableReason" class="hint caution">
    <p v-if="task.metrics.unavailableReason">{{ task.metrics.unavailableReason }}</p>
    <details v-if="task.qualityNotes?.length">
      <summary>起报时有 {{ task.qualityNotes.length }} 项质控提示</summary>
      <p v-for="(note, i) in task.qualityNotes" :key="i">{{ qualityNote(note) }}</p>
    </details>
  </section>
  <section>
    <div class="panel-title wrap">
      <div class="heading">
        <h2>流量过程线</h2>
        <span v-if="task.severity" class="tag" :class="task.severity">{{ levels[task.severity] }}</span>
      </div>
      <div class="segments">
        <button v-for="name in ['全场', '洪峰时段']" :key="name" :aria-pressed="range === name" @click="range = name">{{ name }}</button>
      </div>
    </div>
    <ChartPanel :option="option" aria-label="模拟流量与实测流量对比" />
  </section>
  <section>
    <div class="panel-title wrap">
      <div class="heading"><h2>计算结果</h2><span>{{ points.length }} 个时段</span></div>
      <button v-if="user.role === 'FORECASTER'" class="text-button" @click="download"><ElIcon><Download /></ElIcon>导出误差分析</button>
    </div>
    <p v-if="downloadError" class="hint alarm" role="alert">{{ downloadError }}</p>
    <FlowTable :rows="points" :peak="points[center]" :page="page" sortable @sort="page = 1" />
    <div class="pagination">
      <span>流量误差 = 模拟流量 − 实测流量</span>
      <ElPagination v-model:current-page="page" :page-size="10" :total="points.length" layout="prev, pager, next" />
    </div>
  </section>
</template>
