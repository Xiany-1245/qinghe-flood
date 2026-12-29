<script setup>
import { ElPagination } from 'element-plus'
import { pageSize } from '../api/observations'
defineProps({ page: Number, total: Number, loading: Boolean, error: String, empty: String })
defineEmits(['page'])
</script>

<template>
  <div v-if="error || loading || !total" class="list-note" :class="{ problem: error }" role="status">
    {{ error || (loading ? '正在查询…' : empty || '暂无记录') }}
  </div>
  <div v-else-if="total > pageSize" class="pagination">
    <span>共 {{ total }} 条</span>
    <ElPagination :current-page="page" :page-size="pageSize" :pager-count="5" :total="total"
                  layout="prev, pager, next" @current-change="$emit('page', $event)" />
  </div>
</template>
