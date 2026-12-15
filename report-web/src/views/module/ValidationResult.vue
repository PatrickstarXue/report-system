<template>
  <div>
    <el-card>
      <template #header>
        <div class="card-head">
          <div class="head-left">
            <span class="page-title">校验结果</span>
            <el-tag v-if="moduleName" type="info" size="small">{{ moduleName }}</el-tag>
          </div>
          <div class="head-right">
            <el-button size="small" @click="refresh">刷新</el-button>
            <el-button size="small" type="primary" :loading="running" :disabled="!period || !models.length" @click="runValidation">
              执行校验
            </el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" size="small" class="filter-bar">
        <el-form-item label="期数">
          <el-select v-model="period" placeholder="选择期数" filterable style="width:170px" @change="onFilterChange">
            <el-option v-for="p in periods" :key="p" :label="p" :value="p" />
          </el-select>
        </el-form-item>
        <el-form-item label="报表">
          <el-select v-model="modelId" placeholder="全部报表" clearable filterable style="width:260px" @change="onFilterChange">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="校验状态">
          <el-select v-model="query.validationStatus" placeholder="全部" clearable style="width:120px" @change="onFilterChange">
            <el-option label="未通过" value="FAILED" />
            <el-option label="已通过" value="PASSED" />
            <el-option label="未校验" value="NOT_CHECKED" />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-select v-model="query.level" placeholder="全部" clearable style="width:110px" @change="onFilterChange">
            <el-option label="错误" value="ERROR" />
            <el-option label="警告" value="WARN" />
            <el-option label="提示" value="INFO" />
          </el-select>
        </el-form-item>
        <el-form-item><span class="total-tip">共 {{ resultTotal }} 条</span></el-form-item>
      </el-form>

      <el-table :data="results" border stripe size="small" v-loading="loading">
        <el-table-column prop="ruleCode" label="规则编号" width="130" show-overflow-tooltip />
        <el-table-column prop="period" label="期数" width="100" align="center">
          <template #default="{ row }">{{ row.period || '—' }}</template>
        </el-table-column>
        <el-table-column label="校验表" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.modelName || row.tableName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="fieldCode" label="校验字段" width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.fieldCode || '—' }}</template>
        </el-table-column>
        <el-table-column prop="errorMsg" label="错误说明" min-width="190" show-overflow-tooltip />
        <el-table-column label="不通过条数" width="100" align="right">
          <template #default="{ row }">
            <el-button v-if="row.validationStatus === 'FAILED'" link type="danger" @click="showDetail(row)">
              {{ row.errorCount || 0 }}
            </el-button>
            <span v-else class="muted">0</span>
          </template>
        </el-table-column>
        <el-table-column label="预警级别" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.errorLevel === 'ERROR' ? 'danger' : row.errorLevel === 'WARN' ? 'warning' : 'info'">
              {{ levelLabel(row.errorLevel) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ruleVersion" label="规则版本号" width="95" align="center">
          <template #default="{ row }">{{ row.ruleVersion || '—' }}</template>
        </el-table-column>
        <el-table-column label="校验状态" width="95" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="checkTagType(row.validationStatus)">
              {{ checkLabel(row.validationStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处理状态" width="90" align="center">
          <template #default="{ row }">
            <span v-if="row.validationStatus === 'FAILED'">{{ resultStatusLabel(row.status) }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" :disabled="row.validationStatus !== 'FAILED'" @click="showDetail(row)">明细</el-button>
            <el-button link type="warning" :disabled="row.validationStatus !== 'FAILED'" @click="openMark(row)">打标</el-button>
            <el-button link type="success" :loading="running" @click="revalidate(row)">重校验</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper" :total="resultTotal"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" :page-sizes="[20, 50, 100]"
        @current-change="loadResults" @size-change="onSizeChange" />
    </el-card>

    <el-dialog v-model="detailDialog" :title="detailTitle" width="1080px" top="6vh">
      <div v-loading="detailLoading">
        <el-descriptions :column="3" border size="small" style="margin-bottom:10px">
          <el-descriptions-item label="报表">{{ detail.modelName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="期数">{{ detail.period || '—' }}</el-descriptions-item>
          <el-descriptions-item label="校验字段">{{ detail.fieldCode || '—' }}</el-descriptions-item>
          <el-descriptions-item label="规则名称">{{ detail.ruleName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="预警级别">
            <el-tag size="small" :type="detail.errorLevel === 'ERROR' ? 'danger' : detail.errorLevel === 'WARN' ? 'warning' : 'info'">
              {{ levelLabel(detail.errorLevel) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="规则版本">{{ detail.ruleVersion || '—' }}</el-descriptions-item>
          <el-descriptions-item label="错误说明" :span="3">{{ detail.errorMsg || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div class="detail-bar">
          <span class="total-tip">校验不通过记录：<b class="danger">{{ detail.total || 0 }}</b> 条</span>
          <el-button size="small" type="primary" :disabled="!detail.rows || !detail.rows.length" @click="downloadFailures">
            下载明细
          </el-button>
        </div>

        <el-alert v-if="detail.message" :title="detail.message" type="warning" :closable="false" show-icon
          style="margin-bottom:8px" />

        <el-table v-if="detail.rows && detail.rows.length" :data="detail.rows" border stripe size="small" max-height="420">
          <el-table-column v-for="c in detail.columns" :key="c.code" :prop="c.code" :label="c.name || c.code"
            :min-width="c.code === '_ROW_NO' ? 70 : 130">
            <template #default="{ row }">
              <el-input v-if="isEditing(row) && c.code !== '_ROW_NO'" v-model="editForm[c.code]" size="small"
                :type="isNumber(c) ? 'number' : 'text'" />
              <span v-else>{{ row[c.code] === null || row[c.code] === undefined ? '' : row[c.code] }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="detail.canEdit" label="操作" width="130" fixed="right" align="center">
            <template #default="{ row }">
              <template v-if="isEditing(row)">
                <el-button link type="primary" :loading="saving" @click="saveRow">保存</el-button>
                <el-button link @click="cancelEdit">取消</el-button>
              </template>
              <template v-else>
                <el-button link type="primary" @click="startEdit(row)">修改</el-button>
                <el-button link type="danger" @click="deleteRow(row)">删除</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <template #footer><el-button @click="detailDialog = false">关闭</el-button></template>
    </el-dialog>

    <el-dialog v-model="markDialog" title="打标" width="400px">
      <el-radio-group v-model="markStatus">
        <el-radio value="FIXED">已修复</el-radio>
        <el-radio value="IGNORED">已忽略</el-radio>
        <el-radio value="OPEN">待处理</el-radio>
      </el-radio-group>
      <template #footer>
        <el-button @click="markDialog = false">取消</el-button>
        <el-button type="primary" @click="submitMark">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadModels as loadModelRows } from '../../utils/meta'

const route = useRoute()
const moduleId = route.query.moduleId || sessionStorage.getItem('activeModuleId') || ''
const moduleName = ref('')
const periods = ref([])
const models = ref([])
const period = ref(route.query.period || '')
const modelId = ref(route.query.modelId || '')
const running = ref(false)

const results = ref([])
const resultTotal = ref(0)
const loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 20, level: '', validationStatus: '' })

const detailDialog = ref(false)
const detailLoading = ref(false)
const detail = ref({ columns: [], rows: [] })
const detailTitle = computed(() => detail.value.ruleCode ? `校验不通过明细 - ${detail.value.ruleCode}` : '校验不通过明细')
const editRowId = ref('')
const editForm = ref({})
const saving = ref(false)
const markDialog = ref(false), markRow = ref(null), markStatus = ref('FIXED')

const levelLabel = l => ({ ERROR: '错误', WARN: '警告', INFO: '提示' }[l] || l)
const checkLabel = s => ({ PASSED: '已通过', FAILED: '未通过', NOT_CHECKED: '未校验' }[s] || '未校验')
const checkTagType = s => ({ PASSED: 'success', FAILED: 'danger' }[s] || 'info')
const resultStatusLabel = s => ({ OPEN: '待处理', FIXED: '已修复', IGNORED: '已忽略' }[s] || s)

const isNumber = c => {
  const t = (c.dataType || '').toUpperCase()
  return t.includes('DECIMAL') || t.includes('NUMBER') || t.includes('INT') || t.includes('NUMERIC')
}
const isEditing = row => !!editRowId.value && row._ROW_ID === editRowId.value

async function showDetail(row) {
  if (!row.id) { ElMessage.warning('该规则没有不通过记录'); return }
  detail.value = { columns: [], rows: [], ruleCode: row.ruleCode, ruleName: row.ruleName, resultId: row.id }
  editRowId.value = ''
  detailDialog.value = true
  await reloadDetail(row.id)
}

async function reloadDetail(resultId) {
  const id = resultId || detail.value.resultId
  if (!id) return
  detailLoading.value = true
  try {
    const res = await request.get(`/validation/result/${id}/failures`)
    detail.value = res.data || { columns: [], rows: [] }
  } catch {
    ElMessage.warning('该规则已无不通过记录')
    detailDialog.value = false
    loadResults()
  } finally { detailLoading.value = false }
}

function startEdit(row) {
  editRowId.value = row._ROW_ID
  const form = {}
  ;(detail.value.columns || []).forEach(c => {
    if (c.code === '_ROW_NO') return
    form[c.code] = row[c.code]
  })
  editForm.value = form
}
function cancelEdit() { editRowId.value = ''; editForm.value = {} }

async function saveRow() {
  saving.value = true
  try {
    const payload = { _ROW_ID: editRowId.value, ...editForm.value }
    await request.post('/report/data/todo-save', {
      modelId: detail.value.modelId,
      period: detail.value.period,
      rows: [payload]
    })
    ElMessage.success('已保存')
    editRowId.value = ''
    await afterDataChange()
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || '保存失败')
  } finally { saving.value = false }
}

async function deleteRow(row) {
  await ElMessageBox.confirm('删除后该条记录将从报表中移除，是否删除？', '删除数据', { type: 'warning' })
  try {
    await request.post('/report/data/todo-delete', {
      modelId: detail.value.modelId,
      period: detail.value.period,
      rowId: row._ROW_ID
    })
    ElMessage.success('已删除')
    await afterDataChange()
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || '删除失败')
  }
}

/** 数据变更后提示重新校验；选择重新校验则立刻执行并刷新列表 */
async function afterDataChange() {
  const targetModel = detail.value.modelId
  let revalidateNow = false
  try {
    await ElMessageBox.confirm('数据已变更，是否立即重新执行该校验？', '重新校验',
      { type: 'info', confirmButtonText: '立即校验', cancelButtonText: '稍后' })
    revalidateNow = true
  } catch { revalidateNow = false }
  if (revalidateNow) {
    await runPeriodValidation([targetModel])
    detailDialog.value = false
    await loadResults(1)
  } else {
    loadResults()
    reloadDetail()
  }
}

async function downloadFailures() {
  const id = detail.value.resultId
  if (!id) return
  const res = await request.get(`/validation/result/${id}/failures/export`, { responseType: 'blob' })
  const blob = res.data instanceof Blob ? res.data : new Blob([res.data])
  const cd = res.headers?.['content-disposition'] || ''
  let name = '校验不通过明细.xlsx'
  const m = /filename\*=UTF-8''([^;]+)/i.exec(cd) || /filename="?([^";]+)"?/i.exec(cd)
  if (m && m[1]) { try { name = decodeURIComponent(m[1]) } catch { name = m[1] } }
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = name
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success('已开始下载')
}

function openMark(row) {
  if (!row.id) { ElMessage.warning('该规则没有不通过记录'); return }
  markRow.value = row
  markStatus.value = row.status || 'OPEN'
  markDialog.value = true
}
async function submitMark() {
  if (!markRow.value) return
  await request.post(`/validation/result/${markRow.value.id}/handle`, { status: markStatus.value })
  ElMessage.success('已更新处理状态')
  markDialog.value = false
  loadResults()
}

async function loadModule() {
  if (!moduleId) return
  const res = await request.get(`/portal/module/id/${moduleId}/workbench`)
  moduleName.value = (res.data && res.data.moduleName) || ''
}

async function loadPeriods() {
  if (!moduleId) return
  const res = await request.get('/validation/periods', { params: { moduleId } })
  periods.value = res.data || []
  if (period.value && !periods.value.includes(period.value)) periods.value.unshift(period.value)
  if (!period.value && periods.value.length) period.value = periods.value[0]
}

async function loadModels() {
  if (!moduleId) return
  models.value = (await loadModelRows({ parentField: 'moduleId', parentValue: moduleId })) || []
}

async function loadResults(page) {
  if (page) query.pageNum = page
  if (!period.value) {
    results.value = []
    resultTotal.value = 0
    return
  }
  loading.value = true
  try {
    const res = await request.post('/validation/result/page', {
      moduleId: moduleId || null,
      period: period.value,
      modelId: modelId.value || null,
      level: query.level || null,
      validationStatus: query.validationStatus || null,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    results.value = res.data.records || []
    resultTotal.value = res.data.total || 0
  } finally { loading.value = false }
}

function onFilterChange() { query.pageNum = 1; loadResults() }
function onSizeChange() { query.pageNum = 1; loadResults() }
function refresh() { loadResults() }

/** 按报表执行校验（重校验 / 明细数据变更后） */
async function runPeriodValidation(ids) {
  running.value = true
  try {
    const res = await request.post('/validation/period/run', { period: period.value, modelIds: ids })
    const list = res.data || []
    const failed = list.filter(r => r.status === 'FAILED').length
    ElMessage[failed ? 'warning' : 'success'](
      failed ? `校验完成，${failed} 张报表存在未通过项` : '校验完成，全部通过')
    return list
  } catch {
    ElMessage.error('校验执行失败')
    return []
  } finally { running.value = false }
}

async function revalidate(row) {
  if (!row.modelId) { ElMessage.warning('该规则未关联报表'); return }
  await runPeriodValidation([row.modelId])
  await loadResults()
}

async function runValidation() {
  if (!period.value) { ElMessage.warning('请先选择期数'); return }
  const ids = modelId.value ? [modelId.value] : models.value.map(m => m.id)
  if (!ids.length) { ElMessage.warning('当前模块没有可校验的报表'); return }
  await runPeriodValidation(ids)
  await loadResults(1)
}

onMounted(async () => {
  await loadModule()
  await Promise.all([loadModels(), loadPeriods()])
  await loadResults(1)
})
</script>

<style scoped>
.card-head { display: flex; justify-content: space-between; align-items: center; }
.head-left { display: flex; align-items: center; gap: 10px; }
.head-right { display: flex; gap: 8px; }
.page-title { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.filter-bar { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 12px; }
.filter-bar :deep(.el-form-item) { margin-bottom: 0; }
.total-tip { color: var(--wb-ink-3); font-size: 12px; margin-left: 4px; }
.detail-bar { display: flex; justify-content: space-between; align-items: center; margin: 2px 0 8px; }
.danger { color: var(--wb-danger); }
.muted { color: var(--wb-ink-4); }
.pager { margin-top: 12px; justify-content: flex-end; }
</style>
