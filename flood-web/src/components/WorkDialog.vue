<script setup>
import { ref, onMounted } from 'vue'
defineProps({ title: String, busy: Boolean, problem: String, confirm: String, disabled: Boolean })
const emit = defineEmits(['cancel', 'save'])
const dialog = ref()
onMounted(() => dialog.value.showModal())
</script>

<template>
  <dialog ref="dialog" class="work" :aria-label="title" @cancel.prevent="!busy && emit('cancel')">
    <form @submit.prevent="emit('save')">
      <h2>{{ title }}</h2>
      <fieldset :disabled="busy"><slot /></fieldset>
      <p v-if="problem" class="problem" role="alert">{{ problem }}</p>
      <div class="controls end">
        <button type="button" :disabled="busy" @click="emit('cancel')">{{ confirm ? '取消' : '关闭' }}</button>
        <button v-if="confirm" class="primary" :disabled="busy || disabled">{{ busy ? '处理中…' : confirm }}</button>
      </div>
    </form>
  </dialog>
</template>
