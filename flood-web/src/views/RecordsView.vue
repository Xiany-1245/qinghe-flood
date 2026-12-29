<script setup>
import { computed, ref, watch } from 'vue'
import { ElIcon, ElPagination } from 'element-plus'
import { Calendar, ArrowDown } from '@element-plus/icons-vue'
import FlowTable from '../components/FlowTable.vue'
import { points, peak } from '../data/sample'

const page = ref(1)
const size = 10
const date = ref('')
const range = ref('全部时段')
const dates = [...new Set(points.map(p => p.time.slice(0, 10)))]
const center = points.indexOf(peak)
const filtered = computed(() => {
  if (date.value) return points.filter(p => p.time.startsWith(date.value))
  if (range.value === '有降雨') return points.filter(p => p.rainfall > 0)
  if (range.value === '洪峰前后') return points.slice(center - 6, center + 7)
  return points
})
watch(filtered, () => { page.value = 1 })
</script>

<template>
  <section>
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
