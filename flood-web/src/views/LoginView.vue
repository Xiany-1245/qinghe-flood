<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElIcon } from 'element-plus'
import { User, Lock, View, Hide, ArrowRight, Loading } from '@element-plus/icons-vue'
import { login, notice } from '../api'
import { menu } from '../router'

const route = useRoute()
const router = useRouter()
const username = ref(localStorage.getItem('qinghe.username') || '')
const remember = ref(Boolean(username.value))
const password = ref('')
const visible = ref(false)
const busy = ref(false)

async function submit() {
  if (busy.value) return
  if (!username.value || !password.value.trim()) {
    notice.value = '请输入用户名和密码'
    return
  }
  busy.value = true
  notice.value = ''
  try {
    await login(username.value, password.value)
    if (remember.value) localStorage.setItem('qinghe.username', username.value)
    else localStorage.removeItem('qinghe.username')
    // 只返回当前角色有权访问的页面。
    const target = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    const allowed = menu.value.some(page => page.path === target.split('?')[0])
    await router.replace(allowed ? target : menu.value[0].path)
  } catch (error) {
    notice.value = error.status === 401 ? '用户名或密码错误，或账号已停用' :
      error.status ? error.message : '无法连接业务服务，请稍后重试'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <main class="login">
    <div class="identity">
      <img src="/river.svg" width="56" height="56" alt="" />
      <h1>青河流域洪水预报系统</h1>
    </div>
    <form @submit.prevent="submit">
      <h2>账号登录</h2>
      <label for="username">用户名</label>
      <div class="field">
        <ElIcon><User /></ElIcon>
        <input id="username" v-model.trim="username" name="username" autocomplete="username"
               maxlength="64" placeholder="请输入用户名" />
      </div>
      <label for="password">密码</label>
      <div class="field">
        <ElIcon><Lock /></ElIcon>
        <input id="password" v-model="password" name="password" autocomplete="current-password"
               :type="visible ? 'text' : 'password'" placeholder="请输入密码" />
        <button type="button" :aria-label="visible ? '隐藏密码' : '显示密码'" @click="visible = !visible">
          <ElIcon><Hide v-if="visible" /><View v-else /></ElIcon>
        </button>
      </div>
      <label class="remember"><input type="checkbox" v-model="remember" />记住用户名</label>
      <p role="alert">{{ notice }}</p>
      <button class="submit" :disabled="busy">
        {{ busy ? '登录中…' : '登录' }}
        <ElIcon><Loading v-if="busy" class="is-loading" /><ArrowRight v-else /></ElIcon>
      </button>
    </form>
  </main>
</template>

<style scoped>
.login {
  min-height: 100vh;
  min-height: 100svh;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 48px 10%;
  gap: 36px;
  background: linear-gradient(90deg, #042440aa, #05294418 64%, #062a4444),
              url('/basin.png') 54% center / cover #123653;
}
.identity { color: white; text-shadow: 0 2px 18px #08284066; }
h1 { font-size: clamp(30px, 3.1vw, 58px); margin-top: 14px; white-space: nowrap; }
form {
  background: white;
  width: 414px;
  padding: 40px 42px 42px;
  border-radius: 20px;
  box-shadow: 0 18px 65px #031d3a35;
}
h2 { font-size: 26px; margin-bottom: 28px; }
label { font-weight: 500; }
.field {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--muted);
  font-size: 18px;
  height: 48px;
  padding-inline: 14px;
  border: 1px solid #d7dfeb;
  border-radius: 8px;
  margin: 8px 0 20px;
}
.field:focus-within { border-color: var(--blue); box-shadow: 0 0 0 3px #205edb12; }
.field input { min-width: 0; flex: 1; color: var(--ink); font: inherit; font-size: 15px; border: 0; outline: 0; }
.field input::placeholder { color: #8e9bb0; }
.field button { height: 100%; }
.remember { display: inline-flex; gap: 8px; align-items: center; color: #50617a; cursor: pointer; }
.remember input { margin: 0; width: 15px; height: 15px; accent-color: var(--blue); }
p { color: #c23836; min-height: 30px; padding-top: 4px; font-size: 13px; }
.submit { justify-content: center; gap: 10px; width: 100%; height: 48px; background: var(--blue); color: white; font-size: 16px; font-weight: 600; border-radius: 8px; }
.submit:hover { background: #174dbe; }
.submit:disabled { opacity: .7; }
@media (max-width: 1000px) {
  .login { padding-inline: 5%; }
  form { width: 380px; padding: 32px; }
}
@media (max-width: 810px) {
  .login { flex-direction: column; justify-content: center; gap: 26px; }
  .identity { display: flex; align-items: center; gap: 10px; }
  .identity img { width: 38px; height: 38px; }
  h1 { font-size: clamp(19px, 5.5vw, 27px); margin-top: 0; letter-spacing: .5px; }
  form { max-width: 100%; padding: 28px 24px; }
  h2 { font-size: 22px; margin-bottom: 22px; }
  .field input { font-size: 16px; }
}
</style>
