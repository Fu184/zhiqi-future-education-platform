<script setup>
import { ArrowUpRight, Plus, Sparkles, UserRound } from 'lucide-vue-next'

import { iconMap } from '../config/portal'
import { useUi } from '../composables/useUi'
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../services/api'
import AdminPager from '../components/admin/AdminPager.vue'
const { dialog, go } = useUi()
const route = useRoute()
const works = ref([]),
  page = ref(1),
  total = ref(0),
  error = ref(''),
  loading = ref(false)
async function load() {
  loading.value = true
  try {
    const result = await api(`/public/works?page=${page.value}`)
    works.value = result.items
    total.value = result.total
    error.value = ''
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
watch(
  () => [route.query.work, works.value],
  ([id]) => {
    const work = works.value.find((w) => String(w.id) === String(id))
    if (work) dialog.value = { kind: 'work', item: work }
  },
  { flush: 'post' },
)
watch(page, load)
onMounted(load)
</script>

<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">STUDENT SHOWCASE</span>
      <h1>作品展示</h1>
      <p>每一个作品，都是勇敢探索的证明。</p>
    </div>
    <Sparkles :size="124" :stroke-width="1" />
  </section>
  <section class="container page-body">
    <p v-if="error" class="form-error" role="alert">
      {{ error }} <button @click="load">重试</button>
    </p>
    <div class="section-top compact">
      <div>
        <h2>创意作品集</h2>
        <p>看看大家如何把灵感变成现实。</p>
      </div>
      <button class="btn btn-primary" @click="go('/create')"><Plus :size="17" /> 创作新作品</button>
    </div>
    <div class="works-grid">
      <article
        v-for="work in works"
        :key="work.id"
        class="work-card"
        @click="dialog = { kind: 'work', item: work }"
      >
        <div :class="['work-art', work.color]">
          <component :is="iconMap[work.icon] || Sparkles" :size="68" :stroke-width="1.1" /><span>{{
            work.type
          }}</span>
        </div>
        <div class="work-info">
          <span class="tag">{{ work.type }}</span>
          <h3>{{ work.title }}</h3>
          <p>{{ work.description }}</p>
          <div>
            <span> <UserRound :size="14" /> {{ work.author }} </span>
            <ArrowUpRight :size="18" />
          </div>
        </div>
      </article>
    </div>
    <p v-if="!works.length && !loading" class="empty-state">暂无已公开作品。</p>
    <AdminPager v-model:page="page" :total="total" :disabled="loading" />
  </section>
</template>
