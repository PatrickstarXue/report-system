<template>
  <div class="sch-monitor">
    <section class="main-panel">
      <div class="panel-head">
        <div>
          <h2>调度监控</h2>
          <p class="sub">查看计划与作业的执行状态、进度与耗时，支持多选批量重运行与删除</p>
        </div>
        <div class="status-filter">
          <button v-for="s in statusOptions" :key="s.value" type="button" class="status-btn"
                  :class="{ active: activeStatus === s.value }" @click="pickStatus(s.value)">{{ s.label }}</button>
        </div>
      </div>

      <el-tabs v-model="activeTab" class="monitor-tabs">
        <el-tab-pane label="计划监控" name="plan">
          <div class="tool-bar">
            <el-input v-model="planQuery.keyword" size="small" clearable placeholder="计划名称/期次/结果" style="width:220px" @keyup.enter="loadPlans(1)" />
            <el-button size="small" type="primary" @click="loadPlans(1)">查询</el-button>
            <div class="tool-spacer" />
            <el-button size="small" type="warning" :disabled="!planSel.length" @click="batchRerun('plan')">批量重运行</el-button>
            <el-button size="small" type="danger" :disabled="!planSel.length" @click="batchDelete('plan')">批量删除</el-button>
          </div>
          <el-table ref="planTableRef" :data="planList" border stripe size="small" v-loading="planLoading"
                    @selection-change="rows => planSel = rows">
            <el-table-column type="selection" width="42" align="center" />
            <el-table-column prop="planName" label="计划名称" min-width="160" show-overflow-tooltip />
            <el-table-column prop="period" label="期数" width="105" align="center" />
            <el-table-column label="作业频度" width="150">
              <template #default="{ row }">{{ freqText(row.freqType) }}</template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="95" align="center">
              <template #default="{ row }"><el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" width="160">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="进度" width="150">
              <template #default="{ row }">
                <div class="progress-cell">
                  <el-progress :percentage="progressOf(row)" :stroke-width="6" :show-text="false"
                               :status="row.status === 'FAILED' ? 'exception' : row.status === 'SUCCESS' ? 'success' : undefined" />
                  <span class="progress-num">{{ row.doneJobs || 0 }}/{{ row.totalJobs || 0 }}（{{ progressOf(row) }}%）</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="startTime" label="开始时间" width="160">
              <template #default="{ row }">{{ formatTime(row.startTime) }}</template>
            </el-table-column>
            <el-table-column prop="endTime" label="结束时间" width="160">
              <template #default="{ row }">{{ formatTime(row.endTime) }}</template>
            </el-table-column>
            <el-table-column label="运行时间" width="100" align="center">
              <template #default="{ row }">{{ duration(row.costMs) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="185" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="warning" @click="rerun('plan', row)">重新运行</el-button>
                <el-button link type="primary" @click="openView(row)">查看</el-button>
                <el-button link type="danger" @click="remove('plan', row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination style="margin-top:14px;justify-content:flex-end" layout="total,prev,pager,next"
                         :total="planTotal" v-model:current-page="planQuery.pageNum" v-model:page-size="planQuery.pageSize"
                         @current-change="loadPlans()" />
        </el-tab-pane>

        <el-tab-pane label="作业监控" name="job">
          <div class="tool-bar">
            <el-input v-model="jobQuery.keyword" size="small" clearable placeholder="作业名称/期次/结果" style="width:220px" @keyup.enter="loadJobs(1)" />
            <el-button size="small" type="primary" @click="loadJobs(1)">查询</el-button>
            <div class="tool-spacer" />
            <el-button size="small" type="warning" :disabled="!jobSel.length" @click="batchRerun('job')">批量重运行</el-button>
            <el-button size="small" type="danger" :disabled="!jobSel.length" @click="batchDelete('job')">批量删除</el-button>
          </div>
          <el-table ref="jobTableRef" :data="jobList" border stripe size="small" v-loading="jobLoading"
                    @selection-change="rows => jobSel = rows">
            <el-table-column type="selection" width="42" align="center" />
            <el-table-column prop="jobName" label="作业名称" min-width="180" show-overflow-tooltip />
            <el-table-column prop="period" label="期数" width="110" align="center">
              <template #default="{ row }">{{ row.period || '—' }}</template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100" align="center">
              <template #default="{ row }"><el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="startTime" label="开始时间" width="165">
              <template #default="{ row }">{{ formatTime(row.startTime) }}</template>
            </el-table-column>
            <el-table-column prop="endTime" label="结束时间" width="165">
              <template #default="{ row }">{{ formatTime(row.endTime) }}</template>
            </el-table-column>
            <el-table-column label="运行时间" width="110" align="center">
              <template #default="{ row }">{{ duration(row.costMs) }}</template>
            </el-table-column>
          </el-table>
          <el-pagination style="margin-top:14px;justify-content:flex-end" layout="total,prev,pager,next"
                         :total="jobTotal" v-model:current-page="jobQuery.pageNum" v-model:page-size="jobQuery.pageSize"
                         @current-change="loadJobs()" />
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="viewDialog" title="计划运行详情" width="860px" destroy-on-close>
      <el-descriptions :column="3" border size="small">
        <el-descriptions-item label="计划名称">{{ viewRow.planName }}</el-descriptions-item>
        <el-descriptions-item label="期数">{{ viewRow.period }}</el-descriptions-item>
        <el-descriptions-item label="状态"><el-tag :type="statusType(viewRow.status)" size="small">{{ statusLabel(viewRow.status) }}</el-tag></el-descriptions-item>
        <el-descriptions-item label="作业频度">{{ freqText(viewRow.freqType) }}</el-descriptions-item>
        <el-descriptions-item label="进度">{{ viewRow.doneJobs || 0 }}/{{ viewRow.totalJobs || 0 }}（{{ progressOf(viewRow) }}%）</el-descriptions-item>
        <el-descriptions-item label="运行时间">{{ duration(viewRow.costMs) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatTime(viewRow.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="开始时间">{{ formatTime(viewRow.startTime) }}</el-descriptions-item>
        <el-descriptions-item label="结束时间">{{ formatTime(viewRow.endTime) }}</el-descriptions-item>
        <el-descriptions-item label="结果信息" :span="3">{{ viewRow.message || '—' }}</el-descriptions-item>
      </el-descriptions>
      <div class="detail-sub">作业执行明细</div>
      <el-table :data="runJobs" border stripe size="small" v-loading="runLoading">
        <el-table-column prop="jobName" label="作业名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="95" align="center">
          <template #default="{ row }"><el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="startTime" label="开始时间" width="160"><template #default="{ row }">{{ formatTime(row.startTime) }}</template></el-table-column>
        <el-table-column prop="endTime" label="结束时间" width="160"><template #default="{ row }">{{ formatTime(row.endTime) }}</template></el-table-column>
        <el-table-column label="运行时间" width="100" align="center"><template #default="{ row }">{{ duration(row.costMs) }}</template></el-table-column>
        <el-table-column prop="message" label="结果" min-width="180" show-overflow-tooltip />
      </el-table>
      <template #footer><el-button @click="viewDialog = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const statusOptions = [
  { label: '全部', value: '' }, { label: '成功', value: 'SUCCESS' },
  { label: '失败', value: 'FAILED' }, { label: '运行中', value: 'RUNNING' },
  { label: '未运行', value: 'NOT_RUN' }
]
const activeStatus = ref(''), activeTab = ref('plan')
const planList = ref([]), planTotal = ref(0), planLoading = ref(false), planSel = ref([]), planTableRef = ref()
const jobList = ref([]), jobTotal = ref(0), jobLoading = ref(false), jobSel = ref([]), jobTableRef = ref()
const planQuery = reactive({ pageNum: 1, pageSize: 20, status: '', keyword: '' })
const jobQuery = reactive({ pageNum: 1, pageSize: 20, status: '', keyword: '' })
const viewDialog = ref(false), viewRow = ref({}), runJobs = ref([]), runLoading = ref(false)
let timer = null

const statusLabel = s => ({ SUCCESS: '成功', FAILED: '失败', RUNNING: '执行中', NOT_RUN: '未运行' }[s] || s || '—')
const statusType = s => ({ SUCCESS: 'success', FAILED: 'danger', RUNNING: 'warning', NOT_RUN: 'info' }[s] || 'info')
const freqText = f => ({ DAILY: '按日', MONTHLY: '按月' }[f] || f || '—')
const formatTime = v => v ? String(v).replace('T', ' ').slice(0, 19) : '—'
const progressOf = row => {
  const total = Number(row.totalJobs || 0)
  return total > 0 ? Math.min(100, Math.round(((row.doneJobs || 0) / total) * 100)) : 0
}
const duration = ms => {
  if (ms == null) return '—'
  if (ms < 1000) return ms + 'ms'
  if (ms < 60000) return (ms / 1000).toFixed(1) + 's'
  return `${Math.floor(ms / 60000)}m${Math.round((ms % 60000) / 1000)}s`
}
async function loadPlans(page) {
  if (page) planQuery.pageNum = page
  planLoading.value = true
  try {
    const res = await request.get('/schedule/monitor/plan/page', { params: planQuery })
    planList.value = res.data.records
    planTotal.value = res.data.total
  } finally { planLoading.value = false }
}
async function loadJobs(page) {
  if (page) jobQuery.pageNum = page
  jobLoading.value = true
  try {
    const res = await request.get('/schedule/monitor/job/page', { params: jobQuery })
    jobList.value = res.data.records
    jobTotal.value = res.data.total
  } finally { jobLoading.value = false }
}
function reload() { activeTab.value === 'plan' ? loadPlans() : loadJobs() }
function pickStatus(val) {
  activeStatus.value = val
  planQuery.status = val
  jobQuery.status = val
  loadPlans(1)
  loadJobs(1)
}
async function rerun(kind, row) {
  const label = kind === 'plan' ? row.planName : row.jobName
  await ElMessageBox.confirm(`确认重新运行「${label}」？`, '提示', { type: 'warning' })
  if (kind === 'plan') await request.post(`/schedule/monitor/plan/${row.id}/rerun`)
  else await request.post(`/schedule/monitor/job/${row.id}/rerun`)
  ElMessage.success('已触发重新运行')
  reload()
}
async function batchRerun(kind) {
  const sel = kind === 'plan' ? planSel.value : jobSel.value
  const ids = sel.map(r => r.id)
  await ElMessageBox.confirm(`确认批量重运行选中的 ${ids.length} 条记录？`, '提示', { type: 'warning' })
  await request.post(`/schedule/monitor/${kind}/batch-rerun`, ids)
  ElMessage.success('批量重运行完成')
  kind === 'plan' ? planTableRef.value?.clearSelection() : jobTableRef.value?.clearSelection()
  reload()
}
async function remove(kind, row) {
  const label = kind === 'plan' ? row.planName : row.jobName
  await ElMessageBox.confirm(`确认删除「${label}」的监控记录？`, '提示', { type: 'warning' })
  await request.delete(`/schedule/monitor/${kind}/${row.id}`)
  ElMessage.success('删除成功')
  reload()
}
async function batchDelete(kind) {
  const sel = kind === 'plan' ? planSel.value : jobSel.value
  const ids = sel.map(r => r.id)
  await ElMessageBox.confirm(`确认批量删除选中的 ${ids.length} 条监控记录？`, '提示', { type: 'warning' })
  await request.delete(`/schedule/monitor/${kind}/batch-delete`, { data: ids })
  ElMessage.success('批量删除成功')
  kind === 'plan' ? planTableRef.value?.clearSelection() : jobTableRef.value?.clearSelection()
  reload()
}
async function openView(row) {
  viewRow.value = row
  viewDialog.value = true
  runLoading.value = true
  try { runJobs.value = (await request.get(`/schedule/monitor/plan/${row.id}/executions`)).data || [] }
  finally { runLoading.value = false }
}
onMounted(() => {
  loadPlans()
  loadJobs()
  timer = setInterval(reload, 15000)
})
onBeforeUnmount(() => { if (timer) clearInterval(timer) })
</script>

<style scoped>
.sch-monitor { display: flex; }
.main-panel { flex: 1; min-width: 0; background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: var(--wb-radius-lg); padding: var(--wb-card-pad); box-shadow: var(--wb-shadow); }
.panel-head { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin-bottom: 14px; flex-wrap: wrap; }
.panel-head h2 { margin: 0; font-size: 17px; font-weight: 600; color: var(--wb-ink); }
.sub { margin: 4px 0 0; font-size: 12px; color: var(--wb-ink-3); }
.status-filter { display: inline-flex; background: var(--wb-bg); border: 1px solid var(--wb-line); border-radius: var(--wb-radius); padding: 3px; gap: 2px; }
.status-btn { border: none; background: transparent; color: var(--wb-ink-3); cursor: pointer; padding: 6px 14px; border-radius: calc(var(--wb-radius) - 1px); font-size: 12px; }
.status-btn:hover { color: var(--wb-ink); }
.status-btn.active { background: var(--wb-surface); color: var(--wb-brand); font-weight: 600; box-shadow: var(--wb-shadow); }
.tool-bar { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; }
.tool-spacer { flex: 1; }
.progress-cell { display: flex; flex-direction: column; gap: 3px; }
.progress-num { font-size: 11px; color: var(--wb-ink-3); }
.detail-sub { font-size: 13px; font-weight: 600; margin: 14px 0 8px; color: var(--wb-ink); }
</style>
