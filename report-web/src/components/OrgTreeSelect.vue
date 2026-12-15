<template>
  <el-tree-select
    v-model="inner"
    :data="tree"
    node-key="orgName"
    :props="{ label: 'orgName', children: 'children', value: 'orgName' }"
    clearable filterable check-strictly check-on-click-node default-expand-all
    v-bind="$attrs"
    @change="val => emit('change', val)"
  />
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { loadOrgTree } from '../utils/meta'

// 筛选栏机构树：节点值统一取 orgName。数据由组件内部自治加载，
// loadOrgTree 自带 60s 缓存与请求去重，多实例不会重复请求。
const props = defineProps({
  modelValue: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue', 'change'])

const tree = ref([])
const inner = computed({
  get: () => props.modelValue,
  set: v => emit('update:modelValue', v)
})

onMounted(async () => {
  try { tree.value = (await loadOrgTree()) || [] }
  catch { tree.value = [] }
})
</script>
