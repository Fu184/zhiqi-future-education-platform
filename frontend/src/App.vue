<script setup>
import { RouterView, useRoute, useRouter } from 'vue-router'
import { computed, onMounted, onUnmounted, watch } from 'vue'
import { CheckCircle2 } from 'lucide-vue-next'
import PortalLayout from './layouts/PortalLayout.vue'
import AdminLayout from './layouts/AdminLayout.vue'
import PublishedPage from './components/PublishedPage.vue'
import { platform, loadPublic } from './stores/platform'
import ContentDetailsDialog from './components/dialogs/ContentDetailsDialog.vue'
import { provideUi } from './composables/useUi'
import { authStore } from './stores/auth'
import { restoreSession, setSession, landingPage } from './services/auth'
const { toast, notify } = provideUi()
const route = useRoute()
const router = useRouter()
let sessionTimer
function ensureAccess() {
  const user = authStore.user
  if (user?.passwordChangeRequired && route.path !== '/account') return router.replace('/account')
  if (!user && (route.meta.authenticated || route.meta.roles || route.meta.learning))
    return router.replace({
      path: '/login',
      query: { redirect: route.fullPath, reason: 'expired' },
    })
  if (
    user &&
    ((route.meta.roles && !route.meta.roles.includes(user.role)) ||
      (route.meta.learning && !user.canLearn) ||
      (user.role === 'government' && !['/account', '/government'].includes(route.path)))
  )
    return router.replace(landingPage(user))
}
async function syncSession() {
  if (document.hidden) return
  try {
    await restoreSession({ force: true })
    await ensureAccess()
  } catch {
    /* 网络错误保持当前页面，显示会话错误。 */
  }
}
function authRequired(event) {
  if (event.detail?.code === 'PASSWORD_CHANGE_REQUIRED') {
    if (authStore.user) authStore.user.passwordChangeRequired = true
    void router.replace('/account')
  } else {
    setSession(null)
    notify('登录已失效，请重新登录')
    void ensureAccess()
  }
}
const publishedPage = computed(() =>
  route.path !== '/organization' &&
  !route.meta.adminShell &&
  !route.meta.authenticated &&
  !route.meta.roles &&
  !route.meta.learning
    ? platform.pages.find((p) => p.path === route.path)
    : null,
)
function refresh() {
  if (!document.hidden) void loadPublic()
}
onMounted(() => {
  refresh()
  window.addEventListener('focus', refresh)
  window.addEventListener('focus', syncSession)
  window.addEventListener('platform:auth-sync', syncSession)
  window.addEventListener('platform:auth-required', authRequired)
  sessionTimer = setInterval(() => {
    if (authStore.user) void syncSession()
  }, 60000)
})
onUnmounted(() => {
  window.removeEventListener('focus', refresh)
  window.removeEventListener('focus', syncSession)
  window.removeEventListener('platform:auth-sync', syncSession)
  window.removeEventListener('platform:auth-required', authRequired)
  clearInterval(sessionTimer)
})
watch(
  () => route.path,
  () => {
    if (!route.meta.adminShell) refresh()
  },
)
</script>
<template>
  <component :is="route.meta.adminShell ? AdminLayout : PortalLayout">
    <p v-if="platform.error && !route.meta.adminShell" class="container form-error" role="alert">
      {{ platform.error }} <button @click="loadPublic">重试</button>
    </p>
    <PublishedPage v-if="publishedPage" :content="publishedPage" />
    <RouterView v-else :key="$route.path" />
  </component>
  <ContentDetailsDialog />
  <div v-if="toast" class="toast" role="status"><CheckCircle2 :size="18" />{{ toast }}</div>
</template>
