<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-weight:600">作业管理</span>
          <el-button type="primary" @click="openAdd">新增作业</el-button>
        </div>
      </template>
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="关键字"><el-input v-model="query.keyword" placeholder="作业名称/编码/存储过程" clearable @keyup.enter="load(1)" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="query.status" clearable style="width:100px"><el-option label="启用" :value="1" /><el-option label="停用" :value="0" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" @click="load(1)">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="list" border stripe size="small" v-loading="loading">
        <el-table-column prop="jobCode" label="作业编码" width="150" />
        <el-table-column prop="jobName" label="作业名称" min-width="160" />
        <el-table-column prop="procName" label="存储过程" min-width="180" />
        <el-table-column prop="dbType" label="数据源" width="90" />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" :loading="executingId === row.id" @click="execute(row)">立即执行</el-button>
            <el-button link type="primary" @click="openExecutions(row)">执行记录</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggle(row)">{{ row.status === 1 ? '停用' : '启用' }}</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next" :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load()" />
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑作业' : '新增作业'" width="760px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="作业编码" prop="jobCode"><el-input v-model="form.jobCode" :disabled="!!form.id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="作业名称" prop="jobName"><el-input v-model="form.jobName" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="存储过程" prop="procName"><el-input v-model="form.procName" placeholder="如 SP_SYNC_ACCOUNT 或 RSFITOPR.SP_SYNC" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="数据源"><el-select v-model="form.dbType" style="width:100%"><el-option label="达梦 DM（系统库）" value="DM" /><el-option label="GBase 8a（业务库）" value="GBASE" /></el-select></el-form-item></el-col>
        </el-row>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="调用参数">
          <el-table :data="paramRows" border size="small">
            <el-table-column label="参数名" min-width="140"><template #default="{ row }"><el-input v-model="row.name" size="small" placeholder="如 P_PERIOD" /></template></el-table-column>
            <el-table-column label="类型" width="130"><template #default="{ row }"><el-select v-model="row.type" size="small"><el-option v-for="t in paramTypes" :key="t" :label="t" :value="t" /></el-select></template></el-table-column>
            <el-table-column label="值" min-width="160"><template #default="{ row }"><el-input v-model="row.value" size="small" placeholder="参数值" /></template></el-table-column>
            <el-table-column width="60"><template #default="{ row }"><el-button link type="danger" @click="paramRows.splice(paramRows.indexOf(row),1)">删</el-button></template></el-table-column>
          </el-table>
          <el-button size="small" style="margin-top:8px" @click="paramRows.push({name:'',type:'VARCHAR',value:''})">添加参数</el-button>
          <div class="tip">参数按表格顺序绑定存储过程的 IN 参数；暂不支持 OUT 参数。</div>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>

    <el-drawer v-model="execDrawer" title="执行记录" size="60%">
      <el-table :data="executions" border stripe size="small" v-loading="execLoading">
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }"><el-tag :type="row.status === 'SUCCESS' ? 'success' : row.status === 'RUNNING' ? 'warning' : 'danger'">{{ row.status }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="triggerType" label="触发方式" width="100">
          <template #default="{ row }">{{ row.triggerType === 'SCHEDULE' ? '计划调度' : '手动' }}</template>
        </el-table-column>
        <el-table-column prop="operatorName" label="操作人" width="120" />
        <el-table-column prop="startTime" label="开始时间" width="165"><template #default="{ row }">{{ formatTime(row.startTime) }}</template></el-table-column>
        <el-table-column prop="costMs" label="耗时(ms)" width="100" />
        <el-table-column prop="message" label="结果" min-width="220" show-overflow-tooltip />
      </el-table>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), total = ref(0), loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', status: null })
const dialog = ref(false), formRef = ref()
const paramTypes = ['VARCHAR', 'INTEGER', 'BIGINT', 'DECIMAL', 'DATE', 'TIMESTAMP', 'BOOLEAN']
const paramRows = ref([])
const executingId = ref('')
const form = reactive({ id: '', jobCode: '', jobName: '', procName: '', dbType: 'DM', status: 1, remark: '' })
const rules = {
  jobCode: [{ required: true, message: '请输入作业编码', trigger: 'blur' }],
  jobName: [{ required: true, message: '请输入作业名称', trigger: 'blur' }],
  procName: [{ required: true, message: '请输入存储过程名', trigger: 'blur' }]
}

const execDrawer = ref(false), executions = ref([]), execLoading = ref(false)
const formatTime = v => v ? String(v).replace('T', ' ').slice(0, 19) : '—'

async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.get('/schedule/job/page', { params: query })
    list.value = res.data.records
    total.value = res.data.total
  } finally { loading.value = false }
}
function reset() {
  Object.assign(form, { id: '', jobCode: '', jobName: '', procName: '', dbType: 'DM', status: 1, remark: '' })
  paramRows.value = []
}
function openAdd() { reset(); dialog.value = true }
function openEdit(row) {
  reset()
  Object.assign(form, row)
  try { paramRows.value = row.paramDef ? JSON.parse(row.paramDef) : [] } catch { paramRows.value = [] }
  dialog.value = true
}
async function save() {
  await formRef.value.validate()
  form.paramDef = JSON.stringify(paramRows.value.filter(p => p.name))
  await request.post('/schedule/job', form)
  ElMessage.success('保存成功')
  dialog.value = false
  load()
}
async function toggle(row) {
  await request.put(`/schedule/job/${row.id}/status`, null, { params: { status: row.status === 1 ? 0 : 1 } })
  ElMessage.success('操作成功')
  load()
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除作业「${row.jobName}」？`, '提示', { type: 'warning' })
  await request.delete(`/schedule/job/${row.id}`)
  ElMessage.success('删除成功')
  load()
}
async function execute(row) {
  executingId.value = row.id
  try {
    await request.post(`/schedule/job/${row.id}/execute`)
    ElMessage.success('存储过程执行成功')
    load()
  } finally { executingId.value = '' }
}
async function openExecutions(row) {
  execDrawer.value = true
  execLoading.value = true
  try {
    const res = await request.get(`/schedule/job/${row.id}/executions`, { params: { pageNum: 1, pageSize: 50 } })
    executions.value = res.data.records
  } finally { execLoading.value = false }
}
onMounted(() => load())
</script>

<style scoped>
.tip { color: var(--wb-ink-3); font-size: 12px; margin-top: 4px; }
</style>
