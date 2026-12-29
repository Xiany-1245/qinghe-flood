import { computed, watch } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import { DataLine, Setting, Timer, Bell, Warning, SetUp, Pouring, Tickets, Monitor, Document, DataAnalysis, Collection } from '@element-plus/icons-vue'
import { user, restoreUser } from '../api'

export const roles = { FORECASTER: '预报员', LEADER: '值班长', ADMIN: '管理员' }
const forecast = { roles: ['FORECASTER', 'LEADER'], sample: true }
const pages = [
  { path: '/', name: '洪水预报', icon: DataLine, meta: { roles: forecast.roles }, component: () => import('../views/ForecastView.vue') },
  { path: '/products', name: '预报产品', icon: Collection, meta: { roles: forecast.roles }, component: () => import('../views/ProductsView.vue') },
  { path: '/rainfall', name: '站点雨情', icon: Pouring, meta: forecast, component: () => import('../views/RainfallView.vue') },
  { path: '/records', name: '时段明细', icon: Tickets, meta: forecast, component: () => import('../views/RecordsView.vue') },
  { path: '/observations', name: '观测数据', icon: DataAnalysis, meta: { roles: forecast.roles }, component: () => import('../views/ObservationsView.vue') },
  { path: '/monitor', name: '系统监控', icon: Monitor, meta: { roles: ['ADMIN'] }, component: () => import('../views/MonitorView.vue') },
  { path: '/versions', name: '模型方案', icon: SetUp, meta: { roles: ['FORECASTER', 'ADMIN'] }, component: () => import('../views/VersionsView.vue') },
  { path: '/warnings', name: '预警中心', icon: Warning, meta: { roles: ['FORECASTER', 'LEADER'] }, component: () => import('../views/WarningsView.vue') },
  { path: '/messages', name: '站内消息', icon: Bell, meta: { roles: ['FORECASTER', 'LEADER', 'ADMIN'] }, component: () => import('../views/MessagesView.vue') },
  { path: '/jobs', name: '定时任务', icon: Timer, meta: { roles: ['ADMIN'] }, component: () => import('../views/JobsView.vue') },
  { path: '/users', name: '系统设置', icon: Setting, meta: { roles: ['ADMIN'] }, component: () => import('../views/UsersView.vue') },
  { path: '/audits', name: '操作记录', icon: Document, meta: { roles: ['LEADER', 'ADMIN'] }, component: () => import('../views/AuditView.vue') },
]

// 菜单、登录落点和路由守卫共用同一份权限表。
export const menu = computed(() => pages.filter(page => page.meta.roles.includes(user.value?.role)))

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: '登录', component: () => import('../views/LoginView.vue') },
    ...pages,
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

const sessionReady = restoreUser()
router.beforeEach(async to => {
  await sessionReady
  if (!user.value) {
    if (to.path !== '/login') return { path: '/login', query: { redirect: to.fullPath } }
    return
  }
  if (!to.meta.roles?.includes(user.value.role)) return menu.value[0].path
})

watch(user, account => {
  if (!account) router.replace('/login')
})

router.afterEach(to => {
  document.title = to.name + ' · 青河流域洪水预报系统'
})

export default router
