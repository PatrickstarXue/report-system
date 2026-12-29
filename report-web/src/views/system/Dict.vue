<template>
  <div>
    <el-tabs v-model="tab" type="card">
      <!-- ① 报表字典 -->
      <el-tab-pane label="报表字典" name="report">
        <el-card>
          <div class="toolbar">
            <el-input v-model="report.keyword" placeholder="模块代码/表名/字段名" size="small" clearable style="width:240px" @keyup.enter="loadReport(1)" />
            <el-button size="small" @click="loadReport(1)">查询</el-button>
            <el-button size="small" type="primary" :loading="report.syncing" @click="syncReport">同步元数据</el-button>
            <el-button size="small" :loading="report.exporting" @click="exportReport">导出Excel</el-button>
            <span v-if="report.last.syncTime" class="meta">最近同步 {{ report.last.syncTime }} · {{ report.last.rowCount }} 行</span>
          </div>
          <el-table :data="report.rows" border stripe size="small" v-loading="report.loading" height="560">
            <el-table-column v-for="c in reportCols" :key="c.prop" :prop="c.prop" :label="c.label"
              :width="c.width" :min-width="c.minWidth" :align="c.align || 'left'" :header-align="c.align || 'left'" show-overflow-tooltip>
              <template #header>
                <ColFilter :sort-order="rptSort.field === c.prop ? rptSort.order : ''"
                  :filtered="!!rptFilters[c.prop]" :selected="rptFilters[c.prop]"
                  :load-values="() => loadColValues('report', c.prop)"
                  @sort="o => changeSort('report', c.prop, o)"
                  @filter="v => changeFilter('report', c.prop, v)"
                  @reset="resetColumn('report', c.prop)">
                  <span>{{ c.label }}</span>
                </ColFilter>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination style="margin-top:12px;justify-content:flex-end" layout="total,prev,pager,next" :total="report.total"
            v-model:current-page="report.pageNum" v-model:page-size="report.pageSize" @current-change="loadReport()" />
        </el-card>
      </el-tab-pane>

      <!-- ② 映射字典 -->
      <el-tab-pane label="映射字典" name="mapping">
        <el-card>
          <div class="toolbar">
            <el-input v-model="map.keyword" placeholder="目标表/字段/码值" size="small" clearable style="width:220px" @keyup.enter="loadMap(1)" />
            <el-input v-model="map.tagSysId" placeholder="目标系统" size="small" clearable style="width:130px" @keyup.enter="loadMap(1)" />
            <el-input v-model="map.codeType" placeholder="码值类型" size="small" clearable style="width:150px" @keyup.enter="loadMap(1)" />
            <el-button size="small" @click="loadMap(1)">查询</el-button>
            <el-button size="small" type="primary" @click="openMap()">新增</el-button>
          </div>
          <el-table :data="map.rows" border stripe size="small" v-loading="map.loading" height="560">
            <el-table-column v-for="c in mappingCols" :key="c.prop" :prop="c.prop" :label="c.label"
              :width="c.width" show-overflow-tooltip>
              <template #header>
                <ColFilter :sort-order="mapSort.field === c.prop ? mapSort.order : ''"
                  :filtered="!!mapFilters[c.prop]" :selected="mapFilters[c.prop]"
                  :load-values="() => loadColValues('mapping', c.prop)"
                  @sort="o => changeSort('mapping', c.prop, o)"
                  @filter="v => changeFilter('mapping', c.prop, v)"
                  @reset="resetColumn('mapping', c.prop)">
                  <span>{{ c.label }}</span>
                </ColFilter>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click="openMap(row)">编辑</el-button>
                <el-button link type="danger" @click="removeMap(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination style="margin-top:12px;justify-content:flex-end" layout="total,prev,pager,next" :total="map.total"
            v-model:current-page="map.pageNum" v-model:page-size="map.pageSize" @current-change="loadMap()" />
        </el-card>
      </el-tab-pane>

      <!-- ③ 上游系统字典 -->
      <el-tab-pane label="上游系统字典" name="upstream">
        <el-card>
          <div class="up-toolbar">
            <el-upload :auto-upload="false" :limit="1" :on-change="onUpChange" :show-file-list="false" accept=".xls,.xlsx,.zip">
              <el-button size="small" type="primary">选择 xls / zip</el-button>
            </el-upload>
            <el-input v-if="upFile && !isZip" v-model="up.newSysName" placeholder="上游系统名" size="small" style="width:160px" />
            <el-button size="small" type="primary" :loading="up.uploading" :disabled="!upFile" @click="doUpload">上传</el-button>
            <span class="up-divider" />
            <el-select v-model="up.fileId" filterable placeholder="选择上游系统 / 文件" size="small" style="width:340px" @change="selectFileById" :disabled="!up.allFiles.length">
              <el-option v-for="f in up.allFiles" :key="f.id" :label="f.sysName + ' · ' + f.fileName" :value="f.id">
                <span>{{ f.sysName }}</span><span class="opt-sep"> · </span><span class="opt-file">{{ f.fileName }}</span>
              </el-option>
            </el-select>
            <el-button size="small" type="danger" plain :disabled="!up.fileId" @click="removeCurrent">删除</el-button>
            <span v-if="upFile" class="meta">{{ upFile.name }}</span>
            <span v-if="up.error" class="upload-error">{{ up.error }}</span>
          </div>
          <div v-if="!up.fileId" class="empty-hint">请选择文件查看 Excel 内容，或上传 xls / zip</div>
          <template v-else>
            <el-tabs v-model="up.sheet" type="card" class="sheet-tabs" @tab-change="loadRows">
              <el-tab-pane v-for="s in up.sheets" :key="s.sheetName" :label="s.sheetName + ' (' + s.rowCount + ')'" :name="s.sheetName" />
            </el-tabs>
            <el-table :data="displayRows" border stripe size="small" height="600" v-loading="up.loading">
              <el-table-column prop="rowNo" label="#" width="56" align="right" />
              <el-table-column v-for="col in upMaxCols" :key="col" min-width="130" show-overflow-tooltip>
                <template #header>
                  <ColFilter :sort-order="colView.sortCol === col ? colView.sortOrder : ''"
                    :filtered="!!colView.filters[col]" :selected="colView.filters[col]"
                    :load-values="() => colValues(col)"
                    @sort="o => setColSort(col, o)"
                    @filter="v => setColFilter(col, v)"
                    @reset="resetCol(col)">
                    <span>{{ excelCol(col) }}</span>
                  </ColFilter>
                </template>
                <template #default="{ row }">{{ cellText(row, col) }}</template>
              </el-table-column>
            </el-table>
          </template>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="map.dialog" :title="map.form.id ? '编辑映射' : '新增映射'" width="860px">
      <el-form :model="map.form" label-width="130px" size="small">
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="目标表码值"><el-input v-model="map.form.target_code_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="目标表码值名称"><el-input v-model="map.form.target_code_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="目标表名"><el-input v-model="map.form.tag_code_from_tab" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="目标表中文名"><el-input v-model="map.form.tag_code_tab_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="目标表字段名"><el-input v-model="map.form.tag_code_column" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="目标字段中文名"><el-input v-model="map.form.tag_code_column_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="目标表所属系统"><el-input v-model="map.form.tag_sys_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="码值类型"><el-input v-model="map.form.tag_code_type_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="集市标准码值"><el-input v-model="map.form.ds_code_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="集市码值名称"><el-input v-model="map.form.ds_code_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="集市表名"><el-input v-model="map.form.ds_code_from_tab" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="集市码值类型代码"><el-input v-model="map.form.ds_code_type_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="集市码值类型名称"><el-input v-model="map.form.ds_code_type_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="集市上级码值"><el-input v-model="map.form.ds_parent_code_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源码值"><el-input v-model="map.form.src_code_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源码值名称"><el-input v-model="map.form.src_code_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源表名"><el-input v-model="map.form.src_code_from_tab" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源码值类型代码"><el-input v-model="map.form.src_code_type_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源类型名称"><el-input v-model="map.form.src_code_type_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源系统名称"><el-input v-model="map.form.src_sys_id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="贴源上级码值"><el-input v-model="map.form.src_parent_code_id" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer><el-button @click="map.dialog=false">取消</el-button><el-button type="primary" :loading="map.saving" @click="saveMap">确定</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import ColFilter from '../../components/ColFilter.vue'

const tab = ref('report')
const reportCols = [
  { prop: 'MODULE_CODE', label: '模块代码', width: 130 },
  { prop: 'TABLE_NAME_EN', label: '业务模块表英文名', width: 180 },
  { prop: 'TABLE_NAME_CN', label: '表中文名', minWidth: 160 },
  { prop: 'FIELD_SEQ', label: '字段序号', width: 100, align: 'right' },
  { prop: 'FIELD_NAME_EN', label: '字段英文名', width: 160 },
  { prop: 'FIELD_NAME_CN', label: '字段中文名', minWidth: 150 },
  { prop: 'FIELD_TYPE', label: '字段类型', width: 140 },
  { prop: 'PRIMARY_KEY_FLG', label: '主键', width: 80, align: 'center' },
  { prop: 'NULLABLE_FLG', label: '允许空值', width: 104, align: 'center' }
]
const mappingCols = [
  { prop: 'target_code_id', label: '目标表码值', width: 240 },
  { prop: 'target_code_name', label: '目标表码值名称', width: 240 },
  { prop: 'tag_code_from_tab', label: '目标表名', width: 140 },
  { prop: 'tag_code_tab_name', label: '目标表中文名', width: 150 },
  { prop: 'tag_code_column', label: '目标表字段名', width: 150 },
  { prop: 'tag_code_column_name', label: '目标字段中文名', width: 150 },
  { prop: 'tag_sys_id', label: '所属系统', width: 116 },
  { prop: 'tag_code_type_id', label: '码值类型', width: 142 },
  { prop: 'ds_code_id', label: '集市标准码值', width: 130 },
  { prop: 'ds_code_name', label: '集市码值名称', width: 168 },
  { prop: 'ds_code_from_tab', label: '集市表名', width: 130 },
  { prop: 'ds_code_type_id', label: '集市码值类型', width: 146 },
  { prop: 'ds_code_type_name', label: '集市码值类型名称', width: 174 },
  { prop: 'ds_parent_code_id', label: '集市上级码值', width: 142 },
  { prop: 'src_code_id', label: '贴源码值', width: 280 },
  { prop: 'src_code_name', label: '贴源码值名称', width: 280 },
  { prop: 'src_code_from_tab', label: '贴源表名', width: 130 },
  { prop: 'src_code_type_id', label: '贴源码值类型', width: 146 },
  { prop: 'src_code_type_name', label: '贴源类型名称', width: 150 },
  { prop: 'src_sys_id', label: '贴源系统', width: 116 },
  { prop: 'src_parent_code_id', label: '贴源上级码值', width: 142 }
]
const rptSort = reactive({ field: '', order: '' })
const rptFilters = reactive({})
const mapSort = reactive({ field: '', order: '' })
const mapFilters = reactive({})

function colFilterParam(filters) {
  const active = Object.keys(filters).map(field => ({ field, values: filters[field] }))
  return active.length ? JSON.stringify(active) : undefined
}
async function loadColValues(kind, field) {
  if (kind === 'report') {
    const res = await request.get('/system/dict-data/report/column-values', {
      params: { field, keyword: report.keyword || undefined }
    })
    return res.data || []
  }
  const res = await request.get('/system/dict-data/mapping/column-values', {
    params: { field, keyword: map.keyword || undefined, tagSysId: map.tagSysId || undefined, codeType: map.codeType || undefined }
  })
  return res.data || []
}
function changeSort(kind, field, order) {
  const s = kind === 'report' ? rptSort : mapSort
  if (order) { s.field = field; s.order = order } else { s.field = ''; s.order = '' }
  if (kind === 'report') loadReport(1); else loadMap(1)
}
function changeFilter(kind, field, values) {
  const f = kind === 'report' ? rptFilters : mapFilters
  if (values && values.length) f[field] = values.slice(); else delete f[field]
  if (kind === 'report') loadReport(1); else loadMap(1)
}
function resetColumn(kind, field) {
  const s = kind === 'report' ? rptSort : mapSort
  const f = kind === 'report' ? rptFilters : mapFilters
  delete f[field]
  if (s.field === field) { s.field = ''; s.order = '' }
  if (kind === 'report') loadReport(1); else loadMap(1)
}
function clearReportColumns() {
  Object.keys(rptFilters).forEach(k => delete rptFilters[k])
  rptSort.field = ''; rptSort.order = ''
}

const report = reactive({
  keyword: '', rows: [], total: 0, pageNum: 1, pageSize: 20,
  loading: false, syncing: false, exporting: false, last: {}
})
async function loadReport(p) {
  if (p) report.pageNum = p
  report.loading = true
  try {
    const res = await request.get('/system/dict-data/report/page', {
      params: {
        pageNum: report.pageNum, pageSize: report.pageSize, keyword: report.keyword || undefined,
        filters: colFilterParam(rptFilters),
        sortField: rptSort.field || undefined, sortOrder: rptSort.order || undefined
      }
    })
    report.rows = res.data.records; report.total = res.data.total
  } finally { report.loading = false }
}
async function loadLastSync() {
  try { report.last = (await request.get('/system/dict-data/report/last-sync')).data || {} } catch { report.last = {} }
}
async function syncReport() {
  report.syncing = true
  try {
    const n = await request.post('/system/dict-data/report/sync')
    ElMessage.success(`已同步 ${n.data} 行`)
    report.keyword = ''; clearReportColumns(); loadReport(1); loadLastSync()
  } finally { report.syncing = false }
}
async function exportReport() {
  report.exporting = true
  try {
    const res = await request.get('/system/dict-data/report/export', {
      params: { keyword: report.keyword || undefined }, responseType: 'blob', timeout: 60000
    })
    const blob = new Blob([res.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url; a.download = '报表字典.xlsx'; a.click()
    URL.revokeObjectURL(url)
  } finally { report.exporting = false }
}

const map = reactive({
  keyword: '', tagSysId: '', codeType: '', rows: [], total: 0, pageNum: 1, pageSize: 20,
  loading: false, dialog: false, saving: false, form: {}
})
async function loadMap(p) {
  if (p) map.pageNum = p
  map.loading = true
  try {
    const res = await request.get('/system/dict-data/mapping/page', {
      params: {
        pageNum: map.pageNum, pageSize: map.pageSize, keyword: map.keyword || undefined,
        tagSysId: map.tagSysId || undefined, codeType: map.codeType || undefined,
        filters: colFilterParam(mapFilters),
        sortField: mapSort.field || undefined, sortOrder: mapSort.order || undefined
      }
    })
    map.rows = res.data.records; map.total = res.data.total
  } finally { map.loading = false }
}
function openMap(row) { map.form = row ? { ...row } : { id: '' }; map.dialog = true }
async function saveMap() {
  map.saving = true
  try {
    await request.post('/system/dict-data/mapping', map.form)
    ElMessage.success('保存成功'); map.dialog = false; loadMap()
  } finally { map.saving = false }
}
async function removeMap(row) {
  await ElMessageBox.confirm('确认删除该映射？', '提示', { type: 'warning' })
  await request.delete('/system/dict-data/mapping/' + row.id)
  ElMessage.success('删除成功'); loadMap()
}

const upFile = ref(null)
const up = reactive({
  allFiles: [], sheets: [], rows: [], newSysName: '', fileId: '', sheet: '',
  loading: false, uploading: false, error: ''
})
const isZip = computed(() => (upFile.value?.name || '').toLowerCase().endsWith('.zip'))
const upMaxCols = computed(() => {
  let max = 0
  up.rows.forEach(r => { max = Math.max(max, (r.cells || []).length) })
  return Math.min(Math.max(max, 1), 30)
})
const excelCol = n => { let s = ''; while (n > 0) { n--; s = String.fromCharCode(65 + n % 26) + s; n = Math.floor(n / 26) } return s }

// —— Excel 列筛选 / 排序（前端对已加载 ≤500 行生效）——
const colView = reactive({ sortCol: 0, sortOrder: '', filters: {} })
const cellText = (row, col) => {
  const v = (row.cells || [])[col - 1]
  return v === null || v === undefined ? '' : String(v)
}
const compareCell = (a, b) => {
  if (a === '' || b === '') return a === b ? 0 : (a === '' ? 1 : -1)
  const na = Number(a), nb = Number(b)
  if (Number.isFinite(na) && Number.isFinite(nb)) return na - nb
  return a.localeCompare(b, 'zh-CN', { numeric: true })
}
const colValues = col => {
  const set = new Set()
  up.rows.forEach(r => set.add(cellText(r, col)))
  return [...set].sort(compareCell)
}
const displayRows = computed(() => {
  const active = Object.entries(colView.filters)
  let rows = up.rows
  if (active.length) {
    rows = rows.filter(row => active.every(([c, sel]) => sel.includes(cellText(row, Number(c)))))
  }
  const sc = colView.sortCol, so = colView.sortOrder
  if (!sc || !so) return rows
  return rows.slice().sort((a, b) => {
    const av = cellText(a, sc), bv = cellText(b, sc)
    if (av === '' || bv === '') return av === bv ? 0 : (av === '' ? 1 : -1)
    const d = compareCell(av, bv)
    return so === 'asc' ? d : -d
  })
})
function resetColView() {
  colView.sortCol = 0; colView.sortOrder = ''
  colView.filters = {}
}
function setColSort(col, order) {
  if (!order) {
    if (colView.sortCol === col) { colView.sortCol = 0; colView.sortOrder = '' }
    return
  }
  colView.sortCol = col; colView.sortOrder = order
}
function setColFilter(col, values) {
  if (values && values.length) colView.filters[col] = values.slice()
  else delete colView.filters[col]
}
function resetCol(col) {
  delete colView.filters[col]
  if (colView.sortCol === col) { colView.sortCol = 0; colView.sortOrder = '' }
}
function onUpChange(file) { upFile.value = file.raw; up.error = '' }
async function loadAllFiles() {
  try { up.allFiles = (await request.get('/system/dict-data/upstream/files')).data || [] } catch { up.allFiles = [] }
}
async function selectFileById(id) {
  up.fileId = id; up.sheet = ''; up.sheets = []; up.rows = []
  if (!id) return
  try { up.sheets = (await request.get('/system/dict-data/upstream/sheets', { params: { fileId: id } })).data || [] }
  catch { up.sheets = [] }
  if (up.sheets.length) { up.sheet = up.sheets[0].sheetName; await loadRows() }
}
async function doUpload() {
  if (!upFile.value) return
  up.uploading = true
  up.error = ''
  try {
    const fd = new FormData()
    fd.append('file', upFile.value)
    if (!isZip.value && up.newSysName) fd.append('sysName', up.newSysName)
    const res = await request.post('/system/dict-data/upstream/upload', fd, { timeout: 180000 })
    const parsed = res.data || []
    ElMessage.success(`已解析 ${parsed.length} 个文件`)
    upFile.value = null; up.newSysName = ''
    await loadAllFiles()
    const first = parsed[0]
    const hit = first && up.allFiles.find(f => f.sysName === first.sysName && f.fileName === first.fileName)
    await selectFileById(hit ? hit.id : (up.allFiles[0]?.id || ''))
  } catch (e) {
    up.error = '上传失败：' + (e?.message || e?.data?.message || '请检查文件是否为有效的 xls/xlsx 或 zip')
  } finally { up.uploading = false }
}
async function loadRows() {
  if (!up.fileId || !up.sheet) return
  up.loading = true
  resetColView()
  try {
    up.rows = (await request.get('/system/dict-data/upstream/rows', {
      params: { fileId: up.fileId, sheetName: up.sheet, limit: 500 }
    })).data || []
  } finally { up.loading = false }
}
async function removeCurrent() {
  if (!up.fileId) return
  await ElMessageBox.confirm('确认删除该文件及解析数据？', '提示', { type: 'warning' })
  await request.delete('/system/dict-data/upstream/' + up.fileId)
  ElMessage.success('删除成功')
  up.fileId = ''; up.sheet = ''; up.sheets = []; up.rows = []
  await loadAllFiles()
  if (up.allFiles.length) await selectFileById(up.allFiles[0].id)
}
async function initUpstream() {
  await loadAllFiles()
  if (up.allFiles.length && !up.fileId) await selectFileById(up.allFiles[0].id)
}
onMounted(() => { loadReport(); loadLastSync(); loadMap(); initUpstream() })
</script>

<style scoped>
.toolbar { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; margin-bottom: 10px; }
.meta { font-size: 12px; color: var(--wb-ink-3); }
.upload-error { font-size: 12px; color: #d03050; }
.side-title { font-size: 13px; color: var(--wb-ink-2); margin-bottom: 8px; }
.up-toolbar { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; padding: 4px 2px 14px; border-bottom: 1px solid var(--wb-line); margin-bottom: 12px; }
.up-divider { width: 1px; height: 20px; background: var(--wb-line); margin: 0 2px; }
.opt-sep { color: var(--wb-ink-3); }
.opt-file { color: var(--wb-ink-3); font-size: 12px; }
.empty-hint { height: 560px; display: flex; align-items: center; justify-content: center; color: var(--wb-ink-3); font-size: 14px; border: 1px dashed var(--wb-line); border-radius: 4px; }
.sheet-tabs { margin-bottom: 10px; }
.sheet-tabs :deep(.el-tabs__header) { margin-bottom: 0; }
.sheet-tabs :deep(.el-tabs__item) { font-size: 13px; }
</style>
