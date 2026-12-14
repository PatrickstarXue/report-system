<template>
  <div>
    <el-tabs v-model="activeTab" type="card">
    <el-tab-pane label="流程定义" name="definition">
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>流程定义（系统唯一流程：数据报送流程）</span><el-button type="primary" @click="openAdd">新建流程</el-button>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading">
        <el-table-column prop="defCode" label="流程编码" width="160" />
        <el-table-column prop="defName" label="流程名称" width="180" />
        <el-table-column prop="bizType" label="业务类型" width="140" />
        <el-table-column label="当前版本" width="110">
          <template #default="{ row }"><el-tag>{{ versionLabel(row.currentVersion) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><el-tag :type="row.status === 'ENABLED' ? 'success' : 'danger'">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="180" />
        <el-table-column label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑节点</el-button>
            <el-button link type="info" @click="showVersions(row)">版本</el-button>
            <el-button link type="warning" @click="publish(row)">发布新版</el-button>
            <el-button link :type="row.status === 'ENABLED' ? 'danger' : 'success'" @click="toggle(row)">{{ row.status === 'ENABLED' ? '停用' : '启用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next"
        :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load" />
    </el-card>
    </el-tab-pane>

    <el-tab-pane label="模块审批流程" name="moduleFlow">
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>模块审批流程配置（经办节点固定为当前生成人，无需配置）</span>
          <div>
            <el-select v-model="flowModuleId" placeholder="选择报送模块" style="width:240px;margin-right:8px" @change="loadModuleFlow">
              <el-option v-for="m in modules" :key="m.id" :label="m.moduleName" :value="m.id" />
            </el-select>
            <el-button type="primary" :disabled="!flowModuleId" @click="saveModuleFlow">保存</el-button>
          </div>
        </div>
      </template>
      <div style="display:flex;justify-content:space-between;align-items:center;margin:8px 0">
        <b>审批节点</b><el-button size="small" type="primary" plain @click="addFlowNode">+ 添加节点</el-button>
      </div>
      <el-table :data="flowNodes" border size="small">
        <el-table-column label="排序" width="70"><template #default="{ $index }"><el-input-number v-model="flowNodes[$index].sortNo" :min="2" size="small" controls-position="right" style="width:60px" /></template></el-table-column>
        <el-table-column label="节点编码" width="130"><template #default="{ row }"><el-input v-model="row.nodeCode" size="small" /></template></el-table-column>
        <el-table-column label="节点名称" width="130"><template #default="{ row }"><el-input v-model="row.nodeName" size="small" /></template></el-table-column>
        <el-table-column label="分派方式" width="110">
          <template #default="{ row }"><el-select v-model="row.assignType" size="small"><el-option label="角色" value="ROLE" /><el-option label="指定人" value="USER" /></el-select></template>
        </el-table-column>
        <el-table-column label="分派值" width="150"><template #default="{ row }"><el-input v-model="row.assignValue" size="small" placeholder="角色编码/用户ID，多个逗号分隔" /></template></el-table-column>
        <el-table-column label="通过方式" width="110">
          <template #default="{ row }"><el-select v-model="row.approveMode" size="small"><el-option label="任一通过" value="ANY" /><el-option label="全部通过" value="ALL" /><el-option label="按比例" value="RATIO" /></el-select></template>
        </el-table-column>
        <el-table-column label="驳回" width="120">
          <template #default="{ row }"><el-select v-model="row.rejectAction" size="small"><el-option label="退回发起人" value="BACK_TO_START" /><el-option label="退回上节点" value="BACK_TO_PREVIOUS" /></el-select></template>
        </el-table-column>
        <el-table-column label="时限(h)" width="90"><template #default="{ $index }"><el-input-number v-model="flowNodes[$index].timeoutHours" :min="0" size="small" controls-position="right" style="width:80px" /></template></el-table-column>
        <el-table-column label="操作" width="70"><template #default="{ $index }"><el-button link type="danger" size="small" @click="flowNodes.splice($index,1)">删除</el-button></template></el-table-column>
      </el-table>
    </el-card>
    </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="dialog" :title="form.id ? '编辑流程（保存将发布新版本）' : '新建流程'" width="900px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="流程编码" prop="defCode"><el-input v-model="form.defCode" :disabled="!!form.id" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="流程名称" prop="defName"><el-input v-model="form.defName" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <div style="display:flex;justify-content:space-between;align-items:center;margin:8px 0">
        <b>审批节点</b><el-button size="small" type="primary" plain @click="addNode">+ 添加节点</el-button>
      </div>
      <el-table :data="form.nodes" border size="small">
        <el-table-column label="排序" width="70"><template #default="{ $index }"><el-input-number v-model="form.nodes[$index].sortNo" :min="1" size="small" controls-position="right" style="width:60px" /></template></el-table-column>
        <el-table-column label="节点编码" width="130"><template #default="{ row }"><el-input v-model="row.nodeCode" size="small" /></template></el-table-column>
        <el-table-column label="节点名称" width="130"><template #default="{ row }"><el-input v-model="row.nodeName" size="small" /></template></el-table-column>
        <el-table-column label="分派方式" width="110">
          <template #default="{ row }"><el-select v-model="row.assignType" size="small"><el-option label="角色" value="ROLE" /><el-option label="指定人" value="USER" /><el-option label="发起人" value="INITIATOR" /></el-select></template>
        </el-table-column>
        <el-table-column label="分派值" width="150"><template #default="{ row }"><el-input v-model="row.assignValue" size="small" placeholder="如 SUPER_ADMIN" :disabled="row.assignType === 'INITIATOR'" /></template></el-table-column>
        <el-table-column label="通过方式" width="110">
          <template #default="{ row }"><el-select v-model="row.approveMode" size="small"><el-option label="任一通过" value="ANY" /><el-option label="全部通过" value="ALL" /><el-option label="按比例" value="RATIO" /></el-select></template>
        </el-table-column>
        <el-table-column label="驳回" width="120">
          <template #default="{ row }"><el-select v-model="row.rejectAction" size="small"><el-option label="退回发起人" value="BACK_TO_START" /><el-option label="退回上节点" value="BACK_TO_PREVIOUS" /><el-option label="指定节点" value="SPECIFIED" /></el-select></template>
        </el-table-column>
        <el-table-column label="时限(h)" width="90"><template #default="{ row }"><el-input-number v-model="row.timeoutHours" :min="0" size="small" controls-position="right" style="width:80px" /></template></el-table-column>
        <el-table-column label="操作" width="70"><template #default="{ $index }"><el-button link type="danger" size="small" @click="form.nodes.splice($index,1)">删除</el-button></template></el-table-column>
      </el-table>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">保存并发布</el-button></template>
    </el-dialog>

    <el-dialog v-model="versionDialog" title="流程版本历史" width="700px">
      <el-table :data="versions" border size="small">
        <el-table-column prop="versionNo" label="版本" width="90" />
        <el-table-column prop="nodeCount" label="节点数" width="90" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }"><el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status === 'ACTIVE' ? '当前' : '历史' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="publishTime" label="发布时间" width="180" />
        <el-table-column prop="description" label="说明" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), total = ref(0), loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 20 })
const activeTab = ref('definition')
const modules = ref([]), flowModuleId = ref(''), flowNodes = ref([])
const dialog = ref(false), formRef = ref(), versionDialog = ref(false), versions = ref([]), versionMap = ref({})
const form = reactive({ id: '', defCode: '', defName: '', bizType: 'REPORT_BATCH', status: 'ENABLED', description: '', nodes: [] })
const rules = {
  defCode: [{ required: true, message: '请输入流程编码', trigger: 'blur' }],
  defName: [{ required: true, message: '请输入流程名称', trigger: 'blur' }]
}
const versionLabel = id => versionMap.value[id] || id?.slice(0, 8) || '—'

async function load() {
  loading.value = true
  try {
    const res = await request.get('/workflow/definition/page', { params: query })
    list.value = res.data.records; total.value = res.data.total
    const all = await request.get('/workflow/definition/page', { params: { pageNum: 1, pageSize: 100 } })
    const versionLists = await Promise.all((all.data.records || []).map(d =>
      request.get(`/workflow/definition/${d.id}/versions`)))
    const map = {}
    versionLists.forEach(r => (r.data || []).forEach(v => { map[v.id] = v.versionNo }))
    versionMap.value = map
  } finally { loading.value = false }
}
function reset() { Object.assign(form, { id: '', defCode: '', defName: '', bizType: 'REPORT_BATCH', status: 'ENABLED', description: '', nodes: [] }) }
async function openAdd() { reset(); addNode(); dialog.value = true }
async function openEdit(row) {
  reset()
  Object.assign(form, { id: row.id, defCode: row.defCode, defName: row.defName, bizType: row.bizType, status: row.status, description: row.description })
  form.nodes = (await request.get(`/workflow/definition/${row.id}/nodes`)).data
  dialog.value = true
}
function addNode() {
  form.nodes.push({ nodeCode: 'NODE' + (form.nodes.length + 1), nodeName: '新节点', nodeType: 'APPROVE', assignType: 'ROLE', assignValue: 'SUPER_ADMIN', approveMode: 'ANY', approveRatio: 100, sortNo: form.nodes.length + 1, rejectAction: 'BACK_TO_START', timeoutHours: 24 })
}
async function save() {
  await formRef.value.validate()
  if (!form.nodes.length) { ElMessage.error('请至少配置一个审批节点'); return }
  if (form.id) await request.put('/workflow/definition', form)
  else await request.post('/workflow/definition', form)
  ElMessage.success('保存成功'); dialog.value = false; load()
}
async function showVersions(row) { versions.value = (await request.get(`/workflow/definition/${row.id}/versions`)).data; versionDialog.value = true }
async function publish(row) {
  await ElMessageBox.confirm(`确认为「${row.defName}」发布新版本？在途流程不受影响。`, '提示', { type: 'warning' })
  await request.post(`/workflow/definition/${row.id}/publish`)
  ElMessage.success('新版本已发布'); load()
}
async function toggle(row) {
  await request.post(`/workflow/definition/${row.id}/toggle`, null, { params: { status: row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED' } })
  ElMessage.success('状态已更新'); load()
}
async function loadModules() {
  const res = await request.get('/meta/module/page', { params: { pageNum: 1, pageSize: 200 } }).catch(() => ({ data: { records: [] } }))
  modules.value = (res.data?.records || []).filter(m => m.status === 1)
}
async function loadModuleFlow() {
  if (!flowModuleId.value) { flowNodes.value = []; return }
  const res = await request.get('/workflow/module-config/' + flowModuleId.value)
  flowNodes.value = (res.data || []).map(n => ({ ...n }))
}
function addFlowNode() {
  flowNodes.value.push({ nodeCode: 'REVIEW' + (flowNodes.value.length + 1), nodeName: '审批' + (flowNodes.value.length + 1), assignType: 'ROLE', assignValue: 'SUPER_ADMIN', approveMode: 'ANY', approveRatio: 100, sortNo: flowNodes.value.length + 2, rejectAction: 'BACK_TO_START', timeoutHours: 24 })
}
async function saveModuleFlow() {
  if (!flowModuleId.value) { ElMessage.error('请选择报送模块'); return }
  await request.put('/workflow/module-config', { moduleId: flowModuleId.value, nodes: flowNodes.value })
  ElMessage.success('模块审批流程已保存'); loadModuleFlow()
}
onMounted(() => { load(); loadModules() })
</script>
