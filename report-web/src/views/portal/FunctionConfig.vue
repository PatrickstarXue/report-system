<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">模块功能搭配</span>
          <el-button type="primary" @click="load">刷新</el-button>
        </div>
      </template>
      <el-table :data="modules" border stripe v-loading="loading">
        <el-table-column prop="moduleName" label="报送模块" min-width="220" />
        <el-table-column prop="moduleCode" label="模块编码" min-width="180" />
        <el-table-column label="启用功能" min-width="520">
          <template #default="{ row }">
            <el-checkbox-group v-model="selected[row.moduleId]">
              <el-checkbox v-for="f in allFunctions" :key="f.funcId" :label="f.funcId" style="margin-right:12px">
                {{ f.funcName }}
              </el-checkbox>
            </el-checkbox-group>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="save(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../../utils/request'

const loading = ref(false), modules = ref([]), allFunctions = ref([]), selected = reactive({})

async function load() {
  loading.value = true
  try {
    const res = await request.get('/portal/module-functions')
    modules.value = res.data || []
    const map = {}
    const funcs = {}
    for (const m of modules.value) {
      selected[m.moduleId] = (m.functions || []).filter(f => f.enabled === 1).map(f => f.funcId)
      for (const f of (m.functions || [])) funcs[f.funcId] = f
    }
    allFunctions.value = Object.values(funcs).sort((a, b) => (a.sortNo || 0) - (b.sortNo || 0))
  } finally { loading.value = false }
}

async function save(row) {
  await request.put('/portal/module-functions', { moduleId: row.moduleId, funcIds: selected[row.moduleId] || [] })
  ElMessage.success('已保存：' + row.moduleName)
  await load()
}
onMounted(load)
</script>
