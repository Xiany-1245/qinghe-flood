<script setup>
import { ref } from 'vue'
import { ElIcon, ElPopover } from 'element-plus'
import { FullScreen, Calendar, Download, Clock, Connection, ArrowDown } from '@element-plus/icons-vue'
import { pages } from './router'
import { downloadSample, points } from './data/sample'
import { getHealth } from './api'

const state = ref('')

async function checkHealth() {
  state.value = '检查中…'
  const ok = await getHealth().catch(() => false)
  state.value = ok ? '业务服务正常' : '暂时无法连接业务服务'
}

function fullscreen() {
  if (document.fullscreenElement) document.exitFullscreen()
  else document.documentElement.requestFullscreen()
}
</script>

<template>
  <header>
    <div class="shell topbar">
      <RouterLink class="brand" to="/">
        <img src="/river.svg" alt="" width="39" height="39" />
        青河流域洪水预报系统
      </RouterLink>
      <nav aria-label="主导航">
        <RouterLink v-for="page in pages" :key="page.path" :to="page.path">
          <ElIcon :size="18"><component :is="page.icon" /></ElIcon>{{ page.name }}
        </RouterLink>
      </nav>
      <div class="tools">
        <ElPopover trigger="click" placement="bottom-end" :width="224" @show="checkHealth">
          <template #reference>
            <button title="检查服务连接" aria-label="检查服务连接">
              <ElIcon :size="18"><Connection /></ElIcon><span>服务状态</span><ElIcon :size="13"><ArrowDown /></ElIcon>
            </button>
          </template>
          <div class="service">
            <b aria-live="polite">{{ state }}</b>
            <p>当前使用一期历史检验数据，离线也可查看。</p>
            <button @click="checkHealth" :disabled="state === '检查中…'">重新检查</button>
          </div>
        </ElPopover>
        <button title="切换全屏" aria-label="切换全屏" @click="fullscreen"><ElIcon :size="18"><FullScreen /></ElIcon></button>
      </div>
    </div>
  </header>
  <div class="hero">
    <div class="shell hero-body">
      <div>
        <h1>青河水文站 <span>历史样本</span></h1>
        <div class="meta">
          <span>第 4 场洪水</span>
          <span><ElIcon><Calendar /></ElIcon>{{ points[0].time }} — {{ points.at(-1).time }}</span>
          <span><ElIcon><Clock /></ElIcon>6 小时间隔</span>
        </div>
      </div>
      <button class="download" @click="downloadSample($route.path === '/rainfall')">
        <ElIcon :size="17"><Download /></ElIcon>导出全场数据
      </button>
    </div>
  </div>
  <main class="shell"><RouterView /></main>
</template>
