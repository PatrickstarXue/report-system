<template>
  <div>
    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>报送模块</span>
          <div>
            <el-button @click="openGenerate">动态建表</el-button>
            <el-button type="primary" @click="openAdd">新增模块</el-button>
          </div>
        </div>
      </template>
      <el-table :data="list" border stripe v-loading="loading" size="small">
        <el-table-column prop="moduleCode" label="模块编码" width="160" />
        <el-table-column prop="shortName" label="英文简称" width="100" />
        <el-table-column prop="moduleName" label="模块名称" width="180" />
        <el-table-column prop="regulator" label="所属分类" width="120">
          <template #default="{ row }">{{ categoryLabel(row.regulator) }}</template>
        </el-table-column>
        <el-table-column prop="reportCycle" label="报送周期" width="110" />
        <el-table-column prop="deadline" label="截止时间" width="150" />
        <el-table-column prop="respRole" label="责任角色" width="130" />
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'warning'">{{ row.status === 1 ? '已发布' : '草稿' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openConfig(row)">配置</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="togglePublish(row)">{{ row.status === 1 ? '停用' : '发布' }}</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:16px;justify-content:flex-end" layout="total,prev,pager,next" :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" @current-change="load()" />
    </el-card>

    <el-dialog v-model="dialog" :title="form.id ? '编辑模块' : '新增模块'" width="600px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="模块编码" prop="moduleCode"><el-input v-model="form.moduleCode" :disabled="!!form.id" /></el-form-item>
        <el-form-item label="英文简称"><el-input v-model="form.shortName" placeholder="如 FAL，用于表名/存储过程前缀" /></el-form-item>
        <el-form-item label="模块名称" prop="moduleName"><el-input v-model="form.moduleName" /></el-form-item>
        <el-form-item label="所属分类">
          <el-select v-model="form.regulator" style="width:100%">
            <el-option v-for="item in regulatorOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="监管依据"><el-input v-model="form.regBasis" /></el-form-item>
        <el-form-item label="报送周期"><el-select v-model="form.reportCycle" style="width:100%"><el-option label="月度" value="MONTHLY" /><el-option label="季度" value="QUARTERLY" /><el-option label="年度" value="YEARLY" /><el-option label="日报" value="DAILY" /></el-select></el-form-item>
        <el-form-item label="截止时间"><el-input v-model="form.deadline" placeholder="如 10th working day" /></el-form-item>
        <el-form-item label="责任角色"><el-input v-model="form.respRole" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>

    <el-dialog v-model="configDialog" title="模块完整配置" width="900px">
      <el-descriptions :column="2" border size="small" style="margin-bottom:16px">
        <el-descriptions-item label="模块编码">{{ config.module?.moduleCode }}</el-descriptions-item>
        <el-descriptions-item label="模块名称">{{ config.module?.moduleName }}</el-descriptions-item>
        <el-descriptions-item label="所属分类">{{ categoryLabel(config.module?.regulator) }}</el-descriptions-item>
        <el-descriptions-item label="报送周期">{{ config.module?.reportCycle }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ config.module?.status === 1 ? '已发布' : '草稿' }}</el-descriptions-item>
      </el-descriptions>
      <el-tabs>
        <el-tab-pane v-for="t in configTabs" :key="t.key" :label="t.label + ' (' + (config[t.key] || []).length + ')'">
          <el-table :data="config[t.key] || []" border size="small" max-height="360">
            <el-table-column v-for="c in t.columns" :key="c.prop" :prop="c.prop" :label="c.label" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-dialog>

    <el-dialog v-model="genDialog" title="动态建表" width="650px">
      <el-form :model="genForm" label-width="100px">
        <el-form-item label="所属模块"><el-select v-model="genForm.moduleId" style="width:100%"><el-option v-for="o in modules" :key="o.value" :label="o.label" :value="o.value" /></el-select></el-form-item>
        <el-form-item label="表名"><el-input v-model="genForm.tableName" placeholder="如 T_DEMO_MAIN，仅字母数字下划线" /></el-form-item>
        <el-form-item label="数据层"><el-select v-model="genForm.dataLayer" style="width:100%"><el-option label="达梦 DM" value="DM" /><el-option label="GBase" value="GBASE" /></el-select></el-form-item>
        <el-form-item label="字段定义">
          <el-table :data="genForm.columns" border size="small">
            <el-table-column label="字段名" width="140"><template #default="{ row }"><el-input v-model="row.fieldCode" size="small" /></template></el-table-column>
            <el-table-column label="类型" width="140"><template #default="{ row }"><el-select v-model="row.dataType" size="small"><el-option v-for="t in sqlTypes" :key="t" :label="t" :value="t" /></el-select></template></el-table-column>
            <el-table-column label="长度" width="100"><template #default="{ row }"><el-input-number v-model="row.dataLength" :min="0" size="small" controls-position="right" /></template></el-table-column>
            <el-table-column label="主键" width="70"><template #default="{ row }"><el-checkbox v-model="row.primaryKey" :true-label="1" :false-label="0" /></template></el-table-column>
            <el-table-column label="可空" width="70"><template #default="{ row }"><el-checkbox v-model="row.nullable" :true-label="1" :false-label="0" /></template></el-table-column>
            <el-table-column width="60"><template #default="{ row }"><el-button link type="danger" @click="genForm.columns.splice(genForm.columns.indexOf(row),1)">删</el-button></template></el-table-column>
          </el-table>
          <el-button size="small" style="margin-top:8px" @click="genForm.columns.push({ fieldCode:'', dataType:'VARCHAR', dataLength:64, nullable:1, primaryKey:0 })">添加字段</el-button>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="genDialog=false">取消</el-button><el-button type="primary" @click="generate">建表</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { loadModuleOptions } from '../../utils/meta'

const list = ref([]), total = ref(0), loading = ref(false)
const query = reactive({ pageNum: 1, pageSize: 20 })
const dialog = ref(false), formRef = ref()
const form = reactive({ id: '', moduleCode: '', shortName: '', moduleName: '', regulator: 'SAFE', regBasis: '', reportCycle: 'MONTHLY', deadline: '', respRole: '', remark: '' })
const regulatorOptions = [
  { value: 'NFRA', label: '国家金监局' },
  { value: 'PBOC', label: '中国人民银行' },
  { value: 'SAFE', label: '国家外汇管理局' },
  { value: 'SYSTEM', label: '系统管理' }
]
const categoryLabel = code => regulatorOptions.find(item => item.value === code)?.label || '国家外汇管理局'
const rules = {
  moduleCode: [{ required: true, message: '请输入模块编码', trigger: 'blur' }],
  moduleName: [{ required: true, message: '请输入模块名称', trigger: 'blur' }]
}
const configDialog = ref(false), config = ref({})
const configTabs = [
  { key: 'models', label: '数据模型', columns: [{ prop: 'modelCode', label: '编码' }, { prop: 'modelName', label: '名称' }, { prop: 'tableName', label: '表名' }] },
  { key: 'fields', label: '字段', columns: [{ prop: 'fieldCode', label: '编码' }, { prop: 'fieldName', label: '名称' }, { prop: 'dataType', label: '类型' }] },
  { key: 'forms', label: '表单', columns: [{ prop: 'fieldCode', label: '字段' }, { prop: 'labelText', label: '标签' }, { prop: 'componentType', label: '组件' }] },
  { key: 'rules', label: '规则', columns: [{ prop: 'ruleCode', label: '编码' }, { prop: 'ruleName', label: '名称' }, { prop: 'expression', label: '表达式' }] },
  { key: 'templates', label: '模板', columns: [{ prop: 'templateCode', label: '编码' }, { prop: 'templateName', label: '名称' }, { prop: 'fileFormat', label: '格式' }] }
]
const genDialog = ref(false), modules = ref([])
const genForm = reactive({ moduleId: '', tableName: '', dataLayer: 'DM', columns: [{ fieldCode: 'ID', dataType: 'VARCHAR', dataLength: 32, nullable: 0, primaryKey: 1 }] })
const sqlTypes = ['VARCHAR', 'CHAR', 'INTEGER', 'BIGINT', 'DECIMAL', 'TIMESTAMP', 'DATE', 'TEXT', 'CLOB']

async function load() {
  loading.value = true
  try { const res = await request.get('/meta/module/page', { params: query }); list.value = res.data.records; total.value = res.data.total }
  finally { loading.value = false }
}
function reset() { Object.assign(form, { id: '', moduleCode: '', shortName: '', moduleName: '', regulator: 'SAFE', regBasis: '', reportCycle: 'MONTHLY', deadline: '', respRole: '', remark: '' }) }
function openAdd() { reset(); dialog.value = true }
function openEdit(row) { reset(); Object.assign(form, row); dialog.value = true }
async function save() {
  await formRef.value.validate()
  await request.post('/meta/module', form)
  ElMessage.success('保存成功，菜单与通用功能已同步，刷新页面后左侧可见'); dialog.value = false; load()
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除模块「${row.moduleName}」？`, '提示', { type: 'warning' })
  await request.delete('/meta/module/' + row.id)
  ElMessage.success('删除成功'); load()
}
async function togglePublish(row) {
  await request.post('/meta/module/publish', { moduleId: row.id, publish: row.status !== 1 })
  ElMessage.success('操作成功'); load()
}
async function openConfig(row) {
  const res = await request.get(`/meta/module/${row.id}/config`)
  config.value = res.data; configDialog.value = true
}
async function openGenerate() {
  modules.value = await loadModuleOptions()
  if (!genForm.moduleId && modules.value.length) genForm.moduleId = modules.value[0].value
  genDialog.value = true
}
async function generate() {
  await request.post('/meta/module/generate-table', genForm)
  ElMessage.success('建表成功'); genDialog.value = false
}
onMounted(load)
</script>
