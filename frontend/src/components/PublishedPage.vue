<script setup>
import { RouterLink } from 'vue-router'
import { site, hasPublicContact } from '../config/site'
defineProps({ content: Object })
</script>
<template>
  <article class="container published-page">
    <nav><RouterLink to="/">首页</RouterLink> / {{ content.title }}</nav>
    <header>
      <h1>{{ content.title }}</h1>
      <p>{{ content.summary }}</p>
    </header>
    <img v-if="content.cover" :src="content.cover" :alt="content.title" />
    <div class="content-prose">{{ content.body }}</div>
    <section v-if="content.path === '/contact' && hasPublicContact">
      <h2>联系方式</h2>
      <p>{{ site.operator }}</p>
      <p v-if="site.phone">电话：{{ site.phone }}</p>
      <p v-if="site.email">
        邮箱：<a :href="`mailto:${site.email}`">{{ site.email }}</a>
      </p>
      <p v-if="site.address">地址：{{ site.address }}</p>
    </section>
  </article>
</template>
<style scoped>
.published-page {
  max-width: 1000px;
  padding-top: 30px;
  padding-bottom: 80px;
  min-height: 55dvh;
}
.published-page nav {
  font-size: 12px;
  color: #8a99a8;
}
.published-page header {
  padding: 28px 0;
  border-bottom: 1px solid #e2e9ef;
}
.published-page h1 {
  font-size: 31px;
  line-height: 1.5;
  color: #2b455e;
  margin-bottom: 14px;
}
.published-page header p {
  line-height: 1.9;
  color: #8492a2;
}
.published-page > img {
  max-width: 100%;
  max-height: 460px;
  object-fit: contain;
  margin-top: 28px;
}
.published-page section {
  border-top: 1px solid #e2e9ef;
  padding-top: 25px;
  margin-top: 30px;
}
.published-page section p {
  line-height: 2;
  color: #73869a;
}
</style>
