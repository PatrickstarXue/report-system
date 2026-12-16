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
      <div class="menu-config">
        <div class="menu-config-head">
          <span>配置菜单功能</span>
          <span class="menu-config-tip">勾选的菜单将在该模块中展示，取消勾选将同步移除对应角色的菜单授权</span>
        </div>
        <el-table :data="menuFunctions" border size="small" max-height="380" v-loading="menuLoading">
          <el-table-column label="菜单功能" prop="funcName" min-width="140" />
          <el-table-column label="功能编码" prop="funcCode" min-width="150" />
          <el-table-column label="分类" width="110">
            <template #default="{ row }">{{ categoryName(row.category) }}</template>
          </el-table-column>
          <el-table-column label="启用" width="80" align="center">
            <template #default="{ row }">
              <el-checkbox :model-value="row.enabled === 1" @change="v => onToggle(row, v)" />
            </template>
          </el-table-column>
        </el-table>
      </div>
      <template #footer>
        <el-button @click="configDialog = false">取消</el-button>
        <el-button type="primary" :loading="menuSaving" @click="saveMenuConfig">保存配置</el-button>
      </template>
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
const menuFunctions = ref([]), menuLoading = ref(false), menuSaving = ref(false)
const categoryName = code => ({ COLLECT: '数据采集', PROCESS: '数据处理', QUERY: '数据查询', VALIDATE: '校验处理' })[code] || '其他'
function onToggle(row, val) { row.enabled = val ? 1 : 0 }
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
  config.value = { module: row }
  configDialog.value = true
  await loadMenuFunctions(row.id)
}
async function loadMenuFunctions(moduleId) {
  menuLoading.value = true
  try {
    const res = await request.get('/portal/module-functions')
    const target = (res.data || []).find(m => m.moduleId === moduleId)
    menuFunctions.value = (target?.functions || []).map(f => ({ ...f, origEnabled: f.enabled === 1 ? 1 : 0 }))
  } catch { menuFunctions.value = [] }
  finally { menuLoading.value = false }
}
async function saveMenuConfig() {
  const moduleId = config.value.module?.id
  if (!moduleId) return
  // 取消勾选的功能：检查角色占用，提示后确认删除
  const removing = menuFunctions.value.filter(f => f.origEnabled === 1 && f.enabled !== 1)
  for (const f of removing) {
    try {
      const res = await request.get('/portal/module-functions/usage', { params: { moduleId, funcId: f.funcId } })
      const roles = res.data || []
      if (roles.length) {
        try {
          await ElMessageBox.confirm(
            `菜单「${f.funcName}」已授权给角色：${roles.join('、')}。删除后这些角色将无法查看此菜单，确认继续？`,
            '删除确认', { type: 'warning' })
        } catch { return }
      }
    } catch { /* 检查失败不阻断，保存时服务端仍会级联清理 */ }
  }
  menuSaving.value = true
  try {
    const funcIds = menuFunctions.value.filter(f => f.enabled === 1).map(f => f.funcId)
    await request.put('/portal/module-functions', { moduleId, funcIds })
    ElMessage.success('菜单配置已保存，角色授权展示已同步')
    configDialog.value = false
  } catch (e) { ElMessage.error('保存失败') }
  finally { menuSaving.value = false }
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

<style scoped>
.menu-config-head { display: flex; align-items: baseline; gap: 10px; margin-bottom: 12px; font-size: 14px; font-weight: 600; color: var(--wb-ink); }
.menu-config-tip { font-size: 12px; font-weight: 400; color: var(--wb-ink-3); }
</style>
