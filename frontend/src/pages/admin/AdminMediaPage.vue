<script setup>
import { ref, watch, onMounted } from 'vue'
import { api } from '../../services/api'
import { uploadFile } from '../../services/upload'
import { useUi } from '../../composables/useUi'
import AdminPager from '../../components/admin/AdminPager.vue'
import ConfirmButton from '../../components/admin/ConfirmButton.vue'
const { notify } = useUi()
const items = ref([]),
  page = ref(1),
  total = ref(0),
  visibility = ref('public'),
  busy = ref(false),
  error = ref(''),
  search = ref(''),
  usage = ref(null)
async function load() {
  busy.value = true
  try {
    const result = await api(
      `/admin/media?page=${page.value}&search=${encodeURIComponent(search.value)}`,
    )
    items.value = result.items
    total.value = result.total
    error.value = ''
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function upload(event) {
  const file = event.target.files[0]
  if (!file) return
  busy.value = true
  try {
    await uploadFile(file, visibility.value)
    page.value = 1
    await load()
    notify('素材已上传')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
    event.target.value = ''
  }
}
async function remove(item) {
  busy.value = true
  try {
    await api(`/admin/media/${item.id}`, { method: 'DELETE', body: {} })
    await load()
    notify('素材已删除')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function showUsage(item) {
  try {
    usage.value = { ...(await api(`/admin/media/${item.id}/usage`)), name: item.original_name }
  } catch (e) {
    error.value = e.message
  }
}
async function copy(url) {
  try {
    await navigator.clipboard.writeText(url)
    notify('素材地址已复制')
  } catch {
    notify(`素材地址：${url}`)
  }
}
watch(page, load)
onMounted(load)
</script>
<template>
  <header class="admin-page-heading">
    <div>
      <p class="admin-eyebrow">文件与资源</p>
      <h1>素材库</h1>
      <p>公开图片用于网站展示；学习资源需登录并开通权益；私有文件仅用于作业等个人资料。</p>
    </div>
  </header>
  <section class="admin-panel">
    <div class="admin-toolbar">
      <label
        >上传范围<select v-model="visibility">
          <option value="public">公开素材</option>
          <option value="learning">学习资源</option>
          <option value="private">私有附件</option>
        </select></label
      ><label class="admin-upload-button"
        >{{ busy ? '处理中…' : '上传素材'
        }}<input
          type="file"
          :disabled="busy"
          accept=".png,.jpg,.jpeg,.webp,.gif,.mp4,.webm,.pdf,.txt,.zip,.docx,.pptx"
          @change="upload" /></label
      ><span>单文件不超过 30MB</span>
    </div>
    <form
      class="admin-toolbar"
      @submit.prevent="
        ($event) => {
          page = 1
          load()
        }
      "
    >
      <input v-model="search" placeholder="搜索文件名称" maxlength="100" /><button :disabled="busy">
        搜索
      </button>
    </form>
    <p v-if="error" class="admin-error" role="alert">{{ error }}</p>
    <div class="admin-table-wrap">
      <table>
        <thead>
          <tr>
            <th>文件</th>
            <th>可见范围</th>
            <th>大小</th>
            <th>上传时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td>
              <div class="admin-file-name">
                <img
                  v-if="item.mime_type.startsWith('image/')"
                  :src="item.url"
                  :alt="item.original_name"
                /><span
                  >{{ item.original_name }}<small>{{ item.url }}</small></span
                >
              </div>
            </td>
            <td>
              {{ { public: '公开', learning: '学习资源', private: '私有' }[item.visibility] }}
            </td>
            <td>{{ (item.byte_size / 1024).toFixed(1) }} KB</td>
            <td>{{ item.created_at?.replace('T', ' ') }}</td>
            <td>
              <div class="admin-inline">
                <a :href="item.url" target="_blank" rel="noopener">查看</a
                ><button @click="copy(item.url)">复制地址</button
                ><button @click="showUsage(item)">使用位置</button
                ><ConfirmButton
                  label="删除"
                  message="删除未被使用的素材？"
                  :disabled="busy"
                  @confirm="remove(item)"
                />
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!items.length && !busy" class="admin-empty">
      暂无素材。上传封面、轮播图片或课程资料后即可在编辑页面选择。
    </p>
    <AdminPager v-model:page="page" :total="total" :disabled="busy" />
  </section>
  <section v-if="usage" class="admin-panel">
    <div class="admin-section-heading">
      <h2>{{ usage.name }} 的使用位置</h2>
      <button @click="usage = null">收起</button>
    </div>
    <p v-for="item in usage.contents" :key="item.id">{{ item.kind }} · {{ item.title }}</p>
    <p>作业附件引用：{{ usage.submissions }} 次。历史版本引用的素材也会保留。</p>
  </section>
</template>
