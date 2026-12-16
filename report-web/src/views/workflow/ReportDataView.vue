<template>
  <div class="data-page">
    <div class="page-head">
      <div class="head-left">
        <el-button link type="primary" @click="goBack">
          <el-icon><ArrowLeft /></el-icon>返回
        </el-button>
        <span class="title">{{ title || '报表数据' }}</span>
        <el-tag v-if="period" size="small" type="info">期数 {{ period }}</el-tag>
        <el-tag v-if="orgName" size="small" type="info">{{ orgName }}</el-tag>
        <el-tag v-if="dataDate" size="small" type="info">数据日期 {{ dataDate }}</el-tag>
        <el-tag size="small" type="success">共 {{ total }} 行</el-tag>
      </div>
      <div class="head-right">
        <el-button v-if="!editing" size="small" @click="load">刷新</el-button>
        <el-button v-if="!editing" size="small" type="primary" :disabled="!total" @click="exportExcel">导出 Excel</el-button>
        <el-button v-if="!editing && canEdit && !offline" size="small" type="danger" :loading="resetting" @click="resetInitial">初始化</el-button>
        <el-button v-if="!editing && canEdit && !offline" size="small" type="primary" @click="openAdd">新增</el-button>
        <el-button v-if="!editing" size="small" type="warning" :disabled="!total || !canEdit" @click="startEdit">修改</el-button>
        <template v-else>
          <el-button size="small" type="primary" @click="addBlankRow">新增行</el-button>
          <el-button size="small" @click="cancelEdit">取消</el-button>
          <el-button size="small" type="success" :loading="saving" @click="saveEdit">保存</el-button>
        </template>
      </div>
    </div>

    <div class="filter-bar">
      <FilterConditions v-model="filters" :columns="columns" @submit="search" />
      <el-button size="small" type="primary" @click="search">查询</el-button>
      <el-button size="small" @click="reset">重置</el-button>
      <div class="spacer" />
    </div>

    <el-dialog v-model="addDialog" title="新增单条数据" width="720px" :close-on-click-modal="false">
      <div class="add-form">
        <el-form :model="addForm" label-width="150px" size="small">
          <el-form-item v-for="c in columns" :key="c.code" :label="c.name || c.code">
            <el-date-picker v-if="isDate(c)" v-model="addForm[c.code]" type="date"
              value-format="YYYY-MM-DD" placeholder="选择日期" style="width:100%" />
            <el-input v-else v-model="addForm[c.code]" :type="isNumber(c) ? 'number' : 'text'" clearable />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="addDialog = false">取消</el-button>
        <el-button type="primary" :loading="adding" @click="saveAdd">确定</el-button>
      </template>
    </el-dialog>

    <div class="table-wrap" v-loading="loading">
      <el-alert v-if="offline" type="warning" :closable="false" show-icon
        :title="message || '业务库未连通，暂时无法查看报表数据'" style="margin-bottom:8px" />
      <el-table v-if="!offline" :data="rows" border stripe size="small" height="100%"
        :default-sort="{ prop: '', order: '' }">
        <el-table-column type="index" label="#" width="56" align="center" :index="indexMethod" />
        <el-table-column v-for="c in columns" :key="c.code" :prop="c.code" :label="c.name || c.code"
          min-width="140" show-overflow-tooltip :align="isNumber(c) ? 'right' : 'left'">
          <template #default="{ row }">
            <el-input v-if="editing" v-model="row[c.code]" size="small" :type="isNumber(c) ? 'number' : 'text'" />
            <span v-else>{{ row[c.code] }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="editing" label="操作" width="80" align="center" fixed="right">
          <template #default="{ row, $index }">
            <el-button link type="danger" @click="deleteRow(row, $index)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else :description="message || '业务库未连通'" :image-size="90" />
    </div>

    <div class="pager">
      <el-pagination background layout="total, sizes, prev, pager, next, jumper" :total="total"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        :page-sizes="[20, 50, 100]" @current-change="load" @size-change="onSizeChange" />
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import request from '../../utils/request'
import { notifyTodoChanged } from '../../utils/todoBus'
import FilterConditions from '../../components/FilterConditions.vue'

const route = useRoute()
const router = useRouter()
const modelId = route.query.modelId || ''
const instanceId = route.query.instanceId || ''
const taskId = route.query.taskId || ''
const period = route.query.period || ''
const title = route.query.name || ''
const orgName = route.query.orgName || ''
const moduleId = route.query.moduleId || ''
const backTab = route.query.tab === 'done' ? 'done' : 'todo'
const backStage = route.query.stage === 'REVIEW' ? 'REVIEW' : 'OPERATE'
const readonly = backTab === 'done'

const loading = ref(false)
const rows = ref([])
const columns = ref([])
const total = ref(0)
const dataDate = ref('')
const offline = ref(false)
const message = ref('')
const canEdit = ref(false)
const editing = ref(false)
const saving = ref(false)
const editRows = ref([])
const addDialog = ref(false)
const adding = ref(false)
const resetting = ref(false)
const addForm = reactive({})

const query = reactive({ pageNum: 1, pageSize: 20 })
const filters = ref([{ field: '', op: 'CONTAINS', value: '' }])
const validFilters = () => filters.value.filter(c => c.field && (['EMPTY', 'NEMPTY'].includes(c.op) || String(c.value ?? '').trim() !== ''))

const indexMethod = i => (query.pageNum - 1) * query.pageSize + i + 1
const isNumber = c => {
  const t = (c.dataType || '').toUpperCase()
  return t.includes('DECIMAL') || t.includes('NUMBER') || t.includes('INT') || t.includes('NUMERIC')
}
const isDate = c => (c.dataType || '').toUpperCase() === 'DATE'

function goBack() {
  router.push({ path: '/workflow/task', query: { moduleId, tab: backTab, stage: backStage } })
}

async function load() {
  if (!modelId || !period) { offline.value = true; message.value = '缺少报表或期数参数'; return }
  loading.value = true
  try {
    const res = await request.post('/report/data/todo-view', {
      modelId, period, instanceId,
      pageNum: query.pageNum, pageSize: query.pageSize,
      filters: validFilters()
    })
    const d = res.data || {}
    columns.value = d.columns || []
    rows.value = d.rows || []
    total.value = d.total || 0
    dataDate.value = d.dataDate || ''
    offline.value = !!d.offline
    canEdit.value = !readonly && !!d.canEdit
    message.value = d.message || ''
  } catch (e) {
    offline.value = true
    message.value = '报表数据加载失败'
  } finally { loading.value = false }
}

async function deleteRow(row, index) {
  if (!row._ROW_ID) {
    rows.value.splice(index, 1)
    editRows.value = JSON.parse(JSON.stringify(rows.value))
    return
  }
  await ElMessageBox.confirm('确认删除这一整条记录？删除后不可恢复。', '删除记录', { type: 'warning', confirmButtonText: '删除' })
  try {
    await request.post('/report/data/todo-delete', { modelId, period, rowId: row._ROW_ID })
    rows.value.splice(index, 1)
    editRows.value = JSON.parse(JSON.stringify(rows.value))
    total.value = Math.max(0, total.value - 1)
    ElMessage.success('记录已删除')
    notifyTodoChanged()
  } catch (e) { ElMessage.error('删除失败') }
}

function startEdit() {
  editRows.value = JSON.parse(JSON.stringify(rows.value))
  editing.value = true
}
function cancelEdit() {
  rows.value = editRows.value
  editing.value = false
}
function addBlankRow() {
  const row = { _NEW: true }
  columns.value.forEach(c => { row[c.code] = isNumber(c) || isDate(c) ? null : '' })
  rows.value.push(row)
}

/** 把编辑行转成新增接口需要的字段（数值转换、剔除系统列与标记） */
function newRowPayload(row) {
  const out = {}
  for (const c of columns.value) {
    const value = row[c.code]
    if (isNumber(c)) {
      out[c.code] = value === '' || value === null || value === undefined ? null
        : (Number.isNaN(Number(value)) ? null : Number(value))
    } else {
      out[c.code] = value === undefined || value === null ? '' : value
    }
  }
  return out
}

async function saveEdit() {
  const existing = rows.value.filter(r => r._ROW_ID)
  const fresh = rows.value.filter(r => r._NEW && !r._ROW_ID)
  if (!existing.length && !fresh.length) { ElMessage.warning('没有可保存的数据'); return }
  for (const row of fresh) {
    if (!Object.values(newRowPayload(row)).some(v => v !== null && v !== '')) {
      ElMessage.warning('新增行请至少填写一个字段'); return
    }
  }
  saving.value = true
  let saved = 0, added = 0
  try {
    if (existing.length) {
      const payload = {
        modelId, period,
        rows: existing.map(r => {
          const out = { _ROW_ID: r._ROW_ID }
          for (const c of columns.value) out[c.code] = r[c.code]
          return out
        })
      }
      const res = await request.post('/report/data/todo-save', payload)
      saved = res.data || 0
    }
    for (const row of fresh) {
      await request.post('/report/data/todo-add', { modelId, period, row: newRowPayload(row) })
      added++
    }
    ElMessage.success(`已保存 ${saved} 行${added ? '，新增 ' + added + ' 行' : ''}`)
    editing.value = false
    notifyTodoChanged()
    await load()
    editRows.value = JSON.parse(JSON.stringify(rows.value))
  } catch (e) {
    if (!e?.message) {
      ElMessage.error('保存失败' + (saved || added ? `（此前已保存 ${saved} 行、新增 ${added} 行）` : ''))
    }
  } finally { saving.value = false }
}

function openAdd() {
  Object.keys(addForm).forEach(k => delete addForm[k])
  columns.value.forEach(c => { addForm[c.code] = isDate(c) ? null : '' })
  addDialog.value = true
}
async function saveAdd() {
  const row = {}
  for (const c of columns.value) {
    const value = addForm[c.code]
    if (isNumber(c)) {
      if (value === '' || value === null || value === undefined) row[c.code] = null
      else {
        const n = Number(value)
        row[c.code] = Number.isNaN(n) ? null : n
      }
    } else {
      row[c.code] = value === undefined ? '' : value
    }
  }
  if (!Object.values(row).some(v => v !== null && v !== '')) {
    ElMessage.warning('请至少填写一个字段')
    return
  }
  adding.value = true
  try {
    const res = await request.post('/report/data/todo-add', { modelId, period, row })
    ElMessage.success(`已新增 ${res.data || 1} 行`)
    addDialog.value = false
    query.pageNum = 1
    await load()
  } catch (e) {
    if (!e?.message) ElMessage.error('新增失败')
  } finally {
    adding.value = false
  }
}

async function resetInitial() {
  await ElMessageBox.confirm(
    '此操作将放弃此前页面所有修改，数据将恢复至跑批完成时，请谨慎执行。',
    '初始化报表数据', { type: 'warning', confirmButtonText: '确认初始化', cancelButtonText: '取消' })
  resetting.value = true
  try {
    const res = await request.post('/report/data/initial-reset', { modelId, period })
    ElMessage.success(`已恢复 ${res.data || 0} 行至跑批完成态`)
    query.pageNum = 1
    await load()
  } catch {
    ElMessage.error('初始化失败')
  } finally { resetting.value = false }
}

function search() { query.pageNum = 1; load() }
function reset() {
  filters.value = [{ field: '', op: 'CONTAINS', value: '' }]
  query.pageNum = 1
  load()
}
function onSizeChange() { query.pageNum = 1; load() }

async function exportExcel() {
  if (!taskId) { ElMessage.warning('缺少待办任务，无法导出'); return }
  const res = await request.post('/report/data/export', { taskIds: [taskId] }, { responseType: 'blob' })
  const blob = res.data instanceof Blob ? res.data : new Blob([res.data])
  const name = `${title || '报表数据'}_${period}.xlsx`
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = name
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('已开始下载')
}

onMounted(load)
</script>

<style scoped>
/* 占满左侧菜单以外的整个区域 */
.data-page {
  height: calc(100vh - 60px);
  margin: -16px;
  padding: 10px 14px 8px;
  display: flex;
  flex-direction: column;
  background: var(--wb-surface);
  box-sizing: border-box;
}
.page-head {
  display: flex; align-items: center; justify-content: space-between;
  gap: 10px; padding-bottom: 10px; border-bottom: 1px solid var(--wb-line); flex-wrap: wrap;
}
.head-left { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.title { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.head-right { display: flex; gap: 8px; }
.filter-bar { display: flex; align-items: center; gap: 8px; padding: 10px 0; }
.spacer { flex: 1; }
.hint { color: var(--wb-ink-3); font-size: 12px; }
.table-wrap { flex: 1; min-height: 0; display: flex; flex-direction: column; }
.pager { padding-top: 8px; display: flex; justify-content: flex-end; }
.add-form { max-height: 60vh; overflow: auto; padding-right: 10px; }
</style>
