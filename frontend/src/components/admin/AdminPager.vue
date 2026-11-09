<script setup>
defineProps({ page: Number, total: Number, size: { type: Number, default: 20 }, disabled: Boolean })
defineEmits(['update:page'])
</script>
<template>
  <div class="admin-pager">
    <span>共 {{ total }} 条 · 第 {{ page }} / {{ Math.max(1, Math.ceil(total / size)) }} 页</span>
    <div>
      <button :disabled="disabled || page <= 1" @click="$emit('update:page', page - 1)">
        上一页</button
      ><button :disabled="disabled || page * size >= total" @click="$emit('update:page', page + 1)">
        下一页
      </button>
    </div>
  </div>
</template>
