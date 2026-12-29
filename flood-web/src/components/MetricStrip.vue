<script setup>
import { dateTime } from '../api/observations'
const { points, task } = defineProps({ points: Array, task: Object })
const metrics = task.metrics
const observed = points.reduce((best, p) => p.observed != null && p.observed > (best?.observed ?? -1) ? p : best, null)
const number = (value, digits = 2) => value?.toFixed(digits) ?? '—'
const cards = [
  { label: '模拟洪峰', value: number(task.peakQ), unit: 'm³/s', note: '峰现 ' + dateTime(task.peakAt).slice(5), key: 'simulated', color: '#2164eb' },
  { label: '实测洪峰', value: number(observed?.observed), unit: 'm³/s', note: observed ? '峰现 ' + observed.time.slice(5) : '暂无实测值', key: 'observed', color: '#0aab97' },
  { label: '洪峰误差', value: number(metrics.peakErrorQ), unit: 'm³/s', note: '峰现时间误差 ' + (metrics.peakErrorHours ?? '—') + ' h', key: 'error', color: '#d78a37' },
  { label: '确定性系数 DC', value: number(metrics.dc, 4), note: '均方根误差 ' + number(metrics.rmse) + ' m³/s', key: 'dc', color: '#2164eb' },
]

// 缺测时断开折线，流量和偏差分别按全场范围缩放。
function line(key) {
  const max = Math.max(...points.map(p => Math.abs(p[key]))) || 1
  return points.map((p, i) => {
    if (p[key] == null) return ''
    const y = key === 'error' ? 20 - 18 * p[key] / max : 38 - 36 * p[key] / max
    return (points[i - 1]?.[key] == null ? 'M' : 'L') + i * 79 / (points.length - 1 || 1) + ' ' + y
  }).join(' ')
}
</script>

<template>
  <section class="metrics" aria-label="全场指标">
    <div class="metric" v-for="card in cards" :key="card.key" :style="{ '--accent': card.color }">
      <div class="label">{{ card.label }}</div>
      <div class="value">{{ card.value }} <span>{{ card.unit }}</span></div>
      <div class="note">{{ card.note }}</div>
      <svg v-if="card.key === 'dc' && metrics.dc != null" class="mini ring" viewBox="0 0 48 48" aria-hidden="true">
        <path d="M5 36a21 21 0 1 1 38 0" stroke="#e0edff" stroke-width="5" fill="none" />
        <path d="M5 36a21 21 0 1 1 38 0" pathLength="100" :stroke-dasharray="Math.max(0, metrics.dc) * 100 + ' 100'" stroke="currentColor" stroke-width="5" fill="none" stroke-linecap="round" />
      </svg>
      <svg v-else-if="card.key !== 'dc'" class="mini" viewBox="0 0 80 40" aria-hidden="true">
        <path v-if="card.key === 'error'" d="M0 20H80" stroke="#e1e6ec" />
        <path :d="line(card.key)" fill="none" stroke="currentColor" stroke-linejoin="round" stroke-width="1.8" />
      </svg>
    </div>
  </section>
</template>
