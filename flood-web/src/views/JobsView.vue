<script setup>
import { ref, onMounted } from 'vue'
import { useAction, errorText } from '../api/work'
import { options, schemeName } from '../api/forecasts'
import WorkDialog from '../components/WorkDialog.vue'
import JobRuns from '../components/JobRuns.vue'

const kinds = { QC: '质量巡检', FORECAST: '自动起报', REMIND: '审核提醒', HEALTH: '健康检查', REPORT: '生成日报' }
const jobs = ref([]), events = ref([]), plans = ref([])
const tab = ref('执行计划'), modal = ref(''), form = ref({}), error = ref('')
const jobId = ref(), historyId = ref(), runId = ref()
const { save, problem, saving } = useAction()

async function load() {
  error.value = ''
  try {
    const data = await Promise.all([options('/jobs'), options('/events'), options('/schemes', { status: 'ACTIVE' })])
    jobs.value = data[0]
    events.value = data[1]
    plans.value = data[2]
  } catch (e) { error.value = errorText(e) }
}
onMounted(load)

function open(mode, job = {}) {
  const { jobId: id, ...values } = job
  jobId.value = id
  form.value = id ? values : { kind: 'QC', cronExpr: '0 */5 * * * *', zoneId: 'Asia/Shanghai', enabled: false }
  problem.value = ''
  modal.value = mode
}
function history(id, run) {
  historyId.value = id
  runId.value = run
  tab.value = '执行历史'
}
async function submit() {
  const path = '/jobs' + (jobId.value ? '/' + jobId.value : '')
  if (modal.value === '立即执行') {
    const run = await save(path + '/runs')
    if (run) {
      modal.value = ''
      history(jobId.value, run.runId)
    }
    return
  }
  const data = { ...form.value }
  if (modal.value === '启用' || modal.value === '停用') data.enabled = !data.enabled
  if (data.kind !== 'FORECAST') {
    delete data.eventId
    delete data.schemeId
  }
  if (await save(path, data, jobId.value ? 'PUT' : 'POST')) {
    modal.value = ''
    load()
  }
}
</script>

<template>
  <section class="work">
    <div class="panel-title">
      <div class="segments">
        <button :aria-pressed="tab==='执行计划'" @click="tab='执行计划'">执行计划</button>
        <button :aria-pressed="tab==='执行历史'" @click="history()">执行历史</button>
      </div>
      <button v-if="tab==='执行计划'" class="primary" @click="open('新建计划')">新建计划</button>
    </div>
    <p class="problem">{{ error }}</p>
    <JobRuns v-if="tab==='执行历史'" :key="historyId" :jobs="jobs" :job-id="historyId" :run-id="runId" />
    <template v-else>
      <p v-if="!jobs.length" class="list-note">暂无执行计划</p>
      <article v-for="j in jobs" :key="j.jobId">
        <div>
          <div class="controls"><b>{{ j.code }}</b>{{ kinds[j.kind] }}<span class="pill" :class="{good:j.enabled}">{{ j.enabled ? '已启用' : '已停用' }}</span></div>
          <p class="soft">{{ j.cronExpr }}　{{ j.zoneId }}</p>
          <p v-if="j.schemeId" class="soft">{{ schemeName(plans,j.schemeId) }} · 场次 #{{ j.eventId }}</p>
        </div>
        <div class="controls">
          <button @click="open('编辑计划',j)">编辑</button>
          <button @click="open(j.enabled ? '停用' : '启用',j)">{{ j.enabled ? '停用' : '启用' }}</button>
          <button @click="history(j.jobId)">历史</button>
          <button class="outline" @click="open('立即执行',j)">立即执行</button>
        </div>
      </article>
    </template>
    <WorkDialog v-if="modal" :title="modal" :busy="saving" :problem="problem" confirm="确认" @save="submit" @cancel="modal=''">
      <template v-if="modal.endsWith('计划')">
        <label>计划编码<input required maxlength="64" v-model.trim="form.code" /></label>
        <label>任务类型<select v-model="form.kind"><option v-for="(v,k) in kinds" :key="k" :value="k">{{ v }}</option></select></label>
        <template v-if="form.kind === 'FORECAST'">
          <label>场次<select v-model="form.eventId" required><option v-for="e in events" :key="e.eventId" :value="e.eventId">{{ e.code }}</option></select></label>
          <label>启用方案<select v-model="form.schemeId" required><option v-for="s in plans" :key="s.schemeId" :value="s.schemeId">{{ schemeName(plans,s.schemeId) }}</option></select></label>
        </template>
        <label>Cron 表达式（秒 分 时 日 月 周）<input v-model.trim="form.cronExpr" required maxlength="96" /></label>
        <div class="controls"><button type="button" @click="form.cronExpr='0 */5 * * * *'">每 5 分钟</button><button type="button" @click="form.cronExpr='0 0 * * * *'">每小时</button><button type="button" @click="form.cronExpr='0 0 8 * * *'">每天 8 点</button></div>
        <label>时区<input required maxlength="64" v-model.trim="form.zoneId" /></label>
        <label class="controls"><input v-model="form.enabled" type="checkbox" />启用定时执行</label>
      </template>
      <p v-else>{{ modal }}「{{ form.code }}」的{{ kinds[form.kind] }}{{ modal === '立即执行' ? '任务一次，不改变计划启停状态。' : '计划。' }}</p>
    </WorkDialog>
  </section>
</template>

<style scoped>
article { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; padding: 19px var(--gap); border-top: 1px solid var(--stroke); gap: 15px; }
article p { margin-top: 7px; }
</style>
