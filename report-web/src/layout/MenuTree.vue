<template>
  <template v-for="node in nodes" :key="node.id || node.path || node.code">
    <el-sub-menu v-if="node.children && node.children.length" :index="node.path || node.code">
      <template #title>
        <el-icon v-if="node.icon"><component :is="iconOf(node.icon)" /></el-icon>
        <span>{{ node.name }}</span>
      </template>
      <MenuTree :nodes="node.children" />
    </el-sub-menu>
    <el-menu-item v-else :index="node.path || '/welcome'">
      <el-icon v-if="node.icon"><component :is="iconOf(node.icon)" /></el-icon>
      <span>{{ node.name }}</span>
    </el-menu-item>
  </template>
</template>

<script setup>
defineProps({ nodes: { type: Array, default: () => [] } })

const iconMap = {
  compass: 'Compass', setting: 'Setting', system: 'Setting', files: 'Files',
  document: 'Document', edit: 'Edit', bell: 'Bell', 'circle-check': 'CircleCheck',
  refresh: 'Refresh', search: 'Search', warning: 'Warning', 'data-line': 'DataLine',
  grid: 'Grid', 'office-building': 'OfficeBuilding', user: 'User',
  'user-settings': 'UserFilled', lock: 'Lock', collection: 'Collection'
}
const iconOf = name => iconMap[name] || 'Document'
</script>
