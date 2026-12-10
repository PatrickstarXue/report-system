<template>
  <MetaItemPage
    title="报文模板" api="/meta/template"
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
  { prop: 'templateCode', label: '模板编码', width: 150 },
  { prop: 'templateName', label: '模板名称', width: 170 },
  { prop: 'fileFormat', label: '格式', width: 100 },
  { prop: 'namingRule', label: '命名规则', width: 170 },
  { prop: 'version', label: '版本', width: 80 }
]
const fields = [
  { prop: 'moduleId', label: '所属模块', type: 'select' },
  { prop: 'templateCode', label: '模板编码' },
  { prop: 'templateName', label: '模板名称' },
  { prop: 'fileFormat', label: '文件格式', type: 'select', options: [{ label: 'XML', value: 'XML' }, { label: 'CSV', value: 'CSV' }, { label: 'Excel', value: 'EXCEL' }, { label: 'TXT', value: 'TXT' }] },
  { prop: 'fieldMapping', label: '字段映射', type: 'textarea' },
  { prop: 'namingRule', label: '命名规则' },
  { prop: 'packMethod', label: '打包方式' },
  { prop: 'protocolConfig', label: '接口配置', type: 'textarea' },
  { prop: 'version', label: '版本' },
  { prop: 'status', label: '状态', type: 'switch' },
  { prop: 'remark', label: '备注', type: 'textarea' }
]
onMounted(async () => { modules.value = await loadModuleOptions() })
</script>
