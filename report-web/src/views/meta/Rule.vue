<template>
  <div>
    <MetaItemPage
      title="校验规则" api="/meta/rule"
      parent-field="moduleId" parent-label="模块" :parent-options="modules"
      :columns="cols" :fields="fields"
    />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import MetaItemPage from './MetaItemPage.vue'
import { loadModuleOptions, loadModelOptions } from '../../utils/meta'

const modules = ref([])
const models = ref([])
const cols = [
  { prop: 'moduleId', label: '模块ID', width: 180 },
  { prop: 'ruleCode', label: '规则编码', width: 140 },
  { prop: 'ruleName', label: '规则名称', width: 160 },
  { prop: 'ruleLevel', label: '级别', width: 100 },
  { prop: 'targetField', label: '目标字段', width: 130 },
  { prop: 'errorLevel', label: '错误级别', width: 100 },
  { prop: 'priority', label: '优先级', width: 80 }
]
const fields = [
  { prop: 'moduleId', label: '所属模块', type: 'select' },
  { prop: 'modelId', label: '数据模型', type: 'select' },
  { prop: 'ruleCode', label: '规则编码' },
  { prop: 'ruleName', label: '规则名称' },
  { prop: 'ruleLevel', label: '校验级别', type: 'select', options: [{ label: '字段级', value: 'FIELD' }, { label: '行级', value: 'ROW' }, { label: '表间', value: 'TABLE' }, { label: '跨期', value: 'PERIOD' }, { label: '跨模块（预留）', value: 'MODULE' }] },
  { prop: 'targetField', label: '目标字段' },
  { prop: 'expression', label: '规则表达式', type: 'textarea' },
  { prop: 'errorMessage', label: '错误提示' },
  { prop: 'errorLevel', label: '错误级别', type: 'select', options: [{ label: '错误', value: 'ERROR' }, { label: '警告', value: 'WARN' }, { label: '提示', value: 'INFO' }] },
  { prop: 'priority', label: '优先级', type: 'number' },
  { prop: 'remark', label: '修改建议', type: 'textarea' },
  { prop: 'version', label: '版本' },
  { prop: 'status', label: '状态', type: 'switch' }
]
onMounted(async () => {
  modules.value = await loadModuleOptions()
  models.value = await loadModelOptions()
})
</script>
