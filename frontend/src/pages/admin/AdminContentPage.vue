<script setup>
import { computed, ref, onMounted, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { api } from '../../services/api'
import AdminPager from '../../components/admin/AdminPager.vue'
import ConfirmButton from '../../components/admin/ConfirmButton.vue'
import { loadPublic } from '../../stores/platform'
const route = useRoute()
const labels = {
  news: '新闻资讯',
  page: '页面与专题',
  banner: '首页轮播',
  section: '首页栏目',
  course: '课程资源',
  product: '商品管理',
  settings: '网站设置',
  organization: '学校资料',
}
const kind = computed(() => route.params.kind)
const title = computed(() => labels[kind.value] || '内容管理')
const items = ref([]),
  total = ref(0),
  page = ref(1),
  search = ref(''),
  error = ref(''),
  loading = ref(false)
let requestId = 0
async function load() {
  const started = ++requestId
  loading.value = true
  error.value = ''
  try {
    const result = await api(
      `/admin/content?kind=${kind.value}&page=${page.value}&search=${encodeURIComponent(search.value)}`,
    )
    if (started === requestId) {
      items.value = result.items
      total.value = result.total
    }
  } catch (e) {
    if (started === requestId) error.value = e.message
  } finally {
    if (started === requestId) loading.value = false
  }
}
async function unpublish(item) {
  loading.value = true
  try {
    await api(`/admin/content/${item.id}/unpublish`, {
      method: 'POST',
      body: { version: item.version },
    })
    await load()
    await loadPublic()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
async function deleteDraft(item) {
  loading.value = true
  try {
    await api(`/admin/content/${item.id}`, { method: 'DELETE', body: { version: item.version } })
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
watch(page, load)
watch(kind, () => {
  page.value = 1
  search.value = ''
  load()
})
onMounted(load)
</script>
<template>
  <header class="admin-page-heading">
    <div>
      <p class="admin-eyebrow">网站内容</p>
      <h1>{{ title }}</h1>
      <p>保存草稿后预览，确认内容再发布到网站。</p>
    </div>
    <RouterLink
      v-if="kind !== 'settings' || !total"
      class="admin-primary"
      :to="`/admin/content/${kind}/new`"
      >新增{{ title }}</RouterLink
    >
  </header>
  <section class="admin-panel">
    <form
      class="admin-toolbar"
      @submit.prevent="
        ($event) => {
          page = 1
          load()
        }
      "
    >
      <label class="admin-search"
        ><input v-model="search" maxlength="100" placeholder="搜索内容标题" /></label
      ><button type="submit" :disabled="loading">搜索</button
      ><button type="button" :disabled="loading" @click="load">刷新</button>
    </form>
    <p v-if="error" class="admin-error" role="alert">{{ error }}</p>
    <div class="admin-table-wrap">
      <table>
        <thead>
          <tr>
            <th>标题 / 内容标识</th>
            <th>发布状态</th>
            <th>排序</th>
            <th>更新时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td>
              <RouterLink class="admin-table-title" :to="`/admin/content/${kind}/${item.id}`">{{
                item.title
              }}</RouterLink
              ><small>{{ item.slug }}</small>
            </td>
            <td>
              <span :class="['admin-badge', { live: item.live }]">{{
                item.live ? '已发布' : item.published_version ? '已下架' : '草稿'
              }}</span
              ><small v-if="item.version > item.published_version && item.live">有未发布修改</small>
            </td>
            <td>{{ item.sort_order }}</td>
            <td>{{ item.updated_at?.replace('T', ' ') }}</td>
            <td class="admin-row-actions">
              <RouterLink :to="`/admin/content/${kind}/${item.id}`">编辑</RouterLink
              ><ConfirmButton
                v-if="item.live"
                label="下架"
                message="下架后网站将不再展示，确定吗？"
                :disabled="loading"
                @confirm="unpublish(item)"
              />
              <ConfirmButton
                v-if="!item.live && !item.published_version"
                label="删除草稿"
                message="草稿及其历史版本将删除，确定吗？"
                :disabled="loading"
                @confirm="deleteDraft(item)"
              />
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!items.length && !loading" class="admin-empty">
      暂无内容。可新增内容，或在工作台导入现有栏目草稿。
    </p>
    <p v-if="loading" class="admin-loading" role="status">正在加载内容…</p>
    <AdminPager v-model:page="page" :total="total" :disabled="loading" />
  </section>
</template>
