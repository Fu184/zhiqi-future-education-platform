import { onMounted, ref, watch } from 'vue'
import { api } from '../services/api'
export function useWorks() {
  const myWorks = ref([]),
    page = ref(1),
    total = ref(0),
    error = ref(''),
    loading = ref(false)
  async function load() {
    loading.value = true
    try {
      const result = await api(`/learning/works?page=${page.value}`)
      myWorks.value = result.items
      total.value = result.total
      error.value = ''
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }
  onMounted(load)
  watch(page, load)
  return { myWorks, page, total, error, loading, load }
}
