<script setup>
import { ref, computed } from 'vue'
import MessageBell from './components/MessageBell.vue'
import { ElIcon, ElPopover } from 'element-plus'
import { FullScreen, Grid, Connection, ArrowDown, UserFilled, SwitchButton } from '@element-plus/icons-vue'
import { menu, roles } from './router'
import { getHealth, logout, user } from './api'

const state = ref('')
const more = ref()
const primary = computed(() => user.value?.role === 'ADMIN'
  ? ['/monitor', '/versions', '/jobs', '/users']
  : ['/', '/observations', '/warnings', '/products'])
const tabs = computed(() => primary.value.map(path => menu.value.find(p => p.path === path)))
const extras = computed(() => menu.value.filter(p => p.path !== '/messages' && !primary.value.includes(p.path)))

async function checkHealth() {
  state.value = '检查中…'
  const ok = await getHealth().catch(() => false)
  state.value = ok ? '系统服务正常' : '部分服务暂不可用'
}

function fullscreen() {
  if (document.fullscreenElement) document.exitFullscreen()
  else document.documentElement.requestFullscreen()
}
</script>

<template>
  <RouterView v-if="$route.path === '/login'" />
  <div v-else-if="user && $route.name">
    <header>
      <div class="shell topbar">
        <RouterLink class="brand" :to="menu[0].path">
          <img src="/river.svg" alt="" width="39" height="39" />
          青河流域洪水预报系统
        </RouterLink>
        <nav aria-label="主导航">
          <RouterLink v-for="page in tabs" :key="page.path" :to="page.path">
            <ElIcon :size="18"><component :is="page.icon" /></ElIcon>{{ page.name }}
          </RouterLink>
          <ElPopover ref="more" placement="bottom-end" trigger="click" :width="174">
            <template #reference>
              <button class="more" :class="{ active: extras.some(p=>p.path===$route.path) }">
                <ElIcon><Grid /></ElIcon>更多<ElIcon><ArrowDown /></ElIcon>
              </button>
            </template>
            <div class="extra-menu">
              <RouterLink v-for="page in extras" :key="page.path" :to="page.path" @click="more.hide()">
                <ElIcon><component :is="page.icon" /></ElIcon>{{ page.name }}
              </RouterLink>
            </div>
          </ElPopover>
        </nav>
        <div class="tools">
          <MessageBell />
          <ElPopover trigger="click" placement="bottom-end" :width="224" @show="checkHealth">
            <template #reference>
              <button title="检查服务连接" aria-label="检查服务连接">
                <ElIcon :size="18"><Connection /></ElIcon><span>服务状态</span><ElIcon :size="13"><ArrowDown /></ElIcon>
              </button>
            </template>
            <div class="service">
              <b aria-live="polite">{{ state }}</b>
              <p>检查业务服务、模型服务和数据库的连接状态。</p>
              <button @click="checkHealth" :disabled="state === '检查中…'">重新检查</button>
            </div>
          </ElPopover>
          <button title="切换全屏" aria-label="切换全屏" @click="fullscreen"><ElIcon :size="18"><FullScreen /></ElIcon></button>
          <ElPopover trigger="click" placement="bottom-end" :width="208">
            <template #reference>
              <button class="account" aria-label="账户菜单">
                <ElIcon :size="17"><UserFilled /></ElIcon>
                <span>{{ roles[user.role] }}</span><ElIcon :size="13"><ArrowDown /></ElIcon>
              </button>
            </template>
            <div class="service">
              <b>{{ user.displayName }}</b>
              <p>{{ user.username }} · {{ roles[user.role] }}</p>
              <button class="signout" @click="logout()"><ElIcon><SwitchButton /></ElIcon>退出登录</button>
            </div>
          </ElPopover>
        </div>
      </div>
    </header>
    <RouterView v-if="$route.path === '/'" :key="$route.fullPath" />
    <template v-else>
      <div class="hero">
        <div class="shell hero-body">
          <div>
            <h1>{{ $route.name }}</h1>
            <div class="meta">{{ roles[user.role] }} · {{ user.displayName }}</div>
          </div>
        </div>
      </div>
      <main class="shell"><RouterView /></main>
    </template>
  </div>
</template>
