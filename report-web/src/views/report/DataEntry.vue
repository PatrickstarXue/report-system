<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <div>
            <span style="font-size:16px;font-weight:600">报送数据填报</span>
            <el-tag v-if="batch" :type="editable ? 'success' : 'info'" style="margin-left:12px">
              {{ editable ? '可编辑（草稿）' : statusLabel(batch.status) }}
            </el-tag>
          </div>
          <div>
            <el-button @click="$router.push('/module/home?moduleId=' + moduleId)">返回驾驶舱</el-button>
            <el-button @click="showChanges">变更记录</el-button>
            <el-button v-if="editable" type="primary" :disabled="!modelId" @click="openAdd">新增数据</el-button>
          </div>
        </div>
      </template>

      <el-descriptions v-if="batch" :column="4" border size="small" style="margin-bottom:16px">
        <el-descriptions-item label="期数编号">{{ batch.batchNo }}</el-descriptions-item>
        <el-descriptions-item label="报送期次">{{ batch.period }}</el-descriptions-item>
        <el-descriptions-item label="经办人">{{ batch.operatorName }}</el-descriptions-item>
        <el-descriptions-item label="数据条数">{{ total }}</el-descriptions-item>
      </el-descriptions>

      <el-alert v-if="!editable && batch" type="warning" :closable="false" show-icon
        :title="`数据已锁定（${statusLabel(batch.status)}）`"
        style="margin-bottom:16px" />

      <el-alert v-if="latestIssues.length" :type="hasBlockingIssue ? 'error' : 'warning'" show-icon
        :title="`${latestIssues.length} 个校验问题`"
        style="margin-bottom:16px">
        <div v-for="i in latestIssues.slice(0, 5)" :key="i.id" style="line-height:1.7">
          · [{{ levelLabel(i.errorLevel) }}] {{ i.errorMsg }}<span v-if="i.fieldCode">（字段：{{ i.fieldCode }}）</span>
        </div>
      </el-alert>

      <el-form v-if="moduleId" :inline="true" size="small" style="margin-bottom:8px">
        <el-form-item label="期数">
          <el-select v-model="batchId" placeholder="选择期数" style="width:260px" @change="onBatchChange">
            <el-option v-for="b in batches" :key="b.id" :label="`${b.batchNo} / ${b.period} / ${b.status}`" :value="b.id" />
          </el-select>
        </el-form-item>
      </el-form>

      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="数据模型">
          <el-select v-model="modelId" @change="onModelChange" style="width:220px" placeholder="请选择模型">
            <el-option v-for="m in models" :key="m.id" :label="`${m.modelName} (${m.modelCode})`" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-for="f in queryFields" :key="f.fieldCode" :label="f.fieldName">
          <el-input v-model="conditions[f.fieldCode]" :placeholder="`按${f.fieldName}筛选`" clearable style="width:140px" />
        </el-form-item>
        <el-form-item><el-button type="primary" @click="load">查询</el-button><el-button @click="resetQuery">重置</el-button></el-form-item>
      </el-form>

      <el-table :data="list" border stripe v-loading="loading" size="small">
        <el-table-column type="index" label="#" width="50" />
        <el-table-column v-for="f in fields" :key="f.fieldCode" :prop="f.fieldCode" :label="f.fieldName"
          :min-width="f.dataType === 'VARCHAR' ? 180 : 120" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ formatValue(row[f.fieldCode]) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="CREATE_TIME" label="创建时间" width="165" />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">查看</el-button>
            <el-button v-if="editable" link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next"
        :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load" />
    </el-card>

    <el-dialog v-model="dialog" :title="dialogTitle" width="600px">
      <el-form ref="formRef" :model="form" label-width="110px">
        <el-alert v-if="!editable" type="info" :closable="false" title="只读查看，不可修改" style="margin-bottom:16px" />
        <el-form-item v-for="f in fields" :key="f.fieldCode" :label="f.fieldName"
          :rules="editable && f.nullable !== 1 ? [{ required: true, message: `请输入${f.fieldName}`, trigger: 'blur' }] : []"
          :prop="f.fieldCode">
          <el-input-number v-if="f.dataType === 'DECIMAL' || f.dataType === 'INTEGER' || f.dataType === 'BIGINT'"
            v-model="form[f.fieldCode]" :disabled="!editable" :precision="f.dataType === 'DECIMAL' ? 2 : 0" style="width:100%" />
          <el-input v-else v-model="form[f.fieldCode]" :disabled="!editable"
            :maxlength="f.dataLength || 64" :placeholder="`请输入${f.fieldName}`" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">{{ editable ? '取消' : '关闭' }}</el-button>
        <el-button v-if="editable" type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="changeDrawer" title="数据变更记录" size="50%">
      <el-table :data="changes" border size="small">
        <el-table-column prop="ACTION" label="动作" width="90" />
        <el-table-column prop="FIELD_CODE" label="字段" width="130" />
        <el-table-column prop="OLD_VALUE" label="原值" width="160" show-overflow-tooltip />
        <el-table-column prop="NEW_VALUE" label="新值" width="160" show-overflow-tooltip />
        <el-table-column prop="OPERATOR_NAME" label="操作人" width="110" />
        <el-table-column prop="CREATE_TIME" label="时间" width="165" />
      </el-table>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadModels as loadModelRows } from '../../utils/meta'

const route = useRoute()
const moduleId = route.query.moduleId || ''
const batchId = ref(route.query.batchId || '')
const batches = ref([])
const batch = ref(null), models = ref([]), fields = ref([]), modelId = ref('')
const list = ref([]), total = ref(0), loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 20 })
const conditions = reactive({})
const dialog = ref(false), dialogTitle = ref('新增报送数据'), formRef = ref(), form = reactive({})
const changeDrawer = ref(false), changes = ref([])
const latestIssues = ref([])

const statuses = [
  { value: 'DRAFT', label: '草稿' }, { value: 'SUBMITTED', label: '审批中' },
  { value: 'APPROVED', label: '已通过' }, { value: 'REJECTED', label: '已驳回' },
  { value: 'REPORTED', label: '已报送' }, { value: 'ERROR', label: '差错' }
]
const statusLabel = s => (statuses.find(x => x.value === s) || {}).label || s
const editable = computed(() => batch.value?.status === 'DRAFT')
const hasBlockingIssue = computed(() => latestIssues.value.some(i => i.errorLevel === 'ERROR'))
const levelLabel = l => ({ ERROR: '错误', WARN: '警告', INFO: '提示' }[l] || l)
const queryFields = computed(() => fields.value.filter(f => f.fieldCode !== 'ID'))
const formatValue = v => (v === null || v === undefined ? '—' : String(v))

async function loadBatches() {
  if (!moduleId) return
  const res = await request.get('/report/batch/page', { params: { moduleId, pageNum: 1, pageSize: 100 } })
  batches.value = res.data.records || []
  if (!batchId.value && batches.value.length) batchId.value = batches.value[0].id
}
async function loadBatch() {
  if (!batchId.value) {
    await loadBatches()
    if (!batchId.value) { ElMessage.warning('该模块暂无期数记录'); batch.value = null; return }
  }
  batch.value = (await request.get(`/report/batch/${batchId.value}`)).data
}
async function loadModels() {
  const all = (await loadModelRows()) || []
  models.value = all.filter(m => m.status === 1 && m.moduleId === (batch.value?.moduleId || moduleId))
  const preferred = route.query.modelId
  modelId.value = models.value.some(m => m.id === preferred) ? preferred : (models.value.length ? models.value[0].id : '')
  await loadFields()
}
async function onBatchChange() {
  await loadBatch(); await loadModels(); await load()
}
async function loadFields() {
  const all = (await request.get('/meta/field/list')).data || []
  fields.value = all.filter(f => f.modelId === modelId.value && f.status === 1)
    .sort((a, b) => (a.sortNo || 0) - (b.sortNo || 0))
}
function onModelChange() { conditions && Object.keys(conditions).forEach(k => delete conditions[k]); loadFields(); load() }
function resetQuery() { Object.keys(conditions).forEach(k => delete conditions[k]); query.pageNum = 1; load() }
function buildConditions() {
  const c = {}
  for (const f of queryFields.value) {
    const v = conditions[f.fieldCode]
    if (v !== undefined && v !== null && String(v).trim() !== '') c[f.fieldCode] = v
  }
  return c
}
async function load() {
  if (!modelId.value) { list.value = []; total.value = 0; return }
  loading.value = true
  try {
    const res = await request.post('/report/data/page', {
      batchId: batchId.value, modelId: modelId.value, pageNum: query.pageNum, pageSize: query.pageSize, conditions: buildConditions()
    })
    list.value = res.data.records; total.value = res.data.total
  } finally { loading.value = false }
}
function resetForm() { Object.keys(form).forEach(k => delete form[k]); fields.value.forEach(f => { form[f.fieldCode] = null }) }
function openAdd() { latestIssues.value = []; resetForm(); dialogTitle.value = '新增报送数据'; dialog.value = true }
function openEdit(row) {
  latestIssues.value = []; resetForm(); Object.assign(form, row); dialogTitle.value = editable.value ? '编辑报送数据' : '查看报送数据'; dialog.value = true
}
async function loadRealtimeIssues(dataId) {
  if (!dataId) return
  try {
    const res = await request.get('/validation/realtime/list', { params: { dataId } })
    latestIssues.value = res.data || []
  } catch (e) { latestIssues.value = [] }
}
async function save() {
  await formRef.value.validate().catch(() => { throw new Error('validate') })
  const data = {}
  fields.value.forEach(f => { if (form[f.fieldCode] !== null && form[f.fieldCode] !== undefined && form[f.fieldCode] !== '') data[f.fieldCode] = form[f.fieldCode] })
  const payload = { batchId: batchId.value, modelId: modelId.value, data }
  if (form.ID) payload.dataId = form.ID
  const res = await request.post('/report/data/save', payload)
  ElMessage.success('保存成功'); dialog.value = false; load()
  await loadRealtimeIssues(res.data)
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除这条数据（ID: ${row.ID}）？`, '提示', { type: 'warning' })
  await request.delete('/report/data/delete', { params: { batchId: batchId.value, modelId: modelId.value, dataId: row.ID } })
  ElMessage.success('删除成功'); load()
}
async function showChanges() {
  const res = await request.get('/report/change/page', { params: { batchId: batchId.value, pageNum: 1, pageSize: 50 } })
  changes.value = res.data.records; changeDrawer.value = true
}
onMounted(async () => { await loadBatches(); await loadBatch(); await loadModels(); await load() })
</script>
