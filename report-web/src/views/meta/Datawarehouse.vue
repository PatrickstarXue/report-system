<template>
  <div class="dw-page">
    <el-card class="side">
      <template #header>
        <div class="side-head">
          <span>策略列表</span>
          <el-button size="small" type="primary" link @click="resetForm">新增</el-button>
        </div>
      </template>
      <div v-for="s in strategies" :key="s.id" class="strategy-item" :class="{ active: form.id === s.id }"
        @click="applyStrategy(s)">
        <div class="strategy-name">{{ s.strategyName }}</div>
        <div class="strategy-meta">
          <el-tag size="small" effect="plain">{{ s.dbType }}</el-tag>
          <el-tag size="small" effect="plain" type="info">{{ s.sqlType }}</el-tag>
          <el-button class="del" size="small" type="danger" link @click.stop="remove(s)">删除</el-button>
        </div>
      </div>
      <el-empty v-if="!strategies.length" description="无策略" :image-size="50" />
    </el-card>

    <div class="main">
      <el-card>
        <div class="form-row">
          <el-select v-model="form.dbType" size="small" style="width:120px">
            <el-option label="达梦" value="DM" />
            <el-option label="GBase" value="GBASE" />
          </el-select>
          <el-select v-model="form.sqlType" size="small" style="width:120px">
            <el-option v-for="t in types" :key="t" :label="t" :value="t" />
          </el-select>
          <el-input v-model="form.strategyName" size="small" placeholder="策略名称" style="width:200px" />
          <el-input v-model="form.strategyDesc" size="small" placeholder="策略描述" style="width:240px" />
        </div>
        <el-input v-model="form.sqlText" type="textarea" :rows="8" class="sql-input"
          placeholder="SELECT * FROM RPT_XXX WHERE LOAD_DT = ?" />
        <div class="form-row bottom">
          <el-input v-model="form.params" size="small" placeholder="参数按 ? 顺序用逗号分隔" style="width:280px" />
          <div class="spacer" />
          <el-button size="small" type="primary" :loading="executing" @click="execute">执行</el-button>
          <el-button size="small" @click="save">保存策略</el-button>
        </div>
      </el-card>

      <el-card v-if="result" class="result-card">
        <div class="result-head">
          <el-tag size="small" type="success" effect="plain">{{ result.message }}</el-tag>
          <div class="spacer" />
          <template v-if="result.columns.length">
            <el-select v-model="filterField" size="small" style="width:160px">
              <el-option v-for="c in result.columns" :key="c" :label="c" :value="c" />
            </el-select>
            <el-input v-model="filterValue" size="small" clearable placeholder="筛选该字段" style="width:180px" />
          </template>
        </div>
        <el-table v-if="result.columns.length" :data="filteredRows" border stripe size="small" max-height="52vh">
          <el-table-column type="index" label="#" width="52" align="center" />
          <el-table-column v-for="c in result.columns" :key="c" :prop="c" :label="c"
            min-width="150" show-overflow-tooltip sortable />
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const types = ['SELECT', 'INSERT', 'UPDATE', 'DELETE']
const strategies = ref([])
const form = reactive({ id: '', dbType: 'DM', sqlType: 'SELECT', strategyName: '', strategyDesc: '', sqlText: '', params: '' })
const result = ref(null)
const filterField = ref('')
const filterValue = ref('')
const executing = ref(false)

const filteredRows = computed(() => {
  const rows = result.value?.rows || []
  const field = filterField.value
  const k = filterValue.value.trim().toLowerCase()
  if (!field || !k) return rows
  return rows.filter(r => String(r[field] ?? '').toLowerCase().includes(k))
})

function resetForm() {
  Object.assign(form, { id: '', dbType: 'DM', sqlType: 'SELECT', strategyName: '', strategyDesc: '', sqlText: '', params: '' })
}
function applyStrategy(s) {
  Object.assign(form, {
    id: s.id, dbType: s.dbType, sqlType: s.sqlType, strategyName: s.strategyName,
    strategyDesc: s.strategyDesc || '', sqlText: s.sqlText || '', params: s.paramText || ''
  })
}

async function loadStrategies() {
  try { strategies.value = (await request.get('/datawarehouse/strategy/list')).data || [] }
  catch { strategies.value = [] }
}

async function execute() {
  if (!form.id) {
    ElMessage.warning('请先保存策略后再执行')
    return
  }
  executing.value = true
  try {
    const res = await request.post('/datawarehouse/execute', { strategyId: form.id })
    result.value = res.data || null
    filterField.value = result.value?.columns?.[0] || ''
    filterValue.value = ''
  } catch { result.value = null }
  finally { executing.value = false }
}

async function save() {
  const res = await request.post('/datawarehouse/strategy', {
    id: form.id || undefined, dbType: form.dbType, sqlType: form.sqlType,
    strategyName: form.strategyName, strategyDesc: form.strategyDesc,
    sqlText: form.sqlText, paramText: form.params, status: 1
  })
  if (res.data) form.id = res.data
  ElMessage.success('已保存')
  await loadStrategies()
}

async function remove(s) {
  await ElMessageBox.confirm(`删除策略「${s.strategyName}」？`, '提示', { type: 'warning' })
  await request.delete(`/datawarehouse/strategy/${s.id}`)
  if (form.id === s.id) resetForm()
  await loadStrategies()
}

onMounted(loadStrategies)
</script>

<style scoped>
.dw-page { display: flex; gap: 14px; align-items: stretch; height: 100%; }
.side { width: 250px; flex: 0 0 250px; height: 100%; display: flex; flex-direction: column; overflow: hidden; }
.side :deep(.el-card__body) { flex: 1; min-height: 0; overflow-y: auto; }
.side-head { display: flex; justify-content: space-between; align-items: center; }
.strategy-item { padding: 9px 8px; border-radius: var(--wb-radius-lg); cursor: pointer; }
.strategy-item:hover { background: var(--wb-surface-sunken); }
.strategy-item.active { background: var(--wb-brand-soft); }
.strategy-name { font-size: 13px; font-weight: 600; color: var(--wb-ink); margin-bottom: 6px; }
.strategy-meta { display: flex; align-items: center; gap: 6px; }
.del { margin-left: auto; padding: 0; }
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 14px; overflow-y: auto; }
.form-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.form-row.bottom { margin-top: 10px; }
.spacer { flex: 1; }
.sql-input { margin-top: 10px; font-family: Consolas, Monaco, monospace; font-size: 13px; }
.result-head { display: flex; align-items: center; gap: 10px; margin-bottom: 10px; }
</style>
