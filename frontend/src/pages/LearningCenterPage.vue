<script setup>
import { onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { api } from '../services/api'
import { authStore } from '../stores/auth'
import AdminPager from '../components/admin/AdminPager.vue'
const records = ref([]),
  page = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref(''),
  favorites = ref(false)
async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await api(
      `/learning/records?page=${page.value}&pageSize=20&favorite=${favorites.value}`,
    )
    records.value = result.items
    total.value = result.total
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
watch(page, load)
watch(favorites, () => {
  if (page.value !== 1) page.value = 1
  else void load()
})
onMounted(load)
</script>
<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">LEARNING</span>
      <h1>学习中心</h1>
      <p>{{ authStore.user?.name }}，从上次的进度继续。</p>
    </div>
  </section>
  <section class="container page-body">
    <nav class="learning-shortcuts" aria-label="学习快捷入口">
      <RouterLink to="/courses">浏览课程</RouterLink
      ><RouterLink to="/tasks">我的作业与反馈</RouterLink
      ><RouterLink to="/my-works">我的作品</RouterLink><RouterLink to="/create">开始创作</RouterLink
      ><RouterLink to="/account">账户与权限</RouterLink>
    </nav>
    <div class="section-top">
      <h2>我的课程记录</h2>
      <div class="action-row">
        <label class="checkbox-field"><input v-model="favorites" type="checkbox" />只看收藏</label
        ><button class="btn btn-outline" :disabled="loading" @click="load">刷新</button>
      </div>
    </div>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <p v-if="loading" role="status">正在加载学习记录…</p>
    <div v-else class="learning-record-list">
      <article v-for="record in records" :key="record.course_id" class="management-card">
        <div>
          <h3>{{ record.course_title }}</h3>
          <p>
            已完成 {{ record.completed.length }} / {{ record.chapter_count }} 章<span
              v-if="record.favorite"
            >
              · 已收藏</span
            >
          </p>
          <progress
            :value="record.completed.length"
            :max="Math.max(1, record.chapter_count)"
            :aria-label="`${record.course_title}学习进度`"
          ></progress>
        </div>
        <RouterLink
          v-if="record.course_live"
          class="btn btn-primary"
          :to="`/learn/${record.course_id}`"
          >继续学习</RouterLink
        ><span v-else>课程已下架，记录保留</span>
      </article>
      <p v-if="!records.length" class="empty-state">
        {{ favorites ? '还没有收藏课程。' : '还没有学习记录，浏览课程并开始学习吧。' }}
      </p>
    </div>
    <AdminPager v-model:page="page" :total="total" :disabled="loading" />
  </section>
</template>
