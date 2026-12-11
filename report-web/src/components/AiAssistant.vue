<template>
  <el-drawer :model-value="modelValue" title="AI 助手" size="420px" append-to-body
    @update:model-value="$emit('update:modelValue', $event)">
    <div class="ai-body">
      <div class="ai-status">
        <span class="ai-model">{{ status.model || '—' }}</span>
        <el-tag v-if="!status.enabled" size="small" type="info">未启用</el-tag>
        <el-tag v-else-if="!status.configured" size="small" type="warning">未配置密钥</el-tag>
        <el-tag v-else size="small" type="success">可用</el-tag>
      </div>

      <div class="ai-list">
        <div v-for="(m, i) in messages" :key="i" class="ai-msg" :class="m.role">
          <div class="ai-bubble">{{ m.content }}</div>
        </div>
        <div v-if="loading" class="ai-msg assistant">
          <div class="ai-bubble muted">生成中…</div>
        </div>
      </div>

      <div class="ai-input">
        <div class="ai-input-box">
          <el-input ref="inputRef" v-model="text" type="textarea" :rows="3" placeholder="输入问题"
            class="ai-question-input" @keydown.ctrl.enter.prevent="send" />
          <div class="ai-resize-handle" title="拖动调整输入框高度" @mousedown.prevent="onResizeStart" />
        </div>
        <div class="ai-actions">
          <el-button size="small" @click="clear">清空</el-button>
          <el-button size="small" type="primary" :loading="loading" @click="send">发送</el-button>
        </div>
      </div>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, watch, onUnmounted } from 'vue'
import request from '../utils/request'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  /** 场景编码：general 通用对话；qa 走知识库问答 */
  scene: { type: String, default: 'general' }
})
defineEmits(['update:modelValue'])

const status = ref({})
const messages = ref([])
const text = ref('')
const loading = ref(false)

watch(() => props.modelValue, open => { if (open) loadStatus() })

async function loadStatus() {
  try {
    const res = await request.get('/ai/status')
    status.value = res.data || {}
  } catch { status.value = {} }
}

async function send() {
  const q = text.value.trim()
  if (!q || loading.value) return
  messages.value.push({ role: 'user', content: q })
  text.value = ''
  loading.value = true
  try {
    const res = await request.post('/ai/chat', { scene: props.scene, message: q }, { timeout: 120000 })
    const d = res.data || {}
    messages.value.push({
      role: 'assistant',
      content: d.success ? d.content : (d.errorMessage || '调用失败')
    })
  } catch (e) {
    messages.value.push({ role: 'assistant', content: '调用失败' })
  } finally {
    loading.value = false
  }
}

function clear() { messages.value = [] }

const inputRef = ref()
let startY = 0, startHeight = 80
function textareaEl() { return inputRef.value?.$el?.querySelector('.el-textarea__inner') || null }
function applyHeight(px) {
  const el = textareaEl()
  if (el) el.style.height = px + 'px'
}
function onResizeStart(e) {
  const el = textareaEl()
  startY = e.clientY
  startHeight = el ? el.offsetHeight : 80
  document.addEventListener('mousemove', onResizeMove)
  document.addEventListener('mouseup', onResizeEnd)
}
function onResizeMove(e) {
  applyHeight(Math.max(60, Math.min(400, startHeight - (e.clientY - startY))))
}
function onResizeEnd() {
  document.removeEventListener('mousemove', onResizeMove)
  document.removeEventListener('mouseup', onResizeEnd)
}
onUnmounted(onResizeEnd)
</script>

<style scoped>
.ai-body { display: flex; flex-direction: column; height: 100%; gap: 10px; }
.ai-status { display: flex; align-items: center; gap: 8px; }
.ai-model { font-size: 13px; color: var(--wb-ink-2); }
.ai-list { flex: 1; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; padding-right: 4px; }
.ai-msg { display: flex; }
.ai-msg.user { justify-content: flex-end; }
.ai-bubble { max-width: 86%; padding: 8px 10px; border-radius: 8px; font-size: 13px; line-height: 1.6; white-space: pre-wrap; word-break: break-word; background: var(--wb-bg-soft); color: var(--wb-ink); }
.ai-msg.user .ai-bubble { background: var(--wb-brand); color: #fff; }
.ai-bubble.muted { color: var(--wb-ink-4); }
.ai-input { display: flex; flex-direction: column; gap: 8px; }
.ai-input-box { position: relative; }
.ai-question-input :deep(.el-textarea__inner) { resize: none; }
.ai-resize-handle {
  position: absolute; top: 6px; right: 8px; width: 14px; height: 14px;
  cursor: ns-resize; z-index: 2; opacity: .55;
  border-top: 2px solid var(--wb-ink-3); border-right: 2px solid var(--wb-ink-3);
  border-top-right-radius: 3px;
}
.ai-resize-handle:hover { opacity: 1; }
.ai-actions { display: flex; justify-content: flex-end; gap: 8px; }
</style>
