<script setup>
import { computed, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { request } from '../api'
import { errorText, useAction } from '../api/work'
import { dateTime } from '../api/observations'
import ChartPanel from './ChartPanel.vue'
import WorkDialog from './WorkDialog.vue'

const { task, schemes, purpose } = defineProps({ task: Object, schemes: Array, purpose: String })
const router = useRouter()
const { saving, problem, save } = useAction()
const mode = ref(''), target = ref(), comparison = ref(null)
const source = schemes.find(s => s.schemeId === task.schemeId)
const targets = schemes.filter(s => ['TRIAL','ACTIVE'].includes(s.status) &&
  (!source || (s.modelId === source.modelId && s.paramId !== source.paramId)))

async function start() {
  const body = mode.value === 'compare' ? { targetSchemeId: target.value } : undefined
  const result = await save('/forecasts/' + task.taskId + '/' + mode.value, body)
  if (result) router.push({ path: '/', query: { task: result.taskId } })
}

onMounted(async () => {
  if (task.kind === 'BUSINESS') return
  try {
    comparison.value = await request('/forecasts/' + task.taskId + '/differences')
  } catch (e) { problem.value = errorText(e) }
})

const option = computed(() => ({
  tooltip: { trigger: 'axis', confine: true },
  legend: { top: 0 },
  grid: { top: 52, left: 54, right: 22, bottom: 32 },
  xAxis: { type: 'category', data: comparison.value.points.map(p => dateTime(p.time).slice(5)), axisLabel: { hideOverlap: true } },
  yAxis: { type: 'value', name: '流量 (m³/s)' },
  series: [
    { type: 'line', name: '原预报', color: '#205edb', data: comparison.value.points.map(p => p.originalQ) },
    { type: 'line', name: '本次计算', color: '#ed962e', lineStyle: { type: 'dashed' }, data: comparison.value.points.map(p => p.simulatedQ) },
  ],
}))
</script>

<template>
  <section v-if="task.kind === 'BUSINESS'" class="panel-title work">
    <div class="heading"><h2>历史复盘</h2><span>{{ purpose === 'VALIDATION' ? '独立检验场次仅支持原样重算' : '保留原任务及签发结果' }}</span></div>
    <div class="controls">
      <button class="outline" @click="mode = 'replay'; problem = ''">原样重算</button>
      <button v-if="purpose === 'CALIBRATION'" class="outline" @click="mode = 'compare'; problem = ''">方案对比</button>
    </div>
    <WorkDialog v-if="mode" :title="mode === 'replay' ? '原样重算' : '方案对比'" :busy="saving" :problem="problem"
                :disabled="mode === 'compare' && !target" confirm="开始计算" @cancel="mode = ''" @save="start">
      <p>沿用任务 #{{ task.taskId }} 冻结的输入，单独生成计算结果，不签发产品、不触发预警。</p>
      <template v-if="mode === 'compare'">
        <label v-if="targets.length">同一模型的其他参数方案
          <select v-model="target" required><option v-for="s in targets" :key="s.schemeId" :value="s.schemeId">{{ s.name }} · R{{ s.revision }} · 参数 #{{ s.paramId }}</option></select>
        </label>
        <p v-else>暂无其他可对比的试用或启用方案。</p>
      </template>
    </WorkDialog>
  </section>
  <section v-else class="work">
    <div class="panel-title"><h2>结果对比</h2><RouterLink :to="{ query: { task: task.sourceId } }">原任务 #{{ task.sourceId }}</RouterLink></div>
    <p v-if="problem" class="problem">{{ problem }}</p>
    <template v-if="comparison">
      <p class="bar" :class="{ good: !comparison.differenceCount }">共 {{ comparison.points.length }} 个时段，{{ comparison.differenceCount }} 个时段存在差异</p>
      <ChartPanel :option="option" aria-label="原预报与本次计算流量对比" />
      <details class="bar">
        <summary>逐时段差异（m³/s）</summary>
        <div class="table-scroll"><table>
          <thead><tr><th>时间</th><th>原预报</th><th>本次计算</th><th>差值</th></tr></thead>
          <tbody><tr v-for="p in comparison.points" :key="p.time">
            <td>{{ dateTime(p.time) }}</td><td>{{ p.originalQ?.toFixed(4) ?? '—' }}</td><td>{{ p.simulatedQ?.toFixed(4) ?? '—' }}</td>
            <td :class="{ danger: p.deltaQ !== 0 }">{{ p.deltaQ == null ? '缺测' : +p.deltaQ.toPrecision(6) }}</td>
          </tr></tbody>
        </table></div>
      </details>
    </template>
  </section>
</template>
