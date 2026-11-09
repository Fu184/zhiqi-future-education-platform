<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../../services/api'
import { uploadFile } from '../../services/upload'
const props = defineProps({
  modelValue: String,
  label: String,
  visibility: { type: String, default: 'public' },
  accept: { type: String, default: 'image/*' },
})
const emit = defineEmits(['update:modelValue'])
const assets = ref([]),
  busy = ref(false),
  error = ref(''),
  search = ref(''),
  page = ref(1),
  total = ref(0)
async function load() {
  try {
    const data = await api(
      `/admin/media?page=${page.value}&pageSize=20&search=${encodeURIComponent(search.value)}`,
    )
    assets.value = data.items
    total.value = data.total
  } catch (e) {
    error.value = e.message
  }
}
async function upload(event) {
  const file = event.target.files[0]
  if (!file) return
  busy.value = true
  error.value = ''
  try {
    const item = await uploadFile(file, props.visibility)
    emit('update:modelValue', item.url)
    page.value = 1
    search.value = ''
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
    event.target.value = ''
  }
}
onMounted(load)
</script>
<template>
  <div class="admin-asset-field">
    <label
      >{{ label }}<input :value="modelValue" readonly placeholder="从素材库选择或上传"
    /></label>
    <img
      v-if="modelValue && accept === 'image/*'"
      :src="modelValue"
      :alt="label + '预览'"
      class="admin-asset-thumb"
    />
    <div class="admin-inline">
      <label class="admin-upload-button"
        >{{ busy ? '正在上传…' : '上传文件'
        }}<input type="file" :accept="accept" :disabled="busy" @change="upload" /></label
      ><button type="button" @click="emit('update:modelValue', '')">清除</button>
    </div>
    <details>
      <summary>从素材库选择</summary>
      <div class="admin-inline">
        <input
          v-model="search"
          placeholder="搜索素材名称"
          @keydown.enter.prevent="
            ($event) => {
              page = 1
              load()
            }
          "
        /><button
          type="button"
          @click="
            ($event) => {
              page = 1
              load()
            }
          "
        >
          搜索
        </button>
      </div>
      <div class="admin-asset-options">
        <button
          v-for="asset in assets.filter(
            (a) =>
              a.visibility === visibility &&
              (accept !== 'image/*' || a.mime_type.startsWith('image/')),
          )"
          :key="asset.id"
          type="button"
          @click="emit('update:modelValue', asset.url)"
        >
          {{ asset.original_name }}
        </button>
      </div>
      <div class="admin-inline">
        <button
          type="button"
          :disabled="page <= 1"
          @click="
            ($event) => {
              page--
              load()
            }
          "
        >
          上一页</button
        ><span>{{ page }} / {{ Math.max(1, Math.ceil(total / 20)) }}</span
        ><button
          type="button"
          :disabled="page * 20 >= total"
          @click="
            ($event) => {
              page++
              load()
            }
          "
        >
          下一页
        </button>
      </div>
    </details>
    <p v-if="error" class="admin-error" role="alert">{{ error }}</p>
  </div>
</template>
