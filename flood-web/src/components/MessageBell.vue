<script setup>
import { onUnmounted, watch } from 'vue'
import { ElIcon } from 'element-plus'
import { Bell } from '@element-plus/icons-vue'
import { connectMessages, unread, latest } from '../api/messages'

const disconnect = connectMessages()
let timer
watch(latest, message => {
  clearTimeout(timer)
  if (message) timer = setTimeout(() => { latest.value = null }, 6000)
})
onUnmounted(() => {
  clearTimeout(timer)
  disconnect()
})
</script>

<template>
  <RouterLink to="/messages" class="bell" aria-label="站内消息" title="站内消息">
    <ElIcon :size="19"><Bell /></ElIcon><b v-if="unread">{{ unread > 99 ? '99+' : unread }}</b>
  </RouterLink>
  <RouterLink v-if="latest" to="/messages" class="toast" role="status" @click="latest=null">
    <strong>{{ latest.title }}</strong>{{ latest.body }}
  </RouterLink>
</template>

<style scoped>
.bell { position: relative; color: inherit; height: 34px; }
.bell b { position: absolute; top: -2px; left: 9px; font-size: 10px; background: #c93541; color: white; border-radius: 14px; padding: 1px 5px; }
.toast { position: fixed; z-index: 30; top: 76px; right: 16px; width: min(340px,90vw); padding: 16px; display: grid; gap: 6px; background: white; color: var(--ink); border-radius: 10px; border-left: 4px solid var(--blue); box-shadow: 0 8px 35px #10254333; }
</style>
