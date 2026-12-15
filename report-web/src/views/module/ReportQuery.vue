<template>
  <div>
    <el-card>
      <template #header><span style="font-size:16px;font-weight:600">报表查询</span></template>
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="报表名称">
          <el-select v-model="query.modelId" filterable placeholder="选择报表" style="width:230px" @change="onModelChange">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="期数">
          <el-date-picker v-model="periodRange" type="daterange" value-format="YYYYMMDD"
            start-placeholder="开始" end-placeholder="结束" style="width:250px" @change="reload" />
        </el-form-item>
        <el-form-item label="机构">
          <el-tree-select v-model="query.orgName" :data="orgTree" node-key="orgName"
            :props="{ label: 'orgName', children: 'children', value: 'orgName' }"
            placeholder="机构" clearable filterable check-strictly check-on-click-node default-expand-all
            style="width:180px" @change="reload" />
        </el-form-item>
        <el-form-item label="筛选条件">
          <FilterConditions v-model="filters" :columns="columns" @submit="reload" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="reload">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert v-if="offline" type="warning" :closable="false" :title="offlineMessage" style="margin-bottom:12px" />

      <el-table :data="rows" border stripe size="small" v-loading="loading" height="calc(100vh - 300px)">
        <el-table-column type="index" label="#" width="50" fixed="left" />
        <el-table-column v-for="c in columns" :key="c.code" :prop="c.code" :label="c.name"
          min-width="140" show-overflow-tooltip />
      </el-table>
      <el-pagination style="margin-top:12px;justify-content:flex-end" background
        layout="total,sizes,prev,pager,next" :total="total" :page-sizes="[20,50,100]"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        @size-change="reload" @current-change="load" />
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import request from '../../utils/request'
import { loadModels as loadModelRows, loadOrgTree } from '../../utils/meta'
import { periodRangeParams } from '../../utils/period'
import FilterConditions from '../../components/FilterConditions.vue'

const route = useRoute()
const moduleId = route.query.moduleId || sessionStorage.getItem('activeModuleId') || ''
const models = ref([]), columns = ref([]), rows = ref([]), total = ref(0), orgTree = ref([])
const loading = ref(false), offline = ref(false), offlineMessage = ref('')
const periodRange = ref([])
const filters = ref([{ field: '', op: 'CONTAINS', value: '' }])
const query = reactive({ moduleId, modelId: '', periodStart: '', periodEnd: '', orgName: '', pageNum: 1, pageSize: 20 })
const validFilters = () => filters.value.filter(c => c.field && (['EMPTY', 'NEMPTY'].includes(c.op) || String(c.value ?? '').trim() !== ''))

async function loadOrgs() {
  try { orgTree.value = (await loadOrgTree()) || [] }
  catch { orgTree.value = [] }
}
async function loadBase() {
  loadOrgs()
  if (!moduleId) return
  const [all, permitted] = await Promise.all([
    loadModelRows({ parentField: 'moduleId', parentValue: moduleId }),
    request.get('/system/model-permission/my-models', { params: { action: 'QUERY' } })
  ])
  const ids = new Set(permitted.data || [])
  models.value = (all || []).filter(m => m.status === 1 && ids.has(m.id))
  if (models.value.length) { query.modelId = models.value[0].id; await load() }
}
async function load() {
  if (!query.modelId) return
  Object.assign(query, periodRangeParams(periodRange.value))
  loading.value = true
  try {
    const res = await request.post('/report/data/query', { ...query, filters: validFilters() })
    const d = res.data || {}
    columns.value = d.columns || []
    rows.value = d.rows || []
    total.value = d.total || 0
    offline.value = !!d.offline
    offlineMessage.value = d.message || ''
  } finally { loading.value = false }
}
function reload() { query.pageNum = 1; load() }
function onModelChange() {
  filters.value = [{ field: '', op: 'CONTAINS', value: '' }]
  reload()
}
function reset() {
  query.modelId = models.value[0]?.id || ''
  query.orgName = ''
  filters.value = [{ field: '', op: 'CONTAINS', value: '' }]
  periodRange.value = []
  reload()
}
onMounted(loadBase)
</script>
