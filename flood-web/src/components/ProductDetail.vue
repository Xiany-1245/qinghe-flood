<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElIcon } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { request } from '../api'
import { dateTime } from '../api/observations'
import ForecastResult from './ForecastResult.vue'
import ProductTrace from './ProductTrace.vue'

const props = defineProps({ number: String })
const route = useRoute()
const tracing = computed(() => route.query.tab === 'trace')
const product = ref(null)
const trace = ref(null)
const error = ref('')
const busy = ref(false)

async function load() {
  busy.value = true
  error.value = ''
  const path = '/products/' + encodeURIComponent(props.number)
  try {
    product.value = await request(path)
    trace.value = await request(path + '/trace')
  } catch (e) {
    error.value = e.status === 404 && !product.value ? '未找到该产品，请核对产品编号' :
      e.status ? e.message : '读取失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

// 过程线和阈值取自签发产品，评价指标取自同一任务的历史快照。
const result = computed(() => ({ ...product.value, metrics: trace.value?.metrics ?? {} }))
onMounted(load)
</script>

<template>
  <section>
    <div class="panel-title wrap">
      <RouterLink to="/products"><ElIcon><ArrowLeft /></ElIcon>返回产品列表</RouterLink>
      <div class="segments">
        <RouterLink :class="{ selected: !tracing }" :to="{ query: { no: number } }">签发结果</RouterLink>
        <RouterLink :class="{ selected: tracing }" :to="{ query: { no: number, tab: 'trace' } }">历史追溯</RouterLink>
      </div>
    </div>
    <div v-if="product" class="identity">
      <div class="heading"><h2>{{ product.productNo }}</h2><span class="tag ISSUED">已签发</span></div>
      <div class="actions">
        <span>{{ product.eventCode }}</span>
        <span>{{ product.schemeCode }} · R{{ product.revision }}</span>
        <span>{{ product.signerName }} 于 {{ dateTime(product.signedAt) }} 签发</span>
        <RouterLink :to="{ path: '/', query: { task: product.taskId } }">预报任务 #{{ product.taskId }}</RouterLink>
      </div>
    </div>
    <p v-if="busy" class="hint">正在读取产品…</p>
    <p v-if="error" class="hint alarm" role="alert">{{ error }}　<button class="text-button" @click="load">重试</button></p>
  </section>
  <template v-if="product && !busy">
    <ProductTrace v-if="tracing && trace" :trace="trace" :product="product" />
    <ForecastResult v-else-if="!tracing" :task="result" :warning="product.thresholds.warnQ" historical />
  </template>
</template>

<style scoped>
.segments a { padding: 6px 14px; color: #51627b; font-size: 13px; border-radius: 6px; }
.segments .selected { color: var(--blue); background: white; box-shadow: 0 1px 4px #28467822; font-weight: 600; }
.identity { padding: 0 var(--pad) 20px; }
.identity .actions { margin-top: 8px; font-size: 13px; }
.identity a { margin-left: auto; }
.hint button { display: inline; }
@media(max-width: 740px) {
  .segments a { padding: 5px 8px; }
  .identity a { margin-left: 0; }
}
</style>
