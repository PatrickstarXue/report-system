<template>
  <div>
    <el-card>
      <template #header>
        <div class="card-header">
          <span>报表生成</span>
          <el-tag v-if="moduleName" type="primary" size="small">{{ moduleName }}</el-tag>
        </div>
      </template>

      <el-form :inline="true" :model="form" label-width="70px">
        <el-form-item label="报送模块">
          <el-input :value="moduleName || '未选择模块'" disabled style="width:220px" />
        </el-form-item>
        <el-form-item label="报送周期">
          <el-tag size="small" type="info">{{ cycleLabel }}</el-tag>
        </el-form-item>
        <el-form-item label="期数">
          <el-date-picker v-model="form.period" type="date" value-format="YYYYMMDD"
            placeholder="选择日期" style="width:180px" :disabled-date="disabledDate" @change="onDateChange" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loadingList" @click="load">查询</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar">
        <el-button type="primary" :loading="running" :disabled="!selected.length" @click="generate(false)">
          生成选中报表
        </el-button>
        <el-button :loading="running" :disabled="!items.length" @click="generate(true)">全选生成</el-button>
      </div>

      <div class="table-wrap">
        <el-table ref="tableRef" :data="items" v-loading="loadingList"
          @selection-change="onSelectionChange" style="width:100%">
        <el-table-column type="selection" width="46" />
        <el-table-column prop="modelName" label="报表名称" min-width="180" />
        <el-table-column prop="modelCode" label="模型编码" min-width="150" />
        <el-table-column prop="tableName" label="业务表" min-width="190" />
        <el-table-column prop="procName" label="存储过程" min-width="190" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="tagType(row.status)" size="small">{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="待办" width="86">
          <template #default="{ row }">
            <el-tag v-if="row.todoHandled" type="danger" size="small">已办</el-tag>
            <el-tag v-else-if="row.todoPending" type="warning" size="small">待办</el-tag>
            <el-tag v-else type="info" size="small">无</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="rowCount" label="行数" width="72" align="right" />
        <el-table-column label="最近执行时间" min-width="150">
          <template #default="{ row }">{{ formatTime(row.startTime) }}</template>
        </el-table-column>
        <el-table-column label="结果" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">{{ row.message || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="primary" :loading="runningId === row.modelId" @click="generateOne(row)">生成</el-button>
          </template>
        </el-table-column>
      </el-table>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'
import { notifyTodoChanged } from '../../utils/todoBus'

const route = useRoute()
const moduleId = route.query.moduleId || sessionStorage.getItem('activeModuleId') || ''
const moduleName = ref('')
const cycle = ref('MONTHLY')
const form = reactive({ period: '' })
const items = ref([])
const selected = ref([])
const loadingList = ref(false)
const running = ref(false)
const runningId = ref('')
const tableRef = ref()

const isAdmin = computed(() => {
  try {
    const u = JSON.parse(sessionStorage.getItem('userInfo') || '{}')
    return Array.isArray(u.roles) && u.roles.includes('SUPER_ADMIN')
  } catch { return false }
})
const cycleLabel = computed(() => ({
  DAILY: '日报', MONTHLY: '月报', QUARTERLY: '季报', YEARLY: '年报'
}[cycle.value] || '月报'))
function pad(n) { return String(n).padStart(2, '0') }
function monthEnd(yyyymm) {
  const y = Number(yyyymm.slice(0, 4)), m = Number(yyyymm.slice(4, 6))
  return `${yyyymm}${pad(new Date(y, m, 0).getDate())}`
}
function todayStr() {
  const d = new Date()
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}`
}
function currentMonth() {
  const d = new Date()
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}`
}
function defaultPeriod(c) {
  if (c === 'DAILY') return todayStr()
  const d = new Date(), y = d.getFullYear()
  if (c === 'YEARLY') return `${y}1231`
  if (c === 'QUARTERLY') {
    const em = (Math.floor(d.getMonth() / 3) + 1) * 3
    return `${y}${pad(em)}${pad(new Date(y, em, 0).getDate())}`
  }
  return monthEnd(currentMonth())
}
function periodOfDate(date) {
  return `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}`
}
function cycleEndPeriod(value) {
  const p = String(value || '')
  if (p.length !== 8) return p
  const y = Number(p.slice(0, 4)), m = Number(p.slice(4, 6))
  if (cycle.value === 'YEARLY') return `${y}1231`
  if (cycle.value === 'QUARTERLY') {
    const em = Math.ceil(m / 3) * 3
    return `${y}${pad(em)}${pad(new Date(y, em, 0).getDate())}`
  }
  if (cycle.value === 'DAILY') return p
  return monthEnd(`${y}${pad(m)}`)
}
function cycleEndLabel() {
  return { DAILY: '', MONTHLY: '月末', QUARTERLY: '季末', YEARLY: '年末' }[cycle.value] || '月末'
}
function disabledDate(date) {
  if (isAdmin.value || cycle.value === 'DAILY') return false
  const p = periodOfDate(date)
  return p !== cycleEndPeriod(p)
}
function onDateChange(value) {
  if (!value) return
  if (!isAdmin.value && cycle.value !== 'DAILY') {
    const allowed = cycleEndPeriod(value)
    if (value !== allowed) {
      form.period = allowed
      ElMessage.warning(`普通用户仅可选择${cycleEndLabel()}，已自动调整为 ${allowed}`)
    }
  }
}
function applyCycle(value) {
  const previous = cycle.value
  cycle.value = value || 'MONTHLY'
  const needReset = previous !== cycle.value || !form.period
    || (!isAdmin.value && cycle.value !== 'DAILY' && form.period !== cycleEndPeriod(form.period))
  if (needReset) form.period = defaultPeriod(cycle.value)
}

async function load() {
  if (!moduleId) { ElMessage.warning('请先从总地图选择报送模块'); return }
  loadingList.value = true
  try {
    const m = await request.get(`/portal/module/id/${moduleId}/workbench`)
    moduleName.value = m.data?.moduleName || ''
    applyCycle(m.data?.reportCycle)
    if (!form.period) { ElMessage.warning('请选择期数'); return }
    const res = await request.get('/report/generate/list', { params: { moduleId, period: form.period } })
    items.value = res.data || []
    selected.value = []
  } finally {
    loadingList.value = false
  }
}

function onSelectionChange(rows) { selected.value = rows }

async function generate(all) {
  const targets = all ? items.value : selected.value
  await prepareAndRun(targets)
}

async function generateOne(row) {
  await prepareAndRun([row])
}

/** 当期已有数据时先确认覆盖，再询问是否生成数据报送待办，最后调用批量接口 */
async function prepareAndRun(targets) {
  if (!targets.length) { ElMessage.warning('请先选择报表'); return }
  const existing = targets.filter(x => x.hasData || x.status === 'COMPLETED')
  let confirm = false
  if (existing.length) {
    try {
      await ElMessageBox.confirm(
        `期数 ${form.period} 有 ${existing.length} 张报表已有数据，继续将覆盖。`,
        '确认重新生成',
        { type: 'warning', confirmButtonText: '继续生成', cancelButtonText: '取消' }
      )
      confirm = true
    } catch { return }
  }

  let createTodo = false
  try {
    await ElMessageBox.confirm(
      '是否生成数据报送待办？',
      '是否生成数据报送待办？',
      {
        type: 'question', distinguishCancelAndClose: true,
        confirmButtonText: '是，生成数据报送待办', cancelButtonText: '否，仅生成报表'
      }
    )
    createTodo = true
  } catch (action) {
    if (action === 'close') return
    createTodo = false
  }
  await run(targets.map(x => x.modelId), confirm, createTodo)
}

async function run(modelIds, confirm, createTodo) {
  running.value = true
  try {
    const res = await request.post('/report/generate/run', {
      moduleId, period: form.period, modelIds, confirm, createTodo
    })
    const results = res.data || []
    const ok = results.filter(x => x.status === 'COMPLETED').length
    const fail = results.filter(x => x.status === 'FAILED').length
    const todos = results.reduce((n, x) => n + (x.todoCount || 0), 0)
    const todoTip = todos ? `，生成数据报送待办 ${todos} 条` : ''
    if (fail) ElMessage.warning(`生成完成：成功 ${ok} 张，失败 ${fail} 张${todoTip}`)
    else ElMessage.success(`生成完成：成功 ${ok} 张${todoTip}`)
    notifyTodoChanged()
    await load()
  } catch (e) {
    // 后端兜底：未带确认标记时返回 1007，二次确认后重试一次
    if (e && e.code === 1007 && !confirm) {
      try {
        await ElMessageBox.confirm(e.message || '当期已有数据，是否覆盖？', '确认重新生成', { type: 'warning' })
        await run(modelIds, true, createTodo)
      } catch { /* 用户取消 */ }
    }
  } finally {
    running.value = false
  }
}

function tagType(status) {
  return { NOT_RUN: 'info', RUNNING: 'warning', COMPLETED: 'success', FAILED: 'danger' }[status] || 'info'
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

onMounted(load)
</script>

<style scoped>
.card-header { display: flex; align-items: center; gap: 12px; font-size: 16px; font-weight: 600; }
.toolbar { display: flex; align-items: center; gap: 10px; margin: 4px 0 14px; }
/* 横向滚动隔离：表格列较宽时容器内滚动，固定列才能正确贴合右边界 */
.table-wrap { overflow-x: auto; }
</style>
