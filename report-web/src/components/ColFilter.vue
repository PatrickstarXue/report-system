<template>
  <div class="col-head" :class="{ active: isActive }">
    <span class="col-label"><slot /></span>
    <el-popover trigger="click" :width="256" placement="bottom-start" popper-class="dict-col-popper" @show="onShow">
      <template #reference>
        <span class="col-trigger" :class="{ on: isActive }" title="筛选 / 排序">
          <el-icon :size="13">
            <SortUp v-if="sortOrder === 'asc'" />
            <SortDown v-else-if="sortOrder === 'desc'" />
            <Filter v-else />
          </el-icon>
        </span>
      </template>
      <div class="col-panel">
        <div class="panel-row">
          <span class="panel-label">排序</span>
          <div class="panel-sort">
            <el-button size="small" :type="sortOrder === 'asc' ? 'primary' : ''" :plain="sortOrder === 'asc'" @click="toggleSort('asc')">
              <el-icon><SortUp /></el-icon><span>升序</span>
            </el-button>
            <el-button size="small" :type="sortOrder === 'desc' ? 'primary' : ''" :plain="sortOrder === 'desc'" @click="toggleSort('desc')">
              <el-icon><SortDown /></el-icon><span>降序</span>
            </el-button>
          </div>
        </div>
        <div class="panel-row">
          <span class="panel-label">筛选</span>
          <span class="panel-count">{{ panel.loading ? '…' : panel.selected.length + '/' + panel.values.length }}</span>
        </div>
        <el-input v-model="panel.keyword" size="small" placeholder="搜索值" clearable />
        <div class="panel-tools">
          <el-button link type="primary" size="small" :disabled="panel.loading" @click="selectAll">全选</el-button>
          <el-button link type="primary" size="small" :disabled="panel.loading" @click="clear">清空</el-button>
          <span class="flex-1" />
          <el-button link size="small" @click="reset">重置本列</el-button>
        </div>
        <el-scrollbar max-height="210">
          <div v-if="panel.loading" class="panel-empty">加载中…</div>
          <el-checkbox-group v-else-if="options.length" v-model="panel.selected" class="panel-values" @change="applyFilter">
            <el-checkbox v-for="v in options" :key="v" :value="v" class="panel-check">
              <span class="panel-val" :title="v">{{ v === '' ? '（空白）' : v }}</span>
            </el-checkbox>
          </el-checkbox-group>
          <div v-else class="panel-empty">{{ panel.values.length ? '无匹配值' : '无可选值' }}</div>
        </el-scrollbar>
      </div>
    </el-popover>
  </div>
</template>

<script setup>
import { computed, reactive } from 'vue'
import { Filter, SortUp, SortDown } from '@element-plus/icons-vue'

const props = defineProps({
  sortOrder: { type: String, default: '' },
  filtered: { type: Boolean, default: false },
  selected: { type: Array, default: null },
  loadValues: { type: Function, required: true }
})
const emit = defineEmits(['sort', 'filter', 'reset'])

const panel = reactive({ keyword: '', values: [], selected: [], loading: false })
let seq = 0

const options = computed(() => {
  const kw = panel.keyword.trim().toLowerCase()
  return kw ? panel.values.filter(v => v.toLowerCase().includes(kw)) : panel.values
})
const isActive = computed(() => props.sortOrder !== '' || props.filtered)

async function onShow() {
  const my = ++seq
  panel.keyword = ''
  panel.values = []
  panel.selected = []
  panel.loading = true
  try {
    const vals = await props.loadValues()
    if (my !== seq) return
    panel.values = Array.isArray(vals) ? vals : []
    const cur = props.selected
    panel.selected = Array.isArray(cur) && cur.length ? cur.slice() : panel.values.slice()
  } catch (e) {
    if (my === seq) panel.values = []
  } finally {
    if (my === seq) panel.loading = false
  }
}
function toggleSort(order) {
  emit('sort', props.sortOrder === order ? '' : order)
}
function applyFilter() {
  const sel = panel.selected.slice()
  if (!sel.length || sel.length >= panel.values.length) emit('filter', null)
  else emit('filter', sel)
}
function selectAll() {
  panel.selected = options.value.slice()
  applyFilter()
}
function clear() {
  panel.selected = []
  applyFilter()
}
function reset() {
  emit('reset')
  panel.keyword = ''
  panel.selected = panel.values.slice()
}
</script>

<style scoped>
.col-head { display: flex; align-items: center; gap: 4px; width: 100%; min-width: 0; }
.col-label { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.col-head.active .col-label { color: var(--el-color-primary, #409eff); }
.col-trigger { display: inline-flex; align-items: center; justify-content: center; width: 20px; height: 20px; border-radius: 4px; color: var(--wb-ink-3, #8a94a3); cursor: pointer; flex-shrink: 0; transition: background .15s, color .15s; }
.col-trigger:hover { background: rgba(127, 127, 127, .12); color: var(--wb-ink-2, #4a5568); }
.col-trigger.on { color: var(--el-color-primary, #409eff); }
</style>

<style>
.dict-col-popper.el-popover.el-popper { padding: 10px 12px; }
.dict-col-popper .col-panel { display: flex; flex-direction: column; gap: 8px; }
.dict-col-popper .panel-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.dict-col-popper .panel-label { font-size: 12px; color: var(--wb-ink-3, #8a94a3); }
.dict-col-popper .panel-count { font-size: 12px; color: var(--wb-ink-3, #8a94a3); font-variant-numeric: tabular-nums; }
.dict-col-popper .panel-sort { display: flex; gap: 6px; }
.dict-col-popper .panel-sort .el-button { margin-left: 0; }
.dict-col-popper .panel-sort .el-icon { margin-right: 2px; }
.dict-col-popper .panel-tools { display: flex; align-items: center; gap: 2px; }
.dict-col-popper .panel-tools .el-button { margin-left: 0; padding: 0 2px; }
.dict-col-popper .flex-1 { flex: 1; }
.dict-col-popper .panel-values { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; padding: 2px 0; }
.dict-col-popper .panel-check { height: 26px; margin-right: 0; max-width: 100%; }
.dict-col-popper .panel-check .el-checkbox__label { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 190px; padding-left: 6px; }
.dict-col-popper .panel-val { font-size: 12px; }
.dict-col-popper .panel-empty { padding: 14px 0; text-align: center; font-size: 12px; color: var(--wb-ink-3, #8a94a3); }
</style>
