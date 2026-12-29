<script setup>
import { ref, onMounted } from 'vue'
import { request } from '../api'
import { dateTime, localTime } from '../api/observations'
import { useList, errorText, downloadCsv } from '../api/work'
import ListFooter from '../components/ListFooter.vue'
import ServiceStats from '../components/ServiceStats.vue'

const { rows, page, total, error, loading, load } = useList('/daily-reports')
const snapshot = ref(), from = ref(''), to = ref(''), reportDate = ref('')
const busy = ref(false), problem = ref(''), selected = ref()
async function refresh() {
  busy.value = true
  problem.value = ''
  const params = new URLSearchParams()
  if (from.value) params.set('from',localTime(from.value))
  if (to.value) params.set('to',localTime(to.value))
  try {
    snapshot.value = await request('/monitor?' + params)
  } catch (e) { problem.value = errorText(e) }
  finally { busy.value = false }
}
onMounted(refresh)
async function download(report) {
  try { await downloadCsv('/daily-reports/' + report.runId + '/export', '青河日报-' + report.reportDate + '-' + report.runId) }
  catch (e) { error.value = errorText(e) }
}
</script>

<template>
  <div class="work">
    <section>
      <div class="panel-title">
        <h2>系统运行与业务统计</h2>
        <form class="controls" @submit.prevent="refresh">
          <input type="datetime-local" v-model="from" :max="to" aria-label="统计开始" />至
          <input type="datetime-local" v-model="to" :min="from" aria-label="统计结束" />
          <button class="primary" :disabled="busy">刷新</button>
          <button type="button" :disabled="busy" @click="from=to='';refresh()">今日</button>
        </form>
      </div>
      <p class="problem">{{ problem }}</p>
      <template v-if="snapshot">
        <p class="bar soft">{{ dateTime(snapshot.fromTime) }} 至 {{ dateTime(snapshot.toTime) }}</p>
        <ServiceStats :data="snapshot" />
      </template>
    </section>
    <section>
      <div class="panel-title">
        <div class="heading"><h2>运行日报</h2><span>共 {{ total }} 份</span></div>
        <div class="controls"><input type="date" v-model="reportDate" aria-label="日报日期" />
          <button @click="selected=null;load(1,{date:reportDate})">查询</button>
          <button @click="selected=null;reportDate='';load(1,{})">全部</button>
          <RouterLink to="/jobs">管理日报计划</RouterLink>
        </div>
      </div>
      <article v-for="r in rows" :key="r.runId">
        <div class="panel-title">
          <div><b>{{ r.reportDate }} · #{{ r.runId }}</b><p class="soft">{{ dateTime(r.windowStart) }} 至 {{ dateTime(r.windowEnd) }}</p></div>
          <div class="controls"><button @click="selected=selected===r.runId ? null : r.runId">{{ selected===r.runId ? '收起' : '查看日报' }}</button><button class="outline" @click="download(r)">导出 CSV</button></div>
        </div>
        <ServiceStats v-if="selected===r.runId" :data="r" />
      </article>
      <ListFooter empty="暂无日报，可通过定时任务生成" :page="page" :total="total" :loading="loading" :error="error" @page="load" />
    </section>
  </div>
</template>

<style scoped>
article { border-top: 1px solid var(--stroke); }
input { max-width: 100%; }
</style>
