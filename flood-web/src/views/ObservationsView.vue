<script setup>
import { computed, ref, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElIcon, ElPagination } from 'element-plus'
import { Download, UploadFilled, DocumentChecked, FolderOpened, ArrowRight } from '@element-plus/icons-vue'
import { user, request } from '../api'
import { states, query, pageSize, submitBatch, downloadTemplate, dateTime } from '../api/observations'
import BatchDetail from '../components/BatchDetail.vue'
import './observations.css'

const route = useRoute()
const router = useRouter()
const canEdit = computed(() => user.value?.role === 'FORECASTER')
const events = ref([])
const basins = ref([])
const selected = ref()
const basin = computed(() => basins.value.find(b => b.basinId === selected.value?.basinId))
const file = ref(null)
const uploading = ref(false)
const importError = ref('')
let uploadKey

function chooseFile(input) {
  file.value = input || null
  importError.value = input && !/\.csv$/i.test(input.name) ? '请选择 CSV 文件' : ''
  uploadKey = crypto.randomUUID()
}

async function upload() {
  uploading.value = true
  importError.value = ''
  const form = new FormData()
  form.append('eventId', selected.value.eventId)
  form.append('file', file.value)
  try {
    const batch = await submitBatch('', form, uploadKey)
    eventId.value = status.value = ''
    page.value = 1
    openBatch(batch.batchId)
  } catch (error) {
    // 结构错误的 CSV 也会生成批次，可直接查看拒收原因。
    if (error.batchId) openBatch(error.batchId)
    else importError.value = error.status === 413 ? '文件过大，请缩小文件后重试' :
      error.status ? error.message : '上传中断，请重试'
  } finally {
    uploading.value = false
  }
}

const eventId = ref('')
const status = ref('')
const page = ref(1)
const result = ref({ items: [], total: 0 })
const busy = ref(false)
const failure = ref('')
const batchId = computed(() => route.query.batch)

function openBatch(batch) {
  router.push({ path: '/observations', query: { batch } })
}

async function load() {
  busy.value = true
  failure.value = ''
  try {
    if (!events.value.length) {
      const [data, list] = await Promise.all([request('/events?size=100'), request('/basins')])
      events.value = data.items
      basins.value = list
      selected.value = data.items.find(e => e.code === 'event4') || data.items[0]
    }
    if (!batchId.value) {
      result.value = await query('/batches', { eventId: eventId.value, status: status.value, page: page.value })
    }
  } catch (error) {
    failure.value = error.status ? error.message : '无法连接业务服务'
  } finally {
    busy.value = false
  }
}

function search(number = 1) {
  page.value = number
  load()
}

onMounted(load)
watch(batchId, id => {
  if (!id) load()
  else chooseFile(null)
})
</script>

<template>
  <div class="obs">
    <p v-if="failure" class="feedback error" role="alert">{{ failure }} <button @click="load">重试</button></p>
    <BatchDetail v-if="batchId && events.length" :key="batchId" :batch-id="batchId"
                 :events="events" :basins="basins" :can-edit="canEdit" />
    <template v-else-if="!batchId">
      <section v-if="canEdit && selected">
        <div class="panel-title">
          <h2>导入观测数据</h2>
          <button class="link" @click="downloadTemplate(selected, basin)"><ElIcon><Download /></ElIcon>下载场次模板</button>
        </div>
        <div class="import-grid">
          <div>
            <label for="event">洪水场次</label>
            <select id="event" v-model="selected" :disabled="uploading" @change="chooseFile(null)">
              <option v-for="e in events" :key="e.eventId" :value="e">
                {{ e.code }} · {{ e.purpose === 'VALIDATION' ? '检验' : '率定' }} · {{ e.periodCount }} 个时段
              </option>
            </select>
            <p class="muted">{{ dateTime(selected.startAt) }} 至 {{ dateTime(selected.endAt) }}</p>
          </div>
          <label class="drop" :class="{ chosen: file }" @dragover.prevent @drop.prevent="!uploading && chooseFile($event.dataTransfer.files[0])">
            <input type="file" accept=".csv" aria-label="选择 CSV 文件" :disabled="uploading"
                   @change="chooseFile($event.target.files[0]); $event.target.value = ''" />
            <ElIcon :size="34"><DocumentChecked v-if="file" /><UploadFilled v-else /></ElIcon>
            <span><b>{{ file?.name || '选择或拖入 CSV 文件' }}</b>
              <small>{{ file ? '点击重新选择' : 'UTF-8 编码 · 每 ' + basin.stepHours + ' 小时一行' }}</small>
            </span>
          </label>
          <button class="primary" :disabled="uploading || !file || !/\.csv$/i.test(file.name)" @click="upload">
            {{ uploading ? '正在质控…' : '导入并质控' }}
          </button>
        </div>
        <p v-if="importError" class="feedback error" role="alert">{{ importError }}</p>
      </section>
      <section>
        <div class="panel-title wrap">
          <div class="heading"><h2>导入批次</h2><span>共 {{ result.total }} 批</span></div>
          <div class="actions">
            <select v-model="eventId" aria-label="筛选场次" :disabled="busy" @change="search()">
              <option value="">全部场次</option>
              <option v-for="e in events" :key="e.eventId" :value="e.eventId">{{ e.code }}</option>
            </select>
            <select v-model="status" aria-label="筛选质控状态" :disabled="busy" @change="search()">
              <option value="">全部状态</option>
              <option v-for="(label, code) in states" :key="code" :value="code">{{ label }}</option>
            </select>
          </div>
        </div>
        <div class="table-scroll">
          <table class="batches">
            <thead><tr><th>批次 / 文件名</th><th>场次</th><th>导入时间</th><th>时段数</th><th>未解决</th><th>阻断项</th><th>质控状态</th><th>操作</th></tr></thead>
            <tbody v-if="!busy && !failure">
              <tr v-for="row in result.items" :key="row.batchId">
                <td><button class="link" @click="openBatch(row.batchId)">#{{ row.batchId }} <span class="filename">{{ row.fileName }}</span></button></td>
                <td data-label="场次">{{ events.find(e => e.eventId === row.eventId)?.code }}</td>
                <td data-label="导入时间">{{ dateTime(row.importedAt) }}</td><td data-label="时段数">{{ row.rowCount }}</td>
                <td data-label="未解决">{{ row.issueCount }}</td><td data-label="阻断项" :class="{ error: row.blockingCount }">{{ row.blockingCount }}</td>
                <td><span class="badge" :class="row.status">{{ states[row.status] }}</span></td>
                <td><button class="link" @click="openBatch(row.batchId)">查看详情<ElIcon><ArrowRight /></ElIcon></button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="busy || !result.total" class="empty">
          <ElIcon :size="36"><FolderOpened /></ElIcon>
          {{ busy ? '正在查询…' : eventId || status ? '没有符合条件的批次' : '暂无导入批次' }}
        </div>
        <ElPagination v-if="result.total > pageSize" :current-page="page" :total="result.total" :page-size="pageSize"
                      :disabled="busy" layout="prev, pager, next" @current-change="search" />
      </section>
    </template>
  </div>
</template>
