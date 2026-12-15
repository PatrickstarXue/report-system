<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <div style="display:flex;gap:8px;align-items:center">
            <span>加工配置</span>
            <el-select v-model="filterModuleId" placeholder="全部模块" clearable filterable style="width:180px" @change="load">
              <el-option v-for="m in modules" :key="m.value" :label="m.label" :value="m.value" />
            </el-select>
          </div>
          <div style="display:flex;gap:8px">
            <el-button @click="syncLegacy">同步存量</el-button>
            <el-button type="primary" @click="openAdd">新增</el-button>
          </div>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading" size="small">
        <el-table-column prop="procCode" label="过程编码" width="170" show-overflow-tooltip />
        <el-table-column prop="procName" label="过程名" width="200" show-overflow-tooltip />
        <el-table-column prop="moduleName" label="所属模块" width="180" show-overflow-tooltip />
        <el-table-column label="关联报表" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ modelName(row.modelId) }}</template>
        </el-table-column>
        <el-table-column prop="dbType" label="数据库" width="90" />
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="deploy(row)">部署</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑存储过程' : '新增存储过程'" width="800px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="过程编码" prop="procCode"><el-input v-model="form.procCode" /></el-form-item>
        <el-form-item label="过程名" prop="procName"><el-input v-model="form.procName" placeholder="如 PROC_FAL_Z01_BASE" /></el-form-item>
        <el-form-item label="关联报表" prop="modelId">
          <el-select v-model="form.modelId" clearable filterable style="width:100%">
            <el-option v-for="m in models" :key="m.id" :label="m.modelName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="数据库">
          <el-select v-model="form.dbType" style="width:100%"><el-option label="GBase" value="GBASE" /></el-select>
        </el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="SQL" prop="procSql">
          <el-input v-model="form.procSql" type="textarea" :rows="12" placeholder="CREATE PROCEDURE PROC_XXX(IN p_load_dt DATE) BEGIN ... END" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save(false)">仅保存</el-button>
        <el-button type="primary" @click="save(true)">保存并部署</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadModuleOptions, loadModels as loadModelRows } from '../../utils/meta'

const list = ref([]), models = ref([]), modules = ref([]), loading = ref(false)
const filterModuleId = ref('')
const dialog = ref(false), formRef = ref()
const blank = () => ({ id: '', procCode: '', procName: '', modelId: '', dbType: 'GBASE', status: 1, procSql: '' })
const form = reactive(blank())
const rules = {
  procName: [{ required: true, message: '请输入过程名', trigger: 'blur' }],
  procSql: [{ required: true, message: '请录入完整 SQL', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const params = filterModuleId.value ? { moduleId: filterModuleId.value } : {}
    list.value = (await request.get('/meta/proc/list', { params })).data || []
  } finally { loading.value = false }
}
async function syncLegacy() {
  const r = await request.post('/meta/proc/sync-legacy')
  ElMessage.success(`已补登 ${r.data.synced} 个存量过程`)
  load()
}
async function loadModels() { models.value = (await loadModelRows()) || [] }
const modelName = id => models.value.find(m => m.id === id)?.modelName || ''
function openAdd() { Object.assign(form, blank()); dialog.value = true }
function openEdit(row) { Object.assign(form, blank(), row); dialog.value = true }
async function save(deploy) {
  await formRef.value.validate()
  await request.post(`/meta/proc?deploy=${deploy}`, form)
  ElMessage.success(deploy ? '保存并部署成功' : '保存成功'); dialog.value = false; load()
}
async function deploy(row) {
  await request.post('/meta/proc/deploy/' + row.id)
  ElMessage.success('部署成功')
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除存储过程「${row.procName}」？`, '提示', { type: 'warning' })
  await request.delete('/meta/proc/' + row.id)
  ElMessage.success('删除成功'); load()
}
onMounted(async () => { modules.value = await loadModuleOptions(); await load(); loadModels() })
</script>
