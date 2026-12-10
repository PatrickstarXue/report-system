<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">{{ module.moduleName || '模块工作区' }}</span>
          <el-tag v-if="cycleLabel" size="small" :type="cycleTagType(cycleLabel)">{{ cycleLabel }}</el-tag>
          <el-button @click="$router.push('/welcome')">返回首页</el-button>
        </div>
      </template>
      <el-descriptions :column="3" border size="small" v-if="module.moduleId">
        <el-descriptions-item label="模块编码">{{ module.moduleCode }}</el-descriptions-item>
        <el-descriptions-item label="报送周期">{{ module.reportCycle || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ module.status === 1 ? '启用' : '停用' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-row :gutter="16" style="margin-top:16px">
      <el-col v-for="f in grouped" :key="f.category" :span="6">
        <el-card shadow="never">
          <template #header><span>{{ categoryLabel(f.category) }}</span></template>
          <div class="func-list">
            <el-button v-for="item in f.items" :key="item.funcId" class="func" @click="go(item)">{{ item.funcName }}</el-button>
            <el-empty v-if="!f.items.length" description="未配置" :image-size="40" />
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import request from '../../utils/request'

const route = useRoute(), router = useRouter()
const moduleId = route.query.moduleId || ''
const module = ref({})

const cycleLabel = computed(() => ({
  DAILY: '日报', MONTHLY: '月报', QUARTERLY: '季报', YEARLY: '年报'
}[module.value.reportCycle] || '月报'))
function cycleTagType(label) {
  return { '日报': 'primary', '月报': 'success', '季报': 'warning', '年报': 'danger' }[label] || 'info'
}

const grouped = computed(() => {
  const categories = ['COLLECT', 'PROCESS', 'QUERY', 'VALIDATE']
  return categories.map(c => ({
    category: c,
    items: (module.value.functions || []).filter(f => f.category === c)
  }))
})
const categoryLabel = c => ({ COLLECT: '数据采集', PROCESS: '数据处理', QUERY: '数据查询', VALIDATE: '校验处理' }[c] || c)

async function load() {
  if (!moduleId) return
  module.value = (await request.get(`/portal/module/id/${moduleId}/workbench`)).data || {}
}
function go(item) {
  if (!item.path) return
  const path = item.path.replace('{moduleId}', moduleId).replace('{moduleCode}', module.value.moduleCode || '')
  router.push(path)
}
onMounted(load)
</script>

<style scoped>
.func-list { display: flex; flex-direction: column; gap: 8px; }
.func { margin: 0; }
</style>
