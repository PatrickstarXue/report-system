<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>机构管理</span>
          <el-button type="primary" @click="openAdd(null)">新增机构</el-button>
        </div>
      </template>
      <el-tree :data="tree" :props="{ label: 'orgName', children: 'children' }" default-expand-all node-key="id">
        <template #default="{ data }">
          <span class="tree-node">
            <span>{{ data.orgName }} <el-tag size="small" type="info">{{ data.orgCode }}</el-tag></span>
            <span class="tree-actions">
              <el-button link type="primary" size="small" @click.stop="openAdd(data)">新增下级</el-button>
              <el-button link type="primary" size="small" @click.stop="openEdit(data)">编辑</el-button>
              <el-button link type="danger" size="small" @click.stop="remove(data)">删除</el-button>
            </span>
          </span>
        </template>
      </el-tree>
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑机构' : '新增机构'" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="上级机构" prop="parentId">
          <el-tree-select v-model="form.parentId" :data="tree" node-key="id"
            :props="{ label: 'orgName', children: 'children', value: 'id' }"
            placeholder="选择上级机构" check-strictly check-on-click-node default-expand-all
            clearable :disabled="!!form.id" style="width:100%" />
        </el-form-item>
        <el-form-item label="机构编码" prop="orgCode"><el-input v-model="form.orgCode" /></el-form-item>
        <el-form-item label="机构名称" prop="orgName"><el-input v-model="form.orgName" /></el-form-item>
        <el-form-item label="机构类型"><el-input v-model="form.orgType" /></el-form-item>
        <el-form-item label="排序号"><el-input-number v-model="form.sortNo" :min="0" /></el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadOrgTree, refreshOrgTree } from '../../utils/meta'

const tree = ref([])
const dialog = ref(false)
const formRef = ref()
const form = reactive({ id: '', parentId: '0', orgCode: '', orgName: '', orgType: '', sortNo: 0, status: 1 })
const rules = {
  parentId: [{ required: true, message: '请输入上级机构ID', trigger: 'blur' }],
  orgCode: [{ required: true, message: '请输入机构编码', trigger: 'blur' }],
  orgName: [{ required: true, message: '请输入机构名称', trigger: 'blur' }]
}

async function load() {
  tree.value = (await loadOrgTree()) || []
}
function reset() { Object.assign(form, { id: '', parentId: '0', orgCode: '', orgName: '', orgType: '', sortNo: 0, status: 1 }) }
function openAdd(parent) { reset(); if (parent) form.parentId = parent.id; dialog.value = true }
function openEdit(row) { reset(); Object.assign(form, row); dialog.value = true }
async function save() {
  await formRef.value.validate()
  await request.post('/system/org', form)
  refreshOrgTree()
  ElMessage.success('保存成功'); dialog.value = false; load()
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除机构「${row.orgName}」？`, '提示', { type: 'warning' })
  await request.delete('/system/org/' + row.id)
  refreshOrgTree()
  ElMessage.success('删除成功'); load()
}
onMounted(load)
</script>

<style scoped>
.tree-node { flex: 1; display: flex; justify-content: space-between; align-items: center; padding-right: 12px; }
.tree-actions { margin-left: 20px; }
</style>
