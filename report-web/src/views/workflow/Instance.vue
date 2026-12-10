<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>流程实例监控</span><el-button type="primary" @click="openStart">发起流程</el-button>
        </div>
      </template>
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width:130px">
            <el-option label="运行中" value="RUNNING" /><el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" /><el-option label="已撤销" value="CANCELLED" />
          </el-select>
        </el-form-item>
        <el-form-item label="业务ID"><el-input v-model="query.bizId" clearable placeholder="批次ID" style="width:180px" /></el-form-item>
        <el-form-item><el-checkbox v-model="query.mine">只看我发起的</el-checkbox></el-form-item>
        <el-form-item><el-button type="primary" @click="load">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="list" border stripe v-loading="loading">
        <el-table-column prop="title" label="流程标题" min-width="220" />
        <el-table-column prop="bizId" label="业务ID" width="190" />
        <el-table-column prop="initiatorName" label="发起人" width="110" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }"><el-tag :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="currentNodeCode" label="当前节点" width="120" />
        <el-table-column prop="startTime" label="开始时间" width="170" />
        <el-table-column prop="endTime" label="结束时间" width="170" />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="showDetail(row.id)">追踪</el-button>
            <el-button v-if="row.status === 'RUNNING'" link type="danger" @click="cancel(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next"
        :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load" />
    </el-card>

    <el-dialog v-model="startDialog" title="发起审批流程" width="500px">
      <el-form ref="startRef" :model="startForm" :rules="startRules" label-width="90px">
        <el-form-item label="流程定义" prop="defCode">
          <el-select v-model="startForm.defCode" style="width:100%">
            <el-option v-for="d in definitions" :key="d.defCode" :label="d.defName" :value="d.defCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="业务ID" prop="bizId"><el-input v-model="startForm.bizId" placeholder="如业务记录ID" /></el-form-item>
        <el-form-item label="标题"><el-input v-model="startForm.title" placeholder="留空使用流程名称" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="startDialog=false">取消</el-button><el-button type="primary" @click="doStart">发起</el-button></template>
    </el-dialog>

    <el-drawer v-model="detailDrawer" title="流程追踪" size="60%">
      <div v-if="detail.instance" style="margin-bottom:16px">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="流程标题">{{ detail.instance.title }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ detail.instance.status }}</el-descriptions-item>
          <el-descriptions-item label="发起人">{{ detail.instance.initiatorName }}</el-descriptions-item>
          <el-descriptions-item label="当前节点">{{ detail.instance.currentNodeCode || '—' }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <el-tabs>
        <el-tab-pane label="流程轨迹">
          <el-timeline>
            <el-timeline-item v-for="h in detail.history" :key="h.id" :timestamp="h.createTime" placement="top">
              <el-card shadow="never">
                <b>{{ actionLabel(h.action) }}</b>
                <div style="color:var(--wb-ink-2);font-size:13px;margin-top:4px">{{ h.operatorName }} {{ h.opinion || '' }}</div>
              </el-card>
            </el-timeline-item>
          </el-timeline>
        </el-tab-pane>
        <el-tab-pane label="审批任务">
          <el-table :data="detail.tasks" border size="small">
            <el-table-column prop="nodeName" label="节点" width="130" />
            <el-table-column prop="assigneeName" label="审批人" width="120" />
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column prop="opinion" label="意见" />
            <el-table-column prop="approveTime" label="处理时间" width="170" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="审批意见">
          <el-table :data="detail.opinions" border size="small">
            <el-table-column prop="nodeName" label="节点" width="130" />
            <el-table-column prop="approverName" label="审批人" width="120" />
            <el-table-column prop="result" label="结果" width="100" />
            <el-table-column prop="opinion" label="意见" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), total = ref(0), loading = ref(false), definitions = ref([])
const query = reactive({ status: '', bizId: '', mine: false, pageNum: 1, pageSize: 20 })
const startDialog = ref(false), startRef = ref()
const startForm = reactive({ defCode: '', bizId: '', title: '' })
const startRules = {
  defCode: [{ required: true, message: '请选择流程', trigger: 'change' }],
  bizId: [{ required: true, message: '请输入业务ID', trigger: 'blur' }]
}
const detailDrawer = ref(false), detail = ref({})
const statusLabel = s => ({ RUNNING: '运行中', APPROVED: '已通过', REJECTED: '已驳回', CANCELLED: '已撤销' }[s] || s)
const statusType = s => ({ RUNNING: 'warning', APPROVED: 'success', REJECTED: 'danger', CANCELLED: 'info' }[s] || 'info')
const actionLabel = a => ({ START: '流程发起', APPROVE: '审批通过', REJECT: '审批驳回', RETURN: '退回节点', NEXT: '流转节点', CANCEL: '流程撤销', COMPLETE: '流程结束' }[a] || a)

async function load() {
  loading.value = true
  try { const res = await request.get('/workflow/instance/page', { params: query }); list.value = res.data.records; total.value = res.data.total }
  finally { loading.value = false }
}
async function loadDefinitions() { definitions.value = (await request.get('/workflow/definition/list-enabled')).data }
function openStart() { Object.assign(startForm, { defCode: definitions.value[0]?.defCode || '', bizId: '', title: '' }); startDialog.value = true }
async function doStart() {
  await startRef.value.validate()
  const res = await request.post('/workflow/instance/start', null, { params: startForm })
  ElMessage.success('流程已发起：' + res.data); startDialog.value = false; load()
}
async function showDetail(id) { detail.value = (await request.get(`/workflow/instance/${id}`)).data; detailDrawer.value = true }
async function cancel(row) {
  await ElMessageBox.prompt('请输入撤销原因', '撤销流程', { inputValue: '业务取消' })
    .then(async ({ value }) => { await request.post(`/workflow/instance/${row.id}/cancel`, null, { params: { reason: value } }); ElMessage.success('已撤销'); load() })
    .catch(() => {})
}
onMounted(() => { load(); loadDefinitions() })
</script>
