<script setup>
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElIcon } from 'element-plus'
import { Promotion } from '@element-plus/icons-vue'
import { request } from '../api'
import { options, schemeName } from '../api/forecasts'
import { states, dateTime, localTime } from '../api/observations'

const props = defineProps({ events: Array, schemes: Array })
const router = useRouter()
const { query } = useRoute()
const sourceId = Number(query.source) || undefined
const active = props.schemes.filter(s => s.status === 'ACTIVE')
const scheme = ref(active.find(s => s.schemeId === Number(query.scheme)) || active.find(s => s.isDefault) || active[0])
const event = ref(props.events.find(e => e.eventId === Number(query.event)) || props.events.find(e => e.code === 'event4') || props.events[0])
const batches = ref([])
const batch = ref()
const forecastAt = ref('')
const edit = ref(false)
const initial = ref({})
const reason = ref('')
const labels = { WU: '上层蓄水', WL: '下层蓄水', WD: '深层蓄水', S: '自由水', QS: '地表径流', QI: '壤中流', QG: '地下径流' }
const weather = ref(null)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const allowed = b => ['READY', 'DEGRADED'].includes(b?.status) && !b.blockingCount
const ready = computed(() => allowed(batch.value) && scheme.value && weather.value && !saving.value)
let lastBody
let key

watch(event, async current => {
  if (!current) return
  forecastAt.value = dateTime(current.startAt).replace(' ', 'T')
  initial.value = { ...current.initialState }
  edit.value = false
  reason.value = ''
  batches.value = []
  batch.value = null
  loading.value = true
  error.value = ''
  try {
    batches.value = await options('/batches', { eventId: current.eventId })
    batch.value = batches.value.find(b => b.batchId === Number(query.batch)) || batches.value.find(allowed)
  } catch (e) {
    error.value = e.status ? e.message : '无法获取观测批次'
  } finally {
    loading.value = false
  }
}, { immediate: true })

// 仅汇总当前批次的雨情，模型输入由业务服务生成。
watch(batch, async selected => {
  weather.value = null
  if (!allowed(selected)) return
  error.value = ''
  try {
    const rows = await options('/batches/' + selected.batchId + '/observations')
    if (selected !== batch.value) return
    const rain = rows.map(r => r.rainMm)
    weather.value = { sum: rain.reduce((a, b) => a + b, 0), max: Math.max(...rain) }
  } catch (e) {
    if (selected === batch.value) error.value = e.status ? e.message : '无法读取雨情'
  }
})

async function submit() {
  if (!ready.value) return
  const body = {
    batchId: batch.value.batchId, schemeId: scheme.value.schemeId, forecastAt: localTime(forecastAt.value),
    initialState: edit.value ? initial.value : undefined, sourceId,
    changeReason: edit.value || sourceId ? reason.value : undefined,
  }
  // 网络中断后重发相同参数，沿用原请求号。
  const signature = JSON.stringify(body)
  if (signature !== lastBody) key = crypto.randomUUID()
  lastBody = signature
  saving.value = true
  error.value = ''
  try {
    const receipt = await request('/forecasts', { method: 'POST', body, headers: { 'Idempotency-Key': key } })
    await router.replace({ path: '/', query: { task: receipt.taskId } })
  } catch (e) {
    error.value = e.status ? e.message : '连接中断，可重试或查看任务列表'
    saving.value = false
  }
}
</script>

<template>
  <form v-if="event" class="start" @submit.prevent="submit">
    <section>
      <div class="panel-title">
        <h2>{{ sourceId ? '基于任务 #' + sourceId + ' 重新起报' : '起报设置' }}</h2>
        <RouterLink to="/observations">观测数据</RouterLink>
      </div>
      <fieldset :disabled="saving">
        <label>洪水场次
          <select v-model="event" :disabled="loading || !!sourceId">
            <option v-for="item in events" :key="item.eventId" :value="item">{{ item.code }} · {{ dateTime(item.startAt).slice(0,10) }} · {{ item.purpose === 'VALIDATION' ? '检验' : '率定' }}</option>
          </select>
        </label>
        <label>起报时间（北京时间）
          <input type="datetime-local" v-model="forecastAt" required />
        </label>
        <label>观测批次
          <select v-model="batch" required :disabled="loading || !batches.length">
            <option :value="undefined" disabled>{{ loading ? '正在加载…' : batches.length ? '暂无可用批次' : '请先导入观测数据' }}</option>
            <option v-for="item in batches" :key="item.batchId" :value="item" :disabled="!allowed(item)">
              #{{ item.batchId }} · {{ item.fileName }} · {{ states[item.status] }}
            </option>
          </select>
        </label>
        <label>预报方案
          <select v-model="scheme" required :disabled="!active.length">
            <option v-if="!active.length" disabled :value="undefined">暂无启用方案</option>
            <option v-for="item in active" :key="item.schemeId" :value="item">
              {{ schemeName(active, item.schemeId) }}{{ item.isDefault ? '（默认）' : '' }}
            </option>
          </select>
        </label>
      </fieldset>
      <div v-if="batch" class="check">
        <div class="actions">
          <b :class="{ caution: batch.issueCount }">{{ states[batch.status] }}</b>
          <span>{{ batch.rowCount }} 个时段</span>
          <span v-if="weather">累计面雨量 {{ weather.sum.toFixed(1) }} mm</span>
          <span v-if="weather">最大时段雨量 {{ weather.max.toFixed(1) }} mm</span>
          <RouterLink :to="{ path: '/observations', query: { batch: batch.batchId } }">
            质控报告 · {{ batch.issueCount }} 项未解决
          </RouterLink>
        </div>
      </div>
    </section>
    <section>
      <div class="panel-title">
        <h2>模型初始状态</h2>
        <label class="actions"><input type="checkbox" v-model="edit" :disabled="saving" />手动修正</label>
      </div>
      <fieldset class="state-values" :disabled="saving || !edit">
        <label v-for="(label, code) in labels" :key="code">{{ label }} · {{ code }}
          <input v-if="edit" type="number" min="0" step="any" v-model.number="initial[code]" required />
          <strong v-else>{{ event.initialState[code] }}</strong>
          <small v-if="edit">原值 {{ event.initialState[code] }}</small>
        </label>
      </fieldset>
      <label v-if="edit || sourceId" class="reason">{{ sourceId ? '重新起报原因' : '修正原因' }}
        <textarea rows="2" v-model.trim="reason" :disabled="saving" required maxlength="512" placeholder="请填写调整依据"></textarea>
      </label>
      <div class="panel-title wrap submit">
        <span v-if="error" class="alarm" role="alert">{{ error }}</span>
        <span v-else>计算时段　{{ dateTime(event.startAt) }} 至 {{ dateTime(event.endAt) }}</span>
        <button type="submit" class="action" :disabled="!ready || ((edit || sourceId) && !reason)">
          <ElIcon><Promotion /></ElIcon>{{ saving ? '正在起报…' : '确认起报' }}
        </button>
      </div>
    </section>
  </form>
  <section v-else class="placeholder">暂无可用洪水场次</section>
</template>
