import { ref, onUnmounted } from 'vue'
import { demoStore as store } from '../stores/demo'
import { useUi } from './useUi'
import { api } from '../services/api'
import { loadPersonal } from '../stores/platform'
import { useRoute } from 'vue-router'
import { watch } from 'vue'
import { executeBlocks } from '../services/blocks'
export function useCreator() {
  const route = useRoute()
  const { go, notify } = useUi()
  const createMode = ref('Scratch')
  const selectedBlocks = ref(['当绿旗被点击', '说「你好，未来！」', '等待 1 秒'])
  const pythonCode = ref(
    'print("你好，未来！")\n\nfor step in range(3):\n    print("探索第", step + 1, "步")',
  )
  const previewText = ref('')
  const workTitle = ref('我的创意作品')
  const description = ref(''),
    cadModel = ref([]),
    running = ref(false),
    stage = ref({ x: 240, y: 180, angle: 0, speech: '' }),
    loadError = ref('')
  let abort,
    timeout,
    request = 0,
    blockRun = 0
  function stopPreview() {
    blockRun++
    abort?.abort()
    clearTimeout(timeout)
    running.value = false
  }
  onUnmounted(() => {
    request++
    stopPreview()
  })
  watch(createMode, stopPreview)
  const saving = ref(false)
  const version = ref(null)
  watch(
    () => route.query.work,
    async (id) => {
      const started = ++request
      stopPreview()
      loadError.value = ''
      version.value = null
      workTitle.value = '我的创意作品'
      description.value = ''
      cadModel.value = []
      if (!id) {
        createMode.value = 'Scratch'
        saving.value = false
        return
      }
      saving.value = true
      try {
        if (!/^[0-9]+$/.test(id)) throw new Error('作品编号不合法')
        const item = await api(`/learning/works/${id}`)
        if (started !== request) return
        version.value = item.version
        workTitle.value = item.title
        createMode.value = item.type === 'SOLIDWORKS' ? 'CAD' : item.type
        description.value = item.description || ''
        if (createMode.value === 'CAD' && item.source) cadModel.value = JSON.parse(item.source)
        pythonCode.value = item.source || ''
        selectedBlocks.value = [...(item.blocks || [])]
      } catch (error) {
        if (started === request) loadError.value = error.message
      } finally {
        if (started === request) saving.value = false
      }
    },
    { immediate: true },
  )
  function addBlock(text) {
    if (selectedBlocks.value.length >= 500) return notify('最多添加 500 块积木')
    selectedBlocks.value.push(text)
    notify('积木已加入工作区')
  }
  async function runPreview() {
    if (running.value || createMode.value !== 'Scratch') return
    const controller = new AbortController()
    abort = controller
    const started = ++blockRun
    running.value = true
    previewText.value = ''
    const runTimeout = setTimeout(() => controller.abort(), 60000)
    timeout = runTimeout
    try {
      await executeBlocks(
        [...selectedBlocks.value],
        (state) => {
          if (started === blockRun) stage.value = state
        },
        controller.signal,
      )
      if (started === blockRun) previewText.value = '积木运行完成'
    } catch (error) {
      if (started === blockRun) previewText.value = error.message
    } finally {
      clearTimeout(runTimeout)
      if (started === blockRun) running.value = false
    }
  }
  async function saveWork() {
    if (!store.user) return go('/login')
    if (loadError.value) return notify('请先重新加载作品')
    const title = workTitle.value.trim()
    if (!title) return notify('请先填写作品名称')
    if (saving.value) return
    saving.value = true
    try {
      await api(route.query.work ? `/learning/works/${route.query.work}` : '/learning/works', {
        method: route.query.work ? 'PUT' : 'POST',
        body: {
          title,
          version: version.value,
          author: store.user.name,
          authorId: store.user.id,
          type: createMode.value,
          color:
            createMode.value === 'Python'
              ? 'blue'
              : createMode.value === 'Scratch'
                ? 'purple'
                : 'orange',
          icon: createMode.value === 'Python' ? 'Code2' : 'Rocket',
          description: description.value,
          source:
            createMode.value === 'Python'
              ? pythonCode.value
              : createMode.value === 'CAD'
                ? JSON.stringify(cadModel.value)
                : '',
          blocks: createMode.value === 'Scratch' ? selectedBlocks.value : [],
        },
      })
      await loadPersonal()
      notify('作品已保存，等待管理员审核后公开')
      go('/my-works')
    } catch (error) {
      notify(error.message)
    } finally {
      saving.value = false
    }
  }
  return {
    createMode,
    selectedBlocks,
    pythonCode,
    previewText,
    workTitle,
    addBlock,
    runPreview,
    saveWork,
    saving,
    description,
    cadModel,
    running,
    stage,
    loadError,
    stopPreview,
  }
}
