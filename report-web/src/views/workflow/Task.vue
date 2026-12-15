<template>
  <div>
    <el-card>
      <template #header>
        <div class="card-head">
          <div class="head-left">
            <span class="page-title">{{ isDone ? '已办事项' : '待办事项' }}</span>
            <el-tag size="small" :type="isDone ? 'info' : 'warning'">共 {{ total }} 条</el-tag>
          </div>
          <div class="head-right">
            <el-button v-if="moduleId" @click="$router.push('/module/home?moduleId=' + moduleId)">返回驾驶舱</el-button>
            <el-button v-if="!isDone" type="warning" :disabled="!selected.length" @click="batchValidate">
              批量校验{{ selected.length ? ' (' + selected.length + ')' : '' }}
            </el-button>
            <el-button v-if="!isDone" type="success" :disabled="!selected.length" @click="batchPass">
              批量通过{{ selected.length ? ' (' + selected.length + ')' : '' }}
            </el-button>
            <el-button type="primary" :disabled="!selected.length" @click="batchDownload">批量下载</el-button>
          </div>
        </div>
      </template>

      <el-tabs v-model="stage" @tab-change="onStageChange">
        <el-tab-pane name="OPERATE">
          <template #label>数据经办<span v-if="stageCounts.operate && !isDone" class="tab-badge">{{ stageCounts.operate }}</span></template>
        </el-tab-pane>
        <el-tab-pane name="REVIEW">
          <template #label>数据审核<span v-if="stageCounts.review && !isDone" class="tab-badge">{{ stageCounts.review }}</span></template>
        </el-tab-pane>
      </el-tabs>

      <div class="filter-bar">
        <el-select v-model="filters.modelName" placeholder="报表名称" clearable filterable size="small"
          style="width:220px" @change="search" @clear="search">
          <el-option v-for="m in modelOptions" :key="m.id" :label="m.modelName" :value="m.modelName" />
        </el-select>
        <el-date-picker v-model="filters.periodRange" type="daterange" size="small" unlink-panels
          value-format="YYYYMMDD" format="YYYY-MM-DD" range-separator="至"
          start-placeholder="期数起" end-placeholder="期数止" style="width:250px" />
        <el-tree-select v-model="filters.orgName" :data="orgTree" node-key="orgName"
          :props="{ label: 'orgName', children: 'children', value: 'orgName' }"
          placeholder="机构" clearable filterable check-strictly check-on-click-node default-expand-all
          size="small" style="width:190px" />
        <el-button size="small" type="primary" @click="search">查询</el-button>
        <el-button size="small" @click="reset">重置</el-button>
      </div>

      <el-table :data="list" border stripe v-loading="loading" @selection-change="s => selected = s">
        <el-table-column type="selection" width="45" />
        <el-table-column label="报表名称" min-width="230">
          <template #default="{ row }">
            <el-button link type="primary" @click="openReportData(row)">
              {{ row.modelName || row.instanceTitle || '（未关联报表）' }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column prop="orgName" label="机构名称" width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.orgName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="period" label="期数" width="100" align="center">
          <template #default="{ row }">{{ row.period || '—' }}</template>
        </el-table-column>
        <el-table-column label="校验状态" width="105" align="center">
          <template #default="{ row }">
            <el-button v-if="row.validationStatus === 'FAILED'" link type="danger" @click="showFailures(row)">
              未通过
            </el-button>
            <el-tag v-else-if="row.validationStatus === 'PASSED'" size="small" type="success">已通过</el-tag>
            <el-tag v-else size="small" type="info">未校验</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="nodeName" label="审批节点" width="115" show-overflow-tooltip />
        <el-table-column prop="assigneeName" label="审批人" width="95" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="90" align="center">
          <template #default="{ row }"><el-tag :type="taskStatusType(row.status)">{{ taskStatusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="审批意见" width="90" align="center">
          <template #default="{ row }">
            <el-button v-if="row.opinion" link type="primary" @click="showOpinion(row)">查看</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="到达时间" width="155">
          <template #default="{ row }">{{ fmt(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openReportData(row)">处理</el-button>
            <el-button link type="primary" @click="openFlow(row)">流程图</el-button>
            <template v-if="row.status === 'PENDING'">
              <el-button link type="success" @click="openApprove(row, 'APPROVE')">通过</el-button>
              <el-button link type="danger" @click="openApprove(row, 'REJECT')">驳回</el-button>
              <el-button v-if="row.canDelete" link type="warning" @click="deleteTodo(row)">删除</el-button>
            </template>
            <el-button v-else-if="isDone && row.canWithdraw" link type="warning" @click="withdraw(row)">撤回</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        :page-sizes="[20, 50, 100]" @current-change="load" @size-change="onSizeChange" />
    </el-card>

    <!-- 批量校验结果 -->
    <el-dialog v-model="validateDialog" title="批量校验结果" width="600px">
      <el-table :data="validateResults" border size="small">
        <el-table-column prop="modelName" label="报表名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="period" label="期数" width="110" align="center" />
        <el-table-column label="校验状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'FAILED' ? 'danger' : 'success'">
              {{ row.status === 'FAILED' ? '未通过' : '已通过' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="问题" min-width="150">
          <template #default="{ row }">错误 {{ row.errorCount || 0 }} / 警告 {{ row.warnCount || 0 }}</template>
        </el-table-column>
      </el-table>
      <template #footer><el-button @click="validateDialog = false">关闭</el-button></template>
    </el-dialog>

    <!-- 审批意见 -->
    <el-dialog v-model="opinionDialog" title="审批意见" width="520px">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="报表">{{ opinionRow.modelName || opinionRow.instanceTitle || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审批节点">{{ opinionRow.nodeName }}</el-descriptions-item>
        <el-descriptions-item label="审批人">{{ opinionRow.assigneeName }}</el-descriptions-item>
        <el-descriptions-item label="审批意见">
          <div class="opinion-text">{{ opinionRow.opinion }}</div>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer><el-button @click="opinionDialog = false">关闭</el-button></template>
    </el-dialog>

    <!-- 校验未通过时的强制通过提示 -->
    <el-dialog v-model="forceDialog" title="校验未通过提示" width="470px">
      <div class="force-text">
        「{{ forceRow.modelName || '该报表' }}」{{ forceRow.period || '' }} 存在未通过的校验，
        是否强制通过？
      </div>
      <template #footer>
        <el-button @click="forceDialog = false">取消</el-button>
        <el-button type="primary" @click="gotoValidation">去处理</el-button>
        <el-button type="danger" @click="forceApprove">强制通过</el-button>
      </template>
    </el-dialog>

    <!-- 审批 -->
    <el-dialog v-model="approveDialog" :title="approveForm.result === 'APPROVE' ? '审批通过' : '审批驳回'" width="520px">
      <el-form label-width="80px">
        <el-form-item label="意见模板">
          <el-select v-model="pickedTemplate" placeholder="选择常用语（可选）" clearable style="width:100%"
            @change="v => approveForm.opinion = v">
            <el-option v-for="t in templates" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="审批意见">
          <el-input v-model="approveForm.opinion" type="textarea" :rows="3" placeholder="请输入审批意见" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveDialog = false">取消</el-button>
        <el-button :type="approveForm.result === 'APPROVE' ? 'success' : 'danger'" @click="doApprove">确定</el-button>
      </template>
    </el-dialog>

    <!-- 流程图 -->
    <el-drawer v-model="flowDrawer" title="流程图" size="62%">
      <div v-if="detail.instance" class="flow-wrap">
        <el-descriptions :column="4" border size="small" style="margin-bottom:18px">
          <el-descriptions-item label="报表">{{ detail.instance.title }}</el-descriptions-item>
          <el-descriptions-item label="期次">{{ flowPeriod || '—' }}</el-descriptions-item>
          <el-descriptions-item label="发起人">{{ detail.instance.initiatorName }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="instanceStatusType(detail.instance.status)">{{ instanceStatusLabel(detail.instance.status) }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>

        <el-steps v-if="flowNodes.length" :active="activeIndex" align-center finish-status="success" class="flow-steps">
          <el-step v-for="n in flowNodes" :key="n.nodeCode" :title="n.nodeName || n.nodeCode" :status="nodeStatus(n)">
            <template #description>
              <div class="step-desc">{{ nodeDesc(n) }}</div>
              <div v-if="nodeUsers(n).length" class="step-users">处理人：{{ nodeUsers(n).join('、') }}</div>
            </template>
          </el-step>
        </el-steps>
        <el-empty v-else description="暂无流程节点配置" :image-size="70" />

        <div class="timeline-title">流转轨迹</div>
        <el-timeline>
          <el-timeline-item v-for="h in detail.history" :key="h.id" :timestamp="fmt(h.createTime)" placement="top">
            <el-card shadow="never">
              <b>{{ actionLabel(h.action) }}</b>
              <div class="tl-text">{{ h.operatorName }} {{ h.opinion || '' }}</div>
            </el-card>
          </el-timeline-item>
        </el-timeline>
      </div>
      <el-empty v-else description="流程信息加载中" :image-size="70" />
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { notifyTodoChanged, onTodoChanged } from '../../utils/todoBus'
import { loadModels as loadModelRows, loadOrgTree } from '../../utils/meta'
import { periodRangeParams } from '../../utils/period'

const route = useRoute()
const router = useRouter()
const moduleId = ref(route.query.moduleId || '')
const tab = ref(route.query.tab === 'done' ? 'done' : 'todo')
const isDone = computed(() => tab.value === 'done')

const stage = ref(route.query.stage === 'REVIEW' ? 'REVIEW' : 'OPERATE')
const stageCounts = ref({ total: 0, operate: 0, review: 0 })
async function loadStageCounts() {
  try {
    const mid = moduleId.value || sessionStorage.getItem('activeModuleId') || ''
    const res = await request.get('/workflow/task/counts', { params: mid && !['system','schedule','meta','monitor','menu-message-center','overview'].includes(mid) ? { moduleId: mid } : {} })
    stageCounts.value = res.data || { total: 0, operate: 0, review: 0 }
  } catch { stageCounts.value = { total: 0, operate: 0, review: 0 } }
}
const list = ref([])
const total = ref(0)
const loading = ref(false)
const selected = ref([])
const orgTree = ref([])
const modelOptions = ref([])

const filters = reactive({ modelName: '', periodRange: [], orgName: '' })
const query = reactive({ status: 'PENDING', moduleId: moduleId.value, stage: 'OPERATE', pageNum: 1, pageSize: 20 })

const templates = ref([])
const pickedTemplate = ref('')
const approveDialog = ref(false)
const approveForm = reactive({ taskId: '', result: 'APPROVE', opinion: '' })

const opinionDialog = ref(false)
const opinionRow = ref({})

const validateDialog = ref(false)
const validateResults = ref([])

const forceDialog = ref(false)
const forceRow = ref({})

const flowDrawer = ref(false)
const detail = ref({})
const flowPeriod = ref('')

const flowNodes = computed(() => (detail.value.nodes || []).slice().sort((a, b) => (a.sortNo || 0) - (b.sortNo || 0)))
const activeIndex = computed(() => {
  const code = detail.value.instance?.currentNodeCode
  const idx = flowNodes.value.findIndex(n => n.nodeCode === code)
  return idx < 0 ? 0 : idx
})

const taskStatusLabel = s => ({ PENDING: '待处理', APPROVED: '已通过', REJECTED: '已驳回', SKIPPED: '已跳过' }[s] || s)
const taskStatusType = s => ({ PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', SKIPPED: 'info' }[s] || 'info')
const actionLabel = a => ({ START: '流程发起', APPROVE: '审批通过', REJECT: '审批驳回', RETURN: '退回节点', NEXT: '流转节点', CANCEL: '流程撤销', COMPLETE: '流程结束' }[a] || a)
const instanceStatusLabel = s => ({ RUNNING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', CANCELED: '已撤销', CANCELLED: '已撤销' }[s] || s)
const instanceStatusType = s => ({ RUNNING: 'warning', APPROVED: 'success', REJECTED: 'danger', CANCELED: 'info', CANCELLED: 'info' }[s] || 'info')
const fmt = v => (v ? String(v).replace('T', ' ').slice(0, 19) : '—')

function nodeTasks(node) { return (detail.value.tasks || []).filter(t => t.nodeCode === node.nodeCode) }
function nodeUsers(node) { return (detail.value.nodeUsers || {})[node.nodeCode] || [] }
function nodeStatus(node) {
  const ts = nodeTasks(node)
  if (ts.some(t => t.status === 'REJECTED')) return 'error'
  if (ts.some(t => t.status === 'APPROVED')) return 'success'
  if (detail.value.instance?.currentNodeCode === node.nodeCode) return 'process'
  return 'wait'
}
function nodeDesc(node) {
  const ts = nodeTasks(node)
  const done = ts.find(t => t.status === 'APPROVED') || ts.find(t => t.status === 'REJECTED')
  if (done) return `${done.assigneeName || ''} ${fmt(done.approveTime)}`
  const pending = ts.find(t => t.status === 'PENDING')
  if (pending) return `待${pending.assigneeName || ''}处理`
  return detail.value.instance?.currentNodeCode === node.nodeCode ? '处理中' : '未开始'
}

async function load() {
  query.status = isDone.value ? '' : 'PENDING'
  query.moduleId = moduleId.value
  query.stage = stage.value
  query.modelName = filters.modelName || undefined
  query.orgName = filters.orgName || undefined
  Object.assign(query, periodRangeParams(filters.periodRange, undefined))
  loading.value = true
  try {
    const res = await request.get('/workflow/task/page', { params: query })
    list.value = res.data.records || []
    total.value = res.data.total || 0
    selected.value = []
  } catch (e) {
    list.value = []
    total.value = 0
  } finally { loading.value = false }
}

function search() { query.pageNum = 1; load() }
function reset() {
  filters.modelName = ''
  filters.periodRange = []
  filters.orgName = ''
  query.pageNum = 1
  load()
}
function onStageChange() { query.pageNum = 1; load() }
function onSizeChange() { query.pageNum = 1; load() }

async function loadOrgs() {
  try { orgTree.value = (await loadOrgTree()) || [] }
  catch { orgTree.value = [] }
}

async function loadModels() {
  try {
    const params = moduleId.value ? { parentField: 'moduleId', parentValue: moduleId.value } : {}
    const list = (await loadModelRows(params)) || []
    modelOptions.value = list.filter(m => m.status === 1).map(m => ({ id: m.id, modelName: m.modelName }))
  } catch { modelOptions.value = [] }
}

function openReportData(row) {
  if (!row.modelId) { ElMessage.warning('该任务未关联报表模型'); return }
  router.push({
    path: '/workflow/task/data',
    query: {
      modelId: row.modelId, period: row.period, instanceId: row.instanceId,
      taskId: row.id, name: row.modelName, orgName: row.orgName, moduleId: moduleId.value, tab: tab.value, stage: stage.value
    }
  })
}

function showOpinion(row) { opinionRow.value = row; opinionDialog.value = true }

function openApprove(row, result) {
  // 校验未通过时先提示，用户可选择去处理或强制通过
  if (result === 'APPROVE' && row.validationStatus === 'FAILED') {
    forceRow.value = row
    forceDialog.value = true
    return
  }
  showApproveDialog(row, result)
}

function showApproveDialog(row, result) {
  approveForm.taskId = row.id
  approveForm.result = result
  approveForm.opinion = ''
  pickedTemplate.value = ''
  approveDialog.value = true
}

function gotoValidation() {
  const row = forceRow.value
  forceDialog.value = false
  if (!row.modelId || !row.period) { ElMessage.warning('该任务未关联报表或期数'); return }
  router.push({
    path: '/module/validate',
    query: {
      moduleId: moduleId.value || row.moduleId || '',
      period: row.period,
      modelId: row.modelId
    }
  })
}

function forceApprove() {
  const row = forceRow.value
  forceDialog.value = false
  showApproveDialog(row, 'APPROVE')
}

async function doApprove() {
  await request.post('/workflow/task/approve', approveForm)
  ElMessage.success('审批完成')
  approveDialog.value = false
  load()
  notifyTodoChanged()
}

async function batchPass() {
  if (!selected.value.length) return
  const failed = selected.value.filter(t => t.validationStatus === 'FAILED').length
  const message = failed
    ? `所选任务中有 ${failed} 条存在未通过的校验，强制通过后仍会按当前数据流转，确认批量通过 ${selected.value.length} 个任务？`
    : `确认批量通过 ${selected.value.length} 个任务？`
  await ElMessageBox.confirm(message, failed ? '存在校验未通过' : '批量通过', { type: 'warning',
    confirmButtonText: failed ? '强制通过' : '确定' })
  const payload = selected.value.map(t => ({ taskId: t.id, result: 'APPROVE', opinion: '批量通过' }))
  const res = await request.post('/workflow/task/batch-approve', payload)
  const d = res.data || {}
  if (d.failed) ElMessage.warning(`成功 ${d.success} 条，失败 ${d.failed} 条：${(d.messages || []).slice(0, 3).join('；')}`)
  else ElMessage.success(`已批量通过 ${d.success || 0} 条`)
  selected.value = []
  load()
  notifyTodoChanged()
}

async function batchValidate() {
  const items = selected.value.filter(t => t.modelId && t.period)
  if (!items.length) { ElMessage.warning('所选任务未关联报表'); return }
  const periods = [...new Set(items.map(t => t.period))]
  if (periods.length > 1) { ElMessage.warning('批量校验仅支持同一期数，请重新选择'); return }
  loading.value = true
  try {
    const res = await request.post('/validation/period/run', {
      period: periods[0],
      modelIds: [...new Set(items.map(t => t.modelId))]
    })
    validateResults.value = res.data || []
    validateDialog.value = true
    const failed = validateResults.value.filter(r => r.status === 'FAILED').length
    ElMessage[failed ? 'warning' : 'success'](
      failed ? `${failed} 张报表校验未通过` : `全部 ${validateResults.value.length} 张报表校验通过`)
    selected.value = []
    load()
  } catch (e) {
    ElMessage.error('校验执行失败')
  } finally { loading.value = false }
}

function showFailures(row) {
  if (!row.modelId || !row.period) {
    ElMessage.warning('该任务未关联报表或期数')
    return
  }
  router.push({
    path: '/module/validate',
    query: {
      moduleId: moduleId.value || row.moduleId || '',
      period: row.period,
      modelId: row.modelId
    }
  })
}

async function batchDownload() {
  if (!selected.value.length) return
  const taskIds = selected.value.map(t => t.id)
  const res = await request.post('/report/data/export', { taskIds }, { responseType: 'blob' })
  const blob = res.data instanceof Blob ? res.data : new Blob([res.data])
  const cd = res.headers?.['content-disposition'] || ''
  let name = taskIds.length === 1 ? ((selected.value[0].modelName || '报表数据') + '_' + (selected.value[0].period || '') + '.xlsx') : '报表数据.zip'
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

async function deleteTodo(row) {
  await ElMessageBox.confirm('删除后该表该期可重新生成报表，是否删除当期全部数据报送待办？', '删除数据报送待办', { type: 'warning' })
  const res = await request.post('/workflow/task/delete-todo', null, { params: { taskId: row.id } })
  ElMessage.success(`已删除 ${res.data || 0} 条待办`)
  load()
  notifyTodoChanged()
}

async function deleteDone(row) {
  await ElMessageBox.confirm(
    '删除后该事项将从已办中移除且不可恢复，同一报表同一期次可重新生成待办，是否删除？',
    '删除已办事项', { type: 'warning', confirmButtonText: '删除' })
  const res = await request.post('/workflow/task/delete-done', null, { params: { taskId: row.id } })
  ElMessage.success(`已删除该事项（${res.data || 0} 条任务记录）`)
  load()
  notifyTodoChanged()
}

async function withdraw(row) {
  await ElMessageBox.confirm(
    '撤回后该事项退回你的待办，需重新审批，是否继续？',
    '撤回事项', { type: 'warning', confirmButtonText: '撤回' })
  await request.post('/workflow/task/withdraw', null, { params: { taskId: row.id } })
  ElMessage.success('已撤回，事项已退回待办')
  load()
  notifyTodoChanged()
}

async function openFlow(row) {
  flowDrawer.value = true
  detail.value = {}
  flowPeriod.value = row.period || ''
  try {
    const res = (await request.get(`/workflow/instance/${row.instanceId}`)).data
    detail.value = res || {}
  } catch { detail.value = {} }
}

async function loadTemplates() {
  try { templates.value = (await request.get('/workflow/task/opinion-templates')).data || [] } catch { templates.value = [] }
}

watch(() => route.fullPath, () => {
  const changed = moduleId.value !== (route.query.moduleId || '')
  tab.value = route.query.tab === 'done' ? 'done' : 'todo'
  moduleId.value = route.query.moduleId || ''
  query.pageNum = 1
  if (changed) { filters.modelName = ''; loadModels(); loadStageCounts() }
  load()
})

let offTodoChanged = null
onMounted(() => {
  load(); loadStageCounts(); loadTemplates(); loadOrgs(); loadModels()
  offTodoChanged = onTodoChanged(() => { load(); loadStageCounts() })
})
onUnmounted(() => { if (offTodoChanged) offTodoChanged() })
</script>

<style scoped>
.card-head { display: flex; justify-content: space-between; align-items: center; }
.head-left { display: flex; align-items: center; gap: 10px; }
.page-title { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.head-right { display: flex; gap: 8px; }
.filter-bar { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; flex-wrap: wrap; }
.pager { margin-top: 14px; justify-content: flex-end; }
.muted { color: var(--wb-ink-4); }
.opinion-text { white-space: pre-wrap; line-height: 1.6; }
.flow-wrap { padding: 4px 2px; }
.flow-steps { margin: 8px 0 22px; }
.step-desc { font-size: 12px; color: var(--wb-ink-3); }
.step-users { font-size: 11px; color: var(--wb-ink-3); margin-top: 2px; max-width: 160px; line-height: 1.5; }
.timeline-title { font-weight: 600; margin: 6px 0 12px; color: var(--wb-ink); }
.tl-text { color: var(--wb-ink-2); font-size: 13px; margin-top: 4px; }
.force-text { line-height: 1.8; color: var(--wb-ink); }
.tab-badge { display: inline-block; margin-left: 6px; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 8px; background: #f56c6c; color: #fff; font-size: 11px; line-height: 16px; text-align: center; }
</style>
