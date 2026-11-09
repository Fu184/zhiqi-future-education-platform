<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ArrowRight } from 'lucide-vue-next'
import { authStore as store } from '../stores/auth'
import { api } from '../services/api'
import { assertPassword } from '../services/password'
import { landingPage, setSession } from '../services/auth'
import RolePermissions from '../components/RolePermissions.vue'

const router = useRouter(),
  route = useRoute()
const mode = ref('login')
const form = ref({ phone: '', password: '', name: '', code: '' })
const confirmPassword = ref(''),
  showPassword = ref(false),
  roles = ref([]),
  registrationAvailable = ref(false),
  optionsError = ref('')
async function loadOptions() {
  try {
    const options = await api('/auth/options')
    roles.value = options.roles
    registrationAvailable.value = options.registrationAvailable
    optionsError.value = ''
  } catch {
    optionsError.value = '无法加载注册状态，请重试'
    registrationAvailable.value = false
  }
}
onMounted(loadOptions)
const error = ref(''),
  smsNote = ref(''),
  busy = ref(false),
  sending = ref(false),
  countdown = ref(0)
let timer
onUnmounted(() => clearInterval(timer))
function selectMode(value) {
  if (busy.value) return
  mode.value = value
  error.value = ''
}
async function sendCode() {
  error.value = ''
  smsNote.value = ''
  sending.value = true
  try {
    if (!/^1[3-9][0-9]{9}$/.test(form.value.phone.trim()))
      throw new Error('请输入有效的中国大陆手机号')
    const data = await api('/auth/sms', { method: 'POST', body: { phone: form.value.phone } })
    smsNote.value = data.devCode
      ? `本地测试模式：验证码 ${data.devCode}（没有发送短信）`
      : '验证码已发送，5 分钟内有效。'
    countdown.value = data.retryAfter
    clearInterval(timer)
    timer = setInterval(() => {
      if (--countdown.value <= 0) clearInterval(timer)
    }, 1000)
  } catch (e) {
    error.value = e.message
  } finally {
    sending.value = false
  }
}
async function submit() {
  if (busy.value) return
  error.value = ''
  busy.value = true
  try {
    if (mode.value === 'register' && form.value.password !== confirmPassword.value)
      throw new Error('两次输入的密码不一致')
    assertPassword(form.value.password)
    form.value.phone = form.value.phone.trim()
    const input =
      mode.value === 'register'
        ? form.value
        : { phone: form.value.phone, password: form.value.password }
    setSession((await api(`/auth/${mode.value}`, { method: 'POST', body: input })).user)
    const redirect = route.query.redirect
    const safeRedirect =
      typeof redirect === 'string' &&
      redirect.startsWith('/') &&
      !redirect.startsWith('//') &&
      redirect !== '/login'
    const target = safeRedirect ? router.resolve(redirect) : null
    const permitted =
      target &&
      target.path !== '/login' &&
      (!target.meta.roles || target.meta.roles.includes(store.user.role)) &&
      (!target.meta.learning || store.user.canLearn)
    await router.push(
      store.user.passwordChangeRequired
        ? '/account'
        : store.user.role === 'government'
          ? '/government'
          : permitted
            ? redirect
            : landingPage(store.user),
    )
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="login-page">
    <div class="login-visual">
      <div>
        <span class="kicker light">WELCOME TO ZHIQI FUTURE</span>
        <h1>每一次好奇<br />都是未来的起点</h1>
        <p>探索 · 创造 · 成长</p>
      </div>
    </div>
    <div class="login-form-wrap">
      <form class="login-form" @submit.prevent="submit">
        <div class="brand-mini">智启未来</div>
        <h2>{{ mode === 'login' ? '欢迎回来' : '注册学习账号' }}</h2>
        <div class="auth-tabs">
          <button
            type="button"
            :class="{ selected: mode === 'login' }"
            @click="selectMode('login')"
          >
            登录</button
          ><button
            v-if="registrationAvailable"
            type="button"
            :class="{ selected: mode === 'register' }"
            @click="selectMode('register')"
          >
            注册
          </button>
        </div>
        <label v-if="mode === 'register'"
          >姓名 / 昵称<input
            v-model="form.name"
            required
            maxlength="40"
            autocomplete="nickname"
            placeholder="请输入姓名或昵称"
        /></label>
        <label
          >手机号<input
            v-model="form.phone"
            type="tel"
            required
            pattern="1[3-9][0-9]{9}"
            maxlength="11"
            autocomplete="username"
            placeholder="请输入手机号"
        /></label>
        <label
          >密码<input
            v-model="form.password"
            :type="showPassword ? 'text' : 'password'"
            required
            minlength="8"
            maxlength="72"
            :autocomplete="mode === 'register' ? 'new-password' : 'current-password'"
            placeholder="至少 8 个字符"
        /></label>
        <label v-if="mode === 'register'"
          >确认密码<input
            v-model="confirmPassword"
            :type="showPassword ? 'text' : 'password'"
            required
            minlength="8"
            maxlength="72"
            autocomplete="new-password"
        /></label>
        <label class="checkbox-field"
          ><input v-model="showPassword" type="checkbox" />显示密码</label
        >
        <label v-if="mode === 'register'"
          >短信验证码
          <div class="sms-input">
            <input
              v-model="form.code"
              required
              inputmode="numeric"
              pattern="[0-9]{6}"
              maxlength="6"
              autocomplete="one-time-code"
              placeholder="六位验证码"
            /><button type="button" :disabled="sending || countdown > 0" @click="sendCode">
              {{ sending ? '发送中…' : countdown > 0 ? `${countdown} 秒后重发` : '获取验证码' }}
            </button>
          </div>
        </label>
        <p v-if="smsNote && mode === 'register'" class="notice-bar" role="status">{{ smsNote }}</p>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="route.query.reason === 'expired'" class="notice-bar">
          登录已失效，请重新登录以继续。
        </p>
        <p v-if="optionsError" class="form-error">
          {{ optionsError }} <button type="button" @click="loadOptions">重试</button>
        </p>
        <p v-else-if="!registrationAvailable" class="muted">
          公开注册暂未开放，请联系管理员获取账号。
        </p>
        <button type="submit" class="btn btn-primary" :disabled="busy">
          {{ busy ? '提交中…' : mode === 'login' ? '登录平台' : '验证并注册' }}
          <ArrowRight :size="17" />
        </button>
        <details class="login-help">
          <summary>忘记密码或无法登录？</summary>
          <p>
            学生联系所属老师，老师联系校长，校长、独立用户和政府账号联系平台管理员。管理者核实身份后可重置密码，下次登录需设置新密码。若提示机构停用，请联系所属机构处理。
          </p>
        </details>
        <details class="login-help">
          <summary>各级用户有什么区别？</summary>
          <RolePermissions :roles="roles" />
        </details>
        <small v-if="mode === 'register'"
          >自行注册为普通用户，购买学习资料后开通学习权限。机构与政府账号由管理员创建。</small
        >
        <p class="login-information-links">
          <RouterLink to="/privacy">隐私说明</RouterLink><span> · </span
          ><RouterLink to="/site-notice">网站使用说明</RouterLink>
        </p>
      </form>
    </div>
  </section>
</template>

<style scoped>
.login-information-links {
  margin: 8px 0 0;
  color: #687d96;
  font-size: 12px;
  line-height: 1.8;
}
.login-information-links a:hover {
  color: #214f7d;
  text-decoration: underline;
  text-underline-offset: 3px;
}
</style>
