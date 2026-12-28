<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>用户管理</span>
          <el-button type="primary" @click="openAdd">新增用户</el-button>
        </div>
      </template>
      <el-form :inline="true" :model="query">
        <el-form-item label="账号"><el-input v-model="query.username" placeholder="账号" clearable /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="query.realName" placeholder="姓名" clearable /></el-form-item>
        <el-form-item label="状态"><el-select v-model="query.status" style="width:120px"><el-option label="未停用" :value="1" /><el-option label="已停用" :value="0" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" @click="load(1)">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="list" border stripe v-loading="loading">
        <el-table-column prop="username" label="账号" width="130" />
        <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column prop="orgName" label="机构" width="140" />
        <el-table-column prop="email" label="邮箱" />
        <el-table-column prop="mobile" label="手机" width="130" />
        <el-table-column prop="roleNames" label="角色" width="160">
          <template #default="{ row }">{{ (row.roleNames || []).join('、') }}</template>
        </el-table-column>
        <el-table-column prop="status" label="是否停用" width="130">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '否' : '是' }}</el-tag>
            <el-tag v-if="lockedIds.includes(row.id)" type="danger" size="small" style="margin-left:4px">已锁定</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="380" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="openRoles(row)">分配角色</el-button>
            <el-button link type="warning" @click="initPassword(row)">初始化密码</el-button>
            <el-button v-if="lockedIds.includes(row.id)" link type="danger" @click="unlock(row)">解锁</el-button>
            <el-button v-if="row.status === 1" link type="warning" @click="setStatus(row, 0)">停用</el-button>
            <el-button v-else link type="primary" @click="setStatus(row, 1)">启用</el-button>
            <el-button v-if="row.status === 0" link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,sizes,prev,pager,next" :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" :page-sizes="[10,20,50]" @current-change="load()" @size-change="load(1)" />
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑用户' : '新增用户'" width="550px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="登录账号" prop="username"><el-input v-model="form.username" :disabled="!!form.id" /></el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="form.password" type="password" :placeholder="form.id ? '不修改请留空' : '请输入密码'" /></el-form-item>
        <el-form-item label="姓名" prop="realName"><el-input v-model="form.realName" /></el-form-item>
        <el-form-item label="所属机构" prop="orgId">
          <el-tree-select v-model="form.orgId" :data="orgTree" node-key="id"
            :props="{ label: 'orgName', children: 'children', value: 'id' }"
            placeholder="选择机构" check-strictly check-on-click-node default-expand-all
            style="width:100%" />
        </el-form-item>
        <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
        <el-form-item label="手机"><el-input v-model="form.mobile" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="数据范围"><el-select v-model="form.dataScope" style="width:100%"><el-option label="全部" value="ALL" /><el-option label="本机构" value="ORG" /><el-option label="本机构及下级" value="ORG_CHILD" /><el-option label="仅本人" value="SELF" /></el-select></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="roleDialog" title="分配角色" width="650px">
      <el-form :inline="true" :model="roleQuery">
        <el-form-item label="角色名称"><el-input v-model="roleQuery.roleName" placeholder="角色名称" clearable @keyup.enter="loadRoles(1)" /></el-form-item>
        <el-form-item label="角色编码"><el-input v-model="roleQuery.roleCode" placeholder="角色编码" clearable @keyup.enter="loadRoles(1)" /></el-form-item>
        <el-form-item><el-button type="primary" @click="loadRoles(1)">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="roleList" border size="small" height="320" v-loading="roleLoading">
        <el-table-column label="选择" width="60" align="center">
          <template #default="{ row }"><el-checkbox :model-value="checkedRoles.has(row.id)" @change="v => toggleRole(row.id, v)" /></template>
        </el-table-column>
        <el-table-column prop="roleName" label="角色名称" min-width="160" />
        <el-table-column prop="roleCode" label="角色编码" width="160" />
        <el-table-column prop="roleType" label="类型" width="100" />
      </el-table>
      <el-pagination style="margin-top:12px;justify-content:flex-end" layout="total,prev,pager,next" :total="roleTotal" v-model:current-page="roleQuery.pageNum" v-model:page-size="roleQuery.pageSize" @current-change="loadRoles()" />
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" @click="saveRoles">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadOrgTree } from '../../utils/meta'

const list = ref([]), total = ref(0), loading = ref(false)
const lockedIds = ref([])
const query = reactive({ username: '', realName: '', status: 1, pageNum: 1, pageSize: 10 })
const dialog = ref(false), formRef = ref()
const form = reactive({ id: '', username: '', password: '', realName: '', orgId: '', email: '', mobile: '', status: 1, dataScope: 'ORG' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  orgId: [{ required: true, message: '请选择机构', trigger: 'change' }]
}
const orgTree = ref([]), roleDialog = ref(false), currentUser = ref(null)
const roleList = ref([]), roleTotal = ref(0), roleLoading = ref(false)
const roleQuery = reactive({ roleName: '', roleCode: '', pageNum: 1, pageSize: 10 })
const checkedRoles = reactive(new Set())

async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.get('/system/user/page', { params: query })
    list.value = res.data.records; total.value = res.data.total
    await loadLockedIds()
  } finally { loading.value = false }
}
async function loadLockedIds() {
  try {
    const res = await request.get('/system/user/locked-ids')
    lockedIds.value = res.data || []
  } catch { lockedIds.value = [] }
}
async function loadMeta() {
  try { orgTree.value = (await loadOrgTree()) || [] }
  catch { orgTree.value = [] }
}
async function loadRoles(page) {
  if (page) roleQuery.pageNum = page
  roleLoading.value = true
  try {
    const res = await request.get('/system/role/page', { params: roleQuery })
    roleList.value = res.data.records; roleTotal.value = res.data.total
  } finally { roleLoading.value = false }
}
function toggleRole(id, checked) { checked ? checkedRoles.add(id) : checkedRoles.delete(id) }
function reset() { Object.assign(form, { id: '', username: '', password: '', realName: '', orgId: '', email: '', mobile: '', status: 1, dataScope: 'ORG' }) }
function openAdd() { reset(); dialog.value = true }
function openEdit(row) { reset(); Object.assign(form, row); form.password = ''; dialog.value = true }
async function save() {
  await formRef.value.validate()
  await request.post('/system/user', form)
  ElMessage.success('保存成功'); dialog.value = false; load(1)
}
async function setStatus(row, status) {
  await ElMessageBox.confirm(`确认${status === 0 ? '停用' : '启用'}用户「${row.realName}」？`, '提示', { type: 'warning' })
  await request.put(`/system/user/${row.id}/status`, null, { params: { status } })
  ElMessage.success(status === 0 ? '已停用，该用户将无法登录' : '已启用'); load(1)
}
async function initPassword(row) {
  await ElMessageBox.confirm(`确认将用户「${row.realName}」的密码重置为随机密码？重置后该用户首次登录需修改密码。`, '初始化密码', { type: 'warning' })
  const res = await request.post(`/system/user/${row.id}/init-password`)
  await ElMessageBox.alert(`新密码：${res.data}`, '密码已重置', { confirmButtonText: '知道了' })
  load(1)
}
async function unlock(row) {
  await ElMessageBox.confirm(`确认解锁用户「${row.realName}」？`, '解锁账号', { type: 'warning' })
  await request.post(`/system/user/${row.id}/unlock`)
  ElMessage.success('账号已解锁'); load(1)
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除用户「${row.realName}」？`, '提示', { type: 'warning' })
  await request.delete('/system/user/' + row.id)
  ElMessage.success('删除成功'); load()
}
async function openRoles(row) {
  currentUser.value = row
  const res = await request.get(`/system/user/${row.id}/roles`)
  checkedRoles.clear()
  ;(res.data || []).forEach(id => checkedRoles.add(typeof id === 'object' ? id.id : id))
  roleQuery.roleName = ''; roleQuery.roleCode = ''; roleQuery.pageNum = 1
  roleDialog.value = true
  await loadRoles(1)
}
async function saveRoles() {
  await request.put('/system/user/roles', { userId: currentUser.value.id, roleIds: Array.from(checkedRoles) })
  ElMessage.success('分配成功'); roleDialog.value = false; load()
}
onMounted(() => { load(); loadMeta() })
</script>
