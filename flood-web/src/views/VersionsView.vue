<script setup>
import { ref, computed, onMounted } from 'vue'
import { user } from '../api'
import { options } from '../api/forecasts'
import { dateTime } from '../api/observations'
import { useAction, errorText } from '../api/work'
import WorkDialog from '../components/WorkDialog.vue'
import ParametersPanel from '../components/ParametersPanel.vue'

const admin = user.value.role === 'ADMIN'
const tabs = admin ? ['预报方案','参数版本','模型版本'] : ['预报方案','参数版本']
const tab = ref(tabs[0])
const schemes = ref([]), models = ref([]), params = ref([])
const modal = ref(''), selected = ref(), form = ref({}), error = ref('')
const { saving, problem, save } = useAction()
const states = { DRAFT: '草稿', TRIAL: '试用', ACTIVE: '已启用', DISABLED: '已停用' }
const actions = { TRIAL: '试用', ACTIVATE: '启用', SET_DEFAULT: '设为默认', DISABLE: '停用', ROLLBACK: '回滚', DELETE: '删除草稿' }
const title = computed(() => actions[modal.value] || modal.value)
const version = (items, id, key) => items.find(i => i[key] === id)?.versionCode || '#' + id
async function load() {
  error.value = ''
  try {
    const data = await Promise.all([options('/schemes'), options('/parameters'), admin ? options('/models') : []])
    schemes.value = data[0]
    params.value = data[1]
    models.value = data[2]
  } catch (e) { error.value = errorText(e) }
}
onMounted(load)

function open(name, item) {
  selected.value = item
  problem.value = ''
  form.value = name === '修订方案'
    ? { code: item.code, name: item.name, modelId: item.modelId, paramId: item.paramId, sourceRef: item.sourceRef }
    : name === '新建方案' ? { sourceRef: 'QH-CSV' } : {}
  modal.value = name
}

function available(s) {
  const list = []
  if (s.status === 'ACTIVE') {
    if (!s.isDefault) list.push('SET_DEFAULT')
  } else {
    if (s.status !== 'TRIAL') list.push('TRIAL')
    list.push('ACTIVATE')
  }
  if (s.status !== 'DISABLED' && !s.isDefault && !s.jobIds?.length) list.push('DISABLE')
  if (s.status === 'DISABLED' && s.regressionVerdict === 'PASS' &&
      schemes.value.some(v => v.code === s.code && v.status === 'ACTIVE' && v.revision > s.revision)) list.push('ROLLBACK')
  if (s.status === 'DRAFT') list.push('DELETE')
  return list
}

async function submit() {
  const path = '/schemes/' + selected.value?.schemeId
  let result
  switch (modal.value) {
    case '注册模型': result = await save('/models', form.value); break
    case '新建方案': result = await save('/schemes', form.value); break
    case '修订方案': result = await save(path + '/revisions', form.value); break
    case 'DELETE': result = await save(path, undefined, 'DELETE'); break
    default: result = await save(path + '/transitions', { action: modal.value, reason: form.value.reason })
  }
  if (result) {
    modal.value = ''
    load()
  }
}
</script>

<template>
  <section class="work">
    <div class="panel-title">
      <div class="segments"><button v-for="t in tabs" :key="t" :aria-pressed="t === tab" @click="tab=t">{{ t }}</button></div>
      <button v-if="admin && tab !== '参数版本'" class="primary" @click="open(tab === '模型版本' ? '注册模型' : '新建方案')">{{ tab === '模型版本' ? '注册模型' : '新建方案' }}</button>
    </div>
    <div v-if="error" class="problem">{{ error }} <button @click="load">重试</button></div>
    <ParametersPanel v-if="tab === '参数版本'" :params="params" :admin="admin" @changed="load" />
    <div v-else-if="tab === '模型版本'" class="table-scroll"><table>
      <thead><tr><th>模型版本</th><th>制品位置</th><th>注册时间</th></tr></thead>
      <tbody><tr v-for="m in models" :key="m.modelId"><td>{{ m.versionCode }}</td><td>{{ m.artifactRef }}</td><td>{{ dateTime(m.registeredAt) }}</td></tr></tbody>
    </table></div>
    <template v-else>
      <div v-for="s in schemes" :key="s.schemeId" class="scheme">
        <div>
          <div class="controls"><b>{{ s.name }} · R{{ s.revision }}</b>
            <span class="pill" :class="{ good: s.status === 'ACTIVE' }">{{ states[s.status] }}</span>
            <span v-if="s.isDefault" class="good">默认</span>
          </div>
          <div class="controls soft">
            <span>{{ s.code }}</span><span>模型 {{ version(models,s.modelId,'modelId') }}</span>
            <span>参数 {{ version(params,s.paramId,'paramId') }}</span><span>数据源 {{ s.sourceRef }}</span>
            <span v-if="s.jobIds?.length">调度编号 {{ s.jobIds.join('、') }}</span>
            <span v-if="s.regressionVerdict">回归检验 {{ s.regressionVerdict === 'PASS' ? '通过' : s.regressionVerdict }}</span>
          </div>
        </div>
        <div v-if="admin" class="controls">
          <button @click="open('修订方案',s)">修订</button>
          <button v-for="a in available(s)" :key="a" :class="{ danger: ['DELETE','DISABLE'].includes(a) }" @click="open(a,s)">{{ actions[a] }}</button>
        </div>
      </div>
      <p v-if="!schemes.length" class="list-note">暂无可用方案</p>
    </template>
    <WorkDialog v-if="modal" :title="title" :busy="saving" :problem="problem" :confirm="actions[modal] ? '确认' + title : '保存'" @cancel="modal=''" @save="submit">
      <template v-if="modal === '注册模型'">
        <label>模型版本<input v-model.trim="form.versionCode" required maxlength="64" /></label>
        <label>已部署制品位置<input v-model.trim="form.artifactRef" required maxlength="512" /></label>
      </template>
      <template v-else-if="!actions[modal]">
        <label>方案编码<input v-model.trim="form.code" :readonly="!!selected" required maxlength="48" /></label>
        <label>方案名称<input v-model.trim="form.name" required maxlength="100" /></label>
        <label>模型版本<select v-model="form.modelId" required><option v-for="m in models" :key="m.modelId" :value="m.modelId">{{ m.versionCode }}</option></select></label>
        <label>参数版本<select v-model="form.paramId" required><option v-for="p in params" :key="p.paramId" :value="p.paramId">{{ p.versionCode }}</option></select></label>
        <label>数据源<input v-model.trim="form.sourceRef" required maxlength="128" /></label>
      </template>
      <template v-else>
        <p>{{ selected.name }} · R{{ selected.revision }}</p>
        <p v-if="['ROLLBACK','ACTIVATE'].includes(modal)">通过回归检验后切换同编码的启用版本，并迁移相关定时任务。</p>
        <p v-else-if="modal === 'DELETE'">删除后无法恢复该草稿。</p>
        <p v-else-if="modal === 'DISABLE'">停用后不可再选择此方案起报，历史任务保留。</p>
      </template>
      <label v-if="selected && modal !== 'DELETE'">操作原因<textarea v-model.trim="form.reason" required maxlength="512"></textarea></label>
    </WorkDialog>
  </section>
</template>

<style scoped>
.scheme { display: flex; align-items: center; flex-wrap: wrap; justify-content: space-between; gap: 16px; padding: 22px var(--gap); border-top: 1px solid var(--stroke); }
.scheme b { font-size: 16px; }
.scheme .soft { margin-top: 10px; gap: 18px; }
</style>
