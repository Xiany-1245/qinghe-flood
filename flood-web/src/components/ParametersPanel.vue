<script setup>
import { ref, watch } from 'vue'
import { request } from '../api'
import { dateTime } from '../api/observations'
import { downloadCsv, errorText, useAction } from '../api/work'
import WorkDialog from './WorkDialog.vue'

const props = defineProps({ params: Array, admin: Boolean })
const emit = defineEmits(['changed'])
const id = ref(), base = ref(), item = ref(), changes = ref([])
const modal = ref(''), file = ref(), form = ref({}), error = ref('')
const { save, saving, problem } = useAction()

watch(id, async current => {
  item.value = null
  base.value = undefined
  error.value = ''
  try {
    const data = await request('/parameters/' + current)
    if (id.value === current) item.value = data
  } catch (e) { error.value = errorText(e) }
})

watch(() => props.params, versions => {
  if (versions.length && !versions.some(p => p.paramId === id.value)) id.value = versions[0].paramId
}, { immediate: true })

async function compare() {
  const selected = base.value
  error.value = ''
  changes.value = []
  if (!selected) return
  try {
    const data = await request('/parameters/' + id.value + '/diff?baseParamId=' + selected)
    if (base.value === selected) changes.value = data
  } catch (e) { error.value = errorText(e) }
}

function open(mode) {
  form.value = mode === '编辑参数' ? { values: { ...item.value.values }, baseParamId: id.value } : {}
  file.value = null
  problem.value = ''
  modal.value = mode
}

async function submit() {
  let result
  if (modal.value === '导入 CSV') {
    const data = new FormData()
    data.append('file', file.value)
    data.append('versionCode', form.value.versionCode)
    data.append('reason', form.value.reason)
    result = await save('/parameters/import', data)
  } else result = await save('/parameters', form.value)
  if (result) {
    modal.value = ''
    id.value = result.paramId
    emit('changed')
  }
}

async function download() {
  try { await downloadCsv('/parameters/' + id.value + '/export', item.value.versionCode + '-参数') }
  catch (e) { error.value = errorText(e) }
}
</script>

<template>
  <div class="controls bar">
    <select v-model="id" aria-label="参数版本"><option v-for="p in params" :key="p.paramId" :value="p.paramId">{{ p.versionCode }}</option></select>
    <select v-model="base" aria-label="对比基准" @change="compare">
      <option :value="undefined">选择对比基准</option>
      <option v-for="p in params" :key="p.paramId" :value="p.paramId" :disabled="id === p.paramId">{{ p.versionCode }}</option>
    </select>
    <button :disabled="!item" @click="download">导出 CSV</button>
    <button v-if="admin" @click="open('导入 CSV')">导入 CSV</button>
    <button v-if="admin" :disabled="!item" class="primary" @click="open('编辑参数')">编辑参数</button>
  </div>
  <p v-if="error" class="problem">{{ error }}</p>
  <template v-if="item">
    <p class="soft bar">{{ dateTime(item.createdAt) }} · {{ item.reason }}</p>
    <div v-if="base" class="bar">
      <h2>差异 {{ changes.length }} 项</h2>
      <p v-for="d in changes" :key="d.name">{{ d.name }}　{{ d.before }} → {{ d.after }}</p>
    </div>
    <div class="tiles bar"><div v-for="(v,k) in item.values" :key="k">{{ k }}<strong>{{ v }}</strong></div></div>
  </template>
  <WorkDialog v-if="modal" :title="modal" :busy="saving" :problem="problem" confirm="保存新版本" @save="submit" @cancel="modal=''">
    <label>新版本号<input v-model.trim="form.versionCode" maxlength="64" required /></label>
    <label v-if="modal === '导入 CSV'">参数文件（可按导出文件格式填写）<input type="file" required accept=".csv" @change="file=$event.target.files[0]" /></label>
    <div v-else class="fields"><label v-for="(_,key) in form.values" :key="key">{{ key }}<input type="number" step="any" required v-model.number="form.values[key]" /></label></div>
    <label>变更原因<textarea v-model.trim="form.reason" required maxlength="512"></textarea></label>
  </WorkDialog>
</template>

<style scoped>
.fields { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 10px; }
.tiles strong { font-size: 15px; overflow-wrap: anywhere; }
</style>
