import { ref, onMounted } from 'vue'
import { api } from '../services/api'
export function useAssistant() {
  const aiInput = ref(''),
    aiMessages = ref([{ role: 'assistant', text: '你好，请描述你遇到的学习问题。' }]),
    busy = ref(false),
    error = ref(''),
    status = ref(null)
  onMounted(async () => {
    try {
      status.value = await api('/public/ai-status')
    } catch (e) {
      error.value = e.message
    }
  })
  async function sendAi(text = aiInput.value) {
    const prompt = text.trim()
    if (!prompt || busy.value) return
    error.value = ''
    busy.value = true
    try {
      const result = await api('/learning/assistant', { method: 'POST', body: { prompt } })
      aiMessages.value.push(
        { role: 'user', text: prompt },
        { role: 'assistant', text: result.answer },
      )
      aiInput.value = ''
    } catch (e) {
      error.value = e.message
    } finally {
      busy.value = false
    }
  }
  return { aiInput, aiMessages, sendAi, busy, error, status }
}
