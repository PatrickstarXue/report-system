<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center;gap:12px">
          <span>报表模型</span>
          <div style="display:flex;align-items:center;gap:8px">
            <el-select v-model="filterModuleId" clearable filterable placeholder="全部模块" style="width:220px" @change="load">
              <el-option v-for="m in modules" :key="m.value" :label="m.label" :value="m.value" />
            </el-select>
            <el-button type="primary" @click="openAdd">新增</el-button>
          </div>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading" size="small">
        <el-table-column label="所属模块" width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ moduleName(row.moduleId) }}</template>
        </el-table-column>
        <el-table-column prop="modelCode" label="模型编码" width="150" show-overflow-tooltip />
        <el-table-column prop="modelName" label="模型名称" min-width="170" show-overflow-tooltip />
        <el-table-column prop="tableName" label="表名" width="190" show-overflow-tooltip />
        <el-table-column prop="dataLayer" label="数据层" width="90" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-switch :model-value="row.status === 1" @change="v => toggle(row, v)" />
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog" title="新增报表模型" width="620px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="所属模块" prop="moduleId">
          <el-select v-model="form.moduleId" filterable style="width:100%" @change="onModule">
            <el-option v-for="m in modules" :key="m.value" :label="m.label" :value="m.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="模型编码" prop="modelCode"><el-input v-model="form.modelCode" placeholder="如 FAL_Z01_BASE" /></el-form-item>
        <el-form-item label="模型名称" prop="modelName"><el-input v-model="form.modelName" /></el-form-item>
        <el-form-item label="表名" prop="tableName"><el-input v-model="form.tableName" placeholder="如 RPT_FAL_Z01_BASE" /></el-form-item>
        <el-form-item label="数据层">
          <el-select v-model="form.dataLayer" style="width:100%">
            <el-option label="GBase（报送表_R + 装载表_L）" value="GBASE" />
            <el-option label="达梦 DM（单表）" value="DM" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../../utils/request'
import { loadModuleOptions, loadModels as loadModelRows, refreshModels } from '../../utils/meta'

const list = ref([]), modules = ref([]), loading = ref(false), filterModuleId = ref('')
const dialog = ref(false), formRef = ref()
const blank = () => ({ moduleId: '', modelCode: '', modelName: '', tableName: '', dataLayer: 'GBASE', status: 1 })
const form = reactive(blank())
const rules = {
  moduleId: [{ required: true, message: '请选择模块', trigger: 'change' }],
  modelCode: [{ required: true, message: '请输入模型编码', trigger: 'blur' }],
  modelName: [{ required: true, message: '请输入模型名称', trigger: 'blur' }],
  tableName: [{ required: true, message: '请输入表名', trigger: 'blur' }]
}
const moduleName = id => modules.value.find(m => m.value === id)?.label || ''
function onModule() {
  const m = modules.value.find(x => x.value === form.moduleId)
  if (m?.shortName && !form.tableName) form.tableName = 'RPT_' + m.shortName.toUpperCase() + '_'
}

async function load() {
  loading.value = true
  const params = filterModuleId.value ? { parentField: 'moduleId', parentValue: filterModuleId.value } : {}
  try { list.value = (await loadModelRows(params)) || [] } finally { loading.value = false }
}
function openAdd() { Object.assign(form, blank()); dialog.value = true }
async function save() {
  await formRef.value.validate()
  const shortName = modules.value.find(x => x.value === form.moduleId)?.shortName
  await request.post('/meta/model/create', { model: { ...form }, shortName })
  refreshModels()
  ElMessage.success('新增成功，物理表已建立'); dialog.value = false; load()
}
async function toggle(row, val) {
  await request.post('/meta/model', { ...row, status: val ? 1 : 0 })
  refreshModels()
  row.status = val ? 1 : 0
  ElMessage.success('状态已更新')
}
onMounted(async () => { modules.value = await loadModuleOptions(); load() })
</script>
