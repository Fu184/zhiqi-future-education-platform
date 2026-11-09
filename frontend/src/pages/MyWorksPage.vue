<script setup>
import { Plus, Sparkles } from 'lucide-vue-next'
import { demoStore as store } from '../stores/demo'

import { useWorks } from '../composables/useWorks'
import { iconMap } from '../config/portal'
import { useUi } from '../composables/useUi'
import { statusLabel } from '../services/status'
import AdminPager from '../components/admin/AdminPager.vue'
import ConfirmButton from '../components/admin/ConfirmButton.vue'
import { api } from '../services/api'
import { loadPersonal } from '../stores/platform'
const { notify } = useUi()
const { dialog, go } = useUi()
const { myWorks, page, total, error, loading, load } = useWorks()
async function deleteWork(work) {
  if (loading.value) return
  loading.value = true
  try {
    await api(`/learning/works/${work.id}`, { method: 'DELETE', body: { version: work.version } })
    notify('作品已删除')
    await load()
    await loadPersonal()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">MY WORKS</span>
      <h1>我的作品</h1>
      <p>查看保存到账号的创作与审核结果。</p>
    </div>
    <Sparkles :size="124" :stroke-width="1" />
  </section>
  <section class="container page-body">
    <p v-if="error" class="form-error" role="alert">
      {{ error }} <button @click="load">重试</button>
    </p>
    <div class="section-top compact">
      <div>
        <h2>我的创作记录</h2>
        <p>作品保存在服务器，切换设备也可查看。</p>
      </div>
      <button class="btn btn-primary" @click="go('/create')"><Plus :size="17" /> 创作新作品</button>
    </div>
    <div v-if="myWorks.length" class="works-grid">
      <article
        v-for="work in myWorks"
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
          <p>
            {{ statusLabel(work.status)
            }}<template v-if="work.reviewNote"> · {{ work.reviewNote }}</template>
          </p>
          <button class="btn btn-outline" @click.stop="go(`/create?work=${work.id}`)">
            编辑并重新提交
          </button>
          <div @click.stop>
            <ConfirmButton
              label="删除作品"
              message="确定删除此作品吗？公开展示也将移除。"
              :disabled="loading"
              @confirm="deleteWork(work)"
            />
          </div>
        </div>
      </article>
    </div>
    <div v-else class="empty-state">
      {{ store.user ? '你还没有保存作品，去创作中心试试吧。' : '登录后查看自己的作品。' }}
    </div>
    <AdminPager v-model:page="page" :total="total" :disabled="loading" />
  </section>
</template>
