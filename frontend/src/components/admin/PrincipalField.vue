<script setup>
import { onMounted, ref } from 'vue'
import { api } from '../../services/api'
defineProps({ modelValue: Number })
defineEmits(['update:modelValue'])
const search = ref(''),
  options = ref([]),
  error = ref('')
async function load() {
  try {
    options.value = await api(
      `/users/parents?role=principal&search=${encodeURIComponent(search.value)}`,
    )
    error.value = ''
  } catch (e) {
    error.value = e.message
  }
}
onMounted(load)
</script>
<template>
  <div>
    <label
      >机构负责人（校长账号）<select
        :value="modelValue"
        required
        @change="$emit('update:modelValue', Number($event.target.value))"
      >
        <option value="">请选择</option>
        <option v-if="modelValue && !options.some((o) => o.id === modelValue)" :value="modelValue">
          当前校长 #{{ modelValue }}
        </option>
        <option v-for="option in options" :key="option.id" :value="option.id">
          {{ option.name }} · {{ option.phone }}
        </option>
      </select></label
    >
    <div class="admin-inline">
      <input
        v-model="search"
        placeholder="搜索校长姓名或手机号"
        maxlength="100"
        @keydown.enter.prevent="load"
      /><button type="button" @click="load">查找校长</button>
    </div>
    <p v-if="error" class="admin-error" role="alert">{{ error }}</p>
    <small>账号与名额在“用户与机构”中维护；这里填写经过核实的机构公开资料。</small>
  </div>
</template>
