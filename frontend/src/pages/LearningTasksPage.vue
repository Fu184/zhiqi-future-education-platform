<script setup>
import { ref, computed, onMounted } from 'vue'
import { api } from '../services/api'
import { platform, loadPersonal } from '../stores/platform'
import { uploadFile } from '../services/upload'
import { statusLabel } from '../services/status'
import { useUi } from '../composables/useUi'
const { notify } = useUi()
const filter = ref(''),
  selected = ref(null),
  answer = ref(''),
  attachment = ref(null),
  busy = ref(false),
  error = ref('')
const tasks = computed(() =>
  platform.tasks.filter((t) => !filter.value || t.status === filter.value),
)
async function load() {
  busy.value = true
  error.value = ''
  try {
    platform.tasks = await api('/learning/tasks')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
function open(task) {
  selected.value = task
  answer.value = task.answer || ''
  attachment.value = task.attachment_id
    ? { id: task.attachment_id, original_name: '已提交附件' }
    : null
}
async function upload(event) {
  const file = event.target.files[0]
  if (!file) return
  busy.value = true
  try {
    attachment.value = await uploadFile(file)
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
    event.target.value = ''
  }
}
async function submit() {
  busy.value = true
  error.value = ''
  try {
    await api(`/learning/tasks/${selected.value.id}/submit`, {
      method: 'POST',
      body: { answer: answer.value, attachmentId: attachment.value?.id || null },
    })
    selected.value = null
    await load()
    await loadPersonal()
    notify('作业已提交，等待老师批阅')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">学习空间</span>
      <h1>学习任务与作业</h1>
      <p>查看老师布置的任务，提交作业并查看批阅反馈。</p>
    </div>
  </section>
  <section class="container page-body">
    <p v-if="error" class="form-error" role="alert">
      {{ error }} <button @click="load">重试</button>
    </p>
    <div class="toolbar">
      <div class="tabs">
        <button
          v-for="value in ['', 'assigned', 'submitted', 'returned', 'reviewed']"
          :key="value"
          :class="{ selected: filter === value }"
          @click="filter = value"
        >
          {{ value ? statusLabel(value) : '全部任务' }}
        </button>
      </div>
      <button class="btn btn-outline" :disabled="busy" @click="load">刷新</button>
    </div>
    <div class="task-list">
      <article v-for="task in tasks" :key="task.id" class="task-card">
        <div class="task-main">
          <div class="task-meta">
            {{ task.teacher }} · {{ task.course || '综合实践' }} · 截止 {{ task.due_at || '不限' }}
          </div>
          <h3>{{ task.title }}</h3>
          <p>{{ task.description }}</p>
          <p v-if="task.feedback">
            老师反馈：{{ task.feedback
            }}<template v-if="task.score !== null"> · {{ task.score }} 分</template>
          </p>
        </div>
        <div class="task-side">
          <span class="status-badge">{{
            task.active ? statusLabel(task.status) : '任务已关闭'
          }}</span
          ><button class="task-action" @click="open(task)">
            {{ task.status === 'reviewed' ? '查看作业' : '填写与提交' }} →
          </button>
        </div>
      </article>
    </div>
    <p v-if="!tasks.length && !busy" class="empty-state">暂无任务，老师布置后会显示在这里。</p>
    <p v-if="busy" class="empty-state" role="status">正在处理…</p>
    <form v-if="selected" class="student-submission" @submit.prevent="submit">
      <div class="section-top compact">
        <h2>{{ selected.title }}</h2>
        <button type="button" class="btn btn-outline" @click="selected = null">收起</button>
      </div>
      <p>{{ selected.description }}</p>
      <label class="form-field"
        >作业内容<textarea
          v-model="answer"
          maxlength="10000"
          :readonly="selected.status === 'reviewed' || !selected.active"
          placeholder="记录你的思路和完成结果"
        ></textarea></label
      ><template v-if="selected.status !== 'reviewed' && selected.active"
        ><label class="form-field"
          >上传附件（最大 30MB）<input
            type="file"
            :disabled="busy"
            accept=".png,.jpg,.jpeg,.webp,.gif,.pdf,.txt,.zip,.docx,.pptx"
            @change="upload"
        /></label>
        <p v-if="attachment">
          {{ attachment.original_name }}
          <button type="button" @click="attachment = null">移除附件</button>
        </p>
        <button class="btn btn-primary" :disabled="busy || (!answer.trim() && !attachment)">
          {{ busy ? '处理中…' : '提交给老师' }}
        </button></template
      ><a
        v-if="selected.attachment_id"
        :href="`/api/media/${selected.attachment_id}`"
        target="_blank"
        rel="noopener"
        >查看原附件</a
      >
      <p v-if="selected.feedback">
        老师反馈：{{ selected.feedback }} · 分数 {{ selected.score ?? '待评分' }}
      </p>
    </form>
  </section>
</template>
<style scoped>
.student-submission {
  padding: 28px;
  margin-top: 32px;
  border: 1px solid #dfe8f0;
  background: white;
  border-radius: 6px;
}
.student-submission > p {
  line-height: 1.9;
  color: #8294a5;
}
.student-submission textarea {
  min-height: 230px;
}
.student-submission > a {
  display: block;
  margin-top: 20px;
  color: #286aa4;
}
.task-card {
  align-items: start;
}
.task-main p {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
