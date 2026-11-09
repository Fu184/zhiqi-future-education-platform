import { authStore as store } from '../stores/auth'
import { api } from './api'
export const managementRoles = ['admin', 'principal', 'teacher']
export const landingPage = (user) =>
  user?.passwordChangeRequired
    ? '/account'
    : user?.home ||
      (user?.role === 'government'
        ? '/government'
        : user?.role === 'admin'
          ? '/admin'
          : managementRoles.includes(user?.role)
            ? '/admin/teaching'
            : '/account')
const channel =
  typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel('zhiqi-session') : null
channel?.addEventListener('message', () => window.dispatchEvent(new Event('platform:auth-sync')))
let checkedAt = 0,
  pending = null,
  generation = 0
export function setSession(user) {
  store.sessionError = ''
  generation++
  store.user = user
  checkedAt = Date.now()
  channel?.postMessage('changed')
}
export async function restoreSession({ force = false } = {}) {
  if (!force && Date.now() - checkedAt < 30000) return store.user
  if (pending) return pending
  const started = generation
  pending = (async () => {
    try {
      const data = await api('/auth/me')
      if (started === generation) {
        store.sessionError = ''
        store.user = data.user
        checkedAt = Date.now()
      }
    } catch (error) {
      if (error.status !== 401) {
        if (started === generation)
          store.sessionError = '无法验证登录状态，请检查网络或后端服务后重试。'
        throw error
      }
      if (started === generation) {
        store.sessionError = ''
        store.user = null
        checkedAt = Date.now()
      }
    }
    return store.user
  })()
  try {
    return await pending
  } finally {
    pending = null
  }
}
export async function logout() {
  await api('/auth/logout', { method: 'POST', body: {} })
  setSession(null)
}
