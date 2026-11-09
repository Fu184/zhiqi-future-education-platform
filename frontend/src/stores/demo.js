// Compatibility facade; business data is loaded from the server.
import { reactive } from 'vue'
import { authStore } from './auth'
import { platform } from './platform'
export const demoStore = reactive({
  get news() {
    return platform.news
  },
  get tasks() {
    return platform.tasks
  },
  get works() {
    return platform.works
  },
  get favorites() {
    return platform.records.filter((r) => r.favorite).map((r) => r.course_id)
  },
  get enrolled() {
    return platform.records.map((r) => r.course_id)
  },
  get user() {
    return authStore.user
  },
  set user(value) {
    authStore.user = value
  },
  cart: [],
})
