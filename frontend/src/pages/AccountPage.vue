<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { authStore as store } from '../stores/auth'
import { api } from '../services/api'
import { assertPassword } from '../services/password'
import { landingPage, setSession, restoreSession, logout } from '../services/auth'
import RolePermissions from '../components/RolePermissions.vue'
const router = useRouter()
const form = ref({ oldPassword: '', newPassword: '', confirmPassword: '' })
const name = ref(store.user?.name || ''),
  roles = ref([]),
  sessions = ref([])
const error = ref(''),
  message = ref(''),
  busy = ref(false),
  showPassword = ref(false)
async function load() {
  try {
    roles.value = (await api('/auth/options')).roles
    if (!store.user?.passwordChangeRequired) sessions.value = await api('/auth/sessions')
  } catch (e) {
    error.value = e.message
  }
}
async function mutate(action) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  message.value = ''
  try {
    await action()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
function submit() {
  return mutate(async () => {
    assertPassword(form.value.newPassword)
    if (form.value.newPassword !== form.value.confirmPassword)
      throw new Error('两次输入的新密码不一致')
    message.value = (
      await api('/auth/password', {
        method: 'POST',
        body: { oldPassword: form.value.oldPassword, newPassword: form.value.newPassword },
      })
    ).message
    form.value = { oldPassword: '', newPassword: '', confirmPassword: '' }
    await restoreSession({ force: true })
    await load()
  })
}
function saveProfile() {
  return mutate(async () => {
    setSession(
      (await api('/auth/profile', { method: 'PATCH', body: { name: name.value.trim() } })).user,
    )
    message.value = '个人资料已更新'
  })
}
function revoke() {
  return mutate(async () => {
    message.value = (
      await api('/auth/sessions/revoke-others', { method: 'POST', body: {} })
    ).message
    sessions.value = await api('/auth/sessions')
  })
}
async function signOut() {
  await mutate(async () => {
    await logout()
    await router.replace('/login')
  })
}
onMounted(load)
</script>
<template>
  <section class="container page-body account-center">
    <div class="section-top">
      <div>
        <span class="kicker">ACCOUNT</span>
        <h1>账户设置</h1>
        <p>{{ store.user?.name }} · {{ store.user?.roleLabel }}</p>
      </div>
      <div class="action-row">
        <button
          v-if="!store.user?.passwordChangeRequired && store.user?.home !== '/account'"
          class="btn btn-outline"
          @click="router.push(landingPage(store.user))"
        >
          进入我的工作台</button
        ><button class="btn btn-outline" :disabled="busy" @click="signOut">退出登录</button>
      </div>
    </div>
    <p v-if="store.user?.passwordChangeRequired" class="notice-bar" role="status">
      这是初始或重置密码。请先设置自己的密码，再进入平台。
    </p>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <p v-if="message" class="notice-bar" role="status">{{ message }}</p>
    <div class="account-grid">
      <section class="management-card">
        <h2>我的身份与范围</h2>
        <dl class="account-facts">
          <dt>手机号</dt>
          <dd>{{ store.user?.phone }}</dd>
          <dt>身份</dt>
          <dd>{{ store.user?.roleLabel }}</dd>
          <dt>归属</dt>
          <dd>{{ store.user?.parentName || '独立账号' }}</dd>
          <dt>权限范围</dt>
          <dd>{{ store.user?.scopeLabel }}</dd>
          <template v-if="store.user?.role === 'principal'"
            ><dt>老师名额</dt>
            <dd>{{ store.user.teacherUsed }} / {{ store.user.teacher_quota }}</dd>
            <dt>学校学生总名额</dt>
            <dd>{{ store.user.student_quota }}</dd></template
          ><template v-if="store.user?.role === 'teacher'"
            ><dt>学生名额</dt>
            <dd>{{ store.user.studentUsed }} / {{ store.user.student_quota }}</dd></template
          >
        </dl>
        <form
          v-if="!store.user?.passwordChangeRequired"
          class="account-form"
          @submit.prevent="saveProfile"
        >
          <label class="form-field"
            >姓名 / 昵称<input
              v-model="name"
              required
              maxlength="40"
              autocomplete="nickname" /></label
          ><button class="btn btn-outline" :disabled="busy">保存个人资料</button>
        </form>
        <p class="muted">
          手机号由管理员核实后修改，账号归属在开户时确定。忘记密码时，学生联系老师，老师联系校长，独立账号联系平台管理员。
        </p>
      </section>
      <form class="management-card account-form" @submit.prevent="submit">
        <h2>修改密码</h2>
        <label class="form-field"
          >原密码<input
            v-model="form.oldPassword"
            :type="showPassword ? 'text' : 'password'"
            required
            minlength="8"
            maxlength="72"
            autocomplete="current-password" /></label
        ><label class="form-field"
          >新密码<input
            v-model="form.newPassword"
            :type="showPassword ? 'text' : 'password'"
            required
            minlength="8"
            maxlength="72"
            autocomplete="new-password" /></label
        ><label class="form-field"
          >确认新密码<input
            v-model="form.confirmPassword"
            :type="showPassword ? 'text' : 'password'"
            required
            minlength="8"
            maxlength="72"
            autocomplete="new-password" /></label
        ><label class="checkbox-field"
          ><input v-model="showPassword" type="checkbox" />显示密码</label
        >
        <p class="muted">至少 8 个字符，UTF-8 不超过 72 字节。修改后其他登录会话会失效。</p>
        <button class="btn btn-primary" :disabled="busy">
          {{ busy ? '保存中…' : '保存密码' }}
        </button>
      </form>
    </div>
    <section v-if="!store.user?.passwordChangeRequired" class="management-card account-sessions">
      <div class="section-top">
        <h2>登录会话</h2>
        <button class="btn btn-outline" :disabled="busy || sessions.length < 2" @click="revoke">
          退出其他登录
        </button>
      </div>
      <p class="muted">会话有效期 7 天。公共电脑使用后请退出登录。</p>
      <ul>
        <li v-for="(session, i) in sessions" :key="i">
          {{ session.current ? '当前浏览器' : '其他登录会话' }} · 登录于
          {{ new Date(session.createdAt).toLocaleString('zh-CN') }} · 到期
          {{ new Date(session.expiresAt).toLocaleString('zh-CN') }}
        </li>
      </ul>
    </section>
    <details class="management-card account-sessions">
      <summary>查看各级用户的区别</summary>
      <RolePermissions :roles="roles" :current="store.user?.role" />
    </details>
  </section>
</template>
