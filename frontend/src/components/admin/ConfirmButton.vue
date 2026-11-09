<script setup>
import { ref } from 'vue'
defineProps({ label: String, message: String, disabled: Boolean })
const emit = defineEmits(['confirm'])
const confirming = ref(false)
function confirm() {
  confirming.value = false
  emit('confirm')
}
</script>
<template>
  <span class="admin-confirm"
    ><button v-if="!confirming" type="button" :disabled="disabled" @click="confirming = true">
      {{ label }}</button
    ><span v-else role="group" :aria-label="message"
      ><small>{{ message }}</small
      ><button type="button" :disabled="disabled" @click="confirm">确定</button
      ><button type="button" @click="confirming = false">取消</button></span
    ></span
  >
</template>
