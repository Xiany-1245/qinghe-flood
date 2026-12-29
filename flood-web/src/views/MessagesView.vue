<script setup>
import { ref, watch } from 'vue'
import { user } from '../api'
import { revision, online, countUnread } from '../api/messages'
import { useList, useAction } from '../api/work'
import { dateTime } from '../api/observations'
import ListFooter from '../components/ListFooter.vue'

const { rows, total, loading, error, page, load } = useList('/messages')
const { save, problem, saving } = useAction()
const filter = ref('')
function refresh() {
  load(1, { unread: filter.value })
  countUnread()
}
watch(revision, () => load(page.value))

async function read(item) {
  const result = await save('/messages/' + item.messageId + '/read', undefined, 'PUT')
  if (!result) return
  item.readAt = result.readAt
  countUnread()
  if (filter.value === 'true') load(rows.value.length === 1 ? Math.max(1,page.value - 1) : page.value)
}
</script>

<template>
  <section class="work">
    <div class="panel-title">
      <div class="heading"><h2>收件箱</h2><span class="pill" :class="{good:online}">{{ online ? '实时推送已连接' : '正在重连' }}</span></div>
      <div class="controls">
        <select v-model="filter" aria-label="消息状态" @change="refresh"><option value="">全部消息</option><option value="true">未读</option><option value="false">已读</option></select>
        <button @click="refresh">刷新</button>
      </div>
    </div>
    <p class="problem">{{ problem }}</p>
    <article v-for="m in rows" :key="m.messageId" :class="{fresh: !m.readAt}">
      <div class="controls"><b>{{ m.title }}</b><span class="soft">{{ dateTime(m.createdAt) }}</span>
        <button v-if="!m.readAt" :disabled="saving" @click="read(m)">标为已读</button>
        <span v-else class="soft">已读</span>
      </div>
      <p>{{ m.body }}</p>
      <div v-if="user.role !== 'ADMIN'" class="controls">
        <RouterLink v-if="m.taskId" :to="{path:'/',query:{task:m.taskId}}">查看任务 #{{ m.taskId }}</RouterLink>
        <RouterLink v-if="m.batchId" :to="{path:'/observations',query:{batch:m.batchId}}">查看批次 #{{ m.batchId }}</RouterLink>
        <RouterLink v-if="m.type === 'WARNING'" to="/warnings">预警中心</RouterLink>
      </div>
    </article>
    <ListFooter :page="page" :total="total" :loading="loading" :error="error" @page="load" />
  </section>
</template>

<style scoped>
article { padding: 20px var(--gap); border-top: 1px solid var(--stroke); }
article.fresh { background: #f5f9ff; border-left: 3px solid var(--blue); }
article button { margin-left: auto; }
article p { margin: 8px 0; color: #536581; }
</style>
