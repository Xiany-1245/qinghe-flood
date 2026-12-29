<script setup>
import { computed, ref } from 'vue'
import { ElIcon } from 'element-plus'
import { Close } from '@element-plus/icons-vue'
import { dateTime, localTime, submitBatch } from '../api/observations'

const props = defineProps({ batchId: String, stations: Array })
const emit = defineEmits(['saved'])
const dialog = ref()
const row = ref(null)
const issue = ref(null)
const field = ref('P')
const value = ref('')
const reason = ref('')
const saving = ref(false)
const error = ref('')
const fields = computed(() => [
  { code: 'time', label: '观测时间', value: dateTime(row.value.time) },
  { code: 'P', label: '面雨量 (mm)', value: row.value.rainMm },
  { code: 'EM', label: '蒸发量 (mm)', value: row.value.emMm },
  { code: 'Q', label: '实测流量 (m³/s)', value: row.value.observedQ },
  ...props.stations.map(s => ({
    code: s.code, label: s.name + '站雨量 (mm)', stationId: s.stationId,
    value: row.value.stationRain.find(v => v.stationId === s.stationId)?.rainMm,
  })),
])
const current = computed(() => fields.value.find(item => item.code === field.value))

function open(record, problem = null) {
  row.value = record
  issue.value = problem
  field.value = problem?.field || 'P'
  value.value = reason.value = error.value = ''
  dialog.value.showModal()
}

async function save() {
  const change = { lineNo: row.value.lineNo, field: field.value }
  if (field.value === 'time') {
    change.field = 'TIME'
    change.time = localTime(value.value)
  } else {
    change.value = Number(value.value)
    if (current.value.stationId) {
      change.field = 'STATION_RAIN'
      change.stationId = current.value.stationId
    }
  }
  saving.value = true
  try {
    // 修正接口会同时执行质控，直接采用返回的批次状态。
    const data = await submitBatch('/' + props.batchId + '/corrections', { changes: [change], reason: reason.value })
    dialog.value.close()
    emit('saved', data)
  } catch (e) {
    error.value = e.status ? e.message : '修正失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<template>
  <dialog ref="dialog" aria-labelledby="correction-title" @cancel="saving && $event.preventDefault()">
    <form v-if="row" @submit.prevent="save">
      <div class="dialog-head">
        <h2 id="correction-title">修正观测数据</h2>
        <button type="button" aria-label="关闭" :disabled="saving" @click="dialog.close()"><ElIcon><Close /></ElIcon></button>
      </div>
      <p class="muted">第 {{ row.lineNo }} 行 · {{ dateTime(row.time) }}</p>
      <label>修正字段
        <select v-model="field" :disabled="saving" @change="value = ''; error = ''">
          <option v-for="item in fields" :key="item.code" :value="item.code">{{ item.label }}</option>
        </select>
      </label>
      <p class="muted">当前值　{{ current.value ?? '缺测' }}
        <span v-if="issue?.field === field">　原值　{{ issue.rawValue || '空值' }}</span>
      </p>
      <label>修正值
        <input v-if="field === 'time'" v-model="value" required type="datetime-local" />
        <input v-else v-model="value" required type="number" min="0" step="any" placeholder="请输入非负数" />
      </label>
      <label>修正原因
        <textarea v-model.trim="reason" required maxlength="512" rows="3" placeholder="填写核对依据或修正原因"></textarea>
      </label>
      <p v-if="error" role="alert" class="error">{{ error }}</p>
      <div class="actions">
        <button type="button" class="outline" :disabled="saving" @click="dialog.close()">取消</button>
        <button class="primary" :disabled="saving || !reason || value === ''">{{ saving ? '保存中…' : '保存并重新质控' }}</button>
      </div>
    </form>
  </dialog>
</template>
