<script setup>
import { computed, ref } from 'vue'
import { ElIcon } from 'element-plus'
import { ArrowRight } from '@element-plus/icons-vue'
import ChartPanel from '../components/ChartPanel.vue'
import FlowTable from '../components/FlowTable.vue'
import MetricStrip from '../components/MetricStrip.vue'
import { points, peak } from '../data/sample'

const range = ref('全场')
const center = points.indexOf(peak)
const rows = computed(() => range.value === '全场' ? points : points.slice(center - 6, center + 7))
const warning = 500

// 保留各时段原始数值，悬停查看同一时刻的模拟值和实测值。
const option = computed(() => ({
  animationDuration: 360,
  textStyle: { fontFamily: 'Segoe UI, Microsoft YaHei, sans-serif', color: '#6b7c91' },
  tooltip: {
    trigger: 'axis', confine: true, borderWidth: 0, padding: [12, 16],
    valueFormatter: value => value.toFixed(2) + ' m³/s',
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
    min: 0, max: warning, interval: 100, axisLabel: { margin: 12 },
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
        label: { position: 'insideEndBottom', formatter: '警戒流量 ' + warning, color: '#bc6d1d', distance: 8 },
        data: [{ yAxis: warning }],
      },
      markPoint: {
        symbol: 'circle', symbolSize: 12, itemStyle: { color: '#2164eb', borderColor: 'white', borderWidth: 2 },
        label: { position: 'top', distance: 6, formatter: peak.simulated.toFixed(2),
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
  <MetricStrip />
  <section>
    <div class="panel-title">
      <h2>流量过程线</h2>
      <div class="segments">
        <button v-for="name in ['全场', '洪峰时段']" :key="name" :aria-pressed="range === name" @click="range = name">{{ name }}</button>
      </div>
    </div>
    <ChartPanel :option="option" aria-label="青河水文站模拟流量与实测流量对比" />
  </section>
  <section>
    <div class="panel-title">
      <h2>洪峰前后时段</h2>
      <RouterLink to="/records">全部明细 <ElIcon><ArrowRight /></ElIcon></RouterLink>
    </div>
    <FlowTable :rows="points.slice(center - 2, center + 3)" />
  </section>
</template>
