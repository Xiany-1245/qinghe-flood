<script setup>
import { ref, onMounted } from 'vue'
import { user } from '../api'
import { dates, useList } from '../api/work'
import { dateTime } from '../api/observations'
import { statuses, options } from '../api/forecasts'
import ListFooter from '../components/ListFooter.vue'
import WorkDialog from '../components/WorkDialog.vue'

const { rows, page, total, error, loading, load } = useList('/audits')
const events = ref([]), filters = ref({}), selected = ref()
const actions = {
  SUBMIT: '提交审核', REJECT: '驳回预报', ISSUE: '签发预报', CREATE: '创建预报',
  REPLAY: '原样重算', COMPARE: '方案对比', FAILED: '预报失败', MODEL_ATTEMPT: '调用模型',
  WARNING_HANDLE: '处理预警', CSV_IMPORT: '导入数据', BATCH_CHECK: '数据质控', BATCH_CORRECT: '修正数据',
  USER_CREATE: '创建用户', USER_UPDATE: '修改用户', BASIN_THRESHOLDS: '修改预警阈值',
  JOB_CREATE: '创建定时任务', JOB_UPDATE: '修改定时任务', JOB_RUN: '执行任务',
  SCHEME_CREATE: '创建方案', SCHEME_DELETE: '删除草稿', SCHEME_REVISE: '修订方案',
  SCHEME_TRIAL: '试用方案', SCHEME_ACTIVATE: '启用方案', SCHEME_DISABLE: '停用方案',
  SCHEME_SET_DEFAULT: '设为默认', SCHEME_ROLLBACK: '回滚方案', PARAM_CREATE: '创建参数', MODEL_REGISTER: '注册模型',
}
const labels = { ...statuses, SUCCEEDED: '成功', ENABLED: '启用', DISABLED: '停用', ACTIVE: '启用', TRIAL: '试用',
  UNHANDLED: '未处理', HANDLED: '已处理', warnQ: '警戒流量', guaranteeQ: '保证流量', displayName: '姓名', role: '角色', enabled: '启用状态' }
onMounted(async () => { events.value = await options('/events').catch(() => []) })

function search() {
  const { from, to, ...params } = filters.value
  load(1, { ...params, ...dates(from, to) })
}
</script>

<template>
  <section class="work">
    <div class="panel-title"><div class="heading"><h2>操作历史</h2><span>共 {{ total }} 条</span></div></div>
    <form class="bar controls" @submit.prevent="search">
      <select aria-label="洪水场次" v-model="filters.eventId"><option :value="undefined">全部场次</option>
        <option v-for="e in events" :key="e.eventId" :value="e.eventId">{{ e.code }}</option>
      </select>
      <input v-model="filters.taskId" type="number" min="1" placeholder="任务编号" />
      <input v-model="filters.actorId" type="number" min="1" placeholder="操作人编号" />
      <input v-model.trim="filters.objectType" placeholder="对象类型" />
      <input v-model.trim="filters.objectKey" placeholder="对象编号" />
      <input type="date" v-model="filters.from" aria-label="开始日期" :max="filters.to" />至
      <input type="date" v-model="filters.to" aria-label="结束日期" :min="filters.from" />
      <button class="primary">查询</button><button type="button" @click="filters={}; search()">重置</button>
    </form>
    <div class="table-scroll"><table>
      <thead><tr><th>操作时间</th><th>操作人</th><th>操作内容</th><th>对象类型</th><th>对象编号</th><th>任务编号</th><th>详情</th></tr></thead>
      <tbody><tr v-for="r in rows" :key="r.auditId">
        <td>{{ dateTime(r.occurredAt) }}</td><td>{{ r.actorName }} {{ r.actorId ? '#' + r.actorId : '' }}</td>
        <td>{{ actions[r.action] || r.action }}</td><td>{{ r.objectType }}</td><td>{{ r.objectKey }}</td>
        <td>{{ r.taskId ?? '—' }}</td><td><button @click="selected=r">查看记录</button></td>
      </tr></tbody>
    </table></div>
    <ListFooter :page="page" :total="total" :loading="loading" :error="error" @page="load" />
    <WorkDialog v-if="selected" :title="(actions[selected.action] || selected.action) + ' · #' + selected.auditId" @cancel="selected=null">
      <p>{{ selected.actorName }} · {{ dateTime(selected.occurredAt) }}</p>
      <p>{{ selected.objectType }}　{{ selected.objectKey }}</p>
      <p v-if="selected.reason">操作原因　{{ selected.reason }}</p>
      <p v-if="selected.detail?.attempt">第 {{ selected.detail.attempt }} 次调用</p>
      <p v-if="selected.detail?.after">结果　
        <template v-if="selected.detail.before">{{ labels[selected.detail.before] || selected.detail.before }} → </template>
        {{ selected.objectType === 'IMPORT_BATCH' && selected.detail.after === 'READY' ? '可用' : labels[selected.detail.after] || selected.detail.after }}
      </p>
      <p v-for="c in selected.detail?.fields" :key="c.name">{{ labels[c.name] || c.name }}　{{ c.before || '空' }} → {{ c.after || '空' }}</p>
      <RouterLink v-if="selected.taskId && user.role === 'LEADER'" :to="{path:'/', query:{task:selected.taskId}}">查看任务 #{{ selected.taskId }}</RouterLink>
    </WorkDialog>
  </section>
</template>

<style scoped>
input:not([type=date]) { width: 116px; }
</style>
