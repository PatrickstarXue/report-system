<template>
  <div class="sch-job">
    <aside class="cat-panel">
      <div class="cat-title">作业分类</div>
      <div class="cat-list">
        <button type="button" class="cat-item" :class="{ active: activeCategory === '' }" @click="pickCategory('')">
          <span class="cat-name">全部作业</span>
          <span class="cat-count">{{ totalAll }}</span>
        </button>
        <button v-for="c in categories" :key="c.name" type="button" class="cat-item"
                :class="{ active: activeCategory === c.name }" @click="pickCategory(c.name)">
          <span class="cat-name">{{ c.name }}</span>
          <span class="cat-count">{{ c.count }}</span>
        </button>
      </div>
      <div class="cat-foot">按分类归集调度作业</div>
    </aside>

    <section class="main-panel">
      <div class="panel-head">
        <div>
          <h2>作业管理</h2>
          <p class="sub">作业是最小调度执行单位，支持 PROC 存储过程与 JAVA 接口两种类型</p>
        </div>
        <el-button type="primary" @click="openAdd">新增作业</el-button>
      </div>

      <el-form :inline="true" :model="query" size="small" class="filter-bar">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="作业名称/编码/描述" clearable style="width:200px" @keyup.enter="load(1)" />
        </el-form-item>
        <el-form-item label="作业类型">
          <el-select v-model="query.jobType" clearable placeholder="全部" style="width:120px" @change="load(1)">
            <el-option label="PROC" value="PROC" />
            <el-option label="JAVA" value="JAVA" />
          </el-select>
        </el-form-item>
        <el-form-item label="是否启用">
          <el-select v-model="query.status" clearable placeholder="全部" style="width:100px" @change="load(1)">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="load(1)">查询</el-button></el-form-item>
      </el-form>

      <el-table :data="list" border stripe size="small" v-loading="loading" class="job-table">
        <el-table-column prop="jobName" label="作业名称" min-width="170" show-overflow-tooltip />
        <el-table-column prop="jobDesc" label="作业描述" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.jobDesc || '—' }}</template>
        </el-table-column>
        <el-table-column prop="jobType" label="作业类型" width="105" align="center">
          <template #default="{ row }">
            <el-tag :type="row.jobType === 'JAVA' ? 'warning' : 'primary'" size="small" effect="light">{{ row.jobType || 'PROC' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="category" label="分类" width="110" show-overflow-tooltip />
        <el-table-column label="参数信息" min-width="190" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="param-summary">{{ paramSummary(row) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="是否启用" width="95" align="center">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column prop="updateTime" label="修改时间" width="160">
          <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" :loading="executingId === row.id" @click="openExecute(row)">执行</el-button>
            <el-button link type="primary" @click="openView(row)">查看</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:14px;justify-content:flex-end" layout="total,prev,pager,next"
                     :total="total" v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
                     @current-change="load()" />
    </section>

    <!-- 新增 / 编辑 -->
    <el-dialog v-model="dialog" :title="form.id ? '编辑作业' : '新增作业'" width="760px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="作业名称" prop="jobName"><el-input v-model="form.jobName" placeholder="如 客户账户数据加工" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="作业编码" prop="jobCode"><el-input v-model="form.jobCode" :disabled="!!form.id" placeholder="如 JOB_SYNC_ACCOUNT" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="作业分类" prop="category">
              <el-select v-model="form.category" filterable allow-create default-first-option style="width:100%" placeholder="选择或输入分类">
                <el-option v-for="c in categoryNames" :key="c" :label="c" :value="c" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="作业类型" prop="jobType">
              <el-radio-group v-model="form.jobType" @change="onTypeChange">
                <el-radio-button value="PROC">PROC 存储过程</el-radio-button>
                <el-radio-button value="JAVA">JAVA 接口</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="作业描述"><el-input v-model="form.jobDesc" type="textarea" :rows="2" placeholder="描述作业用途与执行内容" /></el-form-item>
        <el-row v-if="form.jobType === 'PROC'" :gutter="16">
          <el-col :span="14"><el-form-item label="存储过程" prop="procName"><el-input v-model="form.procName" placeholder="如 SP_SYNC_ACCOUNT 或 RSFITOPR.SP_SYNC" /></el-form-item></el-col>
          <el-col :span="10">
            <el-form-item label="数据源"><el-select v-model="form.dbType" style="width:100%">
              <el-option label="达梦 DM（系统库）" value="DM" />
              <el-option label="GBase 8a（业务库）" value="GBASE" />
            </el-select></el-form-item>
          </el-col>
        </el-row>
        <el-form-item v-else label="JAVA 接口" prop="javaCode">
          <el-select v-model="form.javaCode" filterable style="width:100%" placeholder="选择白名单注册的接口" @change="onJavaCodeChange">
            <el-option v-for="h in handlers" :key="h.code" :label="`${h.name} (${h.code})`" :value="h.code" />
          </el-select>
          <div v-if="currentHandler?.params?.length" class="param-schema">
            <div v-for="p in currentHandler.params" :key="p.name" class="schema-line">
              <code>{{ p.name }}</code>
              <el-tag v-if="p.required === '是'" size="small" type="danger" effect="plain">必填</el-tag>
              <span>{{ p.desc }}</span>
              <span v-if="p.example" class="schema-example">例：{{ p.example }}</span>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="是否启用"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="参数信息">
          <el-table :data="paramRows" border size="small">
            <el-table-column label="参数名" min-width="150"><template #default="{ row }"><el-input v-model="row.name" size="small" :placeholder="form.jobType === 'JAVA' ? '如 modelId' : '如 P_PERIOD'" /></template></el-table-column>
            <el-table-column v-if="form.jobType === 'PROC'" label="类型" width="130">
              <template #default="{ row }"><el-select v-model="row.type" size="small"><el-option v-for="t in paramTypes" :key="t" :label="t" :value="t" /></el-select></template>
            </el-table-column>
            <el-table-column label="值" min-width="170"><template #default="{ row }"><el-input v-model="row.value" size="small" placeholder="参数值" /></template></el-table-column>
            <el-table-column width="60" align="center"><template #default="{ row }"><el-button link type="danger" @click="paramRows.splice(paramRows.indexOf(row), 1)">删</el-button></template></el-table-column>
          </el-table>
          <div style="margin-top:8px;display:flex;gap:8px;align-items:center">
            <el-button size="small" @click="addParam">添加参数</el-button>
            <el-button v-if="form.jobType === 'JAVA' && currentHandler?.params?.length" size="small" type="primary" plain @click="applyParamTemplate">填充参数模板</el-button>
          </div>
          <div class="tip">{{ form.jobType === 'JAVA' ? '参数按名称传入 JAVA 接口；作为计划作业运行时自动注入运行期次 period（已配置的值优先）' : '参数按表格顺序绑定存储过程 IN 参数；暂不支持 OUT 参数' }}</div>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog = false">取消</el-button><el-button type="primary" @click="save">确定</el-button></template>
    </el-dialog>

    <!-- 查看 -->
    <el-dialog v-model="viewDialog" title="作业详情" width="680px" destroy-on-close>
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="作业名称">{{ viewRow.jobName }}</el-descriptions-item>
        <el-descriptions-item label="作业编码">{{ viewRow.jobCode }}</el-descriptions-item>
        <el-descriptions-item label="作业分类">{{ viewRow.category }}</el-descriptions-item>
        <el-descriptions-item label="作业类型">{{ viewRow.jobType }}</el-descriptions-item>
        <el-descriptions-item label="作业描述" :span="2">{{ viewRow.jobDesc || '—' }}</el-descriptions-item>
        <el-descriptions-item :label="viewRow.jobType === 'JAVA' ? 'JAVA 接口' : '存储过程'" :span="2">
          {{ viewRow.jobType === 'JAVA' ? viewRow.javaCode : `${viewRow.procName || '—'}（${viewRow.dbType || 'DM'}）` }}
        </el-descriptions-item>
        <el-descriptions-item label="是否启用">{{ viewRow.status === 1 ? '启用' : '停用' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatTime(viewRow.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="修改时间">{{ formatTime(viewRow.updateTime) }}</el-descriptions-item>
      </el-descriptions>
      <div class="detail-sub">参数信息</div>
      <el-table :data="viewParams" border size="small">
        <el-table-column prop="name" label="参数名" min-width="150" />
        <el-table-column v-if="viewRow.jobType !== 'JAVA'" prop="type" label="类型" width="120" />
        <el-table-column prop="value" label="值" min-width="180" />
      </el-table>
      <template #footer>
        <el-button @click="viewDialog = false">关闭</el-button>
        <el-button type="primary" @click="openEdit(viewRow)">编辑</el-button>
      </template>
    </el-dialog>

    <!-- 执行（临时输入参数） -->
    <el-dialog v-model="execDialog" :title="`执行作业 · ${execRow.jobName || ''}`" width="720px" destroy-on-close>
      <div class="exec-meta">
        <span>类型：<el-tag :type="execRow.jobType === 'JAVA' ? 'warning' : 'primary'" size="small" effect="light">{{ execRow.jobType || 'PROC' }}</el-tag></span>
        <span>{{ execRow.jobType === 'JAVA' ? 'JAVA 接口' : '存储过程' }}：<code>{{ execRow.jobType === 'JAVA' ? execRow.javaCode : execRow.procName }}</code></span>
      </div>
      <div v-if="execSchema.length" class="param-schema">
        <div class="schema-title">参数说明</div>
        <div v-for="p in execSchema" :key="p.name" class="schema-line">
          <code>{{ p.name }}</code>
          <el-tag v-if="p.required === '是'" size="small" type="danger" effect="plain">必填</el-tag>
          <span>{{ p.desc }}</span>
          <span v-if="p.example" class="schema-example">例：{{ p.example }}</span>
        </div>
      </div>
      <div class="detail-sub">本次执行参数</div>
      <el-table :data="execParams" border size="small">
        <el-table-column label="参数名" min-width="160">
          <template #default="{ row }"><el-input v-model="row.name" size="small" placeholder="如 period" /></template>
        </el-table-column>
        <el-table-column label="值" min-width="240">
          <template #default="{ row }"><el-input v-model="row.value" size="small" placeholder="输入本次执行的值" /></template>
        </el-table-column>
        <el-table-column width="60" align="center">
          <template #default="{ row }"><el-button link type="danger" @click="execParams.splice(execParams.indexOf(row), 1)">删</el-button></template>
        </el-table-column>
      </el-table>
      <div style="margin-top:8px;display:flex;gap:8px;align-items:center">
        <el-button size="small" @click="execParams.push({ name: '', type: 'VARCHAR', value: '' })">添加参数</el-button>
        <el-button v-if="execSchema.length" size="small" type="primary" plain @click="fillExecTemplate">填充参数模板</el-button>
      </div>
      <div class="tip">本次填写的参数仅用于当前这一次执行，不会修改作业定义。作为计划作业运行时会自动注入运行期次 period。</div>
      <template #footer>
        <el-button @click="execDialog = false">取消</el-button>
        <el-button type="primary" :loading="executingId === execRow.id" @click="confirmExecute">立即执行</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const list = ref([]), total = ref(0), totalAll = ref(0), loading = ref(false)
const categories = ref([]), handlers = ref([])
const activeCategory = ref('')
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', status: null, jobType: '', category: '' })
const dialog = ref(false), formRef = ref()
const paramTypes = ['VARCHAR', 'INTEGER', 'BIGINT', 'DECIMAL', 'DATE', 'TIMESTAMP', 'BOOLEAN']
const paramRows = ref([])
const executingId = ref('')
const form = reactive({ id: '', jobCode: '', jobName: '', jobType: 'PROC', category: '通用作业', jobDesc: '', procName: '', javaCode: '', dbType: 'DM', status: 1, paramDef: '' })
const rules = computed(() => ({
  jobName: [{ required: true, message: '请输入作业名称', trigger: 'blur' }],
  jobCode: [{ required: true, message: '请输入作业编码', trigger: 'blur' }],
  category: [{ required: true, message: '请选择作业分类', trigger: 'change' }],
  ...(form.jobType === 'JAVA'
    ? { javaCode: [{ required: true, message: '请选择 JAVA 接口', trigger: 'change' }] }
    : { procName: [{ required: true, message: '请输入存储过程名', trigger: 'blur' }] })
}))
const viewDialog = ref(false), viewRow = ref({}), viewParams = ref([])
const execDialog = ref(false), execRow = ref({}), execParams = ref([])
const categoryNames = computed(() => categories.value.map(c => c.name))
const currentHandler = computed(() => handlers.value.find(h => h.code === form.javaCode))
const execSchema = computed(() => {
  const h = handlers.value.find(x => x.code === execRow.value?.javaCode)
  return h?.params || []
})
const formatTime = v => v ? String(v).replace('T', ' ').slice(0, 19) : '—'
const parseParams = def => { try { return def ? JSON.parse(def) : [] } catch { return [] } }
const paramSummary = row => {
  const ps = parseParams(row.paramDef)
  if (!ps.length) return '无参数'
  return ps.slice(0, 3).map(p => p.name + (p.value !== '' && p.value != null ? '=' + p.value : '')).join('，') + (ps.length > 3 ? ` 等 ${ps.length} 项` : '')
}

async function loadMeta() {
  try {
    const [cats, hs, all] = await Promise.all([
      request.get('/schedule/job/categories'),
      request.get('/schedule/job/java-handlers'),
      request.get('/schedule/job/page', { params: { pageNum: 1, pageSize: 500 } })
    ])
    handlers.value = hs.data || []
    totalAll.value = all.data?.total || 0
    const counts = {}
    for (const r of all.data?.records || []) counts[r.category] = (counts[r.category] || 0) + 1
    categories.value = (cats.data || []).map(name => ({ name, count: counts[name] || 0 }))
  } catch { /* 忽略统计失败 */ }
}
async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.get('/schedule/job/page', { params: query })
    list.value = res.data.records
    total.value = res.data.total
  } finally { loading.value = false }
}
function pickCategory(name) {
  activeCategory.value = name
  query.category = name || ''
  load(1)
}
function reset() {
  Object.assign(form, { id: '', jobCode: '', jobName: '', jobType: 'PROC', category: '通用作业', jobDesc: '', procName: '', javaCode: '', dbType: 'DM', status: 1, paramDef: '' })
  paramRows.value = []
}
function addParam() { paramRows.value.push({ name: '', type: 'VARCHAR', value: '' }) }
function applyParamTemplate() {
  const ps = currentHandler.value?.params || []
  if (!ps.length) return
  paramRows.value = ps.map(p => ({ name: p.name, type: 'VARCHAR', value: '' }))
  ElMessage.success('已填充参数模板，请填写参数值')
}
function onJavaCodeChange() {
  if (form.javaCode?.startsWith('validation:') && form.category === '通用作业') form.category = '校验作业'
  applyParamTemplate()
}
function onTypeChange() { form.dbType = form.jobType === 'JAVA' ? 'JAVA' : 'DM' }
function openAdd() { reset(); dialog.value = true }
function openEdit(row) {
  reset()
  Object.assign(form, row)
  paramRows.value = parseParams(row.paramDef)
  viewDialog.value = false
  dialog.value = true
}
function openView(row) { viewRow.value = row; viewParams.value = parseParams(row.paramDef); viewDialog.value = true }
async function save() {
  await formRef.value.validate()
  try {
    await ElMessageBox.confirm(
      form.id ? `确认保存对作业「${form.jobName}」的修改？` : `确认新增作业「${form.jobName}」？`,
      '保存确认', { type: 'info', confirmButtonText: '确定保存', cancelButtonText: '取消' }
    )
  } catch { return }
  form.paramDef = JSON.stringify(paramRows.value.filter(p => p.name))
  await request.post('/schedule/job', form)
  ElMessage.success('保存成功')
  dialog.value = false
  loadMeta(); load()
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除作业「${row.jobName}」？`, '提示', { type: 'warning' })
  await request.delete(`/schedule/job/${row.id}`)
  ElMessage.success('删除成功')
  loadMeta(); load()
}
function openExecute(row) {
  execRow.value = row
  execParams.value = parseParams(row.paramDef).map(p => ({ ...p }))
  const p = execParams.value.find(x => x.name === 'period')
  if (p && !p.value) {
    const d = new Date()
    p.value = '' + d.getFullYear() + String(d.getMonth() + 1).padStart(2, '0') + String(d.getDate()).padStart(2, '0')
  }
  execDialog.value = true
}
function fillExecTemplate() {
  const ps = execSchema.value
  if (!ps.length) return
  execParams.value = ps.map(p => ({ name: p.name, type: 'VARCHAR', value: '' }))
  ElMessage.success('已填充参数模板，请填写本次执行的值')
}
async function confirmExecute() {
  try {
    await ElMessageBox.confirm(
      `确认立即执行作业「${execRow.value.jobName}」？将触发一次${execRow.value.jobType === 'JAVA' ? '校验/接口' : '存储过程'}运行。`,
      '执行确认', { type: 'warning', confirmButtonText: '确认执行', cancelButtonText: '取消' }
    )
  } catch { return }
  executingId.value = execRow.value.id
  try {
    const paramDef = JSON.stringify(execParams.value.filter(p => p.name && String(p.name).trim()))
    await request.post(`/schedule/job/${execRow.value.id}/execute`, { paramDef })
    ElMessage.success('作业执行成功')
    execDialog.value = false
  } catch (e) {
    ElMessage.error(e?.message || '作业执行失败')
  } finally { executingId.value = '' }
}
onMounted(async () => { await loadMeta(); load() })
</script>

<style scoped>
.sch-job { display: flex; gap: 16px; align-items: flex-start; }
.cat-panel {
  width: 210px; flex: 0 0 210px; background: var(--wb-surface); border: 1px solid var(--wb-line);
  border-radius: var(--wb-radius-lg); padding: 14px 10px; box-shadow: var(--wb-shadow);
}
.cat-title { font-size: 13px; font-weight: 600; color: var(--wb-ink-3); padding: 0 10px 10px; letter-spacing: .04em; }
.cat-list { display: flex; flex-direction: column; gap: 3px; }
.cat-item {
  display: flex; align-items: center; justify-content: space-between; gap: 8px; width: 100%;
  border: none; background: transparent; color: var(--wb-ink); cursor: pointer;
  padding: 9px 10px; border-radius: var(--wb-radius); text-align: left; font-size: 13px;
}
.cat-item:hover { background: var(--wb-bg); }
.cat-item.active { background: var(--wb-brand-soft, var(--wb-bg)); color: var(--wb-brand); font-weight: 600; }
.cat-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cat-count { font-size: 11px; color: var(--wb-ink-3); background: var(--wb-bg); border-radius: 10px; padding: 1px 7px; }
.cat-foot { margin-top: 14px; padding: 10px; border-top: 1px solid var(--wb-line); font-size: 11px; color: var(--wb-ink-3); }
.main-panel { flex: 1; min-width: 0; background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: var(--wb-radius-lg); padding: var(--wb-card-pad); box-shadow: var(--wb-shadow); }
.panel-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.panel-head h2 { margin: 0; font-size: 17px; font-weight: 600; color: var(--wb-ink); }
.sub { margin: 4px 0 0; font-size: 12px; color: var(--wb-ink-3); }
.filter-bar { margin-bottom: 4px; }
.param-summary { font-size: 12px; color: var(--wb-ink-3); }
.tip { color: var(--wb-ink-3); font-size: 12px; margin-top: 4px; }
.param-schema { margin-top: 8px; padding: 8px 10px; background: var(--wb-bg); border: 1px solid var(--wb-line); border-radius: var(--wb-radius); font-size: 12px; color: var(--wb-ink-3); }
.schema-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; padding: 3px 0; }
.schema-line code { font-family: ui-monospace, SFMono-Regular, monospace; font-size: 12px; color: var(--wb-brand); background: var(--wb-brand-soft, var(--wb-bg)); padding: 1px 6px; border-radius: 4px; }
.schema-example { color: var(--wb-ink-3); opacity: .85; }
.detail-sub { font-size: 13px; font-weight: 600; margin: 14px 0 8px; color: var(--wb-ink); }
.exec-meta { display: flex; flex-wrap: wrap; gap: 16px; align-items: center; font-size: 12px; color: var(--wb-ink-3); margin-bottom: 6px; }
.exec-meta code { font-family: ui-monospace, SFMono-Regular, monospace; color: var(--wb-brand); background: var(--wb-brand-soft, var(--wb-bg)); padding: 1px 6px; border-radius: 4px; }
.schema-title { font-size: 12px; font-weight: 600; color: var(--wb-ink); margin-bottom: 4px; }
</style>
