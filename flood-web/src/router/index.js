import { createRouter, createWebHistory } from 'vue-router'
import { DataLine, Pouring, Tickets } from '@element-plus/icons-vue'

export const pages = [
  { path: '/', name: '洪水预报', icon: DataLine, component: () => import('../views/ForecastView.vue') },
  { path: '/rainfall', name: '站点雨情', icon: Pouring, component: () => import('../views/RainfallView.vue') },
  { path: '/records', name: '时段明细', icon: Tickets, component: () => import('../views/RecordsView.vue') },
]

const router = createRouter({
  history: createWebHistory(),
  routes: [...pages, { path: '/:pathMatch(.*)*', redirect: '/' }],
  scrollBehavior: () => ({ top: 0 }),
})

router.afterEach(to => {
  document.title = to.name + ' · 青河流域洪水预报系统'
})

export default router
