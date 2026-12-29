<template>
  <div class="sch-plan">
    <section class="main-panel">
      <div class="panel-head">
        <div>
          <h2>计划管理</h2>
          <p class="sub">将作业拖拽连线编排为多作业任务，同层级并行、上下游串行</p>
        </div>
        <el-button type="primary" @click="openAdd">新增计划</el-button>
      </div>
      <el-form :inline="true" :model="query" size="small" class="filter-bar">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="计划名称/编码" clearable style="width:200px" @keyup.enter="load(1)" />
        </el-form-item>
        <el-form-item label="生效状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width:110px" @change="load(1)">
            <el-option label="生效" :value="1" />
            <el-option label="未生效" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="load(1)">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="list" border stripe size="small" v-loading="loading">
        <el-table-column prop="planName" label="计划名称" min-width="170" show-overflow-tooltip />
        <el-table-column label="执行频度" min-width="190">
          <template #default="{ row }">
            <div class="freq-cell">
              <span>{{ freqLabel(row.freqType) }}</span>
              <span class="freq-detail">{{ freqDetail(row) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="作业数" width="85" align="center">
          <template #default="{ row }">{{ jobCount(row.graphDef) }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="160">
          <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
        </el-table-column>
        <el-table-column prop="status" label="生效状态" width="100" align="center">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '生效' : '未生效' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" :loading="executingId === row.id" @click="execute(row)">执行</el-button>
            <el-button link type="primary" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
            <el-button link type="primary" @click="openView(row)">查看</el-button>
            <el-button link type="primary" @click="copy(row)">复制</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:14px;justify-content:flex-end" layout="total,prev,pager,next"
                     :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
                     @current-change="load()" />
    </section>

    <!-- 新增 / 修改 -->
    <el-dialog v-model="dialog" :title="form.id ? '修改计划' : '新增计划'" width="min(94vw, 1580px)" top="3vh" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="计划编码" prop="planCode"><el-input v-model="form.planCode" :disabled="!!form.id" placeholder="如 PLAN_DAILY_SYNC" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="计划名称" prop="planName"><el-input v-model="form.planName" placeholder="如 每日报送数据加工" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="执行频度" prop="freqType">
              <el-radio-group v-model="form.freqType">
                <el-radio-button value="DAILY">按日</el-radio-button>
                <el-radio-button value="MONTHLY">按月</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="8"><el-form-item label="执行时刻" prop="runTime"><el-time-picker v-model="form.runTime" value-format="HH:mm" format="HH:mm" placeholder="如 02:30" style="width:100%" /></el-form-item></el-col>
          <el-col :span="8">
            <el-form-item v-if="form.freqType === 'MONTHLY'" label="每月第几天" prop="dayOfMonth">
              <el-input-number v-model="form.dayOfMonth" :min="1" :max="31" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="生效开始"><el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="生效结束"><el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="生效状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /><span class="tip">停用后不参与自动调度</span></el-form-item></el-col>
        </el-row>
        <el-form-item label="作业编排" prop="graphDef">
          <JobGraphEditor v-model="form.graphDef" :jobs="jobs" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog = false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>

    <!-- 查看 -->
    <el-dialog v-model="viewDialog" title="计划详情" width="min(94vw, 1580px)" top="3vh" destroy-on-close>
      <el-descriptions :column="3" border size="small">
        <el-descriptions-item label="计划编码">{{ viewRow.planCode }}</el-descriptions-item>
        <el-descriptions-item label="计划名称">{{ viewRow.planName }}</el-descriptions-item>
        <el-descriptions-item label="执行频度">{{ freqLabel(viewRow.freqType) }} · {{ freqDetail(viewRow) }}</el-descriptions-item>
        <el-descriptions-item label="生效状态">{{ viewRow.status === 1 ? '生效' : '未生效' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatTime(viewRow.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="更新时间">{{ formatTime(viewRow.updateTime) }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="3">{{ viewRow.remark || '—' }}</el-descriptions-item>
      </el-descriptions>
      <div class="detail-sub">作业编排（{{ jobCount(viewRow.graphDef) }} 个作业）</div>
      <JobGraphEditor :model-value="viewRow.graphDef || ''" :jobs="jobs" readonly />
      <template #footer><el-button @click="viewDialog = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import JobGraphEditor from '../../components/JobGraphEditor.vue'

const list = ref([]), total = ref(0), loading = ref(false), jobs = ref([])
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', status: null })
const dialog = ref(false), formRef = ref(), executingId = ref('')
const form = reactive({ id: '', planCode: '', planName: '', freqType: 'DAILY', runTime: '02:30', dayOfMonth: 1, startTime: '', endTime: '', status: 1, remark: '', graphDef: '' })
const rules = {
  planCode: [{ required: true, message: '请输入计划编码', trigger: 'blur' }],
  planName: [{ required: true, message: '请输入计划名称', trigger: 'blur' }],
  freqType: [{ required: true, message: '请选择执行频度', trigger: 'change' }],
  runTime: [{ required: true, message: '请选择执行时刻', trigger: 'change' }],
  dayOfMonth: [{ required: true, message: '请选择每月第几天', trigger: 'change' }],
  graphDef: [{ validator: (r, v, cb) => {
    try { const g = v ? JSON.parse(v) : {}; cb(g.nodes && g.nodes.length ? undefined : new Error('请至少编排一个作业')) }
    catch { cb(new Error('请至少编排一个作业')) }
  }, trigger: 'change' }]
}
const viewDialog = ref(false), viewRow = ref({})
const formatTime = v => v ? String(v).replace('T', ' ').slice(0, 19) : '—'
const freqLabel = type => ({ DAILY: '按日', MONTHLY: '按月' }[type] || type)
const freqDetail = row => {
  const time = row.runTime || '—'
  return row.freqType === 'MONTHLY' ? `每月 ${row.dayOfMonth || 1} 日 ${time}` : `每日 ${time}`
}
const jobCount = def => { try { return (def ? JSON.parse(def).nodes || [] : []).length } catch { return 0 } }

async function loadJobs() {
  try { jobs.value = (await request.get('/schedule/job/list')).data || [] } catch { jobs.value = [] }
}
async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.get('/schedule/plan/page', { params: query })
    list.value = res.data.records
    total.value = res.data.total
  } finally { loading.value = false }
}
function reset() {
  Object.assign(form, { id: '', planCode: '', planName: '', freqType: 'DAILY', runTime: '02:30', dayOfMonth: 1, startTime: '', endTime: '', status: 1, remark: '', graphDef: '' })
}
function openAdd() { reset(); dialog.value = true }
function openEdit(row) {
  reset()
  Object.assign(form, row)
  if (!form.graphDef && row.jobId) {
    form.graphDef = JSON.stringify({ nodes: [{ id: 'n1', jobId: row.jobId, x: 40, y: 40 }], edges: [] })
  }
  dialog.value = true
}
function openView(row) { viewRow.value = row; viewDialog.value = true }
async function save() {
  await formRef.value.validate()
  try {
    await ElMessageBox.confirm(
      form.id ? `确认保存对计划「${form.planName}」的修改？` : `确认新增计划「${form.planName}」？`,
      '保存确认', { type: 'info', confirmButtonText: '确定保存', cancelButtonText: '取消' }
    )
  } catch { return }
  await request.post('/schedule/plan', form)
  ElMessage.success('保存成功')
  dialog.value = false
  load()
}
async function execute(row) {
  try {
    await ElMessageBox.confirm(
      `确认立即执行计划「${row.planName}」？将按编排触发其全部作业运行。`,
      '执行确认', { type: 'warning', confirmButtonText: '确认执行', cancelButtonText: '取消' }
    )
  } catch { return }
  executingId.value = row.id
  try {
    await request.post(`/schedule/plan/${row.id}/execute`)
    ElMessage.success('计划已执行，可在「调度监控」查看运行结果')
    load()
  } catch (e) { ElMessage.error(e?.message || '计划执行失败') }
  finally { executingId.value = '' }
}
async function copy(row) {
  await ElMessageBox.confirm(`确认复制计划「${row.planName}」？副本默认未生效。`, '提示', { type: 'info' })
  await request.post(`/schedule/plan/${row.id}/copy`)
  ElMessage.success('复制成功')
  load()
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除计划「${row.planName}」？`, '提示', { type: 'warning' })
  await request.delete(`/schedule/plan/${row.id}`)
  ElMessage.success('删除成功')
  load()
}
onMounted(async () => { await loadJobs(); load() })
</script>

<style scoped>
.sch-plan { display: flex; }
.main-panel { flex: 1; min-width: 0; background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: var(--wb-radius-lg); padding: var(--wb-card-pad); box-shadow: var(--wb-shadow); }
.panel-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.panel-head h2 { margin: 0; font-size: 17px; font-weight: 600; color: var(--wb-ink); }
.sub { margin: 4px 0 0; font-size: 12px; color: var(--wb-ink-3); }
.filter-bar { margin-bottom: 4px; }
.freq-cell { display: flex; flex-direction: column; line-height: 1.35; }
.freq-detail { font-size: 11px; color: var(--wb-ink-3); }
.tip { color: var(--wb-ink-3); font-size: 12px; margin-left: 8px; }
.detail-sub { font-size: 13px; font-weight: 600; margin: 14px 0 8px; color: var(--wb-ink); }
</style>
