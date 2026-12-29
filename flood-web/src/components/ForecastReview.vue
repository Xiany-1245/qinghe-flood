<script setup>
import { ref, computed, watch } from 'vue'
import { ElIcon } from 'element-plus'
import { Check, Close, Promotion, Stamp } from '@element-plus/icons-vue'
import { request, user } from '../api'
import { levels, qualityNote } from '../api/forecasts'
import { dateTime } from '../api/observations'

const props = defineProps({ task: Object, scheme: String })
const emit = defineEmits(['refresh'])
const dialog = ref()
const action = ref('')
const titles = { submit: '提交审核', reject: '驳回预报', issue: '签发预报' }
const confirmLabels = { submit: '确认提交', reject: '确认驳回', issue: '确认签发' }
const reason = ref('')
const saving = ref(false)
const message = ref('')
const error = ref('')
const product = ref(null)
const stage = computed(() => ({ READY: 0, REVIEW: 1, REJECTED: 2, ISSUED: 2 })[props.task.status])
let key
let lastRequest

// 签发信息来自正式产品，刷新页面后仍能查看。
watch(() => props.task.productNo, async number => {
  if (!number || product.value?.productNo === number) return
  try {
    product.value = await request('/products/' + encodeURIComponent(number))
  } catch {
    message.value = '暂时无法读取签发人和签发时间'
  }
}, { immediate: true })

function open(name) {
  action.value = name
  error.value = ''
  message.value = ''
  dialog.value.showModal()
}

async function confirmReview() {
  const reject = action.value === 'reject'
  if (saving.value || (reject && !reason.value)) return
  const path = '/forecasts/' + props.task.taskId + '/' + action.value
  const body = reject ? { reason: reason.value } : undefined
  // 相同操作重试时保留请求号，修改驳回原因后使用新请求号。
  const signature = path + (body?.reason ?? '')
  if (signature !== lastRequest) key = crypto.randomUUID()
  lastRequest = signature
  saving.value = true
  error.value = ''
  try {
    const result = await request(path, { method: 'POST', headers: { 'Idempotency-Key': key }, body })
    if (action.value === 'issue') product.value = result
  } catch (e) {
    if (e.status !== 409) {
      error.value = e.status ? e.message : '连接中断，请重试或刷新任务状态'
      return
    }
    message.value = '任务状态已变化，已重新读取当前结果。'
  } finally {
    saving.value = false
  }
  dialog.value?.close()
  emit('refresh')
}
</script>

<template>
  <section class="review">
    <div class="panel-title wrap">
      <div class="steps" aria-label="预报审核进度">
        <div v-for="(name, i) in ['预报员提交', '值班长审核', task.status === 'REJECTED' ? '已驳回' : '签发产品']"
             :key="name" :class="{ done: i < stage || task.status === 'ISSUED', current: i === stage && stage < 2, rejected: i === 2 && task.status === 'REJECTED' }">
          <i><ElIcon v-if="i < stage || task.status === 'ISSUED'"><Check /></ElIcon>
            <ElIcon v-else-if="i === 2 && task.status === 'REJECTED'"><Close /></ElIcon>
            <template v-else>{{ i + 1 }}</template>
          </i>{{ name }}
        </div>
      </div>
      <div v-if="task.status !== 'REJECTED'" class="actions" aria-live="polite">
        <template v-if="task.status === 'READY'">
          <button v-if="user.role === 'FORECASTER'" class="action" @click="open('submit')">
            <ElIcon><Promotion /></ElIcon>提交审核
          </button>
          <span v-else>等待预报员提交</span>
        </template>
        <template v-else-if="task.status === 'REVIEW'">
          <template v-if="user.role === 'LEADER'">
            <button class="reject" @click="open('reject')">驳回</button>
            <button class="action" @click="open('issue')"><ElIcon><Stamp /></ElIcon>签发预报</button>
          </template>
          <template v-else>
            <span>已提交，等待值班长审核</span>
            <button class="text-button" @click="emit('refresh')">刷新状态</button>
          </template>
        </template>
        <template v-else-if="task.status === 'ISSUED'">
          <RouterLink :to="{ path: '/products', query: { no: task.productNo } }">查看产品 {{ task.productNo }}</RouterLink>
          <span v-if="product">{{ product.signerName }} · {{ dateTime(product.signedAt) }} 签发</span>
        </template>
      </div>
    </div>
    <p v-if="task.status === 'REJECTED'" class="hint alarm"><b>驳回原因　</b>{{ task.rejectionReason }}</p>
    <p v-if="message" class="hint caution" role="status">{{ message }}</p>
    <dialog ref="dialog" aria-labelledby="review-title" @cancel="saving && $event.preventDefault()">
      <form @submit.prevent="confirmReview">
        <h2 id="review-title">{{ titles[action] }} · 任务 #{{ task.taskId }}</h2>
        <dl>
          <dt>预报方案</dt><dd>{{ scheme }}</dd>
          <dt>起报时间</dt><dd>{{ dateTime(task.forecastAt) }}</dd>
          <dt>模拟洪峰</dt><dd>{{ task.peakQ?.toFixed(2) }} m³/s</dd>
          <dt>峰现时间</dt><dd>{{ dateTime(task.peakAt) }}</dd>
          <dt>预警等级</dt><dd>{{ levels[task.severity] }}</dd>
          <dt>质控提示</dt><dd>
            <template v-if="!task.qualityNotes?.length">无</template>
            <p v-for="(note, i) in task.qualityNotes" :key="i">{{ qualityNote(note) }}</p>
          </dd>
        </dl>
        <label v-if="action === 'reject'">驳回原因
          <textarea v-model.trim="reason" rows="3" maxlength="512" required :disabled="saving" placeholder="请说明需要预报员核对或修正的内容"></textarea>
        </label>
        <p v-else-if="action === 'issue'">将以「{{ user.displayName }}」的名义签发并发布正式产品。签发后原产品不可修改或删除。</p>
        <p v-else>提交后将通知值班长审核。</p>
        <p v-if="error" class="alarm" role="alert">{{ error }}</p>
        <div class="actions">
          <button type="button" :disabled="saving" @click="dialog.close()">取消</button>
          <button class="action" :class="{ danger: action === 'reject' }" :disabled="saving || (action === 'reject' && !reason)">
            {{ saving ? '处理中…' : confirmLabels[action] }}
          </button>
        </div>
      </form>
    </dialog>
  </section>
</template>

<style scoped>
.review { overflow: hidden; }
.steps, .steps > div, .steps i { display: flex; align-items: center; }
.steps { color: var(--muted); font-size: 13px; }
.steps i { width: 24px; height: 24px; border-radius: 50%; background: #eff3f8; justify-content: center; font-style: normal; margin-right: 7px; }
.steps > div + div::before { content: ''; width: clamp(24px, 4vw, 72px); height: 1px; background: #d7dfeb; margin: 0 14px; }
.current { color: var(--blue); font-weight: 600; }
.current i { background: var(--blue); color: white; }
.done { color: #087964; }
.done i { background: #ddf6f0; }
.rejected, .reject { color: #bb3037; }
.rejected i { background: #ffeded; }
.reject { border: 1px solid #efbabb; padding: 8px 18px; border-radius: 8px; }
.reject:hover { background: #fff4f4; }
.review .actions a { font-weight: 600; }
dialog { width: min(440px, 94vw); border: 0; border-radius: 16px; padding: 26px; color: inherit; }
dialog::backdrop { background: #10254366; }
dl { display: grid; grid-template-columns: auto 1fr; gap: 10px 18px; padding: 16px; background: #f4f7fc; border-radius: 9px; margin: 18px 0; }
dt { color: var(--muted); }
dd { margin: 0; overflow-wrap: anywhere; }
dialog textarea { display: block; width: 100%; margin-top: 8px; }
dialog .actions { margin-top: 22px; justify-content: flex-end; }
dialog .action.danger { background: #b72e33; }
dialog .alarm { padding: 8px; margin-top: 10px; }
@media(max-width: 740px) {
  .steps { font-size: 12px; width: 100%; justify-content: space-between; }
  .steps > div + div::before { width: 12px; margin: 0 6px 0 0; }
  .steps i { width: 18px; height: 18px; margin-right: 4px; }
  .panel-title .actions { margin-left: auto; font-size: 13px; }
}
</style>
