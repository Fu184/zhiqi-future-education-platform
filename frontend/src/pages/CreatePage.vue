<script setup>
import { Check, CheckCircle2, Code2, Play, Plus, Rocket, WandSparkles, X } from 'lucide-vue-next'

import { useCreator } from '../composables/useCreator'
import { defineAsyncComponent } from 'vue'
import PythonRunner from '../components/creator/PythonRunner.vue'
const CadEditor = defineAsyncComponent(() => import('../components/creator/CadEditor.vue'))
const {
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
} = useCreator()
function selectMode(mode) {
  createMode.value = mode
  previewText.value = ''
}
</script>

<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">MAKE IT REAL</span>
      <h1>创作中心</h1>
      <p>每一个想法，都值得被动手实现。</p>
    </div>
    <WandSparkles :size="124" :stroke-width="1" />
  </section>
  <section class="container page-body">
    <p v-if="loadError" class="form-error" role="alert">{{ loadError }}</p>
    <div class="creator-tabs">
      <button
        v-for="mode in ['Scratch', 'Python', 'CAD']"
        :key="mode"
        :class="{ selected: createMode === mode }"
        @click="selectMode(mode)"
      >
        {{ mode === 'Scratch' ? '图形化编程' : mode === 'Python' ? 'Python 编程' : '三维设计'
        }}<span>{{ mode }}</span>
      </button>
    </div>
    <div class="creator-shell">
      <div class="creator-top">
        <div>
          <span class="tiny-label">PROJECT / NEW</span
          ><input v-model="workTitle" aria-label="作品名称" maxlength="200" />
        </div>
        <div>
          <button
            v-if="createMode === 'Scratch'"
            class="btn btn-outline"
            :disabled="running"
            @click="runPreview"
          >
            <Play :size="16" /> 运行预览</button
          ><button v-if="running" class="btn btn-outline" @click="stopPreview">停止预览</button
          ><button class="btn btn-primary" :disabled="saving || !!loadError" @click="saveWork">
            <Check :size="16" /> {{ saving ? '保存中…' : '保存并提交审核' }}
          </button>
        </div>
      </div>
      <div v-if="createMode === 'Scratch'" class="creator-workspace">
        <aside class="blocks-panel">
          <h4>积木工具箱</h4>
          <p>点击积木加入工作区</p>
          <button
            v-for="block in [
              '移动 10 步',
              '旋转 15 度',
              '说「你好！」',
              '等待 1 秒',
              '重复 3 次',
              '如果碰到边缘就反弹',
              '回到起点',
            ]"
            :key="block"
            @click="addBlock(block)"
          >
            {{ block }}
            <Plus :size="15" />
          </button>
        </aside>
        <div class="canvas-panel">
          <div class="canvas-head">
            <span>脚本工作区</span><span>{{ selectedBlocks.length }} 块积木</span>
          </div>
          <div class="block-stack">
            <div v-for="(block, i) in selectedBlocks" :key="i" class="script-block">
              <input
                v-model="selectedBlocks[i]"
                :aria-label="`积木 ${i + 1}`"
                maxlength="300"
              /><button
                :disabled="i === 0 || running"
                @click="
                  ($event) => {
                    const previous = selectedBlocks[i - 1]
                    selectedBlocks[i - 1] = selectedBlocks[i]
                    selectedBlocks[i] = previous
                  }
                "
                aria-label="上移积木"
              >
                ↑</button
              ><button
                :disabled="running"
                @click="selectedBlocks.splice(i, 1)"
                aria-label="移除积木"
              >
                <X :size="13" />
              </button>
            </div>
            <p v-if="!selectedBlocks.length">从左侧添加积木，开始你的创作</p>
          </div>
        </div>
        <div class="stage-panel">
          <div class="stage-head">舞台预览 <span>480 × 360</span></div>
          <div class="stage block-stage" role="img" aria-label="积木运行舞台">
            <div
              class="block-sprite"
              :style="{ left: `${stage.x / 4.8}%`, top: `${stage.y / 3.6}%` }"
            >
              <span v-if="stage.speech" class="block-speech">{{ stage.speech }}</span
              ><Rocket
                :size="42"
                :stroke-width="1.5"
                :style="{ transform: `rotate(${stage.angle + 45}deg)` }"
              />
            </div>
          </div>
          <p class="block-position" data-testid="block-position">
            X {{ Math.round(stage.x) }} · Y {{ Math.round(stage.y) }} · 角度
            {{ Math.round(stage.angle) }}°
          </p>
          <p class="block-position">“重复”执行紧随其后的一个动作；可修改积木中的数字和文字。</p>
        </div>
      </div>
      <div v-else-if="createMode === 'Python'" class="python-workspace">
        <div class="editor-panel">
          <div class="editor-tab"><Code2 :size="16" /> main.py <span>PYTHON</span></div>
          <textarea
            v-model="pythonCode"
            spellcheck="false"
            aria-label="Python 代码编辑器"
          ></textarea>
        </div>
        <PythonRunner :code="pythonCode" />
      </div>
      <CadEditor v-else v-model="cadModel" />
      <label class="creator-description form-field"
        >作品说明<textarea
          v-model="description"
          maxlength="2000"
          rows="3"
          placeholder="介绍作品的用途和创作思路"
        ></textarea>
      </label>
      <div v-if="previewText && createMode !== 'Python'" class="preview-message">
        <CheckCircle2 :size="18" /> {{ previewText }}
      </div>
    </div>
  </section>
</template>

<style scoped>
.block-stage {
  position: relative;
  aspect-ratio: 4 / 3;
  min-height: 220px;
  overflow: hidden;
  display: block;
}
.block-sprite {
  position: absolute;
  transform: translate(-50%, -50%);
  color: #2b78b8;
  transition:
    left 0.08s linear,
    top 0.08s linear;
}
.block-speech {
  position: absolute;
  bottom: 100%;
  left: 50%;
  transform: translateX(-50%);
  min-width: 100px;
  max-width: 220px;
  padding: 10px;
  border: 1px solid #c5d8e8;
  border-radius: 10px;
  background: #fff;
  color: #24435c;
  font-size: 13px;
  overflow-wrap: anywhere;
}
.block-position {
  padding: 10px 16px;
  font-size: 12px;
  color: #64748b;
}
.script-block input {
  min-width: 0;
  flex: 1;
  color: inherit;
  background: transparent;
  border: 0;
  width: 120px;
}
.creator-description {
  margin: 20px;
}
.creator-description textarea {
  min-height: 80px;
}
.python-workspace .editor-panel textarea {
  background: #17273e;
  color: #e5eef8;
}
</style>
