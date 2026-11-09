import { reactive, watch } from 'vue'
import { api } from '../services/api'
import { authStore } from './auth'

export const platform = reactive({
  news: [],
  courses: [],
  pages: [],
  banners: [],
  sections: [],
  products: [],
  organizations: [],
  settings: null,
  works: [],
  myWorks: [],
  tasks: [],
  records: [],
  error: '',
  personalError: '',
  loading: false,
})
let generation = 0
let publicGeneration = 0,
  personalOwner = null
export async function loadPublic() {
  const started = ++publicGeneration
  platform.loading = true
  try {
    const kinds = [
      'news',
      'course',
      'page',
      'banner',
      'section',
      'product',
      'settings',
      'organization',
    ]
    const results = await Promise.all([
      ...kinds.map((kind) => api(`/public/content?kind=${kind}`)),
      api('/public/works?pageSize=100'),
    ])
    if (started !== publicGeneration) return
    const [news, courses, pages, banners, sections, products, settings, organizations, works] =
      results
    platform.news = news
    platform.courses.splice(
      0,
      platform.courses.length,
      ...courses.map((c) => ({
        ...c,
        type: c.category,
        color: c.color || 'blue',
        icon: c.icon || 'BookOpen',
        learners: '',
      })),
    )
    Object.assign(platform, {
      pages,
      banners,
      sections,
      products,
      organizations,
      settings: settings[0] || null,
    })
    platform.works = works.items
    platform.error = ''
  } catch (error) {
    if (started === publicGeneration) platform.error = `网站内容加载失败：${error.message}`
  } finally {
    if (started === publicGeneration) platform.loading = false
  }
}
export async function loadPersonal() {
  const started = ++generation
  const user = authStore.user
  if (personalOwner !== user?.id || !user?.canLearn || user?.passwordChangeRequired) {
    platform.myWorks = []
    platform.tasks = []
    platform.records = []
  }
  personalOwner = user?.id
  platform.personalError = ''
  if (!user?.canLearn || user?.passwordChangeRequired) return
  const results = await Promise.allSettled([
    api('/learning/tasks'),
    api('/learning/works?pageSize=100'),
    api('/learning/records?pageSize=100'),
  ])
  if (started !== generation) return
  if (results[0].status === 'fulfilled') platform.tasks = results[0].value
  if (results[1].status === 'fulfilled') platform.myWorks = results[1].value.items
  if (results[2].status === 'fulfilled') platform.records = results[2].value.items
  const failed = results.find((result) => result.status === 'rejected')
  if (failed) platform.personalError = `个人学习资料加载失败：${failed.reason.message}`
}
watch(
  () => [authStore.user?.id, authStore.user?.canLearn, authStore.user?.passwordChangeRequired],
  () => {
    void loadPersonal()
  },
)
