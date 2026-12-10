<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-weight:600">计划管理</span>
          <el-button type="primary" @click="openAdd">新增计划</el-button>
        </div>
      </template>
      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="关键字"><el-input v-model="query.keyword" placeholder="计划名称/编码" clearable @keyup.enter="load(1)" /></el-form-item>
        <el-form-item label="作业"><el-select v-model="query.jobId" clearable filterable style="width:180px"><el-option v-for="j in jobs" :key="j.id" :label="j.jobName" :value="j.id" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="query.status" clearable style="width:100px"><el-option label="启用" :value="1" /><el-option label="停用" :value="0" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" @click="load(1)">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="list" border stripe size="small" v-loading="loading">
        <el-table-column prop="planCode" label="计划编码" width="140" />
        <el-table-column prop="planName" label="计划名称" min-width="150" />
        <el-table-column prop="jobId" label="关联作业" min-width="150">
          <template #default="{ row }">{{ jobName(row.jobId) }}</template>
        </el-table-column>
        <el-table-column prop="freqType" label="频率" width="110">
          <template #default="{ row }">{{ freqLabel(row.freqType) }}</template>
        </el-table-column>
        <el-table-column label="频率配置" min-width="180">
          <template #default="{ row }">{{ freqDetail(row) }}</template>
        </el-table-column>
        <el-table-column prop="nextRunTime" label="下次执行" width="165"><template #default="{ row }">{{ formatTime(row.nextRunTime) }}</template></el-table-column>
        <el-table-column prop="lastRunTime" label="上次执行" width="165"><template #default="{ row }">{{ formatTime(row.lastRunTime) }}</template></el-table-column>
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggle(row)">{{ row.status === 1 ? '停用' : '启用' }}</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next" :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load()" />
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑计划' : '新增计划'" width="700px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="计划编码" prop="planCode"><el-input v-model="form.planCode" :disabled="!!form.id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="计划名称" prop="planName"><el-input v-model="form.planName" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="关联作业" prop="jobId">
          <el-select v-model="form.jobId" filterable style="width:100%"><el-option v-for="j in jobs" :key="j.id" :label="j.jobName" :value="j.id" /></el-select>
        </el-form-item>
        <el-form-item label="执行频率" prop="freqType">
          <el-select v-model="form.freqType" style="width:100%">
            <el-option label="按日（每天指定时刻）" value="DAILY" />
            <el-option label="按月（每月指定日时刻）" value="MONTHLY" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.freqType === 'MONTHLY'" label="每月第几天">
          <el-input-number v-model="form.dayOfMonth" :min="1" :max="31" />
          <span class="tip">月末天数不足时自动取当月最后一天</span>
        </el-form-item>
        <el-form-item label="执行时刻">
          <el-time-picker v-model="form.runTime" value-format="HH:mm" format="HH:mm" placeholder="如 02:30" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="生效开始"><el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="生效结束"><el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), total = ref(0), loading = ref(false)
const jobs = ref([])
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', jobId: '', status: null })
const dialog = ref(false), formRef = ref()
const form = reactive({
  id: '', planCode: '', planName: '', jobId: '', freqType: 'DAILY',
  runTime: '02:30', dayOfMonth: 1, startTime: '', endTime: '', status: 1, remark: ''
})
const rules = {
  planCode: [{ required: true, message: '请输入计划编码', trigger: 'blur' }],
  planName: [{ required: true, message: '请输入计划名称', trigger: 'blur' }],
  jobId: [{ required: true, message: '请选择关联作业', trigger: 'change' }],
  freqType: [{ required: true, message: '请选择频率类型', trigger: 'change' }]
}
const jobMap = computed(() => {
  const map = {}
  jobs.value.forEach(j => { map[j.id] = j.jobName })
  return map
})
const jobName = id => jobMap.value[id] || '—'
const formatTime = v => v ? String(v).replace('T', ' ').slice(0, 19) : '—'
const freqLabel = type => ({ DAILY: '按日', MONTHLY: '按月' }[type] || type)
const freqDetail = row => {
  const time = row.runTime || '—'
  if (row.freqType === 'MONTHLY') return `每月 ${row.dayOfMonth || 1} 日 ${time}`
  return `每日 ${time}`
}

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
  Object.assign(form, {
    id: '', planCode: '', planName: '', jobId: '', freqType: 'DAILY',
    runTime: '02:30', dayOfMonth: 1, startTime: '', endTime: '', status: 1, remark: ''
  })
}
function openAdd() { reset(); dialog.value = true }
function openEdit(row) { reset(); Object.assign(form, row); dialog.value = true }
async function save() {
  await formRef.value.validate()
  await request.post('/schedule/plan', form)
  ElMessage.success('保存成功')
  dialog.value = false
  load()
}
async function toggle(row) {
  await request.put(`/schedule/plan/${row.id}/status`, null, { params: { status: row.status === 1 ? 0 : 1 } })
  ElMessage.success('操作成功')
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
.tip { color: var(--wb-ink-3); font-size: 12px; margin-left: 8px; }
</style>
