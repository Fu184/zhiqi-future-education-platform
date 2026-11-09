<script setup>
import { ref, onMounted, watch } from 'vue'
import { api } from '../../services/api'
import { platform } from '../../stores/platform'
import { statusLabel } from '../../services/status'
import AdminPager from '../../components/admin/AdminPager.vue'
import ConfirmButton from '../../components/admin/ConfirmButton.vue'
import { useUi } from '../../composables/useUi'
const { notify } = useUi()
const items = ref([]),
  total = ref(0),
  page = ref(1),
  busy = ref(false),
  error = ref(''),
  editing = ref(false),
  form = ref({ title: '', description: '', due: '', courseId: null, active: true }),
  selectedStudents = ref(new Map())
const students = ref([]),
  studentPage = ref(1),
  studentTotal = ref(0),
  studentSearch = ref('')
const selectedTask = ref(null),
  submissions = ref([]),
  submissionPage = ref(1),
  submissionTotal = ref(0),
  reviewing = ref(null),
  reviewForm = ref({ action: 'review', score: 100, feedback: '' })
async function load() {
  busy.value = true
  try {
    const data = await api(`/teaching/tasks?page=${page.value}`)
    items.value = data.items
    total.value = data.total
    error.value = ''
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function loadStudents() {
  try {
    const data = await api(
      `/teaching/students?page=${studentPage.value}&search=${encodeURIComponent(studentSearch.value)}`,
    )
    students.value = data.items
    studentTotal.value = data.total
  } catch (e) {
    error.value = e.message
  }
}
function create() {
  editing.value = true
  form.value = { title: '', description: '', due: '', courseId: null, active: true }
  selectedStudents.value = new Map()
  studentPage.value = 1
  loadStudents()
}
function edit(task) {
  editing.value = true
  form.value = { ...task, due: task.due_at }
}
function select(student, checked) {
  const next = new Map(selectedStudents.value)
  if (checked) next.set(student.id, student.name)
  else next.delete(student.id)
  selectedStudents.value = next
}
async function save() {
  busy.value = true
  error.value = ''
  try {
    const f = form.value
    await api(f.id ? `/teaching/tasks/${f.id}` : '/teaching/tasks', {
      method: f.id ? 'PUT' : 'POST',
      body: { ...f, studentIds: [...selectedStudents.value.keys()] },
    })
    editing.value = false
    notify(f.id ? '任务已更新' : '任务已分配给学生')
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function openSubmissions(task) {
  selectedTask.value = task
  reviewing.value = null
  submissionPage.value = 1
  await loadSubmissions()
}
async function loadSubmissions() {
  try {
    const data = await api(
      `/teaching/tasks/${selectedTask.value.id}/submissions?page=${submissionPage.value}`,
    )
    submissions.value = data.items
    submissionTotal.value = data.total
  } catch (e) {
    error.value = e.message
  }
}
function startReview(row) {
  reviewing.value = row
  reviewForm.value = { action: 'review', score: row.score ?? 100, feedback: row.feedback || '' }
}
async function review() {
  busy.value = true
  try {
    await api(`/teaching/submissions/${reviewing.value.id}/review`, {
      method: 'POST',
      body: { ...reviewForm.value, version: reviewing.value.version },
    })
    reviewing.value = null
    await loadSubmissions()
    await load()
    notify('批阅结果已保存')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function toggle(task) {
  busy.value = true
  try {
    await api(`/teaching/tasks/${task.id}`, {
      method: 'PUT',
      body: {
        title: task.title,
        description: task.description,
        due: task.due_at,
        active: !task.active,
      },
    })
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
watch(page, load)
watch(studentPage, loadStudents)
watch(submissionPage, () => {
  if (selectedTask.value) loadSubmissions()
})
onMounted(load)
</script>
<template>
  <header class="admin-page-heading">
    <div>
      <p class="admin-eyebrow">教学工作台</p>
      <h1>任务与批阅</h1>
      <p>在自己的管理范围内布置任务、查看提交并反馈。任务截止日按北京时间计算。</p>
    </div>
    <button class="admin-primary" @click="create">布置任务</button>
  </header>
  <p v-if="error" class="admin-error" role="alert">{{ error }}</p>
  <form v-if="editing" class="admin-panel" @submit.prevent="save">
    <div class="admin-section-heading">
      <h2>{{ form.id ? '编辑任务' : '新任务' }}</h2>
      <button type="button" @click="editing = false">取消编辑</button>
    </div>
    <div class="admin-form-grid">
      <label>任务名称<input v-model="form.title" required maxlength="200" /></label
      ><label
        >截止日期<input v-model="form.due" type="date" /><small
          >可留空，过期后需要延长截止日期才能提交。</small
        ></label
      ><label
        >关联课程<select v-model="form.courseId" :disabled="!!form.id">
          <option :value="null">不关联课程</option>
          <option v-for="course in platform.courses" :key="course.id" :value="course.id">
            {{ course.title }}
          </option>
        </select></label
      ><label v-if="form.id" class="admin-checkbox"
        ><input v-model="form.active" type="checkbox" />开放提交</label
      ><label class="admin-span-2"
        >任务要求<textarea v-model="form.description" required maxlength="8000"></textarea>
      </label>
    </div>
    <section v-if="!form.id" class="admin-student-selector">
      <h3>分配学生 · 已选 {{ selectedStudents.size }} 人</h3>
      <div class="admin-inline">
        <input
          v-model="studentSearch"
          placeholder="按姓名或手机号搜索"
          maxlength="100"
          @keydown.enter.prevent="
            ($event) => {
              studentPage = 1
              loadStudents()
            }
          "
        /><button
          type="button"
          @click="
            ($event) => {
              studentPage = 1
              loadStudents()
            }
          "
        >
          搜索学生</button
        ><button type="button" @click="students.forEach((s) => select(s, true))">选择当前页</button
        ><button type="button" @click="selectedStudents = new Map()">清空选择</button>
      </div>
      <div class="admin-student-options">
        <label v-for="student in students" :key="student.id" class="admin-checkbox"
          ><input
            type="checkbox"
            :checked="selectedStudents.has(student.id)"
            @change="select(student, $event.target.checked)"
          /><span
            >{{ student.name
            }}<small>{{ student.phone }} · {{ student.teacher_name || '独立学生' }}</small></span
          ></label
        >
      </div>
      <p v-if="!students.length" class="admin-empty">没有可分配的学生，请先创建并开通学生账号。</p>
      <AdminPager v-model:page="studentPage" :total="studentTotal" :size="50" /><small
        >每个任务最多分配 500 人，后续新增学生可另外布置任务。</small
      >
    </section>
    <div class="admin-editor-actions">
      <button class="admin-primary" :disabled="busy || (!form.id && !selectedStudents.size)">
        {{ busy ? '保存中…' : form.id ? '保存任务' : '发布任务' }}
      </button>
    </div>
  </form>
  <section class="admin-panel">
    <div class="admin-table-wrap">
      <table>
        <thead>
          <tr>
            <th>任务</th>
            <th>发布人</th>
            <th>截止日期</th>
            <th>提交情况</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="task in items" :key="task.id">
            <td class="admin-table-title">{{ task.title }}</td>
            <td>{{ task.owner_name }}</td>
            <td>{{ task.due_at || '不限' }}</td>
            <td>
              {{ task.reviewed_count }} 已批阅 / {{ task.pending_count }} 待批阅 /
              {{ task.assigned_count }} 人
            </td>
            <td>{{ task.active ? '开放' : '已关闭' }}</td>
            <td>
              <div class="admin-inline">
                <button @click="openSubmissions(task)">查看作业</button
                ><button @click="edit(task)">编辑</button
                ><ConfirmButton
                  :label="task.active ? '关闭提交' : '重新开放'"
                  message="确定修改提交状态？"
                  :disabled="busy"
                  @confirm="toggle(task)"
                />
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!items.length && !busy" class="admin-empty">
      暂无任务。创建一个任务，分配给管理范围内的学生。
    </p>
    <AdminPager v-model:page="page" :total="total" :disabled="busy" />
  </section>
  <section v-if="selectedTask" class="admin-panel">
    <div class="admin-section-heading">
      <h2>{{ selectedTask.title }} · 学生作业</h2>
      <button
        @click="
          ($event) => {
            selectedTask = null
            reviewing = null
          }
        "
      >
        收起
      </button>
    </div>
    <div class="admin-table-wrap">
      <table>
        <thead>
          <tr>
            <th>学生</th>
            <th>状态</th>
            <th>分数</th>
            <th>提交时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in submissions" :key="row.id">
            <td>
              {{ row.student_name }}<small>{{ row.student_phone }}</small>
            </td>
            <td>{{ statusLabel(row.status) }}</td>
            <td>{{ row.score ?? '—' }}</td>
            <td>{{ row.submitted_at?.replace('T', ' ') || '未提交' }}</td>
            <td><button @click="startReview(row)">查看与批阅</button></td>
          </tr>
        </tbody>
      </table>
    </div>
    <AdminPager v-model:page="submissionPage" :total="submissionTotal" />
  </section>
  <form v-if="reviewing" class="admin-panel" @submit.prevent="review">
    <div class="admin-section-heading">
      <h2>{{ reviewing.student_name }} 的作业</h2>
      <button type="button" @click="reviewing = null">收起</button>
    </div>
    <div class="content-prose">{{ reviewing.answer || '没有文字内容' }}</div>
    <a
      v-if="reviewing.attachment_id"
      :href="`/api/media/${reviewing.attachment_id}`"
      target="_blank"
      rel="noopener"
      >下载学生附件</a
    >
    <div v-if="['submitted', 'reviewed'].includes(reviewing.status)" class="admin-form-grid">
      <label
        >处理方式<select v-model="reviewForm.action">
          <option value="review">评分并完成批阅</option>
          <option value="return">退回修改</option>
        </select></label
      ><label v-if="reviewForm.action === 'review'"
        >分数<input
          v-model.number="reviewForm.score"
          type="number"
          min="0"
          max="100"
          required /></label
      ><label class="admin-span-2"
        >老师反馈<textarea
          v-model="reviewForm.feedback"
          :required="reviewForm.action === 'return'"
          maxlength="2000"
        ></textarea></label
      ><button class="admin-primary" :disabled="busy">保存批阅结果</button>
    </div>
    <p v-else>当前状态：{{ statusLabel(reviewing.status) }}。等待学生提交后可批阅。</p>
  </form>
</template>
