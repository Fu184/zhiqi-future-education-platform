<script setup>
import { onUnmounted, ref } from 'vue'
const props = defineProps({ code: String })
const running = ref(false),
  output = ref(''),
  stdin = ref(''),
  frame = ref(null)
let timer,
  runId = 0
const workerCode = `
let py;
onmessage = async ({data}) => {
  const emit = (type, text = '') => postMessage({type, text: String(text)});
  try {
    emit('output', '正在加载本地 Python 环境…\\n');
    const {loadPyodide} = await import(data.base + 'pyodide.mjs');
    py = await loadPyodide({indexURL: data.base});
    const lines = data.stdin.split('\\n'); let cursor = 0;
    py.setStdin({stdin: () => cursor < lines.length ? lines[cursor++] : null});
    py.setStdout({batched: text => emit('output', text + '\\n')});
    py.setStderr({batched: text => emit('output', text + '\\n')});
    await py.runPythonAsync(data.code);
    emit('done');
  } catch (e) { emit('error', e.message); }
};`
const sandbox = `<!doctype html><meta charset="utf-8"><script>
let worker;
onmessage = ({data, source}) => {
 if(source !== parent) return;
 if(data.type === 'stop') { worker?.terminate(); return; }
 if(data.type !== 'run') return;
 worker?.terminate(); const activeId = data.id;
 const url = 'data:text/javascript;charset=utf-8,' + encodeURIComponent(${JSON.stringify(workerCode)});
 worker = new Worker(url, {type:'module', credentials:'omit'});
 worker.onmessage = ({data: result}) => parent.postMessage({id:activeId, ...result}, '*');
 worker.onerror = e => parent.postMessage({id:activeId,type:'error',text:e.message || 'Python 隔离环境无法加载，请检查运行文件和 CORS 配置'}, '*');
 worker.postMessage(data);
}; parent.postMessage({type:'ready'}, '*');
<\/script>`
function stop(message = '运行已停止') {
  clearTimeout(timer)
  frame.value?.contentWindow?.postMessage({ type: 'stop' }, '*')
  if (running.value) output.value += `\n${message}`
  running.value = false
}
function receive(event) {
  if (event.source !== frame.value?.contentWindow || event.data.id !== runId) return
  const data = event.data
  if (data.type === 'output') {
    output.value += String(data.text).slice(0, 50000 - output.value.length)
    if (output.value.length >= 50000) stop('输出超过 50KB，运行已停止')
  } else if (data.type === 'done' || data.type === 'error') {
    if (data.type === 'error') output.value += String(data.text).slice(0, 10000)
    else output.value += '\n运行完成'
    clearTimeout(timer)
    running.value = false
    frame.value?.contentWindow?.postMessage({ type: 'stop' }, '*')
  }
}
window.addEventListener('message', receive)
function run() {
  if (running.value) return
  output.value = ''
  running.value = true
  runId++
  const base = new URL(`${import.meta.env.BASE_URL}python-runtime/`, location.origin).href
  frame.value.contentWindow.postMessage(
    { type: 'run', id: runId, base, code: props.code, stdin: stdin.value },
    '*',
  )
  timer = setTimeout(() => stop('运行超过 60 秒，已停止；可检查循环后重新运行'), 60000)
}
onUnmounted(() => {
  stop()
  window.removeEventListener('message', receive)
})
defineExpose({ run })
</script>
<template>
  <div class="console-panel python-runner">
    <div class="editor-tab">Python 控制台</div>
    <label class="form-field"
      >程序输入（input，每行一项）<textarea
        v-model="stdin"
        rows="3"
        aria-label="Python 程序输入"
      ></textarea>
    </label>
    <div class="action-row">
      <button class="btn btn-primary" :disabled="running" @click="run">
        {{ running ? '运行中…' : '运行 Python' }}</button
      ><button class="btn btn-outline" :disabled="!running" @click="stop()">停止运行</button>
    </div>
    <pre aria-live="polite" data-testid="python-output">{{
      output || '支持 Python 标准库；首次运行加载本地环境。'
    }}</pre>
    <iframe
      ref="frame"
      :srcdoc="sandbox"
      sandbox="allow-scripts"
      referrerpolicy="no-referrer"
      title="Python 隔离运行环境"
      hidden
    ></iframe>
  </div>
</template>

<style scoped>
.python-runner {
  min-width: 0;
  padding-bottom: 20px;
}
.python-runner label,
.python-runner .action-row {
  margin: 16px;
}
.python-runner textarea {
  color: #20384f;
  background: #fff;
  min-height: 80px;
}
.python-runner pre {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  max-height: 400px;
  overflow: auto;
}
</style>
