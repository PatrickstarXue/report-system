<template>
  <div>
    <el-row :gutter="12" style="margin-bottom:12px">
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num danger">{{ stats.open || 0 }}</span>
          <span class="stat-label">待处理预警</span>
        </div></el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num danger">{{ stats.high || 0 }}</span>
          <span class="stat-label">高危未关闭</span>
        </div></el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num">{{ stats.total || 0 }}</span>
          <span class="stat-label">累计预警</span>
        </div></el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never"><div class="stat">
          <span class="stat-num">{{ lastScanText }}</span>
          <span class="stat-label">最近扫描</span>
        </div></el-card>
      </el-col>
    </el-row>

    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-size:16px;font-weight:600">预警监控</span>
          <div>
            <el-button size="small" @click="openRules">指标配置</el-button>
            <el-button size="small" type="primary" :loading="scanning" @click="doScan">执行扫描</el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" :model="query" size="small">
        <el-form-item label="指标">
          <el-select v-model="query.indicator" clearable placeholder="全部" style="width:140px" @change="load(1)">
            <el-option v-for="o in indicators" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-select v-model="query.alertLevel" clearable placeholder="全部" style="width:110px" @change="load(1)">
            <el-option label="高" value="HIGH" />
            <el-option label="中" value="MEDIUM" />
            <el-option label="低" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width:120px" @change="load(1)">
            <el-option label="待处理" value="OPEN" />
            <el-option label="已确认" value="ACK" />
            <el-option label="已忽略" value="IGNORED" />
            <el-option label="已关闭" value="CLOSED" />
          </el-select>
        </el-form-item>
        <el-form-item label="期次">
          <el-date-picker v-model="query.period" type="date" value-format="YYYYMMDD"
            placeholder="全部期次" clearable style="width:150px" @change="load(1)" />
        </el-form-item>
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="标题/模块/内容" clearable style="width:170px"
            @keyup.enter="load(1)" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load(1)">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>

      <div v-if="selection.length" style="margin-bottom:8px">
        <el-button size="small" @click="batchHandle('ACK')">批量确认</el-button>
        <el-button size="small" @click="batchHandle('IGNORED')">批量忽略</el-button>
        <el-button size="small" type="primary" @click="batchHandle('CLOSED')">批量关闭</el-button>
        <span class="sel-tip">已选 {{ selection.length }} 条</span>
      </div>

      <el-table :data="list" border stripe size="small" v-loading="loading"
        @selection-change="v => selection = v">
        <el-table-column type="selection" width="44" />
        <el-table-column label="级别" width="70" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="levelTag(row.alertLevel)">{{ levelLabel(row.alertLevel) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="indicatorName" label="指标" width="120">
          <template #default="{ row }">{{ indLabel(row.indicator) }}</template>
        </el-table-column>
        <el-table-column prop="alertTitle" label="预警内容" min-width="280" show-overflow-tooltip />
        <el-table-column label="指标值/阈值" width="110" align="center">
          <template #default="{ row }">{{ row.metricValue ?? '—' }} / {{ row.threshold ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="period" label="期次" width="105" align="center">
          <template #default="{ row }">{{ row.period || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="产生时间" width="160" align="center" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="detail(row)">详情</el-button>
            <el-button v-if="row.status !== 'CLOSED'" link type="primary" @click="handle(row)">处理</el-button>
            <el-button v-if="row.status === 'CLOSED'" link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination style="margin-top:12px;justify-content:flex-end" background
        layout="total,sizes,prev,pager,next" :total="total" :page-sizes="[10,20,50,100]"
        v-model:current-page="query.pageNum" v-model:page-size="query.pageSize"
        @size-change="load(1)" @current-change="load()" />
    </el-card>

    <!-- 详情 -->
    <el-drawer v-model="detailVisible" title="预警详情" size="480px">
      <el-descriptions v-if="cur" :column="1" border size="small">
        <el-descriptions-item label="预警编号">{{ cur.alertNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="指标">{{ indLabel(cur.indicator) }}</el-descriptions-item>
        <el-descriptions-item label="级别">
          <el-tag size="small" :type="levelTag(cur.alertLevel)">{{ levelLabel(cur.alertLevel) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="标题">{{ cur.alertTitle }}</el-descriptions-item>
        <el-descriptions-item label="内容">{{ cur.alertContent || '—' }}</el-descriptions-item>
        <el-descriptions-item label="模块">{{ cur.moduleName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="期次">{{ cur.period || '—' }}</el-descriptions-item>
        <el-descriptions-item label="指标值/阈值">{{ cur.metricValue ?? '—' }} / {{ cur.threshold ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="statusTag(cur.status)">{{ statusLabel(cur.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="产生时间">{{ cur.createTime }}</el-descriptions-item>
        <el-descriptions-item label="处理人">{{ cur.handleBy || '—' }}</el-descriptions-item>
        <el-descriptions-item label="处理时间">{{ cur.handleTime || '—' }}</el-descriptions-item>
        <el-descriptions-item label="处理说明">{{ cur.handleRemark || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>

    <!-- 处理 -->
    <el-dialog v-model="handleVisible" title="处理预警" width="440px">
      <el-form label-width="80px" size="small">
        <el-form-item label="处理动作">
          <el-radio-group v-model="handleForm.status">
            <el-radio label="ACK">确认知悉</el-radio>
            <el-radio label="IGNORED">忽略</el-radio>
            <el-radio label="CLOSED">关闭</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="处理说明">
          <el-input v-model="handleForm.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button size="small" @click="handleVisible = false">取消</el-button>
        <el-button size="small" type="primary" @click="doHandle">确定</el-button>
      </template>
    </el-dialog>

    <!-- 指标配置 -->
    <el-dialog v-model="rulesVisible" title="预警指标配置" width="820px">
      <el-table :data="rules" border size="small">
        <el-table-column prop="indicatorName" label="指标" width="120" />
        <el-table-column prop="metricDesc" label="判定口径" min-width="240" show-overflow-tooltip />
        <el-table-column label="阈值" width="120" align="center">
          <template #default="{ row }">
            <el-input-number v-model="row.threshold" :controls="false" size="small" style="width:80px" />
          </template>
        </el-table-column>
        <el-table-column label="级别" width="110" align="center">
          <template #default="{ row }">
            <el-select v-model="row.alertLevel" size="small" style="width:88px">
              <el-option label="高" value="HIGH" />
              <el-option label="中" value="MEDIUM" />
              <el-option label="低" value="LOW" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="启用" width="80" align="center">
          <template #default="{ row }">
            <el-switch v-model="row.enabled" :active-value="1" :inactive-value="0" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="saveRule(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../../utils/request'

const route = useRoute()

const list = ref([])
const total = ref(0)
const loading = ref(false)
const scanning = ref(false)
const selection = ref([])
const stats = ref({})
const indicators = ref([])
const rules = ref([])
const lastScanTime = ref('')

const query = reactive({
  indicator: '', alertLevel: '', status: '', period: '', keyword: '',
  pageNum: 1, pageSize: 10
})

const detailVisible = ref(false)
const cur = ref(null)
const handleVisible = ref(false)
const handleForm = reactive({ id: '', status: 'ACK', remark: '' })
const rulesVisible = ref(false)

const lastScanText = computed(() => {
  if (!lastScanTime.value) return '—'
  return String(lastScanTime.value).slice(11, 16)
})

function levelLabel(v) {
  return { HIGH: '高', MEDIUM: '中', LOW: '低' }[v] || (v || '—')
}
function levelTag(v) {
  return { HIGH: 'danger', MEDIUM: 'warning', LOW: 'info' }[v] || 'info'
}
function statusLabel(v) {
  return { OPEN: '待处理', ACK: '已确认', IGNORED: '已忽略', CLOSED: '已关闭' }[v] || (v || '—')
}
function statusTag(v) {
  return { OPEN: 'danger', ACK: 'warning', IGNORED: 'info', CLOSED: 'success' }[v] || 'info'
}
function indLabel(v) {
  const o = indicators.value.find(x => x.value === v)
  return o ? o.label : (v || '—')
}

async function load(page) {
  if (page) query.pageNum = page
  loading.value = true
  try {
    const res = await request.post('/monitor/alert/page', query)
    list.value = res.data.records || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await request.get('/monitor/alert/statistics')
  stats.value = res.data || {}
}

function reset() {
  query.indicator = ''
  query.alertLevel = ''
  query.status = ''
  query.period = ''
  query.keyword = ''
  load(1)
}

function detail(row) {
  cur.value = row
  detailVisible.value = true
}

function handle(row) {
  handleForm.id = row.id
  handleForm.status = row.status === 'OPEN' ? 'ACK' : 'CLOSED'
  handleForm.remark = ''
  handleVisible.value = true
}

async function doHandle() {
  await request.post(`/monitor/alert/${handleForm.id}/handle`, null, {
    params: { status: handleForm.status, remark: handleForm.remark || undefined }
  })
  ElMessage.success('处理成功')
  handleVisible.value = false
  load()
  loadStats()
}

async function batchHandle(status) {
  const label = { ACK: '确认', IGNORED: '忽略', CLOSED: '关闭' }[status]
  await ElMessageBox.confirm(`确定批量${label}选中的 ${selection.value.length} 条预警？`, '提示',
    { type: 'warning' })
  await request.post('/monitor/alert/batch-handle', {
    ids: selection.value.map(x => x.id),
    status,
    remark: `批量${label}`
  })
  ElMessage.success('处理成功')
  load()
  loadStats()
}

async function remove(row) {
  await ElMessageBox.confirm('确定删除该预警记录？', '提示', { type: 'warning' })
  await request.post(`/monitor/alert/${row.id}/delete`)
  ElMessage.success('已删除')
  load()
  loadStats()
}

async function doScan() {
  scanning.value = true
  try {
    const res = await request.post('/monitor/alert/scan')
    const d = res.data || {}
    const hit = (d.details || []).filter(x => (x.hit || 0) > 0)
      .map(x => `${x.indicatorName} ${x.hit}`).join('，')
    ElMessage.success(hit
      ? `扫描完成，新增 ${d.totalCreated} 条；命中：${hit}`
      : `扫描完成，未发现异常`)
    lastScanTime.value = d.scanTime || ''
    load(1)
    loadStats()
  } finally {
    scanning.value = false
  }
}

async function openRules() {
  const res = await request.get('/monitor/alert/rules')
  rules.value = res.data || []
  rulesVisible.value = true
}

async function saveRule(row) {
  await request.post('/monitor/alert/rules/save', {
    id: row.id,
    threshold: String(row.threshold ?? ''),
    alertLevel: row.alertLevel,
    enabled: row.enabled
  })
  ElMessage.success('已保存')
}

async function loadIndicators() {
  const res = await request.get('/monitor/alert/indicator-options')
  indicators.value = res.data || []
}

/** 从站内消息跳转：/monitor/alert?alertId=xxx 自动打开该预警详情 */
async function openFromQuery(id) {
  if (!id) return
  try {
    const res = await request.get(`/monitor/alert/${id}`)
    if (res.data) detail(res.data)
  } catch { /* 预警可能已删除，停留在列表 */ }
}
watch(() => route.query.alertId, id => { if (id) openFromQuery(id) })

onMounted(async () => {
  await loadIndicators()
  load()
  loadStats()
  if (route.query.alertId) openFromQuery(route.query.alertId)
})
</script>

<style scoped>
.stat { display:flex; flex-direction:column; gap:4px; }
.stat-num { font-size:22px; font-weight:600; line-height:1.2; }
.stat-num.danger { color: var(--el-color-danger); }
.stat-label { font-size:12px; color: var(--el-text-color-secondary); }
.sel-tip { margin-left:8px; font-size:12px; color: var(--el-text-color-secondary); }
</style>
