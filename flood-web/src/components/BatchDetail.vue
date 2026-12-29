<script setup>
import { computed, ref, onMounted } from 'vue'
import { ElIcon, ElPagination } from 'element-plus'
import { ArrowLeft, Refresh } from '@element-plus/icons-vue'
import { request } from '../api'
import { query, submitBatch, dateTime, localTime, states, pageSize } from '../api/observations'
import CorrectionDialog from './CorrectionDialog.vue'

const props = defineProps({ batchId: String, events: Array, basins: Array, canEdit: Boolean })
const path = '/batches/' + encodeURIComponent(props.batchId)
const batch = ref(null)
const event = computed(() => props.events.find(e => e.eventId === batch.value?.eventId))
const stations = computed(() => props.basins.find(b => b.basinId === event.value?.basinId)
  ?.stations.filter(s => s.kind === 'RAIN') || [])
const fieldNames = { time: '观测时间', P: '面雨量', EM: '蒸发量', Q: '实测流量', periodCount: '时段总数' }
const kinds = { MISSING: '缺测', TIME: '时间轴异常', FORMAT: '格式错误', NEGATIVE: '负值' }
const fieldLabel = field => fieldNames[field] || stations.value.find(s => s.code === field)?.name || field
const stationValue = (row, id) => row.stationRain.find(s => s.stationId === id)?.rainMm
const issues = ref(false)
const from = ref('')
const to = ref('')
const lineNo = ref('')
const resolved = ref('')
const blocking = ref('')
const page = ref(1)
const result = ref({ items: [], total: 0 })
const busy = ref(false)
const error = ref('')
const feedback = ref('')
const editor = ref()

// 观测记录按原文件行号检索，质控问题按处理状态和阻断级别检索。
async function load(number = 1) {
  page.value = number
  busy.value = true
  error.value = ''
  try {
    if (!batch.value) {
      batch.value = await request(path)
      issues.value = batch.value.issueCount > 0
    }
    result.value = issues.value
      ? await query('/quality-issues', { page: number, batchId: props.batchId, resolved: resolved.value, blocking: blocking.value })
      : await query(path + '/observations', { page: number, lineNo: lineNo.value, from: localTime(from.value), to: localTime(to.value) })
  } catch (e) {
    error.value = e.status ? e.message : '查询失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

function switchTab(showIssues, line = '') {
  issues.value = showIssues
  lineNo.value = line
  from.value = to.value = resolved.value = blocking.value = ''
  load()
}

async function updated(data, message) {
  batch.value = data
  feedback.value = message
  await load()
}

async function recheck() {
  busy.value = true
  feedback.value = ''
  try {
    await updated(await submitBatch('/' + props.batchId + '/checks'), '重新质控完成')
  } catch (e) {
    error.value = e.status ? e.message : '质控失败，请稍后重试'
    busy.value = false
  }
}

// 从问题清单进入修正时，先读取对应行的当前值。
async function correctIssue(issue) {
  busy.value = true
  try {
    const data = await query(path + '/observations', { lineNo: issue.lineNo })
    editor.value.open(data.items[0], issue)
  } catch (e) {
    error.value = e.status ? e.message : '无法读取该行数据'
  } finally {
    busy.value = false
  }
}

onMounted(() => load())
</script>

<template>
  <section>
    <div class="panel-title wrap">
      <RouterLink to="/observations"><ElIcon><ArrowLeft /></ElIcon>返回批次</RouterLink>
      <div v-if="canEdit && batch && batch.status !== 'REJECTED'" class="actions">
        <button class="outline" :disabled="busy" @click="recheck">
          <ElIcon><Refresh /></ElIcon>重新质控
        </button>
        <RouterLink v-if="!busy && ['READY', 'DEGRADED'].includes(batch.status)" class="primary" style="color: white"
                    :to="{ path: '/', query: { view: 'start', event: batch.eventId, batch: batch.batchId } }">手动起报</RouterLink>
      </div>
    </div>
    <template v-if="batch">
      <div class="summary">
        <div>
          <div class="heading">
            <h2>#{{ batch.batchId }} · {{ batch.fileName }}</h2>
            <span class="badge" :class="batch.status">{{ states[batch.status] }}</span>
          </div>
          <p class="muted">{{ event?.code }} · {{ dateTime(batch.importedAt) }} 导入</p>
        </div>
        <div class="numbers">
          <div>时段数<strong>{{ batch.rowCount }}<small> / {{ event?.periodCount }}</small></strong></div>
          <div>未解决<strong>{{ batch.issueCount }}</strong></div>
          <div>阻断项<strong :class="{ error: batch.blockingCount }">{{ batch.blockingCount }}</strong></div>
        </div>
      </div>
      <p class="feedback" :class="batch.status" role="status">
        <b v-if="feedback">{{ feedback }}。 </b>
        <template v-if="batch.status === 'REJECTED'">文件未通过格式检查，请按下方提示修改 CSV 后重新导入。</template>
        <template v-else-if="batch.status === 'BLOCKED'">还有 {{ batch.blockingCount }} 个阻断项，解决后才能起报。</template>
        <template v-else-if="batch.status === 'DEGRADED'">可以起报，需在预报中说明未解决的质量问题。</template>
        <template v-else>质控通过，数据可用于起报。</template>
      </p>
      <div class="panel-title wrap">
        <div class="segments">
          <button :aria-pressed="!issues" :disabled="busy || batch.status === 'REJECTED'" @click="switchTab(false)">观测明细</button>
          <button :aria-pressed="issues" :disabled="busy" @click="switchTab(true)">质控问题</button>
        </div>
        <div v-if="issues" class="actions">
          <select v-model="resolved" :disabled="busy" aria-label="处理状态" @change="load()">
            <option value="">全部问题</option><option value="false">未解决</option><option value="true">已解决</option>
          </select>
          <select v-model="blocking" :disabled="busy" aria-label="问题级别" @change="load()">
            <option value="">全部级别</option><option value="true">阻断</option><option value="false">提示</option>
          </select>
        </div>
        <form v-else class="actions times" @submit.prevent="load()">
          <input v-model="lineNo" type="number" min="2" placeholder="CSV 行号" aria-label="CSV 行号" />
          <input v-model="from" type="datetime-local" aria-label="起始时间" title="起始时间" :max="to" />
          <span>至</span>
          <input v-model="to" type="datetime-local" aria-label="结束时间" title="结束时间" :min="from" />
          <button class="outline" :disabled="busy">查询</button>
          <button type="button" class="link" :disabled="busy" @click="switchTab(false)">重置</button>
        </form>
      </div>
    </template>
    <p v-if="error" class="feedback error" role="alert">{{ error }} <button @click="load(page)">重试查询</button></p>
    <div v-else-if="busy" class="empty">正在读取数据…</div>
    <div v-else-if="!result.total" class="empty">{{ issues ? '没有符合条件的质控问题' : '没有符合条件的观测记录' }}</div>
    <div v-else class="table-scroll">
      <table v-if="issues">
        <thead>
          <tr><th>行号</th><th>观测时间</th><th>字段</th><th>原值 / 说明</th><th>问题</th><th>级别</th><th>处理状态</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="item in result.items" :key="item.issueId">
            <td>{{ item.lineNo ?? '—' }}</td><td>{{ dateTime(item.time) }}</td>
            <td>{{ fieldLabel(item.field) }}</td>
            <td class="raw">{{ item.rawValue || '空值' }}</td>
            <td>
              {{ kinds[item.kind] || item.kind }}
              <small v-if="!item.resolvedAt && !item.blocking && item.field === 'P'">六站加权补算</small>
              <small v-if="!item.resolvedAt && item.field === 'Q'">暂停精度评价</small>
            </td>
            <td><span class="badge" :class="item.blocking ? 'BLOCKED' : 'DEGRADED'">{{ item.blocking ? '阻断' : '提示' }}</span></td>
            <td>{{ item.resolvedAt ? '已解决' : '未解决' }}<small v-if="item.resolvedAt">{{ dateTime(item.resolvedAt) }}</small></td>
            <td>
              <template v-if="item.lineNo && batch.status !== 'REJECTED'">
                <button v-if="canEdit && !item.resolvedAt" class="link" @click="correctIssue(item)">修正</button>
                <button v-else class="link" @click="switchTab(false, item.lineNo)">查看该行</button>
              </template>
              <span v-else>需重新导入</span>
            </td>
          </tr>
        </tbody>
      </table>
      <table v-else class="readings" :class="{ readonly: !canEdit }">
        <thead>
          <tr>
            <th>行号</th><th>观测时间</th><th>面雨量<small>mm</small></th><th>蒸发量<small>mm</small></th>
            <th>实测流量<small>m³/s</small></th>
            <th v-for="s in stations" :key="s.stationId">{{ s.name }}<small>mm</small></th>
            <th v-if="canEdit">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in result.items" :key="row.lineNo">
            <td>{{ row.lineNo }}</td><td>{{ dateTime(row.time) }}</td>
            <td>{{ row.rainMm ?? '—' }}</td><td>{{ row.emMm ?? '—' }}</td><td>{{ row.observedQ ?? '—' }}</td>
            <td v-for="s in stations" :key="s.stationId">{{ stationValue(row, s.stationId) ?? '—' }}</td>
            <td v-if="canEdit"><button class="link" @click="editor.open(row)">修正</button></td>
          </tr>
        </tbody>
      </table>
    </div>
    <ElPagination v-if="!error && result.total > pageSize" :current-page="page" :total="result.total"
                  :page-size="pageSize" :disabled="busy" layout="total, prev, pager, next" @current-change="load" />
    <CorrectionDialog v-if="canEdit" ref="editor" :batch-id="batchId" :stations="stations"
                      @saved="updated($event, '已保存修正并重新质控')" />
  </section>
</template>
