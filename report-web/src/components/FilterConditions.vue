<template>
  <div class="filter-conditions">
    <div v-for="(c, i) in inner" :key="i" class="condition-row">
      <el-select v-model="c.field" filterable clearable placeholder="选择字段" size="small"
        style="width:150px" @change="onFieldChange(c)">
        <el-option v-for="col in columns" :key="col.code" :label="col.name || col.code" :value="col.code" />
      </el-select>
      <el-select v-model="c.op" size="small" style="width:106px">
        <el-option v-for="o in ops" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-date-picker v-if="needValue(c) && isDate(c)" v-model="c.value" type="date"
        value-format="YYYY-MM-DD" placeholder="选择日期" size="small" style="width:160px" />
      <el-input v-else-if="needValue(c)" v-model="c.value" :type="isNumber(c) ? 'number' : 'text'"
        placeholder="输入值" clearable size="small" style="width:160px" @keyup.enter="$emit('submit')" />
      <span v-else class="no-value">无需输入</span>
      <el-button link type="primary" size="small" @click="remove(i)">删除</el-button>
    </div>
    <el-button link type="primary" size="small" class="add-btn" @click="add">+ 添加条件</el-button>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  columns: { type: Array, default: () => [] }
})
const emit = defineEmits(['update:modelValue', 'submit'])

const ops = [
  { value: 'CONTAINS', label: '包含' },
  { value: 'EQ', label: '等于' },
  { value: 'NE', label: '不等于' },
  { value: 'GT', label: '大于' },
  { value: 'GE', label: '大于等于' },
  { value: 'LT', label: '小于' },
  { value: 'LE', label: '小于等于' },
  { value: 'EMPTY', label: '为空' },
  { value: 'NEMPTY', label: '不为空' }
]
const blank = () => ({ field: '', op: 'CONTAINS', value: '' })
const inner = ref(props.modelValue.length ? props.modelValue.map(c => ({ ...c })) : [blank()])

watch(() => props.modelValue, v => {
  if (v === inner.value) return
  inner.value = v && v.length ? v.map(c => ({ ...c })) : [blank()]
})
watch(inner, v => emit('update:modelValue', v), { deep: true })

const typeOf = c => (props.columns.find(x => x.code === c.field)?.dataType || '').toUpperCase()
const isDate = c => typeOf(c).includes('DATE')
const isNumber = c => /DECIMAL|NUMBER|INT|NUMERIC|DOUBLE|FLOAT/.test(typeOf(c))
const needValue = c => c.op !== 'EMPTY' && c.op !== 'NEMPTY'
function onFieldChange(c) {
  c.op = isNumber(c) || isDate(c) ? 'EQ' : 'CONTAINS'
  c.value = ''
}
function add() { inner.value.push(blank()) }
function remove(i) {
  inner.value.splice(i, 1)
  if (!inner.value.length) inner.value.push(blank())
}
</script>

<style scoped>
.filter-conditions { display: flex; flex-direction: column; align-items: flex-start; gap: 6px; }
.condition-row { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.no-value { font-size: 12px; color: var(--wb-ink-3); width: 160px; }
.add-btn { padding: 0; }
</style>
