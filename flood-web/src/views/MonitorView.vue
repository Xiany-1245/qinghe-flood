<script setup>
import { ref, onMounted } from 'vue'
import { ElIcon } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { request } from '../api'

const labels = { server: '业务服务', model: '模型服务', mysql: 'MySQL 数据库' }
const services = ref({})
const busy = ref(false)
const status = ref('')

async function refresh() {
  busy.value = true
  try {
    const data = await request('/monitor')
    services.value = data.services
    status.value = '检查时间 ' + new Date(data.toTime).toLocaleTimeString('zh-CN')
  } catch (error) {
    services.value = {}
    status.value = error.status ? error.message : '无法连接业务服务'
  } finally {
    busy.value = false
  }
}

onMounted(refresh)
</script>

<template>
  <section>
    <div class="panel-title">
      <div class="heading"><h2>服务状态</h2><span aria-live="polite">{{ busy ? '检查中…' : status }}</span></div>
      <button :disabled="busy" @click="refresh"><ElIcon><Refresh /></ElIcon>刷新</button>
    </div>
    <div v-for="(name, key) in labels" :key="key" class="row">
      {{ name }}
      <span :class="services[key]">
        {{ services[key] === 'UP' ? '运行正常' : services[key] === 'DOWN' ? '不可用' : '未知' }}
      </span>
    </div>
  </section>
</template>

<style scoped>
button { gap: 6px; color: var(--blue); }
.row { display: flex; justify-content: space-between; padding: 20px 26px; border-top: 1px solid var(--stroke); }
.row span { color: var(--muted); }
.row span::before { content: ''; display: inline-block; width: 8px; height: 8px; background: currentColor; border-radius: 50%; margin-right: 8px; }
.row .UP { color: #00836e; }
.row .DOWN { color: #c23836; }
</style>
