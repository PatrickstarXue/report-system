<template>
  <div>
    <el-row :gutter="12" style="margin-bottom:12px">
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num danger">{{ stats.open || 0 }}</span>
          <span class="stat-label">未关闭差错</span>
        </div></el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num danger">{{ stats.high || 0 }}</span>
          <span class="stat-label">高危未关闭</span>
        </div></el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num success">{{ stats.resolved || 0 }}</span>
          <span class="stat-label">已处理待归档</span>
        </div></el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num">{{ stats.total || 0 }}</span>
          <span class="stat-label">累计差错</span>
        </div></el-card>
      </el-col>
    </el-row>

    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">差错处理</span>
          <div>
            <el-button size="small" @click="openSync">校验结果转差错</el-button>
            <el-button size="small" type="primary" @click="openCreate">登记差错</el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="期次">
          <el-date-picker v-model="query.period" type="date" value-format="YYYYMMDD"
            placeholder="全部期次" clearable style="width:150px" @change="load(1)" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.errorType" clearable placeholder="全部" style="width:130px" @change="load(1)">
            <el-option v-for="t in types" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-select v-model="query.errorLevel" clearable placeholder="全部" style="width:100px" @change="load(1)">
            <el-option label="高" value="HIGH" />
            <el-option label="中" value="MEDIUM" />
            <el-option label="低" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width:120px" @change="load(1)">
            <el-option label="待处理" value="OPEN" />
            <el-option label="已指派" value="ASSIGNED" />
            <el-option label="处理中" value="HANDLING" />
            <el-option label="已处理" value="RESOLVED" />
            <el-option label="已关闭" value="CLOSED" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源">
          <el-select v-model="query.source" clearable placeholder="全部" style="width:120px" @change="load(1)">
            <el-option label="人工登记" value="MANUAL" />
            <el-option label="校验产生" value="VALIDATION" />
            <el-option label="预警转办" value="ALERT" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="编号/描述/模块/处理人" clearable style="width:180px"
            @keyup.enter="load(1)" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load(1)">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <div v-if="selection.length" style="margin-bottom:8px">
        <el-button size="small" type="primary" @click="batchClose">批量关闭</el-button>
        <span class="sel-tip">已选 {{ selection.length }} 条（仅已处理的可关闭）</span>
      </div>

      <el-table :data="list" border stripe size="small" v-loading="loading"
        @selection-change="v => selection = v">
        <el-table-column type="selection" width="44" />
        <el-table-column prop="errorNo" label="差错编号" width="185" show-overflow-tooltip />
        <el-table-column label="级别" width="70" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="levelTag(row.errorLevel)">{{ levelLabel(row.errorLevel) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="95" align="center">
          <template #default="{ row }">{{ typeLabel(row.errorType) }}</template>
        </el-table-column>
        <el-table-column prop="moduleName" label="模块" width="170" show-overflow-tooltip />
        <el-table-column prop="modelName" label="报表" width="160" show-overflow-tooltip />
        <el-table-column prop="errorDesc" label="差错描述" min-width="240" show-overflow-tooltip />
        <el-table-column prop="period" label="期次" width="105" align="center">
          <template #default="{ row }">{{ row.period || '—' }}</template>
        </el-table-column>
        <el-table-column prop="assigneeName" label="处理人" width="100" show-overflow-tooltip>
          <template #default="{ row }">{{ row.assigneeName || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="detail(row)">详情</el-button>
            <el-button v-if="row.status !== 'CLOSED'" link type="primary" @click="openAssign(row)">指派</el-button>
            <el-button v-if="row.status !== 'CLOSED' && row.status !== 'RESOLVED'" link type="primary"
              @click="openResolve(row)">处理</el-button>
            <el-button v-if="row.status === 'RESOLVED'" link type="success" @click="close(row)">关闭</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination style="margin-top:12px;justify-content:flex-end" background
        layout="total,sizes,prev,pager,next" :total="total" :page-sizes="[10,20,50,100]"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        @size-change="load(1)" @current-change="load()" />
    </el-card>

    <!-- 详情 -->
    <el-drawer v-model="detailVisible" title="差错详情" size="480px">
      <el-descriptions v-if="cur" :column="1" border size="small">
        <el-descriptions-item label="差错编号">{{ cur.errorNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="级别">
          <el-tag size="small" :type="levelTag(cur.errorLevel)">{{ levelLabel(cur.errorLevel) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="类型">{{ typeLabel(cur.errorType) }}</el-descriptions-item>
        <el-descriptions-item label="来源">{{ sourceLabel(cur.source) }}</el-descriptions-item>
        <el-descriptions-item label="模块">{{ cur.moduleName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="报表">{{ cur.modelName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="期次">{{ cur.period || '—' }}</el-descriptions-item>
        <el-descriptions-item label="字段">{{ cur.fieldName || cur.fieldCode || '—' }}</el-descriptions-item>
        <el-descriptions-item label="行号">{{ cur.rowNo ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="差错描述">{{ cur.errorDesc || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="statusTag(cur.status)">{{ statusLabel(cur.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="处理人">{{ cur.assigneeName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="处理说明">{{ cur.handleRemark || '—' }}</el-descriptions-item>
        <el-descriptions-item label="处理时间">{{ cur.handleTime || '—' }}</el-descriptions-item>
        <el-descriptions-item label="关闭时间">{{ cur.closeTime || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>

    <!-- 登记 -->
    <el-dialog v-model="createVisible" title="登记差错" width="520px">
      <el-form :model="form" label-width="90px" size="small">
        <el-form-item label="模块">
          <el-select v-model="form.moduleId" filterable placeholder="选择模块" style="width:100%"
            @change="onModuleChange">
            <el-option v-for="m in modules" :key="m.id" :label="m.moduleName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="报表">
          <el-select v-model="form.modelId" filterable clearable placeholder="选择报表" style="width:100%">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="期次">
          <el-date-picker v-model="form.period" type="date" value-format="YYYYMMDD"
            placeholder="选择期次" style="width:100%" />
        </el-form-item>
        <el-form-item label="差错类型">
          <el-select v-model="form.errorType" style="width:100%">
            <el-option v-for="t in types" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="差错级别">
          <el-select v-model="form.errorLevel" style="width:100%">
            <el-option label="高" value="HIGH" />
            <el-option label="中" value="MEDIUM" />
            <el-option label="低" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item label="字段编码">
          <el-input v-model="form.fieldCode" placeholder="可选" />
        </el-form-item>
        <el-form-item label="差错描述">
          <el-input v-model="form.errorDesc" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="createVisible = false">取消</el-button>
        <el-button size="small" type="primary" @click="doCreate">提交</el-button>
      </template>
    </el-dialog>

    <!-- 指派 -->
    <el-dialog v-model="assignVisible" title="指派处理人" width="440px">
      <el-form label-width="80px" size="small">
        <el-form-item label="处理人">
          <el-select v-model="assignForm.assigneeId" filterable placeholder="选择用户" style="width:100%">
            <el-option v-for="u in users" :key="u.id" :label="u.realName || u.username" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="assignForm.remark" type="textarea" :rows="2" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="assignVisible = false">取消</el-button>
        <el-button size="small" type="primary" @click="doAssign">确定</el-button>
      </template>
    </el-dialog>

    <!-- 处理 -->
    <el-dialog v-model="resolveVisible" title="处理差错" width="460px">
      <el-form label-width="80px" size="small">
        <el-form-item label="处理说明">
          <el-input v-model="resolveForm.remark" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="resolveVisible = false">取消</el-button>
        <el-button size="small" type="primary" @click="doResolve">提交</el-button>
      </template>
    </el-dialog>

    <!-- 校验结果转差错 -->
    <el-dialog v-model="syncVisible" title="校验结果转差错" width="500px">
      <el-form :model="syncForm" label-width="90px" size="small">
        <el-form-item label="报表">
          <el-select v-model="syncForm.modelId" filterable placeholder="选择报表" style="width:100%">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="期次">
          <el-date-picker v-model="syncForm.period" type="date" value-format="YYYYMMDD"
            placeholder="选择期次" style="width:100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="syncVisible = false">取消</el-button>
        <el-button size="small" type="primary" @click="doSync">执行</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadModels as loadModelRows } from '../../utils/meta'

const types = [
  { value: 'DATA', label: '数据差错' },
  { value: 'FORMAT', label: '格式差错' },
  { value: 'LOGIC', label: '逻辑差错' },
  { value: 'TIMELINESS', label: '时效差错' },
  { value: 'OTHER', label: '其他' }
]

const list = ref([])
const total = ref(0)
const loading = ref(false)
const selection = ref([])
const stats = ref({})
const modules = ref([])
const models = ref([])
const users = ref([])

const query = reactive({
  period: '', errorType: '', errorLevel: '', status: '', source: '', keyword: '',
  pageNum: 1, pageSize: 10
})

const detailVisible = ref(false)
const cur = ref(null)

const createVisible = ref(false)
const form = reactive({
  moduleId: '', modelId: '', period: '', errorType: 'DATA', errorLevel: 'MEDIUM',
  fieldCode: '', errorDesc: ''
})

const assignVisible = ref(false)
const assignForm = reactive({ id: '', assigneeId: '', remark: '' })

const resolveVisible = ref(false)
const resolveForm = reactive({ id: '', remark: '' })

const syncVisible = ref(false)
const syncForm = reactive({ modelId: '', period: '' })

function levelLabel(v) {
  return { HIGH: '高', MEDIUM: '中', LOW: '低' }[v] || (v || '—')
}
function levelTag(v) {
  return { HIGH: 'danger', MEDIUM: 'warning', LOW: 'info' }[v] || 'info'
}
function typeLabel(v) {
  const t = types.find(x => x.value === v)
  return t ? t.label : (v || '—')
}
function sourceLabel(v) {
  return { MANUAL: '人工登记', VALIDATION: '校验产生', ALERT: '预警转办' }[v] || (v || '—')
}
function statusLabel(v) {
  return { OPEN: '待处理', ASSIGNED: '已指派', HANDLING: '处理中', RESOLVED: '已处理', CLOSED: '已关闭' }[v]
    || (v || '—')
}
function statusTag(v) {
  return { OPEN: 'danger', ASSIGNED: 'warning', HANDLING: 'warning', RESOLVED: 'primary', CLOSED: 'success' }[v]
    || 'info'
}

async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.post('/monitor/error/page', query)
    list.value = res.data.records || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await request.get('/monitor/error/statistics')
  stats.value = res.data || {}
}

function reset() {
  Object.assign(query, { period: '', errorType: '', errorLevel: '', status: '', source: '', keyword: '' })
  load(1)
}

function detail(row) {
  cur.value = row
  detailVisible.value = true
}

// ---------- 登记 ----------
async function openCreate() {
  Object.assign(form, {
    moduleId: '', modelId: '', period: '', errorType: 'DATA', errorLevel: 'MEDIUM',
    fieldCode: '', errorDesc: ''
  })
  models.value = []
  createVisible.value = true
}

async function onModuleChange(id) {
  form.modelId = ''
  models.value = []
  if (!id) return
  models.value = (await loadModelRows({ moduleId: id })) || []
}

async function doCreate() {
  if (!form.moduleId) return ElMessage.warning('请选择模块')
  if (!form.errorDesc) return ElMessage.warning('请填写差错描述')
  await request.post('/monitor/error/create', form)
  ElMessage.success('登记成功')
  createVisible.value = false
  load(1)
  loadStats()
}

// ---------- 指派 ----------
function openAssign(row) {
  assignForm.id = row.id
  assignForm.assigneeId = row.assigneeId || ''
  assignForm.remark = ''
  assignVisible.value = true
}

async function doAssign() {
  if (!assignForm.assigneeId) return ElMessage.warning('请选择处理人')
  await request.post(`/monitor/error/${assignForm.id}/assign`, {
    assigneeId: assignForm.assigneeId,
    remark: assignForm.remark || undefined
  })
  ElMessage.success('指派成功')
  assignVisible.value = false
  load()
  loadStats()
}

// ---------- 处理 ----------
function openResolve(row) {
  resolveForm.id = row.id
  resolveForm.remark = ''
  resolveVisible.value = true
}

async function doResolve() {
  await request.post(`/monitor/error/${resolveForm.id}/resolve`, {
    remark: resolveForm.remark || undefined
  })
  ElMessage.success('处理完成')
  resolveVisible.value = false
  load()
  loadStats()
}

// ---------- 关闭 ----------
async function close(row) {
  await ElMessageBox.prompt('关闭说明（可选）', '关闭差错', {
    inputType: 'textarea',
    inputPlaceholder: '可选',
    confirmButtonText: '确定',
    cancelButtonText: '取消'
  }).then(async ({ value }) => {
    await request.post(`/monitor/error/${row.id}/close`, { remark: value || undefined })
    ElMessage.success('已关闭')
    load()
    loadStats()
  }).catch(() => {})
}

async function batchClose() {
  await ElMessageBox.confirm('确定批量关闭选中差错？未处理的将被跳过。', '提示', { type: 'warning' })
  const n = await request.post('/monitor/error/batch-close', {
    ids: selection.value.map(x => x.id),
    remark: '批量关闭'
  })
  ElMessage.success(`已关闭 ${n.data || 0} 条`)
  load()
  loadStats()
}

// ---------- 校验转差错 ----------
async function openSync() {
  syncForm.modelId = ''
  syncForm.period = ''
  models.value = []
  syncVisible.value = true
}

async function doSync() {
  if (!syncForm.modelId) return ElMessage.warning('请选择报表')
  if (!syncForm.period) return ElMessage.warning('请选择期次')
  const n = await request.post('/monitor/error/sync-from-validation', syncForm)
  ElMessage.success(`已登记 ${n.data || 0} 条差错`)
  syncVisible.value = false
  load(1)
  loadStats()
}

async function loadBase() {
  try {
    const [m, u] = await Promise.all([
      request.get('/meta/module/page', { params: { pageNum: 1, pageSize: 200 } }).catch(() => ({ data: { records: [] } })),
      request.get('/system/user/page', { params: { pageNum: 1, pageSize: 500 } }).catch(() => ({ data: { records: [] } }))
    ])
    modules.value = (m.data && m.data.records) || []
    users.value = (u.data && u.data.records) || []
  } catch (e) {
    // 基础数据加载失败不阻断列表
  }
}

onMounted(() => {
  load()
  loadStats()
  loadBase()
})
</script>

<style scoped>
.stat { display:flex; flex-direction:column; gap:4px; }
.stat-num { font-size:22px; font-weight:600; line-height:1.2; }
.stat-num.danger { color: var(--el-color-danger); }
.stat-num.success { color: var(--el-color-success); }
.stat-label { font-size:12px; color: var(--el-text-color-secondary); }
.sel-tip { margin-left:8px; font-size:12px; color: var(--el-text-color-secondary); }
</style>
