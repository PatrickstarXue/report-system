<template>
  <div class="initial-page">
    <el-card>
      <div class="filter-bar">
        <el-select v-model="filters.modelId" placeholder="报表名称" clearable filterable size="small" style="width:230px" @change="onModelChange">
          <el-option v-for="m in modelOptions" :key="m.id" :label="m.modelName" :value="m.id" />
        </el-select>
        <el-date-picker v-model="filters.period" type="date" size="small" value-format="YYYYMMDD"
          format="YYYY-MM-DD" placeholder="期数" style="width:160px" />
        <el-select v-model="filters.orgName" placeholder="机构" clearable filterable size="small" style="width:170px">
          <el-option v-for="o in orgOptions" :key="o.id" :label="o.orgName" :value="o.orgName" />
        </el-select>
        <FilterConditions v-model="conditions" :columns="columns" @submit="search" />
        <el-button size="small" type="primary" @click="search">查询</el-button>
        <el-button size="small" type="warning" :disabled="!filters.modelId || !filters.period" @click="openCompare">对比</el-button>
        <div class="spacer" />
        <el-tag size="small" type="info">共 {{ total }} 行</el-tag>
      </div>

      <el-table :data="rows" border stripe size="small" v-loading="loading">
        <el-table-column type="index" label="#" width="52" align="center" :index="indexMethod" />
        <el-table-column v-for="c in columns" :key="c.code" :prop="c.code" :label="c.name || c.code"
          min-width="140" show-overflow-tooltip />
      </el-table>
      <el-empty v-if="!loading && !rows.length && !offline" description="无数据" :image-size="70" />
      <el-alert v-if="offline" type="warning" :closable="false" show-icon :title="message" />

      <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        :page-sizes="[20, 50, 100]" @current-change="load" @size-change="onSizeChange" />
    </el-card>

    <el-dialog v-model="compareDialog" title="初始数据与报送数据差异" width="900px">
      <el-table :data="compare.rows || []" border size="small" v-loading="comparing" max-height="55vh">
        <el-table-column label="差异类型" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.type === 'MODIFIED' ? 'warning' : row.type === 'ADDED' ? 'success' : 'danger'">
              {{ typeName(row.type) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="label" label="数据行" min-width="180" show-overflow-tooltip />
        <el-table-column label="字段差异" min-width="420">
          <template #default="{ row }">
            <div v-for="f in row.fields" :key="f.code" class="diff-line">
              {{ f.name || f.code }}：<span class="old">{{ fmt(f.initialValue) }}</span>
              <span class="arrow">→</span><span class="new">{{ fmt(f.reportValue) }}</span>
            </div>
            <span v-if="!row.fields.length" class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!comparing && !(compare.rows || []).length" description="无差异" :image-size="70" />
      <template #footer>
        <el-tag size="small" type="info">初始 {{ compare.initialCount || 0 }} 行 / 报送 {{ compare.reportCount || 0 }} 行</el-tag>
        <el-button @click="compareDialog = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../../utils/request'
import FilterConditions from '../../components/FilterConditions.vue'

const route = useRoute()
const moduleId = route.query.moduleId || ''

const filters = reactive({ modelId: '', period: '', orgName: '' })
const conditions = ref([{ field: '', op: 'CONTAINS', value: '' }])
const validFilters = () => conditions.value.filter(c => c.field && (['EMPTY', 'NEMPTY'].includes(c.op) || String(c.value ?? '').trim() !== ''))
const query = reactive({ pageNum: 1, pageSize: 20 })
const modelOptions = ref([])
const orgOptions = ref([])
const columns = ref([])
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const offline = ref(false)
const message = ref('')

const compareDialog = ref(false)
const comparing = ref(false)
const compare = ref({})

const indexMethod = i => (query.pageNum - 1) * query.pageSize + i + 1
const typeName = t => ({ MODIFIED: '已修改', ADDED: '报送新增', DELETED: '报送删除' }[t] || t)
const fmt = v => (v === null || v === undefined || v === '' ? '空' : String(v))
const params = () => ({
  modelId: filters.modelId, period: filters.period, orgName: filters.orgName || undefined,
  pageNum: query.pageNum, pageSize: query.pageSize
})

async function load() {
  if (!filters.modelId || !filters.period) {
    rows.value = []; total.value = 0; columns.value = []
    return
  }
  loading.value = true
  try {
    const res = await request.post('/report/data/initial-view', { ...params(), filters: validFilters() })
    const d = res.data || {}
    columns.value = d.columns || []
    rows.value = d.rows || []
    total.value = d.total || 0
    offline.value = !!d.offline
    message.value = d.message || ''
  } catch {
    rows.value = []; total.value = 0
  } finally { loading.value = false }
}

function search() { query.pageNum = 1; load() }
function onModelChange() {
  conditions.value = [{ field: '', op: 'CONTAINS', value: '' }]
  search()
}
function onSizeChange() { query.pageNum = 1; load() }

async function openCompare() {
  compareDialog.value = true
  compare.value = {}
  comparing.value = true
  try {
    const res = await request.get('/report/data/initial-compare', { params: params() })
    compare.value = res.data || {}
    if (compare.value.offline) ElMessage.warning(compare.value.message || '对比失败')
  } catch {
    ElMessage.error('对比失败')
  } finally { comparing.value = false }
}

async function loadModels() {
  try {
    const p = moduleId ? { parentField: 'moduleId', parentValue: moduleId } : {}
    const list = (await request.get('/meta/model/list', { params: p })).data || []
    modelOptions.value = list.filter(m => m.status === 1 && m.dataLayer === 'GBASE')
  } catch { modelOptions.value = [] }
}

async function loadOrgs() {
  try {
    const tree = (await request.get('/system/org/tree')).data || []
    const flat = []
    const walk = nodes => (nodes || []).forEach(n => { flat.push({ id: n.id, orgName: n.orgName }); walk(n.children) })
    walk(tree)
    orgOptions.value = flat
  } catch { orgOptions.value = [] }
}

onMounted(() => { loadModels(); loadOrgs() })
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; flex-wrap: wrap; }
.spacer { flex: 1; }
.pager { margin-top: 12px; justify-content: flex-end; }
.diff-line { line-height: 1.8; }
.old { color: var(--wb-ink-3); }
.new { color: var(--wb-danger); }
.arrow { color: var(--wb-ink-4); margin: 0 6px; }
.muted { color: var(--wb-ink-4); }
</style>
