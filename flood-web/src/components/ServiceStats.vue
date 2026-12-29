<script setup>
defineProps({ data: Object })
const services = { server: '业务服务', model: '模型服务', mysql: 'MySQL 数据库' }
const metrics = {
  到报与缺测: { expected:'应到时段', received:'已到时段', arrivalRate:'到报率', expectedFields:'应到字段', missingFields:'缺测字段', missingRate:'缺测率', issueCount:'质控问题' },
  预报计算: { started:'已启动', finished:'已结束', successful:'成功数', successRate:'成功率', avgDurationMs:'平均耗时 (ms)' },
  预警与运行: { alertCount:'警戒预警', guaranteeCount:'保证预警', handledCount:'已处理', failedRuns:'执行失败', observedSeconds:'观测时长 (s)', downtimeSeconds:'停机时长 (s)', availability:'可用率' },
}
function display(key, value) {
  if (value == null) return '—'
  if (key.endsWith('Rate') || key === 'availability') return (value * 100).toFixed(2) + '%'
  return value
}
</script>

<template>
  <div class="bar controls">
    <span v-for="(name,key) in services" :key="key" class="pill" :class="{good:data.services[key]==='UP',danger:data.services[key]==='DOWN'}">
      {{ name }} · {{ ({UP:'正常', DOWN:'不可用', UNKNOWN:'未知'})[data.services[key]] || '未知' }}
    </span>
  </div>
  <div v-for="(group,name) in metrics" :key="name" class="bar">
    <b>{{ name }}</b>
    <div class="tiles"><div v-for="(label,key) in group" :key="key">{{ label }}<strong>{{ display(key,data.statistics[key]) }}</strong></div></div>
  </div>
</template>

<style scoped>
.tiles { margin-top: 10px; }
</style>
