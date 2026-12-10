<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>角色管理</span>
          <el-button type="primary" @click="openAdd">新增角色</el-button>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading">
        <el-table-column prop="roleCode" label="角色编码" width="160" />
        <el-table-column prop="roleName" label="角色名称" width="160" />
        <el-table-column prop="roleType" label="类型" width="120" />
        <el-table-column prop="dataScope" label="数据范围" width="140" />
        <el-table-column prop="remark" label="备注" />
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '正常' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="openPerm(row)">授权</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next" :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load()" />
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑角色' : '新增角色'" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="角色编码" prop="roleCode"><el-input v-model="form.roleCode" :disabled="!!form.id" /></el-form-item>
        <el-form-item label="角色名称" prop="roleName"><el-input v-model="form.roleName" /></el-form-item>
        <el-form-item label="角色类型"><el-input v-model="form.roleType" /></el-form-item>
        <el-form-item label="数据范围">
          <el-select v-model="form.dataScope" style="width:100%">
            <el-option label="全部" value="ALL" /><el-option label="本机构" value="ORG" />
            <el-option label="本机构及下级" value="ORG_CHILD" /><el-option label="仅本人" value="SELF" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="permDialog" title="角色授权" width="820px">
      <el-tabs v-model="permTab" type="card">
        <el-tab-pane label="菜单权限" name="menu">
          <el-tree ref="permTree" :data="permTreeData" show-checkbox node-key="id" :props="{ label: 'permName', children: 'children' }" default-expand-all style="max-height:420px;overflow:auto" />
        </el-tab-pane>
        <el-tab-pane label="表级权限" name="model">
          <div style="display:flex;gap:8px;margin-bottom:8px">
            <el-select v-model="modelModule" clearable placeholder="全部模块" style="width:220px">
              <el-option v-for="m in moduleOptions" :key="m.id" :label="m.name" :value="m.id" />
            </el-select>
            <el-button size="small" @click="selectAll4Filtered">批量全选4项</el-button>
          </div>
          <el-table :data="filteredModelPermList" border size="small" height="360" v-loading="modelPermLoading">
            <el-table-column prop="moduleName" label="模块" width="130" />
            <el-table-column prop="modelName" label="报表模型" min-width="160" />
            <el-table-column prop="tableName" label="物理表" min-width="160" />
            <el-table-column label="生成" width="70" align="center">
              <template #default="{ row }"><el-checkbox v-model="row.act.GENERATE" /></template>
            </el-table-column>
            <el-table-column label="填报" width="70" align="center">
              <template #default="{ row }"><el-checkbox v-model="row.act.FILL" /></template>
            </el-table-column>
            <el-table-column label="查询" width="70" align="center">
              <template #default="{ row }"><el-checkbox v-model="row.act.QUERY" /></template>
            </el-table-column>
            <el-table-column label="审批" width="70" align="center">
              <template #default="{ row }"><el-checkbox v-model="row.act.APPROVE" /></template>
            </el-table-column>
            <el-table-column label="操作" width="90" align="center">
              <template #default="{ row }"><el-button link type="primary" @click="selectAll4(row)">全选4项</el-button></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
      <template #footer>
        <el-button @click="permDialog = false">取消</el-button>
        <el-button type="primary" @click="savePerm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), total = ref(0), loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 20 })
const dialog = ref(false), formRef = ref()
const form = reactive({ id: '', roleCode: '', roleName: '', roleType: '', dataScope: 'ORG', status: 1, remark: '' })
const rules = {
  roleCode: [{ required: true, message: '请输入角色编码', trigger: 'blur' }],
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
}
const permDialog = ref(false), permTree = ref(), permTreeData = ref([]), currentRole = ref(null)
const permTab = ref('menu')
const modelPermList = ref([]), modelPermLoading = ref(false), modelModule = ref('')
const moduleOptions = computed(() => {
  const map = new Map()
  modelPermList.value.forEach(m => { if (!map.has(m.moduleId)) map.set(m.moduleId, m.moduleName) })
  return Array.from(map, ([id, name]) => ({ id, name }))
})
const filteredModelPermList = computed(() => modelModule.value
  ? modelPermList.value.filter(m => m.moduleId === modelModule.value) : modelPermList.value)
function selectAll4(row) { ['GENERATE', 'FILL', 'QUERY', 'APPROVE'].forEach(k => { row.act[k] = true }) }
function selectAll4Filtered() { filteredModelPermList.value.forEach(selectAll4) }

async function load() {
  loading.value = true
  try { const res = await request.get('/system/role/page', { params: query }); list.value = res.data.records; total.value = res.data.total }
  finally { loading.value = false }
}
function reset() { Object.assign(form, { id: '', roleCode: '', roleName: '', roleType: '', dataScope: 'ORG', status: 1, remark: '' }) }
function openAdd() { reset(); dialog.value = true }
function openEdit(row) { reset(); Object.assign(form, row); dialog.value = true }
async function save() {
  await formRef.value.validate()
  await request.post('/system/role', form)
  ElMessage.success('保存成功'); dialog.value = false; load()
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除角色「${row.roleName}」？`, '提示', { type: 'warning' })
  await request.delete('/system/role/' + row.id)
  ElMessage.success('删除成功'); load()
}
async function openPerm(row) {
  currentRole.value = row
  permTab.value = 'menu'
  modelModule.value = ''
  const [treeRes, checkedRes] = await Promise.all([
    request.get('/system/role/permission-tree'),
    request.get('/system/role/' + row.id + '/permissions')
  ])
  permTreeData.value = treeRes.data || []
  permDialog.value = true
  await nextTick()
  // 只回显叶子权限：父节点（如 menu:module 报送模块）交给树按子节点自动算半选/全选。
  // 若把父节点也 setCheckedKeys，会导致其下所有报送模块被连带勾选，显示成"全部已授权"的假象。
  const leafIds = new Set()
  const walk = nodes => (nodes || []).forEach(n => {
    if (n.children && n.children.length) walk(n.children)
    else leafIds.add(n.id)
  })
  walk(permTreeData.value)
  const ids = (checkedRes.data || []).map(x => x.id || x).filter(id => leafIds.has(id))
  permTree.value.setCheckedKeys(ids)
  loadModelPerm()
}
async function loadModelPerm() {
  modelPermLoading.value = true
  try {
    const res = await request.get('/system/model-permission/role/' + currentRole.value.id)
    modelPermList.value = (res.data || []).map(m => {
      const acts = m.actions || []
      return { ...m, act: { GENERATE: acts.includes('GENERATE'), FILL: acts.includes('FILL'), QUERY: acts.includes('QUERY'), APPROVE: acts.includes('APPROVE') } }
    })
  } finally { modelPermLoading.value = false }
}
async function savePerm() {
  // 父子联动：getCheckedKeys 只含完全勾选节点，需并入半选父节点（模块），
  // 否则"只勾部分功能"时模块权限丢失、模块入口消失。
  const checked = permTree.value.getCheckedKeys()
  const half = permTree.value.getHalfCheckedKeys ? permTree.value.getHalfCheckedKeys() : []
  const ids = Array.from(new Set([...checked, ...half]))
  await request.put('/system/role/permissions', { roleId: currentRole.value.id, permissionIds: ids })
  const items = modelPermList.value.map(m => ({
    modelId: m.modelId,
    actions: ['GENERATE', 'FILL', 'QUERY', 'APPROVE'].filter(k => m.act[k])
  }))
  await request.put('/system/model-permission/role', { roleId: currentRole.value.id, items })
  ElMessage.success('授权成功'); permDialog.value = false
}
onMounted(load)
</script>
