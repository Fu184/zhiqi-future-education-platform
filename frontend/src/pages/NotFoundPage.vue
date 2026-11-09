<script setup>
import { RouterLink } from 'vue-router'
</script>
<template>
  <section class="container page-body">
    <div class="empty-state">
      <h1>页面尚未发布或不存在</h1>
      <p>可以返回首页，或从导航查找已发布内容。</p>
      <RouterLink class="btn btn-primary" to="/">返回首页</RouterLink>
    </div>
  </section>
</template>
