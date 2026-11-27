<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ArrowRight, Eye, EyeOff, BookOpen, Code2, GraduationCap } from 'lucide-vue-next'
import { site } from '../config/site'
import learningIllustration from '../../img/backgrounds/learning-illustration.webp'
import { authStore as store } from '../stores/auth'
import { api } from '../services/api'
import { assertPassword } from '../services/password'
import { landingPage, setSession } from '../services/auth'

const router = useRouter(),
  route = useRoute()
const mode = ref('login')
const form = ref({ phone: '', password: '', name: '', code: '' })
const confirmPassword = ref(''),
  showPassword = ref(false),
  roles = ref([]),
  registrationAvailable = ref(false),
  optionsLoading = ref(true),
  optionsError = ref('')
async function loadOptions() {
  optionsLoading.value = true
  try {
    const options = await api('/auth/options')
    roles.value = options.roles
    registrationAvailable.value = options.registrationAvailable
    optionsError.value = ''
  } catch {
    optionsError.value = '无法加载注册状态，请重试'
    registrationAvailable.value = false
  } finally {
    optionsLoading.value = false
  }
}
onMounted(loadOptions)
const error = ref(''),
  smsNote = ref(''),
  busy = ref(false),
  sending = ref(false),
  countdown = ref(0)
const phone = computed(() => form.value.phone.trim())
const validPhone = computed(() => /^1[3-9][0-9]{9}$/.test(phone.value))
const retryAt = new Map()
let timer
function updateCountdown() {
  countdown.value = Math.max(0, Math.ceil(((retryAt.get(phone.value) || 0) - Date.now()) / 1000))
}
watch(phone, () => {
  form.value.code = ''
  smsNote.value = ''
  updateCountdown()
})
onMounted(() => {
  timer = setInterval(updateCountdown, 250)
})
onUnmounted(() => clearInterval(timer))
function selectMode(value) {
  if (busy.value || sending.value) return
  mode.value = value
  error.value = ''
  showPassword.value = false
  confirmPassword.value = ''
}
async function sendCode() {
  if (sending.value || busy.value || countdown.value > 0) return
  error.value = ''
  smsNote.value = ''
  sending.value = true
  try {
    if (!validPhone.value) throw new Error('请输入有效的中国大陆手机号')
    const destination = phone.value
    const data = await api('/auth/sms', { method: 'POST', body: { phone: destination } })
    smsNote.value = data.devCode
      ? `本地测试模式：验证码 ${data.devCode}（没有发送短信）`
      : `验证码已发送至 ${destination.slice(0, 3)}****${destination.slice(-4)}，5 分钟内有效。`
    retryAt.set(destination, Date.now() + data.retryAfter * 1000)
    updateCountdown()
  } catch (e) {
    error.value = e.message
  } finally {
    sending.value = false
  }
}
async function submit() {
  if (busy.value || sending.value) return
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
  <section class="auth-page" aria-label="账户登录与注册">
    <div class="auth-card">
      <aside class="auth-introduction">
        <div class="auth-brand-label">{{ site.name }} · 科技教育平台</div>
        <h1>让每一个奇思妙想<br />都成为<span>可能</span></h1>
        <p>从好奇出发，在探索中学习，在创造中成长。</p>
        <img
          :src="learningIllustration"
          alt="师生一起探索书本、科技与创意的学习插画"
          class="auth-illustration"
        />
        <div class="auth-features">
          <span><BookOpen :size="17" />课程学习</span>
          <span><Code2 :size="17" />创意实践</span>
          <span><GraduationCap :size="18" />成长记录</span>
        </div>
      </aside>
      <div class="auth-form-panel">
        <header class="auth-heading">
          <span class="auth-eyebrow">欢迎来到{{ site.name }}</span>
          <h2>{{ mode === 'login' ? '登录你的账号' : '开启你的学习之旅' }}</h2>
          <p>
            {{
              mode === 'login' ? '登录后，继续学习与创作。' : '填写账号信息，验证手机号后即可注册。'
            }}
          </p>
        </header>
        <div v-if="registrationAvailable" class="auth-tabs" aria-label="选择登录或注册">
          <button
            type="button"
            :class="{ selected: mode === 'login' }"
            :aria-pressed="mode === 'login'"
            :disabled="busy || sending"
            @click="selectMode('login')"
          >
            账号登录
          </button>
          <button
            type="button"
            :class="{ selected: mode === 'register' }"
            :aria-pressed="mode === 'register'"
            :disabled="busy || sending"
            @click="selectMode('register')"
          >
            注册账号
          </button>
        </div>
        <form class="login-form auth-form" :aria-busy="busy" @submit.prevent="submit">
          <fieldset :disabled="busy || sending">
            <label v-if="mode === 'register'" class="auth-field"
              >姓名 / 昵称
              <input
                v-model="form.name"
                required
                maxlength="40"
                autocomplete="nickname"
                placeholder="请输入姓名或昵称"
              />
            </label>
            <label class="auth-field"
              >手机号
              <input
                v-model="form.phone"
                type="tel"
                inputmode="numeric"
                required
                pattern="1[3-9][0-9]{9}"
                maxlength="11"
                autocomplete="username"
                placeholder="请输入 11 位手机号"
              />
            </label>
            <div class="auth-field">
              <label for="auth-password">密码</label>
              <div class="auth-password">
                <input
                  id="auth-password"
                  v-model="form.password"
                  :type="showPassword ? 'text' : 'password'"
                  required
                  minlength="8"
                  maxlength="72"
                  :autocomplete="mode === 'register' ? 'new-password' : 'current-password'"
                  :placeholder="mode === 'register' ? '设置密码，至少 8 个字符' : '请输入密码'"
                />
                <button
                  type="button"
                  :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                  :aria-pressed="showPassword"
                  aria-controls="auth-password"
                  @click="showPassword = !showPassword"
                >
                  <EyeOff v-if="showPassword" :size="18" /><Eye v-else :size="18" />
                </button>
              </div>
            </div>
            <label v-if="mode === 'register'" class="auth-field"
              >确认密码
              <input
                v-model="confirmPassword"
                :type="showPassword ? 'text' : 'password'"
                required
                minlength="8"
                maxlength="72"
                autocomplete="new-password"
                placeholder="请再次输入密码"
              />
            </label>
            <div v-if="mode === 'register'" class="auth-field">
              <label for="auth-code">短信验证码</label>
              <div class="sms-input">
                <input
                  id="auth-code"
                  v-model="form.code"
                  required
                  inputmode="numeric"
                  pattern="[0-9]{6}"
                  maxlength="6"
                  autocomplete="one-time-code"
                  placeholder="请输入 6 位验证码"
                />
                <button
                  type="button"
                  :disabled="!validPhone || busy || sending || countdown > 0"
                  @click="sendCode"
                >
                  {{ sending ? '发送中…' : countdown > 0 ? `${countdown} 秒后重发` : '获取验证码' }}
                </button>
              </div>
            </div>
          </fieldset>
          <p v-if="smsNote && mode === 'register'" class="notice-bar" role="status">
            {{ smsNote }}
          </p>
          <p v-if="error" id="auth-error" class="form-error" role="alert">{{ error }}</p>
          <p v-if="route.query.reason === 'expired'" class="notice-bar" role="status">
            登录已失效，请重新登录以继续。
          </p>
          <p v-if="optionsError" class="form-error" role="alert">
            {{ optionsError }} <button type="button" @click="loadOptions">重试</button>
          </p>
          <p v-else-if="optionsLoading" class="auth-note" role="status">正在加载账号服务…</p>
          <p v-else-if="!registrationAvailable" class="auth-note">
            公开注册暂未开放，请联系管理员获取账号。
          </p>
          <p v-if="mode === 'register'" class="auth-note">
            注册为普通用户，购买学习资料后开通学习权限。机构与政府账号由管理员创建。
          </p>
          <button type="submit" class="btn btn-primary auth-submit" :disabled="busy || sending">
            {{ busy ? '提交中…' : mode === 'login' ? '登录平台' : '验证并注册'
            }}<ArrowRight :size="17" />
          </button>
        </form>
        <div class="auth-support">
          <details class="login-help">
            <summary>忘记密码或无法登录？</summary>
            <p>
              学生请联系所属老师，老师请联系校长，校长、独立用户和政府账号请联系平台管理员。核实身份后可重置密码，下次登录需设置新密码。机构停用请联系所属机构处理。
            </p>
          </details>
          <details v-if="roles.length" class="login-help auth-role-help">
            <summary>了解用户身份与权限</summary>
            <ul class="auth-role-list">
              <li v-for="role in roles" :key="role.role">
                <strong>{{ role.label }}</strong
                ><span>{{ role.scope }}</span>
              </li>
            </ul>
          </details>
        </div>
      </div>
    </div>
    <p class="auth-legal">
      <span>© {{ new Date().getFullYear() }} {{ site.name }}</span
      ><RouterLink to="/privacy">隐私说明</RouterLink
      ><RouterLink to="/site-notice">网站使用说明</RouterLink>
    </p>
  </section>
</template>

<style scoped>
.auth-page {
  padding: 48px 24px 24px;
  background: #f5f8fd;
  min-height: calc(100dvh - 142px);
}
.auth-card {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  width: min(1080px, 100%);
  margin: 0 auto;
  background: #fff;
  border: 1px solid #e3eaf5;
  border-radius: 16px;
  box-shadow: 0 16px 56px #234b8b0a;
  overflow: hidden;
}
.auth-introduction {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  padding: 48px 40px 32px;
  background: #eef5ff;
}
.auth-brand-label,
.auth-eyebrow {
  color: #3564a0;
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 1px;
}
.auth-introduction h1 {
  margin: 28px 0 16px;
  font-size: clamp(26px, 2.5vw, 36px);
  line-height: 1.65;
  letter-spacing: -0.5px;
  color: #173a70;
}
.auth-introduction h1 span {
  color: #2365e8;
}
.auth-introduction > p {
  color: #5e7491;
  font-size: 14px;
  line-height: 1.9;
}
.auth-illustration {
  display: block;
  width: 112%;
  max-width: none;
  align-self: center;
  margin: auto 0 24px;
  padding-top: 24px;
}
.auth-features {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  margin-top: auto;
  color: #42658c;
  font-size: 12px;
}
.auth-features span {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
.auth-form-panel {
  padding: 42px 48px 32px;
  min-width: 0;
}
.auth-heading h2 {
  margin: 12px 0 10px;
  font-size: 27px;
  line-height: 1.45;
  color: #21354f;
}
.auth-heading p {
  margin: 0;
  color: #6d7d91;
  font-size: 14px;
  line-height: 1.8;
}
.auth-tabs {
  margin: 24px 0 0;
  gap: 28px;
}
.auth-tabs button {
  min-height: 44px;
  padding: 10px 0;
  font-size: 14px;
}
.auth-form {
  width: 100%;
  margin-top: 24px;
}
.auth-form fieldset {
  display: grid;
  min-width: 0;
  gap: 18px;
  margin: 0;
  padding: 0;
  border: 0;
}
.auth-form .auth-field {
  display: grid;
  gap: 8px;
  margin: 0;
  color: #344761;
  font-size: 13px;
  font-weight: 500;
}
.auth-form .auth-field label {
  display: block;
  color: inherit;
  font-weight: inherit;
}
.auth-form input {
  min-width: 0;
  min-height: 46px;
  border: 1px solid #dce4ef;
  border-radius: 6px;
  padding: 12px 14px;
  font-size: 14px;
  font-weight: 400;
  color: #21354f;
  transition: border-color 0.2s;
}
.auth-form input::placeholder {
  color: #8b99ab;
}
.auth-form input:hover {
  border-color: #a8bddc;
}
.auth-password {
  position: relative;
}
.auth-password input {
  padding-right: 48px;
}
.auth-password button {
  position: absolute;
  right: 2px;
  top: 2px;
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  padding: 0;
  color: #74859b;
  border: 0;
  background: transparent;
  border-radius: 4px;
}
.auth-password button:hover {
  color: #2365e8;
  background: #edf4ff;
}
.sms-input button {
  min-height: 46px;
  border-radius: 6px;
}
.auth-form .auth-submit {
  min-height: 48px;
  margin-top: 24px;
  font-size: 15px;
  justify-content: center;
  border-radius: 6px;
}
.auth-form .auth-note {
  margin: 16px 0 0;
  color: #6d7d91;
  font-size: 12px;
  line-height: 1.8;
}
.auth-form :is(.form-error, .notice-bar) {
  margin: 16px 0 0;
  padding: 12px;
  line-height: 1.8;
  font-size: 13px;
}
.auth-form .form-error {
  color: #ac293c;
}
.auth-form .notice-bar {
  color: #3564a0;
}
.auth-support {
  display: grid;
  gap: 12px;
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid #e8edf5;
}
.auth-support p {
  color: #697b91;
  font-size: 12px;
  line-height: 1.9;
  margin-bottom: 0;
}
.auth-role-list {
  display: grid;
  gap: 12px;
  list-style: none;
  margin: 16px 0 0;
  padding: 0;
}
.auth-role-list li {
  display: grid;
  gap: 4px;
  color: #697b91;
  font-size: 12px;
}
.auth-role-list strong {
  color: #344761;
}
.auth-legal {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px 20px;
  margin: 24px auto 0;
  color: #718097;
  font-size: 12px;
  line-height: 1.8;
}
.auth-legal a:hover {
  color: #2365e8;
  text-decoration: underline;
}
@media (max-width: 900px) {
  .auth-introduction {
    padding: 36px 28px;
  }
  .auth-form-panel {
    padding: 36px 28px;
  }
  .auth-features {
    gap: 12px;
  }
}
@media (max-width: 700px) {
  .auth-page {
    padding: 24px 16px;
    min-height: calc(100dvh - 72px);
  }
  .auth-card {
    grid-template-columns: minmax(0, 1fr);
    max-width: 480px;
    border-radius: 12px;
  }
  .auth-introduction {
    display: none;
  }
  .auth-form-panel {
    padding: 30px 24px;
  }
  .auth-heading h2 {
    font-size: 25px;
  }
  .auth-legal {
    max-width: 400px;
    font-size: 11px;
    gap: 8px 16px;
  }
  .auth-legal > span {
    flex-basis: 100%;
    text-align: center;
  }
}
@media (max-width: 360px) {
  .auth-form-panel {
    padding: 26px 18px;
  }
}
</style>
