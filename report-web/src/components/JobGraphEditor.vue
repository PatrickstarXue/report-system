<template>
  <div class="graph-editor">
    <div class="graph-toolbar">
      <span class="graph-hint">拖拽左侧作业到画布；从节点右侧圆点拖到另一节点建立串行依赖，同级节点并行执行</span>
      <div class="graph-actions" v-if="!readonly">
        <el-button size="small" text @click="autoLayout">自动布局</el-button>
        <el-button size="small" text type="danger" @click="clearAll">清空</el-button>
      </div>
    </div>
    <div class="graph-body">
      <div v-if="!readonly" class="job-palette">
        <div class="palette-title">作业库</div>
        <el-input v-model="paletteKeyword" size="small" clearable placeholder="搜索作业" class="palette-search" />
        <div class="palette-list">
          <div v-for="j in filteredJobs" :key="j.id" class="palette-item" draggable="true"
               @dragstart="onPaletteDragStart($event, j)" :title="`${j.jobName}（${j.jobType} · ${j.category}）`">
            <div class="palette-name">{{ j.jobName }}</div>
            <div class="palette-meta">
              <span class="palette-type" :class="j.jobType === 'JAVA' ? 'is-java' : ''">{{ j.jobType || 'PROC' }}</span>
              <span>{{ j.category }}</span>
            </div>
          </div>
          <div v-if="!filteredJobs.length" class="palette-empty">无匹配作业</div>
        </div>
      </div>

      <div ref="canvasRef" class="graph-canvas" @dragover.prevent @drop="onDrop" @click.self="cancelConnect">
        <svg class="graph-svg" :width="canvasWidth" :height="canvasHeight">
          <defs>
            <marker id="graph-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
              <path d="M 0 0 L 10 5 L 0 10 z" fill="var(--wb-brand)" />
            </marker>
          </defs>
          <path v-for="(e, idx) in edges" :key="idx" :d="edgePath(e)" class="edge-line" marker-end="url(#graph-arrow)"
                @click.stop="removeEdge(idx)" />
          <path v-if="connecting" :d="tempPath" class="edge-temp" />
        </svg>
        <div v-for="n in nodes" :key="n.id" class="graph-node" :data-node-id="n.id"
             :style="{ left: n.x + 'px', top: n.y + 'px' }"
             @mousedown.stop="onNodeMouseDown($event, n)">
          <div class="node-body">
            <div class="node-name" :title="jobOf(n.jobId)?.jobName">{{ jobOf(n.jobId)?.jobName || '未知作业' }}</div>
            <div class="node-meta">
              <span class="palette-type" :class="jobOf(n.jobId)?.jobType === 'JAVA' ? 'is-java' : ''">{{ jobOf(n.jobId)?.jobType || 'PROC' }}</span>
              <span>{{ jobOf(n.jobId)?.category || '' }}</span>
            </div>
          </div>
          <span class="port port-in" @mousedown.stop title="输入端口" />
          <span class="port port-out" @mousedown.stop="onPortMouseDown($event, n)" title="拖出连线到下游作业" />
          <button type="button" class="node-param" :class="{ 'has-param': !!n.paramDef }"
                  @mousedown.stop @click.stop="openNodeParam(n)" :title="paramTooltip(n)">参数</button>
          <button v-if="!readonly" type="button" class="node-del" @mousedown.stop @click.stop="removeNode(n.id)" title="移除节点">×</button>
        </div>
        <div v-if="!nodes.length" class="canvas-empty">
          <template v-if="!readonly">从左侧拖入作业，开始编排调度计划</template>
          <template v-else>未编排作业</template>
        </div>
      </div>
    </div>

    <!-- 节点参数配置 -->
    <el-dialog v-model="paramDialog" :title="`节点参数 · ${paramNodeJob?.jobName || ''}`" width="700px"
               append-to-body destroy-on-close>
      <div class="np-meta">
        <span>类型：<el-tag :type="paramNodeJob?.jobType === 'JAVA' ? 'warning' : 'primary'" size="small" effect="light">{{ paramNodeJob?.jobType || 'PROC' }}</el-tag></span>
        <span>{{ paramNodeJob?.jobType === 'JAVA' ? 'JAVA 接口' : '存储过程' }}：<code>{{ paramNodeJob?.jobType === 'JAVA' ? paramNodeJob?.javaCode : paramNodeJob?.procName }}</code></span>
      </div>
      <div v-if="npSchema.length" class="np-schema">
        <div class="np-schema-title">参数说明</div>
        <div v-for="p in npSchema" :key="p.name" class="np-schema-line">
          <code>{{ p.name }}</code>
          <el-tag v-if="p.required === '是'" size="small" type="danger" effect="plain">必填</el-tag>
          <span>{{ p.desc }}</span>
          <span v-if="p.example" class="np-schema-example">例：{{ p.example }}</span>
        </div>
      </div>
      <div class="np-sub">节点运行参数</div>
      <el-table :data="npRows" border size="small">
        <el-table-column label="参数名" min-width="160">
          <template #default="{ row }"><el-input v-model="row.name" size="small" :disabled="readonly" placeholder="如 modelIds" /></template>
        </el-table-column>
        <el-table-column v-if="paramNodeJob?.jobType !== 'JAVA'" label="类型" width="130">
          <template #default="{ row }">
            <el-select v-model="row.type" size="small" :disabled="readonly">
              <el-option v-for="t in paramTypes" :key="t" :label="t" :value="t" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="值" min-width="220">
          <template #default="{ row }"><el-input v-model="row.value" size="small" :disabled="readonly" placeholder="输入该节点运行时的值" /></template>
        </el-table-column>
        <el-table-column v-if="!readonly" width="60" align="center">
          <template #default="{ row }"><el-button link type="danger" @click="npRows.splice(npRows.indexOf(row), 1)">删</el-button></template>
        </el-table-column>
      </el-table>
      <div v-if="!readonly" style="margin-top:8px;display:flex;gap:8px;align-items:center">
        <el-button size="small" @click="npRows.push({ name: '', type: 'VARCHAR', value: '' })">添加参数</el-button>
        <el-button size="small" type="primary" plain @click="fillNodeTemplate">填充作业参数模板</el-button>
        <el-button size="small" @click="npRows = []">清空（沿用作业默认参数）</el-button>
      </div>
      <div class="np-tip">节点参数仅对该计划中的此作业生效，覆盖「作业管理」里的默认参数；期次 period 由计划运行自动注入，一般无需填写。PROC 参数值支持 ${period} 占位符。</div>
      <template #footer>
        <el-button @click="paramDialog = false">{{ readonly ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!readonly" type="primary" @click="saveNodeParam">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import request from '../utils/request'

const NODE_W = 260, NODE_H = 64
const props = defineProps({
  modelValue: { type: String, default: '' },
  jobs: { type: Array, default: () => [] },
  readonly: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const paramTypes = ['VARCHAR', 'INTEGER', 'BIGINT', 'DECIMAL', 'DATE', 'TIMESTAMP', 'BOOLEAN']
const handlers = ref([])
const paramDialog = ref(false), paramNode = ref(null), npRows = ref([])
const paramNodeJob = computed(() => paramNode.value ? jobOf(paramNode.value.jobId) : null)
const npSchema = computed(() => handlers.value.find(h => h.code === paramNodeJob.value?.javaCode)?.params || [])
const parseParams = def => { try { return def ? JSON.parse(def) : [] } catch { return [] } }
function paramTooltip(n) {
  const ps = parseParams(n.paramDef)
  if (!ps.length) return '点击配置该节点运行参数（覆盖作业默认参数）'
  return '节点参数：' + ps.map(p => p.name + (p.value !== '' && p.value != null ? '=' + p.value : '')).join('，')
}
function openNodeParam(n) {
  paramNode.value = n
  npRows.value = parseParams(n.paramDef).map(p => ({ ...p }))
  paramDialog.value = true
}
function fillNodeTemplate() {
  const job = paramNodeJob.value
  const fromJob = parseParams(job?.paramDef)
  npRows.value = (fromJob.length ? fromJob : npSchema.value.map(p => ({ name: p.name, type: 'VARCHAR', value: '' })))
    .filter(p => p.name !== 'period')
    .map(p => ({ ...p }))
}
function saveNodeParam() {
  const rows = npRows.value.filter(p => p.name && String(p.name).trim())
  paramNode.value.paramDef = rows.length ? JSON.stringify(rows) : ''
  paramDialog.value = false
  emitChange()
}

const canvasRef = ref(null)
const canvasWidth = ref(1360)
const canvasHeight = ref(480)
let resizeObserver = null
function measureCanvas() {
  if (!canvasRef.value) return
  const w = canvasRef.value.clientWidth
  const h = canvasRef.value.clientHeight
  if (w > 0) canvasWidth.value = w
  if (h > 0) canvasHeight.value = h
}
onMounted(() => {
  measureCanvas()
  if (typeof ResizeObserver !== 'undefined' && canvasRef.value) {
    resizeObserver = new ResizeObserver(measureCanvas)
    resizeObserver.observe(canvasRef.value)
  }
  request.get('/schedule/job/java-handlers').then(r => { handlers.value = r.data || [] }).catch(() => {})
})
const paletteKeyword = ref('')
const nodes = ref([])
const edges = ref([])
const connecting = ref(null)
let dragState = null

const filteredJobs = computed(() => {
  const kw = paletteKeyword.value.trim().toLowerCase()
  if (!kw) return props.jobs
  return props.jobs.filter(j => (j.jobName || '').toLowerCase().includes(kw) || (j.category || '').toLowerCase().includes(kw))
})
const jobMap = computed(() => {
  const m = {}
  props.jobs.forEach(j => { m[j.id] = j })
  return m
})
const jobOf = id => jobMap.value[id]

function syncFromModel(val) {
  try {
    const g = val ? JSON.parse(val) : {}
    nodes.value = (g.nodes || []).map(n => ({ ...n, x: Number(n.x) || 0, y: Number(n.y) || 0 }))
    edges.value = (g.edges || []).map(e => ({ ...e }))
  } catch {
    nodes.value = []
    edges.value = []
  }
}
function emitChange() {
  emit('update:modelValue', JSON.stringify({
    nodes: nodes.value.map(n => {
      const o = { id: n.id, jobId: n.jobId, x: Math.round(n.x), y: Math.round(n.y) }
      if (n.paramDef) o.paramDef = n.paramDef
      return o
    }),
    edges: edges.value.map(e => ({ ...e }))
  }))
}
watch(() => props.modelValue, v => syncFromModel(v), { immediate: true })

function canvasPoint(e) {
  const rect = canvasRef.value.getBoundingClientRect()
  return { x: e.clientX - rect.left + canvasRef.value.scrollLeft, y: e.clientY - rect.top + canvasRef.value.scrollTop }
}
function onPaletteDragStart(e, job) {
  e.dataTransfer.setData('text/plain', 'job:' + job.id)
  e.dataTransfer.effectAllowed = 'copy'
}
function onDrop(e) {
  if (props.readonly) return
  const raw = e.dataTransfer.getData('text/plain')
  if (!raw || !raw.startsWith('job:')) return
  const jobId = raw.slice(4)
  const p = canvasPoint(e)
  const x = Math.max(8, Math.min(p.x - NODE_W / 2, canvasWidth.value - NODE_W - 8))
  const y = Math.max(8, Math.min(p.y - NODE_H / 2, canvasHeight.value - NODE_H - 8))
  nodes.value.push({ id: 'n' + Date.now() + Math.floor(Math.random() * 1000), jobId, x, y })
  emitChange()
}
function removeNode(id) {
  nodes.value = nodes.value.filter(n => n.id !== id)
  edges.value = edges.value.filter(e => e.from !== id && e.to !== id)
  emitChange()
}
function removeEdge(idx) {
  if (props.readonly) return
  edges.value.splice(idx, 1)
  emitChange()
}
function clearAll() {
  nodes.value = []
  edges.value = []
  emitChange()
}
function onNodeMouseDown(e, n) {
  if (props.readonly || e.button !== 0) return
  const p = canvasPoint(e)
  dragState = { type: 'node', node: n, offsetX: p.x - n.x, offsetY: p.y - n.y }
  window.addEventListener('mousemove', onWindowMove)
  window.addEventListener('mouseup', onWindowUp)
}
function onPortMouseDown(e, n) {
  if (props.readonly || e.button !== 0) return
  const p = canvasPoint(e)
  connecting.value = { from: n.id, x: p.x, y: p.y }
  window.addEventListener('mousemove', onWindowMove)
  window.addEventListener('mouseup', onWindowUp)
}
function onWindowMove(e) {
  if (!dragState && !connecting.value) return
  const p = canvasPoint(e)
  if (dragState && dragState.type === 'node') {
    dragState.node.x = Math.max(4, Math.min(p.x - dragState.offsetX, canvasWidth.value - NODE_W - 4))
    dragState.node.y = Math.max(4, Math.min(p.y - dragState.offsetY, canvasHeight.value - NODE_H - 4))
  } else if (connecting.value) {
    connecting.value.x = p.x
    connecting.value.y = p.y
  }
}
function onWindowUp(e) {
  window.removeEventListener('mousemove', onWindowMove)
  window.removeEventListener('mouseup', onWindowUp)
  if (dragState) { dragState = null; emitChange() }
  if (connecting.value) {
    const target = document.elementFromPoint(e.clientX, e.clientY)?.closest('[data-node-id]')
    const to = target?.getAttribute('data-node-id')
    const from = connecting.value.from
    connecting.value = null
    if (to && to !== from && !edges.value.some(x => x.from === from && x.to === to)) {
      edges.value.push({ from, to })
      emitChange()
    }
  }
}
function cancelConnect() { connecting.value = null }

function nodeCenter(n, side) {
  return { x: n.x + (side === 'out' ? NODE_W : 0), y: n.y + NODE_H / 2 }
}
function curve(x1, y1, x2, y2) {
  const dx = Math.max(40, Math.abs(x2 - x1) * 0.5)
  return `M ${x1} ${y1} C ${x1 + dx} ${y1}, ${x2 - dx} ${y2}, ${x2} ${y2}`
}
function edgePath(edge) {
  const a = nodes.value.find(n => n.id === edge.from)
  const b = nodes.value.find(n => n.id === edge.to)
  if (!a || !b) return ''
  const p1 = nodeCenter(a, 'out'), p2 = nodeCenter(b, 'in')
  return curve(p1.x, p1.y, p2.x, p2.y)
}
const tempPath = computed(() => {
  if (!connecting.value) return ''
  const from = nodes.value.find(n => n.id === connecting.value.from)
  if (!from) return ''
  const p = nodeCenter(from, 'out')
  return curve(p.x, p.y, connecting.value.x, connecting.value.y)
})

function autoLayout() {
  if (!nodes.value.length) return
  const indeg = {}, adj = {}, byId = {}
  nodes.value.forEach(n => { indeg[n.id] = 0; adj[n.id] = []; byId[n.id] = n })
  edges.value.forEach(e => { if (byId[e.from] && byId[e.to]) { adj[e.from].push(e.to); indeg[e.to]++ } })
  const levels = [], done = new Set()
  while (done.size < nodes.value.length) {
    const level = nodes.value.filter(n => !done.has(n.id) && indeg[n.id] === 0)
    if (!level.length) { // 有环，直接按原序单层摆放
      nodes.value.forEach((n, i) => { n.x = 40 + i * (NODE_W + 30); n.y = 40 })
      return
    }
    level.forEach(n => done.add(n.id))
    level.forEach(n => adj[n.id].forEach(t => { indeg[t]-- }))
    levels.push(level)
  }
  levels.forEach((level, li) => level.forEach((n, ni) => {
    n.x = 30 + li * (NODE_W + 60)
    n.y = 24 + ni * (NODE_H + 26)
  }))
  emitChange()
}
onBeforeUnmount(() => {
  if (resizeObserver) { resizeObserver.disconnect(); resizeObserver = null }
  window.removeEventListener('mousemove', onWindowMove)
  window.removeEventListener('mouseup', onWindowUp)
})
</script>

<style scoped>
.graph-editor { width: 100%; flex: 1; min-width: 0; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); overflow: hidden; }
.graph-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 8px 12px; background: var(--wb-bg); border-bottom: 1px solid var(--wb-line); }
.graph-hint { font-size: 12px; color: var(--wb-ink-3); }
.graph-actions { display: flex; gap: 6px; flex-shrink: 0; }
.graph-body { display: flex; }
.job-palette { width: 240px; flex: 0 0 240px; border-right: 1px solid var(--wb-line); background: var(--wb-surface); display: flex; flex-direction: column; }
.palette-title { font-size: 12px; font-weight: 600; color: var(--wb-ink-3); padding: 10px 12px 6px; }
.palette-search { margin: 0 10px 8px; }
.palette-list { overflow-y: auto; max-height: 480px; padding: 0 10px 10px; display: flex; flex-direction: column; gap: 6px; }
.palette-item { border: 1px solid var(--wb-line); border-radius: var(--wb-radius); padding: 7px 9px; cursor: grab; background: var(--wb-bg); }
.palette-item:hover { border-color: var(--wb-brand); }
.palette-name { font-size: 12px; font-weight: 600; color: var(--wb-ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.palette-meta, .node-meta { display: flex; align-items: center; gap: 6px; font-size: 11px; color: var(--wb-ink-3); margin-top: 3px; white-space: nowrap; flex-wrap: nowrap; min-width: 0; }
.node-meta > span:last-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; min-width: 0; }
.palette-type { flex-shrink: 0; font-size: 10px; padding: 0 5px; border-radius: 3px; background: var(--wb-brand-soft, rgba(59,130,246,.12)); color: var(--wb-brand); font-weight: 600; }
.palette-type.is-java { background: rgba(217,119,6,.14); color: #b45309; }
.palette-empty { font-size: 12px; color: var(--wb-ink-3); text-align: center; padding: 20px 0; }
.graph-canvas {
  position: relative; flex: 1; min-width: 0; height: 480px; overflow: auto;
  background-color: var(--wb-surface);
  background-image: linear-gradient(var(--wb-line) 1px, transparent 1px), linear-gradient(90deg, var(--wb-line) 1px, transparent 1px);
  background-size: 20px 20px;
}
.graph-svg { position: absolute; inset: 0; pointer-events: none; }
.edge-line { fill: none; stroke: var(--wb-brand); stroke-width: 1.8; cursor: pointer; pointer-events: stroke; opacity: .8; }
.edge-line:hover { stroke-width: 3; opacity: 1; }
.edge-temp { fill: none; stroke: var(--wb-brand); stroke-width: 1.6; stroke-dasharray: 5 4; }
.graph-node {
  position: absolute; width: 260px; height: 64px; border: 1px solid var(--wb-line);
  border-radius: var(--wb-radius); background: var(--wb-surface); box-shadow: var(--wb-shadow);
  cursor: move; user-select: none; display: flex; align-items: center;
}
.graph-node:hover { border-color: var(--wb-brand); }
.node-body { padding: 0 12px; width: 100%; min-width: 0; }
.node-name { font-size: 12px; font-weight: 600; color: var(--wb-ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.port { position: absolute; top: 50%; width: 10px; height: 10px; margin-top: -5px; border-radius: 50%; background: var(--wb-surface); border: 2px solid var(--wb-brand); }
.port-in { left: -6px; }
.port-out { right: -6px; cursor: crosshair; }
.port-out:hover { background: var(--wb-brand); }
.node-del { position: absolute; top: -7px; right: -7px; width: 18px; height: 18px; border-radius: 50%; border: 1px solid var(--wb-line); background: var(--wb-surface); color: var(--wb-ink-3); cursor: pointer; line-height: 14px; padding: 0; font-size: 12px; }
.node-del:hover { color: #dc2626; border-color: #dc2626; }
.node-param { position: absolute; top: -9px; right: 16px; height: 18px; padding: 0 6px; border-radius: 9px; border: 1px solid var(--wb-line); background: var(--wb-surface); color: var(--wb-ink-3); cursor: pointer; font-size: 10px; line-height: 16px; }
.node-param:hover { border-color: var(--wb-brand); color: var(--wb-brand); }
.node-param.has-param { border-color: var(--wb-brand); background: var(--wb-brand-soft, rgba(59,130,246,.12)); color: var(--wb-brand); font-weight: 600; }
.canvas-empty { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--wb-ink-3); pointer-events: none; }
.np-meta { display: flex; flex-wrap: wrap; gap: 16px; align-items: center; font-size: 12px; color: var(--wb-ink-3); margin-bottom: 6px; }
.np-meta code { font-family: ui-monospace, SFMono-Regular, monospace; color: var(--wb-brand); background: var(--wb-brand-soft, var(--wb-bg)); padding: 1px 6px; border-radius: 4px; }
.np-schema { margin-top: 8px; padding: 8px 10px; background: var(--wb-bg); border: 1px solid var(--wb-line); border-radius: var(--wb-radius); font-size: 12px; color: var(--wb-ink-3); }
.np-schema-title { font-size: 12px; font-weight: 600; color: var(--wb-ink); margin-bottom: 4px; }
.np-schema-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; padding: 3px 0; }
.np-schema-line code { font-family: ui-monospace, SFMono-Regular, monospace; font-size: 12px; color: var(--wb-brand); background: var(--wb-brand-soft, var(--wb-bg)); padding: 1px 6px; border-radius: 4px; }
.np-schema-example { opacity: .85; }
.np-sub { font-size: 13px; font-weight: 600; margin: 14px 0 8px; color: var(--wb-ink); }
.np-tip { color: var(--wb-ink-3); font-size: 12px; margin-top: 8px; }
</style>
