<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>字段定义</span>
          <div>
            <el-select v-model="moduleId" clearable filterable placeholder="筛选模块" style="width:220px" @change="onModule">
              <el-option v-for="m in modules" :key="m.value" :label="m.label" :value="m.value" />
            </el-select>
            <el-select v-model="modelId" clearable filterable placeholder="选择报表" style="width:240px;margin-left:10px" @change="load">
              <el-option v-for="m in reportModels" :key="m.id" :label="m.modelName" :value="m.id" />
            </el-select>
            <el-button type="primary" style="margin-left:10px" :disabled="!modelId" @click="openAdd">新增</el-button>
          </div>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading" size="small">
        <el-table-column prop="fieldCode" label="字段编码" width="160" show-overflow-tooltip />
        <el-table-column prop="fieldName" label="字段名称" width="160" show-overflow-tooltip />
        <el-table-column prop="dataType" label="类型" width="110" />
        <el-table-column prop="dataLength" label="长度" width="80" />
        <el-table-column prop="nullable" label="可空" width="70">
          <template #default="{ row }">{{ row.nullable === 1 ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column prop="primaryKeyFlg" label="主键" width="70">
          <template #default="{ row }">{{ row.primaryKeyFlg === 1 ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column prop="sortNo" label="排序" width="70" />
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">加长</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog" :title="editing ? '加长字段' : '新增字段'" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="字段编码" prop="fieldCode">
          <el-input v-model="form.fieldCode" :disabled="editing" />
        </el-form-item>
        <el-form-item label="字段名称"><el-input v-model="form.fieldName" :disabled="editing" /></el-form-item>
        <el-form-item label="数据类型">
          <el-select v-model="form.dataType" :disabled="editing" style="width:100%">
            <el-option v-for="t in sqlTypes" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item label="长度" prop="dataLength">
          <el-input-number v-model="form.dataLength" :min="editing ? currentLength + 1 : 0" controls-position="right" style="width:100%" />
        </el-form-item>
        <el-form-item label="精度" v-if="form.dataType === 'DECIMAL' && !editing">
          <el-input-number v-model="form.dataPrecision" :min="0" controls-position="right" style="width:100%" />
        </el-form-item>
        <el-form-item label="可空" v-if="!editing"><el-switch v-model="form.nullable" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="排序" v-if="!editing"><el-input-number v-model="form.sortNo" :min="0" controls-position="right" style="width:100%" /></el-form-item>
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
import { loadModuleOptions } from '../../utils/meta'

const modules = ref([]), reportModels = ref([]), list = ref([]), loading = ref(false)
const moduleId = ref(''), modelId = ref('')
const dialog = ref(false), editing = ref(false), formRef = ref(), currentLength = ref(0)
const sqlTypes = ['VARCHAR', 'CHAR', 'INTEGER', 'BIGINT', 'DECIMAL', 'TIMESTAMP', 'DATE', 'TEXT', 'CLOB']
const blank = () => ({ id: '', fieldCode: '', fieldName: '', dataType: 'VARCHAR', dataLength: 64, dataPrecision: 2, nullable: 1, sortNo: 0 })
const form = reactive(blank())
const rules = { fieldCode: [{ required: true, message: '请输入字段编码', trigger: 'blur' }] }

async function load() {
  if (!modelId.value) { list.value = []; return }
  loading.value = true
  try {
    list.value = (await request.get('/meta/field/list', { params: { parentField: 'modelId', parentValue: modelId.value } })).data || []
  } finally { loading.value = false }
}
async function onModule() {
  modelId.value = ''
  list.value = []
  if (!moduleId.value) { reportModels.value = []; return }
  reportModels.value = (await request.get('/meta/model/list', { params: { parentField: 'moduleId', parentValue: moduleId.value } })).data || []
}
function openAdd() { editing.value = false; Object.assign(form, blank()); dialog.value = true }
function openEdit(row) {
  editing.value = true
  currentLength.value = row.dataLength || 0
  Object.assign(form, blank(), { id: row.id, fieldCode: row.fieldCode, fieldName: row.fieldName, dataType: row.dataType, dataLength: currentLength.value, dataPrecision: row.dataPrecision, sortNo: row.sortNo })
  dialog.value = true
}
async function save() {
  await formRef.value.validate()
  if (editing.value) {
    const synced = (await request.post('/meta/field/extend', { id: form.id, dataLength: form.dataLength })).data
    ElMessage.success(synced ? '字段已加长，物理表已同步' : '元数据已更新，物理表同步失败（GBase 离线），请检查连接')
  } else {
    const synced = (await request.post('/meta/field/add', { ...form, modelId: modelId.value })).data
    ElMessage.success(synced ? '新增成功，物理表已同步' : '字段已新增，物理表同步失败（GBase 离线），请检查连接')
  }
  dialog.value = false; load()
}
onMounted(async () => { modules.value = await loadModuleOptions() })
</script>
