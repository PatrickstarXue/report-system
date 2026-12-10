<template>
  <MetaItemPage
    title="表单配置" api="/meta/form"
    parent-field="moduleId" parent-label="模块" :parent-options="modules"
    :columns="cols" :fields="fields"
  />
</template>

<script setup>
import { ref, onMounted } from 'vue'
import MetaItemPage from './MetaItemPage.vue'
import { loadModuleOptions } from '../../utils/meta'

const modules = ref([])
const cols = [
  { prop: 'moduleId', label: '模块ID', width: 180 },
  { prop: 'formCode', label: '表单编码', width: 150 },
  { prop: 'fieldCode', label: '字段编码', width: 140 },
  { prop: 'labelText', label: '标签', width: 150 },
  { prop: 'componentType', label: '组件', width: 120 },
  { prop: 'sortNo', label: '排序', width: 70 },
  { prop: 'requiredFlg', label: '必填', width: 70 }
]
const fields = [
  { prop: 'moduleId', label: '所属模块', type: 'select' },
  { prop: 'formCode', label: '表单编码' },
  { prop: 'formType', label: '表单类型' },
  { prop: 'fieldCode', label: '字段编码' },
  { prop: 'labelText', label: '显示标签' },
  { prop: 'componentType', label: '组件类型', type: 'select', options: [{ label: '输入框', value: 'INPUT' }, { label: '下拉框', value: 'SELECT' }, { label: '日期', value: 'DATE' }, { label: '数字', value: 'NUMBER' }, { label: '文本域', value: 'TEXTAREA' }] },
  { prop: 'sortNo', label: '排序', type: 'number' },
  { prop: 'colSpan', label: '跨列', type: 'number' },
  { prop: 'readonlyFlg', label: '只读', type: 'switch' },
  { prop: 'visibleFlg', label: '可见', type: 'switch' },
  { prop: 'requiredFlg', label: '必填', type: 'switch' },
  { prop: 'linkRule', label: '联动规则' },
  { prop: 'optionsJson', label: '选项JSON', type: 'textarea' },
  { prop: 'status', label: '状态', type: 'switch' }
]
onMounted(async () => { modules.value = await loadModuleOptions() })
</script>
