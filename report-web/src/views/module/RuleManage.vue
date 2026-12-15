<template>
  <div>
    <el-card>
      <template #header><span style="font-size:16px;font-weight:600">校验规则管理</span></template>
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="报表名称">
          <el-select v-model="query.modelId" clearable filterable placeholder="全部" style="width:200px">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width:110px">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="规则">
          <el-input v-model="query.keyword" placeholder="编号/名称" clearable style="width:160px" @keyup.enter="apply" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="apply">查询</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar">
        <el-button type="primary" size="small" @click="add">新增规则</el-button>
        <el-button type="danger" size="small" plain :disabled="!selected.length" @click="removeSelected">
          删除所选{{ selected.length ? `（${selected.length}）` : '' }}
        </el-button>
      </div>

      <el-table ref="ruleTable" :data="filtered" border stripe size="small" v-loading="loading" @selection-change="rows => selected = rows">
        <el-table-column type="selection" width="46" align="center" />
        <el-table-column prop="ruleCode" label="规则编号" width="130" show-overflow-tooltip />
        <el-table-column prop="ruleName" label="规则名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="报表名称" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">{{ modelName(row.modelId) }}</template>
        </el-table-column>
        <el-table-column prop="targetField" label="字段名称" width="130" show-overflow-tooltip />
        <el-table-column label="规则类型" width="100">
          <template #default="{ row }">{{ levelLabel(row.ruleLevel) }}</template>
        </el-table-column>
        <el-table-column prop="ruleDesc" label="规则描述" min-width="170" show-overflow-tooltip />
        <el-table-column prop="expression" label="规则表达式" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预警级别" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.errorLevel === 'ERROR' ? 'danger' : row.errorLevel === 'WARN' ? 'warning' : 'info'" size="small">
              {{ levelName(row.errorLevel) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="version" label="版本号" width="80" align="center" />
        <el-table-column label="操作" width="190" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="edit(row)">修改</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggle(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link @click="showHistory(row)">历史版本</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="editDialog" :title="editingId ? '修改规则' : '新增规则'" width="620px">
      <el-form :model="form" label-width="90px" size="small">
        <el-form-item label="规则编号"><el-input v-model="form.ruleCode" /></el-form-item>
        <el-form-item label="规则名称"><el-input v-model="form.ruleName" /></el-form-item>
        <el-form-item label="报表名称">
          <el-select v-model="form.modelId" clearable filterable style="width:100%">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="字段名称"><el-input v-model="form.targetField" /></el-form-item>
        <el-form-item label="规则类型">
          <el-select v-model="form.ruleLevel" style="width:100%">
            <el-option v-for="o in levels" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="规则描述"><el-input v-model="form.ruleDesc" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="规则表达式">
          <el-input v-model="form.expression" type="textarea" :rows="2"
            placeholder="满足该表达式即判为校验不通过，如：CNY_AMOUNT < 1000" />
          <div class="expr-tip">满足表达式即校验不通过</div>
        </el-form-item>
        <el-form-item label="错误提示"><el-input v-model="form.errorMessage" /></el-form-item>
        <el-form-item label="预警级别">
          <el-select v-model="form.errorLevel" style="width:100%">
            <el-option label="错误" value="ERROR" />
            <el-option label="警告" value="WARN" />
            <el-option label="提示" value="INFO" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="historyDialog" title="历史版本" width="760px">
      <el-table :data="history" border size="small" v-loading="loadingHistory">
        <el-table-column prop="version" label="版本" width="80" />
        <el-table-column prop="ruleDesc" label="规则描述" min-width="180" show-overflow-tooltip />
        <el-table-column prop="expression" label="表达式" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">{{ row.status === 1 ? '启用' : '停用' }}</template>
        </el-table-column>
        <el-table-column prop="archiveBy" label="操作人" width="100" />
        <el-table-column label="归档时间" width="160">
          <template #default="{ row }">{{ fmt(row.archiveTime) }}</template>
        </el-table-column>
      </el-table>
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
const rules = ref([]), models = ref([]), history = ref([]), selected = ref([])
const loading = ref(false), saving = ref(false), loadingHistory = ref(false)
const editDialog = ref(false), historyDialog = ref(false), ruleTable = ref()
const editingId = ref('')
const query = reactive({ modelId: '', status: '', keyword: '' })
const form = reactive({})
const levels = [
  { label: '字段级', value: 'FIELD' }, { label: '行级', value: 'ROW' }, { label: '表间', value: 'TABLE' },
  { label: '跨期', value: 'PERIOD' }, { label: '跨模块', value: 'MODULE' }
]
const filtered = computed(() => rules.value.filter(r => {
  if (query.modelId && r.modelId !== query.modelId) return false
  if (query.status !== '' && query.status !== null && r.status !== Number(query.status)) return false
  const kw = (query.keyword || '').trim()
  if (kw && !((r.ruleCode || '').includes(kw) || (r.ruleName || '').includes(kw))) return false
  return true
}))
const modelName = id => models.value.find(m => m.id === id)?.modelName || '—'
const levelLabel = l => levels.find(o => o.value === l)?.label || l
const levelName = l => ({ ERROR: '错误', WARN: '警告', INFO: '提示' }[l] || l)
const fmt = v => v ? String(v).replace('T', ' ').slice(0, 19) : ''

async function load() {
  if (!moduleId) return
  loading.value = true
  try {
    const [r, m] = await Promise.all([
      request.get('/meta/rule/list', { params: { parentField: 'moduleId', parentValue: moduleId } }),
      loadModelRows({ parentField: 'moduleId', parentValue: moduleId })
    ])
    rules.value = r.data || []
    models.value = m || []
  } finally { loading.value = false }
}
function apply() { /* 本地筛选，computed 已生效 */ }
function clearForm() { Object.keys(form).forEach(k => delete form[k]) }
function add() {
  clearForm()
  Object.assign(form, {
    moduleId, modelId: '', ruleCode: '', ruleName: '', ruleLevel: 'FIELD', targetField: '',
    expression: '', errorMessage: '', ruleDesc: '', errorLevel: 'ERROR',
    priority: 0, scriptType: 'EXPRESSION', version: '1.0', status: 1
  })
  editingId.value = ''
  editDialog.value = true
}
function edit(row) {
  clearForm()
  Object.assign(form, row)
  editingId.value = row.id
  editDialog.value = true
}
async function save() {
  saving.value = true
  try {
    await request.post('/meta/rule', form)
    ElMessage.success(editingId.value ? '已保存' : '已新增')
    editDialog.value = false
    await load()
  } finally { saving.value = false }
}
async function removeSelected() {
  if (!selected.value.length) return
  try {
    await ElMessageBox.confirm(`确认删除选中的 ${selected.value.length} 条规则吗？`, '删除规则', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
    })
  } catch { return }
  try {
    await request.post('/meta/rule/batch-delete', selected.value.map(r => r.id))
    ElMessage.success('已删除')
    ruleTable.value?.clearSelection()
    selected.value = []
    await load()
  } catch { /* 错误信息已由请求拦截器提示 */ }
}
async function toggle(row) {
  await request.post('/meta/rule', { ...row, status: row.status === 1 ? 0 : 1 })
  ElMessage.success(row.status === 1 ? '已停用' : '已启用')
  await load()
}
async function showHistory(row) {
  historyDialog.value = true
  loadingHistory.value = true
  try {
    const res = await request.get('/meta/rule/history', { params: { ruleId: row.id } })
    history.value = res.data || []
  } finally { loadingHistory.value = false }
}
onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; justify-content: flex-end; gap: 8px; margin: 0 0 10px; }
.expr-tip { font-size: 12px; color: var(--wb-ink-3); line-height: 1.6; }
</style>
