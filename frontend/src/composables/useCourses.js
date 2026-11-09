import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { featuredCourses } from '../data'
import { courseCategories } from '../data/homeSections'
import { demoStore as store } from '../stores/demo'
import { api } from '../services/api'
import { loadPersonal } from '../stores/platform'
import { useUi } from './useUi'
export function useCourses() {
  const route = useRoute()
  const keyword = ref(''),
    courseCategory = ref('全部课程')
  watch(
    () => route.query.category,
    (category) => {
      courseCategory.value = courseCategories.includes(category) ? category : '全部课程'
    },
    { immediate: true },
  )
  const { dialog, go, notify } = useUi()
  const filteredCourses = computed(() =>
    featuredCourses.filter(
      (item) =>
        (courseCategory.value === '全部课程' || item.type === courseCategory.value) &&
        `${item.title}${item.summary}`.includes(keyword.value.trim()),
    ),
  )
  const currentCourse = computed(() =>
    dialog.value?.kind === 'course' ? featuredCourses.find((c) => c.id === dialog.value.id) : null,
  )
  function openCourse(id) {
    dialog.value = { kind: 'course', id }
  }
  async function toggleFavorite(id) {
    const favorite = !store.favorites.includes(id)
    try {
      await api(`/learning/courses/${id}/progress`, { method: 'POST', body: { favorite } })
      await loadPersonal()
      notify(favorite ? '已收藏课程' : '已取消收藏')
    } catch (error) {
      notify(error.message)
    }
  }
  async function enroll(id) {
    try {
      await api(`/learning/courses/${id}/progress`, { method: 'POST', body: {} })
      await loadPersonal()
    } catch (error) {
      notify(error.message)
      if (error.status === 401) go('/login')
      return
    }
    dialog.value = null
    go(`/learn/${id}`)
  }
  return {
    keyword,
    courseCategory,
    filteredCourses,
    currentCourse,
    openCourse,
    toggleFavorite,
    enroll,
  }
}
