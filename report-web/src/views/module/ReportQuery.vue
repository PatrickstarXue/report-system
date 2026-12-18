<template>
  <div>
    <el-card>
      <template #header><span style="font-size:16px;font-weight:600">报表查询</span></template>
      <el-form class="filter-form" :inline="true" :model="query" size="small">
        <el-form-item label="报表名称">
          <el-select v-model="query.modelId" filterable placeholder="选择报表" style="width:230px" @change="onModelChange">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="期数">
          <PeriodRangePicker v-model="periodRange" start-placeholder="开始" end-placeholder="结束"
            style="width:250px" @change="reload" />
        </el-form-item>
        <el-form-item label="机构">
          <OrgTreeSelect v-model="query.orgName" placeholder="机构" style="width:180px" @change="reload" />
        </el-form-item>
        <el-form-item class="filter-actions">
          <el-button type="primary" :loading="loading" @click="reload">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert v-if="offline" type="warning" :closable="false" :title="offlineMessage" style="margin-bottom:12px" />

      <el-table :data="rows" border stripe size="small" v-loading="loading" max-height="calc(100vh - 320px)">
        <el-table-column type="index" label="#" width="44" fixed="left" />
        <el-table-column v-for="c in columns" :key="c.code" :prop="c.code" :label="c.name"
          min-width="112" show-overflow-tooltip>
          <template #header>
            <div class="col-head">
              <span class="col-title">{{ c.name }}</span>
              <el-popover placement="bottom-start" :width="240" trigger="click" @show="openColumn(c)">
                <template #reference>
                  <span class="col-filter-btn" :class="{ active: columnActive(c.code) }" title="筛选 / 排序">
                    <el-icon :size="13"><Filter /></el-icon>
                  </span>
                </template>
                <div class="col-panel">
                  <div class="panel-label">排序</div>
                  <el-radio-group :model-value="sort.field === c.code ? sort.order : ''" size="small"
                    @change="v => changeSort(c.code, v)">
                    <el-radio-button value="">不排序</el-radio-button>
                    <el-radio-button value="ASC">升序</el-radio-button>
                    <el-radio-button value="DESC">降序</el-radio-button>
                  </el-radio-group>
                  <div class="panel-label" style="margin-top:10px">按值筛选</div>
                  <el-input v-model="drafts[c.code]" size="small" clearable placeholder="输入关键字"
                    @keyup.enter="applyColumnFilter(c.code)" @clear="onColumnClear(c.code)" />
                  <div class="panel-actions">
                    <el-button size="small" @click="clearColumn(c.code)">清除</el-button>
                    <el-button size="small" type="primary" @click="applyColumnFilter(c.code)">筛选</el-button>
                  </div>
                </div>
              </el-popover>
            </div>
          </template>
        </el-table-column>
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
import { loadModels as loadModelRows } from '../../utils/meta'
import { periodRangeParams } from '../../utils/period'
import OrgTreeSelect from '../../components/OrgTreeSelect.vue'
import PeriodRangePicker from '../../components/PeriodRangePicker.vue'

const route = useRoute()
const moduleId = route.query.moduleId || sessionStorage.getItem('activeModuleId') || ''
const models = ref([]), columns = ref([]), rows = ref([]), total = ref(0)
const loading = ref(false), offline = ref(false), offlineMessage = ref('')
const periodRange = ref([])
/** 列筛选：字段编码 -> 已应用的关键字 */
const colFilters = reactive({})
/** 弹层内正在输入的关键字草稿 */
const drafts = reactive({})
/** 全局排序（单列） */
const sort = reactive({ field: '', order: '' })
const query = reactive({ moduleId, modelId: '', periodStart: '', periodEnd: '', orgName: '', pageNum: 1, pageSize: 20 })

async function loadBase() {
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
    const filters = Object.keys(colFilters).map(field => ({ field, op: 'CONTAINS', value: colFilters[field] }))
    const res = await request.post('/report/data/query', {
      ...query,
      filters,
      orderField: sort.field,
      orderDir: sort.order
    })
    const d = res.data || {}
    columns.value = d.columns || []
    rows.value = d.rows || []
    total.value = d.total || 0
    offline.value = !!d.offline
    offlineMessage.value = d.message || ''
  } finally { loading.value = false }
}
function reload() { query.pageNum = 1; load() }
function clearLocalState() {
  Object.keys(colFilters).forEach(k => delete colFilters[k])
  Object.keys(drafts).forEach(k => delete drafts[k])
  sort.field = ''
  sort.order = ''
}
function onModelChange() {
  clearLocalState()
  reload()
}
function reset() {
  query.modelId = models.value[0]?.id || ''
  query.orgName = ''
  periodRange.value = []
  clearLocalState()
  reload()
}

function openColumn(c) {
  drafts[c.code] = colFilters[c.code] || ''
}
function columnActive(code) {
  return !!colFilters[code] || sort.field === code
}
function applyColumnFilter(code) {
  const kw = String(drafts[code] ?? '').trim()
  if (kw) colFilters[code] = kw
  else delete colFilters[code]
  reload()
}
function onColumnClear(code) {
  drafts[code] = ''
  if (colFilters[code]) {
    delete colFilters[code]
    reload()
  }
}
function changeSort(code, val) {
  const prevField = sort.field, prevOrder = sort.order
  if (!val) {
    if (sort.field === code) { sort.field = ''; sort.order = '' }
  } else {
    sort.field = code
    sort.order = val
  }
  if (prevField === sort.field && prevOrder === sort.order) return
  reload()
}
function clearColumn(code) {
  drafts[code] = ''
  delete colFilters[code]
  if (sort.field === code) { sort.field = ''; sort.order = '' }
  reload()
}
onMounted(loadBase)
</script>

<style scoped>
.filter-form { display: flex; flex-wrap: wrap; }
.filter-form :deep(.filter-actions) { margin-left: auto; margin-right: 0; }
.col-head { display: flex; align-items: center; gap: 4px; min-width: 0; }
.col-title { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.col-filter-btn { display: inline-flex; align-items: center; justify-content: center; width: 20px; height: 20px; flex: none; border-radius: 4px; color: var(--wb-ink-3, #909399); cursor: pointer; transition: background-color .15s, color .15s; }
.col-filter-btn:hover { background: rgba(64, 158, 255, .12); color: #409eff; }
.col-filter-btn.active { background: rgba(64, 158, 255, .16); color: #409eff; }
.panel-label { font-size: 12px; color: var(--wb-ink-3, #909399); margin-bottom: 6px; }
.panel-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 10px; }
</style>
