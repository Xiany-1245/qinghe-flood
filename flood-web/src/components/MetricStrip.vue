<script setup>
import { points, peak, totalRain, dc } from '../data/sample'

// 概览中的小图与主图使用同一组观测时段。
const observed = points.reduce((a, b) => a.observed >= b.observed ? a : b)
const peakTime = point => '峰现 ' + point.time.slice(5)
const cards = [
  { label: '模拟洪峰', value: peak.simulated.toFixed(2), unit: 'm³/s', note: peakTime(peak), key: 'simulated', color: '#2164eb' },
  { label: '实测洪峰', value: observed.observed.toFixed(2), unit: 'm³/s', note: peakTime(observed), key: 'observed', color: '#0aab97' },
  { label: '累计面雨量', value: totalRain.toFixed(1), unit: 'mm', note: '最大时段 ' + Math.max(...points.map(p => p.rainfall)) + ' mm', key: 'rainfall', color: '#378ee9' },
  { label: '确定性系数 DC', value: dc.toFixed(4), note: '均方根误差 ' + Math.sqrt(points.reduce((sum, p) => sum + p.error ** 2, 0) / points.length).toFixed(2) + ' m³/s', key: 'dc', color: '#2164eb' },
]
function line(key) {
  return points.map((p, index) => (index ? 'L' : 'M') + (index * 2) + ' ' + (38 - p[key] / 12)).join(' ')
}
const daily = Array.from({ length: 10 }, (_, i) =>
  points.slice(i * 4, i * 4 + 4).reduce((sum, p) => sum + p.rainfall, 0))
</script>

<template>
  <section class="metrics" aria-label="全场指标">
    <div class="metric" v-for="card in cards" :key="card.key" :style="{ '--accent': card.color }">
      <div class="label">{{ card.label }}</div>
      <div class="value">{{ card.value }} <span>{{ card.unit }}</span></div>
      <div class="note">{{ card.note }}</div>
      <svg v-if="card.key === 'dc'" class="mini ring" viewBox="0 0 48 48" aria-hidden="true">
        <path d="M5 36a21 21 0 1 1 38 0" stroke="#e0edff" stroke-width="5" fill="none" />
        <path d="M5 36a21 21 0 1 1 38 0" pathLength="100" :stroke-dasharray="dc * 100 + ' 100'" stroke="currentColor" stroke-width="5" fill="none" stroke-linecap="round" />
        <path d="M16 26l6 6 11-13" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" />
      </svg>
      <svg v-else-if="card.key === 'rainfall'" class="mini" viewBox="0 0 80 40" aria-hidden="true">
        <rect v-for="(amount, i) in daily" :key="i" :x="i * 8" :y="39 - Math.max(2, amount * .35)"
              width="5" :height="Math.max(2, amount * .35)" rx="1.5" fill="currentColor" :opacity="amount ? 1 : .3" />
      </svg>
      <svg v-else class="mini" viewBox="0 0 80 40" aria-hidden="true">
        <defs>
          <linearGradient :id="card.key" x2="0" y2="1">
            <stop stop-color="currentColor" stop-opacity=".34" /><stop offset="1" stop-color="currentColor" stop-opacity=".03" />
          </linearGradient>
        </defs>
        <path :d="line(card.key) + 'V40 H0Z'" :fill="'url(#' + card.key + ')'" />
        <path :d="line(card.key)" fill="none" stroke="currentColor" stroke-linejoin="round" stroke-width="1.8" />
      </svg>
    </div>
  </section>
</template>
