<script setup>
import { onMounted, ref } from 'vue'
import { request } from '../api'

const entries = ref([])
const message = ref('正在加载…')
const actions = {
  FORECAST_SUBMIT: '提交审核', FORECAST_REJECT: '驳回预报', FORECAST_ISSUE: '签发预报',
  FORECAST_CREATE: '创建预报', FORECAST_REPLAY: '历史重算', FORECAST_COMPARE: '对比结果',
  FORECAST_FAILED: '预报失败', MODEL_ATTEMPT: '调用模型', WARNING_HANDLE: '处理预警',
  CSV_IMPORT: '导入数据', BATCH_CHECK: '数据质控', BATCH_CORRECT: '修正数据',
  USER_CREATE: '创建用户', USER_UPDATE: '修改用户', BASIN_THRESHOLDS: '修改预警阈值',
  JOB_CREATE: '创建定时任务', JOB_UPDATE: '修改定时任务', JOB_RUN: '执行任务',
  SCHEME_TRANSITION: '变更方案状态', SCHEME_CREATE: '创建方案', SCHEME_DELETE: '删除方案',
  SCHEME_REVISE: '修订方案', PARAM_CREATE: '创建参数', MODEL_CREATE: '注册模型',
}

onMounted(async () => {
  try {
    const data = await request('/audits?size=10')
    entries.value = data.items
    message.value = '暂无操作记录'
  } catch (error) {
    message.value = error.status ? error.message : '无法连接业务服务'
  }
})
</script>

<template>
  <section>
    <div class="panel-title">
      <div class="heading"><h2>最近操作</h2><span>最新 10 条</span></div>
    </div>
    <div v-if="entries.length" class="table-scroll">
      <table>
        <thead><tr><th>操作时间</th><th>操作人</th><th>操作内容</th><th>对象编号</th></tr></thead>
        <tbody>
          <tr v-for="row in entries" :key="row.auditId">
            <td>{{ row.occurredAt.slice(0, 19).replace('T', ' ') }}</td>
            <td>{{ row.actorName }}</td>
            <td>{{ actions[row.action] || row.action }}</td>
            <td>{{ row.objectKey }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else role="status">{{ message }}</p>
  </section>
</template>

<style scoped>
p { color: var(--muted); text-align: center; padding: 36px 0 60px; }
</style>
