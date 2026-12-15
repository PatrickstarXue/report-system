<template>
  <div>
    <el-card>
      <template #header><span style="font-size:16px;font-weight:600">重报申请</span></template>
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="报表名称">
          <el-input v-model="query.modelName" placeholder="报表名称" clearable style="width:180px" @keyup.enter="load(1)" />
        </el-form-item>
        <el-form-item label="期数">
          <el-date-picker v-model="periodRange" type="daterange" value-format="YYYYMMDD"
            start-placeholder="开始" end-placeholder="结束" style="width:250px" @change="load(1)" />
        </el-form-item>
        <el-form-item label="机构">
          <el-tree-select v-model="query.orgName" :data="orgTree" node-key="orgName"
            :props="{ label: 'orgName', children: 'children', value: 'orgName' }"
            placeholder="机构" clearable filterable check-strictly check-on-click-node default-expand-all
            style="width:180px" @change="load(1)" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.reportType" clearable placeholder="全部" style="width:110px" @change="load(1)">
            <el-option label="初报" value="INITIAL" />
            <el-option label="重报" value="REPEAT" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load(1)">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" border stripe size="small" v-loading="loading">
        <el-table-column prop="modelName" label="报表名称" min-width="220" show-overflow-tooltip />
        <el-table-column prop="orgName" label="报送机构" width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.orgName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="period" label="期数" width="120" align="center" />
        <el-table-column label="初报/重报" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.reportType === 'REPEAT' ? 'warning' : 'info'" size="small">
              {{ row.reportType === 'REPEAT' ? '重报' : '初报' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tooltip v-if="row.status === 'SKIPPED'"
              content="同一节点其他处理人已完成审批，本任务自动关闭，未做审批操作" placement="top">
              <el-tag size="small" type="info">已跳过</el-tag>
            </el-tooltip>
            <el-tag v-else-if="row.status" size="small" :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="doReapply(row)">申请重报</el-button>
            <el-button link type="primary" @click="openFlow(row)">查看流程</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:12px;justify-content:flex-end" background
        layout="total,sizes,prev,pager,next" :total="total" :page-sizes="[20,50,100]"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @size-change="load(1)" @current-change="load()" />
    </el-card>

    <el-drawer v-model="flowDrawer" title="查看流程" size="62%">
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
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { notifyTodoChanged } from '../../utils/todoBus'
import { loadOrgTree } from '../../utils/meta'
import { periodRangeParams } from '../../utils/period'

const route = useRoute()
const moduleId = route.query.moduleId || sessionStorage.getItem('activeModuleId') || ''
const list = ref([]), total = ref(0), loading = ref(false)
const periodRange = ref([])
const orgTree = ref([])
const query = reactive({ moduleId, modelName: '', periodStart: '', periodEnd: '', orgName: '', reportType: '', pageNum: 1, pageSize: 20 })

async function load(page) {
  if (page) query.pageNum = page
  Object.assign(query, periodRangeParams(periodRange.value))
  loading.value = true
  try {
    const res = await request.get('/report/reapply/page', { params: query })
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally { loading.value = false }
}
function reset() {
  query.modelName = ''; query.orgName = ''; query.reportType = ''
  periodRange.value = []
  load(1)
}
async function doReapply(row) {
  try {
    await ElMessageBox.confirm(
      `对「${row.modelName}」${row.period} 发起重报？将删除当期已办并重新生成待办。`,
      '重报申请', { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' })
  } catch { return }
  await request.post('/report/reapply/run', { modelId: row.modelId, period: row.period })
  ElMessage.success('已发起重报')
  notifyTodoChanged()
  load()
}
const statusLabel = s => ({ PENDING: '待处理', APPROVED: '已通过', REJECTED: '已退回', SKIPPED: '已跳过', CANCELLED: '已取消', COMPLETED: '已完成' }[s] || s)
const statusType = s => ({ PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger', SKIPPED: 'info' }[s] || 'info')

const flowDrawer = ref(false)
const detail = ref({})
const flowPeriod = ref('')
const flowNodes = computed(() => (detail.value.nodes || []).slice().sort((a, b) => (a.sortNo || 0) - (b.sortNo || 0)))
const activeIndex = computed(() => {
  const idx = flowNodes.value.findIndex(n => n.nodeCode === detail.value.instance?.currentNodeCode)
  return idx < 0 ? 0 : idx
})
const fmt = v => (v ? String(v).replace('T', ' ').slice(0, 19) : '—')
const actionLabel = a => ({ START: '流程发起', APPROVE: '审批通过', REJECT: '审批驳回', RETURN: '退回节点', NEXT: '流转节点', CANCEL: '流程撤销', COMPLETE: '流程结束' }[a] || a)
const instanceStatusLabel = s => ({ RUNNING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', CANCELED: '已撤销', CANCELLED: '已撤销' }[s] || s)
const instanceStatusType = s => ({ RUNNING: 'warning', APPROVED: 'success', REJECTED: 'danger', CANCELED: 'info', CANCELLED: 'info' }[s] || 'info')
const nodeTasks = n => (detail.value.tasks || []).filter(t => t.nodeCode === n.nodeCode)
const nodeUsers = n => (detail.value.nodeUsers || {})[n.nodeCode] || []
function nodeStatus(n) {
  const ts = nodeTasks(n)
  if (ts.some(t => t.status === 'REJECTED')) return 'error'
  if (ts.some(t => t.status === 'APPROVED')) return 'success'
  if (detail.value.instance?.currentNodeCode === n.nodeCode) return 'process'
  return 'wait'
}
function nodeDesc(n) {
  const ts = nodeTasks(n)
  const done = ts.find(t => t.status === 'APPROVED') || ts.find(t => t.status === 'REJECTED')
  if (done) return `${done.assigneeName || ''} ${fmt(done.approveTime)}`
  const pending = ts.find(t => t.status === 'PENDING')
  if (pending) return `待${pending.assigneeName || ''}处理`
  return detail.value.instance?.currentNodeCode === n.nodeCode ? '处理中' : '未开始'
}
async function openFlow(row) {
  if (!row.instanceId) { ElMessage.warning('暂无流程记录'); return }
  flowDrawer.value = true
  detail.value = {}
  flowPeriod.value = row.period || ''
  try { detail.value = (await request.get(`/workflow/instance/${row.instanceId}`)).data || {} }
  catch { detail.value = {} }
}

async function loadOrgs() {
  try { orgTree.value = (await loadOrgTree()) || [] }
  catch { orgTree.value = [] }
}
onMounted(() => { load(); loadOrgs() })
</script>

<style scoped>
.muted { color: var(--wb-ink-3); }
.flow-wrap { padding: 4px 2px; }
.flow-steps { margin: 8px 0 22px; }
.step-desc { font-size: 12px; color: var(--wb-ink-3); }
.step-users { font-size: 11px; color: var(--wb-ink-3); margin-top: 2px; max-width: 160px; line-height: 1.5; }
.timeline-title { font-weight: 600; margin: 6px 0 12px; color: var(--wb-ink); }
.tl-text { color: var(--wb-ink-2); font-size: 13px; margin-top: 4px; }
</style>
