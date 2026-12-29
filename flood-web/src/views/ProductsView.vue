<script setup>
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElIcon, ElPagination } from 'element-plus'
import { FolderOpened, Search } from '@element-plus/icons-vue'
import { query, dateTime, pageSize } from '../api/observations'
import { levels, options } from '../api/forecasts'
import ProductDetail from '../components/ProductDetail.vue'
import './forecast.css'

const route = useRoute()
const router = useRouter()
const number = computed(() => route.query.no)
const lookup = ref('')
const events = ref([])
const filters = ref({})
const applied = ref({})
const result = ref({ items: [], total: 0 })
const page = ref(1)
const busy = ref(false)
const error = ref('')

async function load(current = 1) {
  busy.value = true
  error.value = ''
  try {
    if (!events.value.length) events.value = await options('/events')
    result.value = await query('/products', { ...applied.value, page: current })
    page.value = current
  } catch (e) {
    error.value = e.status ? e.message : '暂时无法读取预报产品'
  } finally {
    busy.value = false
  }
}

// 筛选范围按北京时间覆盖起止日期的全天。
function search() {
  const { eventId, from, to } = filters.value
  applied.value = {
    eventId, from: from && from + 'T00:00:00+08:00', to: to && to + 'T23:59:59.999+08:00',
  }
  load()
}

function findProduct() {
  if (lookup.value) router.push({ query: { no: lookup.value } })
}

watch(number, no => {
  if (!no) load(page.value)
}, { immediate: true })
</script>

<template>
  <div class="fc products">
    <ProductDetail v-if="number" :key="number" :number="number" />
    <section v-else>
      <div class="panel-title wrap">
        <div class="heading"><h2>已签发产品</h2><span>共 {{ result.total }} 份</span></div>
        <form class="lookup" @submit.prevent="findProduct">
          <input v-model.trim="lookup" type="search" maxlength="64" aria-label="产品编号" placeholder="输入完整产品编号" required />
          <button class="action" :disabled="!lookup"><ElIcon><Search /></ElIcon>查找</button>
        </form>
      </div>
      <form class="actions filters-row" @submit.prevent="search">
        <select v-model="filters.eventId" aria-label="筛选洪水场次">
          <option :value="undefined">全部场次</option>
          <option v-for="event in events" :key="event.eventId" :value="event.eventId">{{ event.code }}</option>
        </select>
        <div class="dates">
          <span>签发日期</span>
          <input v-model="filters.from" type="date" aria-label="签发开始日期" :max="filters.to" />至
          <input v-model="filters.to" type="date" aria-label="签发结束日期" :min="filters.from" />
        </div>
        <button class="action" :disabled="busy">查询</button>
        <button type="button" class="text-button" :disabled="busy" @click="filters = {}; search()">重置</button>
      </form>
      <p v-if="error" class="hint alarm" role="alert">{{ error }}</p>
      <div v-else-if="busy" class="placeholder">正在查询…</div>
      <div v-else-if="!result.total" class="placeholder">
        <ElIcon :size="40"><FolderOpened /></ElIcon>
        <span>{{ applied.eventId || applied.from || applied.to ? '没有符合条件的产品' : '暂无已签发产品' }}</span>
        <RouterLink to="/?view=tasks">查看预报任务</RouterLink>
      </div>
      <div v-else class="table-scroll">
        <table>
          <thead><tr><th>产品编号</th><th>场次</th><th>起报时间</th><th>洪峰 (m³/s)</th><th>峰现时间</th><th>预警等级</th><th>操作</th></tr></thead>
          <tbody>
            <tr v-for="item in result.items" :key="item.productNo">
              <td><RouterLink :to="{ query: { no: item.productNo } }">{{ item.productNo }}</RouterLink></td>
              <td data-label="场次">{{ events.find(e => e.eventId === item.eventId)?.code ?? item.eventId }}</td>
              <td data-label="起报时间">{{ dateTime(item.forecastAt) }}</td>
              <td data-label="洪峰 (m³/s)">{{ item.peakQ?.toFixed(2) }}</td>
              <td data-label="峰现时间">{{ dateTime(item.peakAt) }}</td>
              <td><span class="tag" :class="item.severity">{{ levels[item.severity] }}</span></td>
              <td><div class="actions">
                <RouterLink :to="{ query: { no: item.productNo } }">查看产品</RouterLink>
                <RouterLink :to="{ query: { no: item.productNo, tab: 'trace' } }">追溯</RouterLink>
              </div></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="pagination" v-if="result.total > pageSize">
        <ElPagination :current-page="page" :total="result.total" :page-size="pageSize" layout="prev, pager, next" :disabled="busy" @current-change="load" />
      </div>
    </section>
  </div>
</template>

<style scoped>
.lookup { display: flex; gap: 8px; }
.lookup input { width: 220px; }
th, td { padding-inline: 16px; }
td { height: 58px; }
td .actions, .pagination { justify-content: flex-end; }
@media(max-width: 740px) {
  .lookup { width: 100%; }
  .lookup input { flex: 1; width: auto; }
  table, tbody { display: block; }
  thead { display: none; }
  tr { display: grid; grid-template-columns: 1fr auto; gap: 12px; align-items: center; padding: 16px; border-top: 1px solid var(--stroke); }
  td { padding: 0; height: auto; border: none; }
  td[data-label], td:last-child { grid-column: 1 / -1; }
  td[data-label]::before { content: attr(data-label); float: left; color: var(--muted); }
  td:nth-child(6) { grid-area: 1 / 2; }
}
</style>
