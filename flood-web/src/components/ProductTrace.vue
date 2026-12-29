<script setup>
import { ref } from 'vue'
import { ElPagination } from 'element-plus'
import { statuses, qualityNote } from '../api/forecasts'
import { dateTime, pageSize, states } from '../api/observations'

const { trace, product } = defineProps({ trace: Object, product: Object })
const input = trace.modelInput
const page = ref(1)
const units = { WU: 'mm', WL: 'mm', WD: 'mm', S: 'mm', QS: 'm³/s', QI: 'm³/s', QG: 'm³/s' }
// 实测值仅用于评价，按起报时保存的时段顺序和模型输入对齐。
const rows = input.observations.map((row, index) => ({ ...row, observed: trace.evaluation[index] }))
</script>

<template>
  <section class="trace">
    <div class="panel-title wrap">
      <h2>起报依据</h2>
      <span>{{ trace.runId ? '定时任务执行 #' + trace.runId : '手动起报' }} · {{ dateTime(trace.frozenAt) }} 冻结</span>
    </div>
    <dl class="facts">
      <div><dt>观测批次</dt><dd>#{{ trace.batch.batchId }} · {{ trace.batch.fileName }}</dd></div>
      <div><dt>质控结果</dt><dd>{{ states[trace.batch.status] }} · {{ trace.batch.rowCount }} 个时段</dd></div>
      <div><dt>预报方案</dt><dd>{{ trace.scheme.name }} · R{{ trace.scheme.revision }}</dd></div>
      <div><dt>数据源</dt><dd>{{ trace.scheme.sourceRef }}</dd></div>
      <div><dt>模型版本</dt><dd>{{ product.modelVersion }}</dd></div>
      <div><dt>参数版本</dt><dd>{{ product.paramVersion }}</dd></div>
      <div><dt>警戒流量</dt><dd>{{ product.thresholds.warnQ }} m³/s</dd></div>
      <div><dt>保证流量</dt><dd>{{ product.thresholds.guaranteeQ }} m³/s</dd></div>
      <div class="wide"><dt>模型制品</dt><dd>{{ trace.model.artifactRef }}</dd></div>
      <div class="wide"><dt>修正记录编号</dt><dd>{{ trace.correctionIds.map(id => '#' + id).join('、') || '无人工修正' }}</dd></div>
    </dl>
    <div v-if="trace.qualityNotes.length" class="hint caution">
      <p v-for="(note, i) in trace.qualityNotes" :key="i">{{ qualityNote(note) }}</p>
    </div>
    <details>
      <summary>流域配置与雨量站权重</summary>
      <div class="actions">
        <span>流域面积 {{ input.basin.areaKm2 }} km²</span><span>时段间隔 {{ input.basin.stepHours }} 小时</span>
        <span v-if="trace.event.config?.outlet">{{ trace.event.config.outlet }}</span>
        <span v-if="trace.event.config?.reservoir">{{ trace.event.config.reservoir }}</span>
      </div>
      <dl class="facts">
        <div v-for="s in trace.stations" :key="s.id"><dt>{{ s.name }} · {{ s.code }}</dt><dd>{{ s.weight }}</dd></div>
      </dl>
    </details>
    <details>
      <summary>初始状态与模型参数</summary>
      <dl class="facts">
        <div v-for="(unit, key) in units" :key="key">
          <dt>{{ key }} ({{ unit }})</dt>
          <dd><del v-if="trace.event.initialState[key] !== input.initialState[key]">{{ trace.event.initialState[key] }}</del>
            {{ input.initialState[key] }}</dd>
        </div>
      </dl>
      <dl class="facts parameters">
        <div v-for="(value, name) in input.parameters" :key="name"><dt>{{ name }}</dt><dd>{{ value }}</dd></div>
      </dl>
    </details>
  </section>
  <section class="trace">
    <div class="panel-title"><h2>版本关联</h2></div>
    <div class="chain">
      <div v-if="trace.sourceId" class="actions">
        来源任务 <RouterLink :to="{ path: '/', query: { task: trace.sourceId } }">#{{ trace.sourceId }}</RouterLink>
        <RouterLink v-if="trace.sourceProductNo" :to="{ query: { no: trace.sourceProductNo, tab: 'trace' } }">{{ trace.sourceProductNo }}</RouterLink>
      </div>
      <div class="actions"><b>当前产品</b> {{ product.productNo }}</div>
      <div v-for="row in trace.revisions" :key="row.taskId" class="actions">
        后续任务 <RouterLink :to="{ path: '/', query: { task: row.taskId } }">#{{ row.taskId }}</RouterLink>
        <span class="tag" :class="row.status">{{ statuses[row.status] }}</span>
        <RouterLink v-if="row.productNo" :to="{ query: { no: row.productNo, tab: 'trace' } }">{{ row.productNo }}</RouterLink>
      </div>
      <div v-if="!trace.revisions.length" class="actions">暂无后续更正</div>
    </div>
  </section>
  <section>
    <div class="panel-title wrap">
      <div class="heading"><h2>起报输入与实测对照</h2><span>{{ rows.length }} 个时段</span></div>
      <span class="note">实测流量仅用于评价</span>
    </div>
    <div class="table-scroll">
      <table>
        <thead><tr><th>时间</th><th>面雨量 <span>(mm)</span></th><th>蒸发量 <span>(mm)</span></th><th>实测流量 <span>(m³/s)</span></th></tr></thead>
        <tbody>
          <tr v-for="row in rows.slice((page - 1) * pageSize, page * pageSize)" :key="row.time">
            <td>{{ dateTime(row.time) }}</td><td>{{ row.rainMm }}</td><td>{{ row.emMm }}</td><td>{{ row.observed ?? '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <div class="pagination" v-if="rows.length > pageSize">
      <ElPagination v-model:current-page="page" :total="rows.length" :page-size="pageSize" layout="prev, pager, next" />
    </div>
  </section>
</template>

<style scoped>
.trace { font-size: 13px; color: var(--muted); }
h2, summary, b { color: var(--ink); }
.facts { margin: 0; padding: 0 var(--pad) 22px; display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 20px; }
.wide { grid-column: span 2; }
dd { margin: 5px 0 0; color: var(--ink); font-size: 15px; overflow-wrap: anywhere; font-weight: 500; }
del { color: var(--muted); margin-right: 8px; }
details { border-top: 1px solid var(--stroke); }
summary { cursor: pointer; padding: 17px var(--pad); font-size: 15px; font-weight: 500; }
details .actions { padding: 0 var(--pad) 18px; }
.parameters { padding-top: 18px; border-top: 1px dashed var(--stroke); background: #f8fafd; border-radius: 0 0 14px 14px; }
.chain { padding: 0 var(--pad) 20px; }
.chain .actions { padding: 0 0 16px 20px; position: relative; }
.chain .actions:last-child { padding-bottom: 0; }
.chain .actions::before { content: ''; position: absolute; top: 6px; left: 0; width: 8px; height: 8px; border-radius: 50%; background: #b6c6dd; }
.chain .actions:has(b)::before { background: var(--blue); }
.chain .actions:not(:last-child)::after { content: ''; position: absolute; left: 3px; top: 16px; bottom: -4px; width: 2px; background: var(--stroke); }
.pagination { justify-content: flex-end; }
@media(max-width: 740px) {
  .facts { grid-template-columns: repeat(2, minmax(0,1fr)); gap: 14px; }
  dd { font-size: 13px; }
  th, td { padding-inline: 6px; font-size: 12px; }
  th span { display: block; margin: 0; font-size: 11px; }
  td:first-child { width: 28%; white-space: normal; }
  .pagination { justify-content: center; }
}
</style>
