<script setup>
import { ref, onMounted } from 'vue'
import { request, user, logout } from '../api'
import { roles } from '../router'
import { useList, useAction, errorText } from '../api/work'
import ListFooter from '../components/ListFooter.vue'
import WorkDialog from '../components/WorkDialog.vue'

const { rows, total, loading, error, page, load } = useList('/users')
const { save, problem, saving } = useAction()
const basins = ref([]), filters = ref({}), form = ref({}), modal = ref('')
const notice = ref(''), selected = ref()
async function loadBasins() {
  try { basins.value = await request('/basins') }
  catch (e) { notice.value = errorText(e) }
}
onMounted(loadBasins)
function open(title, item) {
  modal.value = title
  selected.value = item
  notice.value = problem.value = ''
  if (item?.thresholds) form.value = { ...item.thresholds }
  else form.value = item ? { displayName:item.displayName, role:item.role, enabled:item.enabled } : { role:'FORECASTER' }
}
async function submit() {
  const item = selected.value
  if (item?.basinId) {
    if (await save('/basins/' + item.basinId + '/thresholds', form.value, 'PUT')) {
      modal.value = ''
      notice.value = '阈值已更新，历史产品保持原有判级。'
      loadBasins()
    }
    return
  }
  const body = { ...form.value }
  if (!body.password) delete body.password
  const result = item ? await save('/users/' + item.userId, body, 'PUT') : await save('/users', body)
  if (!result) return
  modal.value = ''
  form.value = {}
  // 修改本人后使用新身份重新登录。
  if (result.userId === user.value?.userId) return logout('账号信息已变更，请重新登录')
  notice.value = '账号 ' + result.username + ' 已保存'
  load(item ? page.value : 1)
}
</script>

<template>
  <div class="work">
    <section>
      <div class="panel-title"><h2>用户管理</h2><button class="primary" @click="open('新建用户')">新建用户</button></div>
      <form class="bar controls" @submit.prevent="load(1, filters)">
        <select v-model="filters.role" aria-label="用户角色"><option :value="undefined">全部角色</option>
          <option v-for="(name,code) in roles" :key="code" :value="code">{{ name }}</option>
        </select>
        <select v-model="filters.enabled" aria-label="账号状态"><option :value="undefined">全部账号</option><option value="true">已启用</option><option value="false">已停用</option></select>
        <button>查询</button>
        <span class="soft" role="status">{{ notice }}</span>
      </form>
      <div class="table-scroll"><table>
        <thead><tr><th>用户名</th><th>显示名称</th><th>用户编号</th><th>角色</th><th>状态</th><th>操作</th></tr></thead>
        <tbody><tr v-for="r in rows" :key="r.userId">
          <td>{{ r.username }} {{ r.userId === user.userId ? '（本人）' : '' }}</td><td>{{ r.displayName }}</td><td>#{{ r.userId }}</td>
          <td>{{ roles[r.role] }}</td><td><span class="pill" :class="{good:r.enabled}">{{ r.enabled ? '已启用' : '已停用' }}</span></td>
          <td><button @click="open('编辑用户',r)">编辑账号</button></td>
        </tr></tbody>
      </table></div>
      <ListFooter :page="page" :total="total" :loading="loading" :error="error" @page="load" />
    </section>
    <section>
      <div class="panel-title"><h2>流域预警阈值</h2><span class="soft">流量单位 m³/s</span></div>
      <div class="controls bar" v-for="b in basins" :key="b.basinId">
        <b>{{ b.name }}</b><span class="pill warn">警戒 {{ b.thresholds.warnQ }}</span><span class="pill danger">保证 {{ b.thresholds.guaranteeQ }}</span>
        <button class="outline" @click="open('修改预警阈值',b)">修改阈值</button>
      </div>
    </section>
    <WorkDialog v-if="modal" :title="modal" :problem="problem" :busy="saving" confirm="确认保存"
                :disabled="!!selected?.basinId && form.warnQ >= form.guaranteeQ" @save="submit" @cancel="modal=''; form={}">
      <template v-if="selected?.basinId">
        <p>{{ selected.name }} · 只影响后续起报</p>
        <label>警戒流量 (m³/s)<input v-model.number="form.warnQ" type="number" min="0" step="any" required /></label>
        <label>保证流量 (m³/s)<input v-model.number="form.guaranteeQ" type="number" min="0" step="any" required /></label>
        <p class="danger" v-if="form.warnQ >= form.guaranteeQ">保证流量必须大于警戒流量</p>
      </template>
      <template v-else>
        <p v-if="selected">{{ selected.username }} · 保存后该账号需重新登录</p>
        <label v-else>用户名<input v-model.trim="form.username" required maxlength="64" autocomplete="off" /></label>
        <label>显示名称<input v-model.trim="form.displayName" required maxlength="64" /></label>
        <label>角色<select v-model="form.role"><option v-for="(name,key) in roles" :key="key" :value="key">{{ name }}</option></select></label>
        <label>{{ selected ? '重置密码（留空保持原密码）' : '初始密码' }}<input type="password" autocomplete="new-password" v-model="form.password" :required="!selected" maxlength="72" /></label>
        <label v-if="selected" class="controls"><input type="checkbox" v-model="form.enabled" />启用账号</label>
      </template>
    </WorkDialog>
  </div>
</template>
