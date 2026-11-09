<script setup>
import { onMounted, onUnmounted, ref, watch, nextTick } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { STLExporter } from 'three/addons/exporters/STLExporter.js'
const model = defineModel({ type: Array, default: () => [] })
const host = ref(null),
  selected = ref(0),
  error = ref('')
let renderer, camera, scene, controls, shapes, resize, frame
function removeSelected() {
  model.value.splice(selected.value, 1)
  selected.value = 0
}
function add(type) {
  if (model.value.length >= 100) return
  const next = [
    ...model.value,
    { type, x: 0, y: 10, z: 0, width: 20, height: 20, depth: 20, rotation: 0, color: '#347db5' },
  ]
  selected.value = next.length - 1
  model.value = next
}
function geometry(item) {
  const size = (key) => Math.max(0.1, Math.min(1000, Number(item[key]) || 20))
  if (item.type === 'sphere') return new THREE.SphereGeometry(size('width') / 2, 32, 20)
  if (item.type === 'cylinder')
    return new THREE.CylinderGeometry(size('width') / 2, size('width') / 2, size('height'), 32)
  return new THREE.BoxGeometry(size('width'), size('height'), size('depth'))
}
function rebuild() {
  if (!shapes) return
  for (const mesh of [...shapes.children]) {
    mesh.geometry.dispose()
    mesh.material.dispose()
    shapes.remove(mesh)
  }
  model.value.forEach((item, index) => {
    const mesh = new THREE.Mesh(
      geometry(item),
      new THREE.MeshStandardMaterial({
        color: item.color,
        roughness: 0.55,
        metalness: 0.1,
        emissive: index === selected.value ? '#12212d' : '#000000',
      }),
    )
    mesh.position.set(Number(item.x) || 0, Number(item.y) || 0, Number(item.z) || 0)
    mesh.rotation.y = ((Number(item.rotation) || 0) * Math.PI) / 180
    shapes.add(mesh)
  })
}
function download(name, content, type) {
  const url = URL.createObjectURL(new Blob([content], { type }))
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
function exportModel() {
  if (!model.value.length) return
  shapes.updateMatrixWorld(true)
  download('design.stl', new STLExporter().parse(shapes), 'model/stl')
}
function resetView() {
  camera?.position.set(80, 65, 90)
  controls?.target.set(0, 10, 0)
  controls?.update()
}
watch(model, rebuild, { deep: true })
watch(selected, rebuild)
onMounted(async () => {
  await nextTick()
  try {
    scene = new THREE.Scene()
    scene.background = new THREE.Color('#edf3f7')
    camera = new THREE.PerspectiveCamera(45, 1, 0.1, 10000)
    renderer = new THREE.WebGLRenderer({ antialias: true })
    renderer.setPixelRatio(Math.min(devicePixelRatio, 2))
    host.value.append(renderer.domElement)
    renderer.domElement.setAttribute('aria-label', '三维设计预览')
    renderer.domElement.setAttribute('role', 'img')
    controls = new OrbitControls(camera, renderer.domElement)
    controls.enableDamping = true
    scene.add(new THREE.HemisphereLight('#ffffff', '#7b8999', 2.5))
    const light = new THREE.DirectionalLight('#ffffff', 3)
    light.position.set(50, 80, 40)
    scene.add(light)
    scene.add(new THREE.GridHelper(200, 20, '#91a8bc', '#c8d5df'))
    shapes = new THREE.Group()
    scene.add(shapes)
    resetView()
    rebuild()
    resize = new ResizeObserver(() => {
      const width = host.value.clientWidth
      const height = host.value.clientHeight
      renderer.setSize(width, height)
      camera.aspect = width / height
      camera.updateProjectionMatrix()
    })
    resize.observe(host.value)
    const render = () => {
      controls.update()
      renderer.render(scene, camera)
      frame = requestAnimationFrame(render)
    }
    render()
  } catch {
    error.value = '无法初始化三维预览，请启用浏览器 WebGL 后重试。'
  }
})
onUnmounted(() => {
  cancelAnimationFrame(frame)
  resize?.disconnect()
  controls?.dispose()
  if (scene)
    scene.traverse((item) => {
      item.geometry?.dispose()
      item.material?.dispose()
    })
  renderer?.dispose()
  renderer?.forceContextLoss()
})
defineExpose({ exportModel })
</script>
<template>
  <div class="cad-editor">
    <div class="cad-tools">
      <h3>三维建模</h3>
      <p>单位：毫米。拖动旋转，滚轮缩放。</p>
      <div class="action-row">
        <button
          class="btn btn-outline"
          v-for="shape in [
            { type: 'box', label: '长方体' },
            { type: 'sphere', label: '球体' },
            { type: 'cylinder', label: '圆柱体' },
          ]"
          :key="shape.type"
          :disabled="model.length >= 100"
          @click="add(shape.type)"
        >
          添加{{ shape.label }}
        </button>
      </div>
      <label class="form-field"
        >选择零件<select v-model="selected">
          <option v-for="(item, i) in model" :key="i" :value="i">
            零件 {{ i + 1 }} · {{ item.type }}
          </option>
        </select></label
      >
      <template v-if="model[selected]"
        ><label
          v-for="field in [
            { key: 'x', label: 'X 位置' },
            { key: 'y', label: 'Y 位置' },
            { key: 'z', label: 'Z 位置' },
            { key: 'width', label: '宽度 / 直径' },
            { key: 'height', label: '高度' },
            { key: 'depth', label: '深度' },
            { key: 'rotation', label: '旋转角度' },
          ]"
          :key="field.key"
          class="form-field"
          >{{ field.label
          }}<input
            v-model.number="model[selected][field.key]"
            type="number"
            :min="['width', 'height', 'depth'].includes(field.key) ? 0.1 : -1000"
            max="1000"
            step=".1"
            required /></label
        ><label class="form-field"
          >零件颜色<input v-model="model[selected].color" type="color" /></label
        ><button class="btn btn-outline" @click="removeSelected()">删除当前零件</button></template
      >
      <div class="action-row">
        <button class="btn btn-outline" @click="resetView">重置视角</button
        ><button class="btn btn-primary" :disabled="!model.length || !!error" @click="exportModel">
          导出 STL
        </button>
      </div>
    </div>
    <div class="cad-viewport" ref="host">
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <p v-else-if="!model.length" class="cad-empty">从左侧添加零件，开始设计</p>
    </div>
  </div>
</template>

<style scoped>
.cad-editor {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  min-height: 540px;
}
.cad-tools {
  padding: 20px;
  border-right: 1px solid #dce5ed;
  max-height: 650px;
  overflow: auto;
}
.cad-tools p {
  font-size: 12px;
  color: #64748b;
  margin: 12px 0;
}
.cad-tools label {
  margin-top: 12px;
}
.cad-tools .btn {
  font-size: 12px;
  padding: 9px 12px;
}
.cad-tools .action-row {
  margin-block: 16px;
}
.cad-viewport {
  position: relative;
  min-height: 420px;
  overflow: hidden;
}
.cad-viewport :deep(canvas) {
  display: block;
  max-width: 100%;
}
.cad-empty {
  position: absolute;
  bottom: 20px;
  left: 20px;
  pointer-events: none;
  color: #64748b;
}
@media (max-width: 720px) {
  .cad-editor {
    grid-template-columns: minmax(0, 1fr);
  }
  .cad-tools {
    max-height: 340px;
    border-right: 0;
    border-bottom: 1px solid #dce5ed;
  }
}
</style>
