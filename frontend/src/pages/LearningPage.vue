<script setup>
import { ref, computed, onMounted } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { api } from '../services/api'
import { loadPersonal } from '../stores/platform'
import { useUi } from '../composables/useUi'
const route = useRoute(),
  { notify } = useUi()
const course = ref(null),
  active = ref(0),
  completed = ref([]),
  busy = ref(false),
  error = ref('')
const chapter = computed(() => course.value?.chapters[active.value])
async function load() {
  try {
    course.value = await api(`/learning/courses/${route.params.id}`)
    const record = await api(`/learning/courses/${route.params.id}/progress`)
    completed.value = [...record.completed]
    error.value = ''
  } catch (e) {
    error.value = e.message
  }
}
async function toggle() {
  busy.value = true
  const next = completed.value.includes(active.value)
    ? completed.value.filter((i) => i !== active.value)
    : [...completed.value, active.value]
  try {
    await api(`/learning/courses/${route.params.id}/progress`, {
      method: 'POST',
      body: { completed: next, version: course.value.version },
    })
    completed.value = next
    await loadPersonal()
    notify('学习记录已保存')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section class="container learning-page">
    <RouterLink to="/courses">← 返回课程资源</RouterLink>
    <p v-if="error" class="form-error" role="alert">
      {{ error }} <button @click="load">重试</button>
    </p>
    <template v-if="course"
      ><header>
        <span class="kicker">课程学习</span>
        <h1>{{ course.title }}</h1>
        <p>{{ course.summary }}</p>
      </header>
      <div class="learning-grid">
        <aside>
          <h2>课程目录</h2>
          <button
            v-for="(item, index) in course.chapters"
            :key="index"
            :class="{ selected: active === index }"
            @click="active = index"
          >
            <span>{{ String(index + 1).padStart(2, '0') }} · {{ item.title }}</span
            ><small>{{ completed.includes(index) ? '已完成' : '待学习' }}</small>
          </button>
          <p>已完成 {{ completed.length }} / {{ course.chapters.length }} 章</p>
          <progress :value="completed.length" :max="Math.max(1, course.chapters.length)"></progress>
        </aside>
        <article v-if="chapter">
          <h2>{{ chapter.title }}</h2>
          <video
            v-if="chapter.video"
            :key="chapter.video"
            :src="chapter.video"
            controls
            preload="metadata"
          ></video>
          <div class="content-prose">{{ chapter.body || '本章节暂未补充文字资料。' }}</div>
          <a
            v-if="chapter.attachment"
            class="btn btn-outline"
            :href="chapter.attachment"
            target="_blank"
            rel="noopener"
            >下载章节资料</a
          >
          <div class="learning-actions">
            <button class="btn btn-primary" :disabled="busy" @click="toggle">
              {{ completed.includes(active) ? '取消完成标记' : '标记本章已完成' }}</button
            ><button
              v-if="active + 1 < course.chapters.length"
              class="btn btn-outline"
              @click="active++"
            >
              下一章 →
            </button>
          </div>
          <p class="learning-note">完成标记用于记录自己的学习进度。</p>
        </article>
        <article v-else class="empty-state">课程尚未添加章节。</article>
      </div></template
    >
    <p v-else-if="!error" class="empty-state">正在加载课程…</p>
  </section>
</template>
<style scoped>
.learning-page {
  padding-top: 30px;
  padding-bottom: 70px;
}
.learning-page > a {
  font-size: 13px;
  color: #5f83a4;
}
.learning-page header {
  padding: 30px 0;
}
.learning-page h1 {
  font-size: 29px;
  line-height: 1.6;
  margin: 10px 0;
}
.learning-page header p {
  color: #8495a6;
  line-height: 1.8;
}
.learning-grid {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 28px;
}
.learning-grid aside {
  padding: 24px;
  background: #eef3f7;
  align-self: start;
  border-radius: 6px;
}
.learning-grid aside h2 {
  font-size: 16px;
  margin-bottom: 20px;
}
.learning-grid aside button {
  display: flex;
  align-items: center;
  justify-content: space-between;
  text-align: left;
  gap: 12px;
  background: transparent;
  width: 100%;
  padding: 15px 8px;
  border: 0;
  border-bottom: 1px solid #dce5ee;
  color: #647d94;
  font-size: 13px;
  cursor: pointer;
}
.learning-grid aside button.selected {
  color: #286aa4;
  font-weight: 600;
  background: #fff;
}
.learning-grid aside small {
  font-size: 10px;
  white-space: nowrap;
  color: #96a6b4;
}
.learning-grid aside p {
  margin-top: 24px;
  font-size: 12px;
  color: #8297a9;
}
.learning-grid progress {
  width: 100%;
  height: 6px;
  accent-color: #347bad;
}
.learning-grid article {
  min-width: 0;
  padding: 28px;
  background: white;
  border: 1px solid #e1e8ee;
  border-radius: 6px;
}
.learning-grid article h2 {
  font-size: 21px;
  line-height: 1.6;
  margin-bottom: 24px;
}
.learning-grid video {
  width: 100%;
  max-height: 540px;
  background: #1e2e3b;
}
.learning-actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 30px;
}
.learning-note {
  font-size: 12px;
  color: #8c9cad;
  margin-top: 14px;
}
@media (max-width: 760px) {
  .learning-grid {
    grid-template-columns: 1fr;
  }
  .learning-grid article {
    padding: 20px;
  }
  .learning-page h1 {
    font-size: 24px;
  }
}
</style>
