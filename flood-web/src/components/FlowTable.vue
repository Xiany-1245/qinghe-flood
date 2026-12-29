<script setup>
import { ref, computed } from 'vue'

const props = defineProps({
  rows: { type: Array, required: true },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  sortable: Boolean,
  peak: Object,
})
const emit = defineEmits(['sort'])
const columns = computed(() => [
  ['time', '观测时间', ''],
  ['rainfall', '面雨量', 'mm'],
  ['observed', '实测流量', 'm³/s'],
  ['simulated', '模拟流量', 'm³/s'],
  ['error', '流量误差', 'm³/s'],
].filter(([key]) => key !== 'rainfall' || Object.hasOwn(props.rows[0] || {}, 'rainfall')))
const sortKey = ref('time')
const ascending = ref(true)
const maxError = computed(() => Math.max(...props.rows.map(p => Math.abs(p.error))) || 1)

function sort(key) {
  ascending.value = sortKey.value === key ? !ascending.value : key === 'time'
  sortKey.value = key
  emit('sort')
}

const visible = computed(() => {
  const start = (props.page - 1) * props.size
  const key = sortKey.value
  const ordered = [...props.rows].sort((a, b) => {
    if (a[key] == null || b[key] == null) return Number(a[key] == null) - Number(b[key] == null)
    const diff = key === 'time' ? a.time.localeCompare(b.time) : a[key] - b[key]
    return ascending.value ? diff : -diff
  })
  return ordered.slice(start, start + props.size)
})
</script>

<template>
  <div class="table-scroll">
    <table class="flow">
      <thead>
        <tr>
          <th v-for="[key, title, unit] in columns" :key="key"
              :aria-sort="sortable && sortKey === key ? (ascending ? 'ascending' : 'descending') : undefined">
            <button :disabled="!sortable" @click="sort(key)">
              {{ title }} <span v-if="unit">({{ unit }})</span>
              <i v-if="sortable" class="sort" :class="{ up: sortKey === key && ascending, down: sortKey === key && !ascending }"></i>
            </button>
          </th>
          <th class="deviation">偏差方向 <span>低估 / 高估</span></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="p in visible" :key="p.time" :class="{ peak: p === peak }">
          <td>{{ p.time.slice(0, 10) }}<span class="hour">{{ p.time.slice(11) }}</span><small v-if="p === peak">洪峰</small></td>
          <td v-if="'rainfall' in p">{{ p.rainfall?.toFixed(1) ?? '—' }}</td>
          <td>{{ p.observed?.toFixed(2) ?? '—' }}</td>
          <td class="sim">{{ p.simulated.toFixed(2) }}</td>
          <td>{{ p.error > 0 ? '+' : '' }}{{ p.error?.toFixed(2) ?? '—' }}</td>
          <td class="deviation">
            <div class="track" aria-hidden="true">
              <i v-if="p.error" :class="{ over: p.error > 0 }" :style="{ width: Math.abs(p.error) / maxError * 50 + '%' }"></i>
            </div>
          </td>
        </tr>
        <tr v-if="!visible.length"><td colspan="6">所选日期没有符合条件的记录</td></tr>
      </tbody>
    </table>
  </div>
</template>
