<script setup>
import { ref } from 'vue'
import MessageBell from './components/MessageBell.vue'
import { ElIcon, ElPopover } from 'element-plus'
import { FullScreen, Calendar, Download, Clock, Connection, ArrowDown, UserFilled, SwitchButton } from '@element-plus/icons-vue'
import { menu, roles } from './router'
import { downloadSample, points } from './data/sample'
import { getHealth, logout, user } from './api'

const state = ref('')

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
          <RouterLink v-for="page in menu.filter(p => p.path !== '/messages')" :key="page.path" :to="page.path">
            <ElIcon :size="18"><component :is="page.icon" /></ElIcon>{{ page.name }}
          </RouterLink>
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
          <div v-if="$route.meta.sample">
            <h1>青河水文站 <span>历史样本</span></h1>
            <div class="meta">
              <span>第 4 场洪水</span>
              <span><ElIcon><Calendar /></ElIcon>{{ points[0].time }} — {{ points.at(-1).time }}</span>
              <span><ElIcon><Clock /></ElIcon>6 小时间隔</span>
            </div>
          </div>
          <div v-else>
            <h1>{{ $route.name }}</h1>
            <div class="meta">{{ roles[user.role] }} · {{ user.displayName }}</div>
          </div>
          <button v-if="$route.meta.sample && user.role === 'FORECASTER'" class="download" @click="downloadSample($route.path === '/rainfall')">
            <ElIcon :size="17"><Download /></ElIcon>导出全场数据
          </button>
        </div>
      </div>
      <main class="shell"><RouterView /></main>
    </template>
  </div>
</template>
