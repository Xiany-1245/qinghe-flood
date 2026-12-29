<script setup>
import { ref, onMounted } from 'vue'
import { request } from '../api'
import { dateTime } from '../api/observations'
import { useList, useAction, errorText } from '../api/work'
import ListFooter from '../components/ListFooter.vue'
import WorkDialog from '../components/WorkDialog.vue'

const { rows, page, total, error, loading, load } = useList('/warnings')
const { save, saving, problem } = useAction()
const basins = ref([]), selected = ref(), opinion = ref('')
const severity = ref(''), handled = ref('')
const notice = ref('')
onMounted(async () => {
  try { basins.value = await request('/basins') } catch (e) { notice.value = errorText(e) }
})
function search() {
  load(1, { severity: severity.value, handled: handled.value })
}
async function handle() {
  if (!opinion.value) return
  const data = await save('/warnings/' + selected.value.taskId + '/handle', { opinion: opinion.value })
  if (data) {
    selected.value = null
    notice.value = '任务 #' + data.taskId + ' 的预警已处理'
    search()
  }
}
</script>

<template>
  <div class="work">
    <section v-for="b in basins" :key="b.basinId">
      <div class="panel-title"><h2>{{ b.name }} · 当前预警分级</h2><span class="soft">流量单位 m³/s</span></div>
      <div class="bands bar">
        <div>正常<b>流量 &lt; {{ b.thresholds.warnQ }}</b></div>
        <div>警戒<b>{{ b.thresholds.warnQ }} ≤ 流量 &lt; {{ b.thresholds.guaranteeQ }}</b></div>
        <div>保证<b>流量 ≥ {{ b.thresholds.guaranteeQ }}</b></div>
      </div>
    </section>
    <section>
      <div class="panel-title">
        <div class="heading"><h2>预警记录</h2><span>共 {{ total }} 条</span></div>
        <div class="controls">
          <select aria-label="预警等级" v-model="severity" @change="search"><option value="">全部等级</option><option value="ALERT">警戒</option><option value="GUARANTEE">保证</option></select>
          <select aria-label="处理状态" v-model="handled" @change="search"><option value="">全部状态</option><option value="false">未处理</option><option value="true">已处理</option></select>
          <button @click="search">刷新</button>
        </div>
      </div>
      <p v-if="notice" class="soft bar" role="status">{{ notice }}</p>
      <article v-for="w in rows" :key="w.taskId">
        <div class="controls">
          <span class="pill" :class="w.severity === 'ALERT' ? 'warn' : 'danger'">{{ w.severity === 'ALERT' ? '警戒' : '保证' }}预警</span>
          <RouterLink :to="{path:'/',query:{task:w.taskId}}">任务 #{{ w.taskId }}</RouterLink>
          <b>洪峰 {{ w.peakQ.toFixed(2) }} m³/s</b><span>峰现 {{ dateTime(w.peakAt) }}</span>
          <button v-if="!w.handledAt" class="primary" @click="selected=w;opinion='';problem=''">处理预警</button>
          <span v-else class="good">已处理</span>
        </div>
        <p class="soft">生成于 {{ dateTime(w.createdAt) }}　起报警戒流量 {{ w.thresholds.warnQ }}，保证流量 {{ w.thresholds.guaranteeQ }} m³/s</p>
        <p v-if="w.handledAt">{{ dateTime(w.handledAt) }}　{{ w.opinion }}</p>
      </article>
      <ListFooter empty="暂无符合条件的预警，正常流量不生成预警记录" :page="page" :total="total" :loading="loading" :error="error" @page="load" />
    </section>
    <WorkDialog v-if="selected" :title="'处理预警 · 任务 #' + selected.taskId" :busy="saving" :problem="problem" :disabled="!opinion" confirm="确认处理" @save="handle" @cancel="selected=null">
      <p>洪峰 {{ selected.peakQ.toFixed(2) }} m³/s · {{ dateTime(selected.peakAt) }}</p>
      <label>处理意见<textarea v-model.trim="opinion" required rows="4" maxlength="512"></textarea></label>
    </WorkDialog>
  </div>
</template>

<style scoped>
.bands { display: grid; grid-template-columns: repeat(3,1fr); gap: 12px; }
.bands div { display: grid; gap: 6px; padding: 16px; border-radius: 9px; color: #087966; background: #ebf9f6; }
.bands div:nth-child(2) { color: #9b5900; background: #fff6e5; }
.bands div:last-child { color: #b52c32; background: #fff0ef; }
article { padding: 18px var(--gap); border-top: 1px solid var(--stroke); }
article button { margin-left: auto; }
article p { margin-top: 10px; overflow-wrap: anywhere; }
@media(max-width:740px) { .bands { grid-template-columns: 1fr; } .bands div { display: flex; justify-content: space-between; } }
</style>
