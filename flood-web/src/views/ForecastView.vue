<script setup>
import { computed, ref, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElIcon } from 'element-plus'
import { Plus, List, DataLine, Loading } from '@element-plus/icons-vue'
import { user, request } from '../api'
import { query, dateTime } from '../api/observations'
import { kinds, options, statuses, pending, schemeName } from '../api/forecasts'
import ForecastStart from '../components/ForecastStart.vue'
import ForecastTasks from '../components/ForecastTasks.vue'
import ReplayPanel from '../components/ReplayPanel.vue'
import ForecastReview from '../components/ForecastReview.vue'
import ForecastResult from '../components/ForecastResult.vue'
import './forecast.css'

const route = useRoute()
const canStart = user.value.role === 'FORECASTER'
const start = canStart && route.query.view === 'start'
const list = route.query.view === 'tasks'
const events = ref([])
const schemes = ref([])
const basins = ref([])
const task = ref(null)
const busy = ref(true)
const error = ref('')
const event = computed(() => events.value.find(e => e.eventId === task.value?.eventId))
const basin = computed(() => basins.value.find(b => b.basinId === event.value?.basinId))
const title = start ? '手动起报' : list ? '预报任务' : '洪水预报'
let timer
let closed = false

// 仅在等待计算结果时轮询当前任务，离开详情页即停止。
async function refresh(id) {
  try {
    task.value = await request('/forecasts/' + id)
    if (!closed && pending(task.value)) timer = setTimeout(() => refresh(id), 2500)
  } catch (e) {
    error.value = e.status ? e.message : '获取任务失败，请重试'
  }
}

async function load() {
  busy.value = true
  error.value = ''
  try {
    const [floods, plans, areas] = await Promise.all([options('/events'), options('/schemes'), request('/basins')])
    events.value = floods
    schemes.value = plans
    basins.value = areas
    if (!start && !list) {
      const id = route.query.task || (await query('/forecasts', { kind: 'BUSINESS', size: 1 })).items[0]?.taskId
      if (id && !closed) await refresh(encodeURIComponent(id))
    }
  } catch (e) {
    error.value = e.status ? e.message : '无法连接业务服务'
  } finally {
    busy.value = false
  }
}

onMounted(load)
onUnmounted(() => {
  closed = true
  clearTimeout(timer)
})
</script>

<template>
  <div class="hero">
    <div class="shell hero-body forecast-head">
      <div>
        <h1>{{ title }} <span v-if="task">#{{ task.taskId }} · {{ task.kind !== 'BUSINESS' && task.status === 'READY' ? '已完成' : statuses[task.status] }}</span></h1>
        <div v-if="task" class="meta">
          <span>{{ event?.code }} · {{ kinds[task.kind] }}</span>
          <span>{{ dateTime(task.forecastAt) }} 起报</span>
          <span>{{ schemeName(schemes, task.schemeId) }}</span>
        </div>
        <div v-else class="meta">青河流域 · 青河水文站</div>
      </div>
      <div class="head-actions">
        <RouterLink v-if="!list" class="glass" to="/?view=tasks"><ElIcon><List /></ElIcon>任务列表</RouterLink>
        <RouterLink v-else class="glass" to="/"><ElIcon><DataLine /></ElIcon>最近预报</RouterLink>
        <RouterLink v-if="canStart && !start" class="download" to="/?view=start"><ElIcon><Plus /></ElIcon>手动起报</RouterLink>
      </div>
    </div>
  </div>
  <main class="shell fc">
    <section v-if="error" class="placeholder" role="alert">{{ error }}<button class="action" @click="load">重试</button></section>
    <section v-else-if="busy" class="placeholder">正在加载…</section>
    <ForecastStart v-else-if="start" :events="events" :schemes="schemes" />
    <ForecastTasks v-else-if="list" :events="events" :schemes="schemes" />
    <section v-else-if="!task" class="placeholder">
      <ElIcon :size="38"><DataLine /></ElIcon>
      <h2>暂无预报任务</h2>
      <RouterLink v-if="canStart" class="action" to="/?view=start">选择观测批次并起报</RouterLink>
    </section>
    <section v-else-if="pending(task)" class="placeholder" role="status">
      <ElIcon :size="34" class="is-loading"><Loading /></ElIcon>
      <h2>任务 #{{ task.taskId }} · {{ task.kind !== 'BUSINESS' && task.status === 'READY' ? '已完成' : statuses[task.status] }}</h2>
      计算完成后将自动显示结果
    </section>
    <template v-else>
      <section v-if="task.failure || task.status === 'FAILED'" class="hint alarm">
        {{ task.failure?.message || '计算失败，请检查输入数据' }}
      </section>
      <ForecastReview v-if="task.kind === 'BUSINESS' && task.points?.length" :task="task"
                      :scheme="schemeName(schemes, task.schemeId)" @refresh="refresh(task.taskId)" />
      <ForecastResult v-if="task.points?.length" :task="task" :warning="basin?.thresholds.warnQ" />
      <section v-if="task.points?.length" class="work panel-title">
        <h2>关联数据</h2>
        <div class="controls">
          <RouterLink :to="{path:'/rainfall',query:{batch:task.batchId}}">站点雨情</RouterLink>
          <RouterLink :to="{path:'/records',query:{task:task.taskId}}">时段明细</RouterLink>
          <RouterLink v-if="task.severity && task.severity !== 'NORMAL'" to="/warnings">预警中心</RouterLink>
        </div>
      </section>
      <ReplayPanel v-if="canStart && task.points?.length" :task="task" :schemes="schemes" :purpose="event?.purpose" />
      <section class="panel-title wrap provenance">
        <div class="actions">
          <RouterLink :to="{ path: '/observations', query: { batch: task.batchId } }">观测批次 #{{ task.batchId }}</RouterLink>
          <RouterLink v-if="task.sourceId" :to="{ query: { task: task.sourceId } }">原任务 #{{ task.sourceId }}</RouterLink>
          <span>方案 #{{ task.schemeId }}</span>
          <span>创建于 {{ dateTime(task.createdAt) }}</span>
          <span v-if="task.finishedAt">完成于 {{ dateTime(task.finishedAt) }}</span>
        </div>
        <RouterLink v-if="canStart && task.kind === 'BUSINESS' && ['FAILED','REJECTED','ISSUED'].includes(task.status)"
                    class="action" :to="{ query: { view: 'start', source: task.taskId, event: task.eventId, batch: task.batchId, scheme: task.schemeId } }">重新起报</RouterLink>
      </section>
    </template>
  </main>
</template>
