<template>
  <div class="cockpit wb-enter">
    <header class="masthead">
      <div class="masthead-main">
        <div class="eyebrow">{{ regulatorLabel || '报送模块' }} · {{ cycleLabel }}</div>
        <h1>{{ moduleInfo.moduleName || '驾驶舱' }}</h1>
        <p>{{ moduleInfo.moduleCode || '—' }} · 截止日 {{ deadline }} 日</p>
      </div>
      <div class="period">
        <span class="period-label">当期报送期次</span>
        <span class="period-value wb-num">{{ period || '—' }}</span>
      </div>
    </header>

    <div v-if="error" class="wb-error" style="margin-top:var(--wb-s4)">{{ error }}</div>

    <div class="metrics">
      <div class="metric"><span class="metric-num wb-num">{{ todoCount }}</span><span class="wb-label">待办</span></div>
      <div class="metric"><span class="metric-num wb-num">{{ doneCount }}</span><span class="wb-label">已办</span></div>
      <div class="metric"><span class="metric-num wb-num">{{ uncheckedCount }}</span><span class="wb-label">未校验</span></div>
      <div class="metric"><span class="metric-num wb-num">{{ generatedCount }}</span><span class="wb-label">当期已生成</span></div>
      <div class="metric"><span class="metric-num wb-num">{{ reportCount }}</span><span class="wb-label">报表总数</span></div>
      <div class="metric wide">
        <span class="metric-num wb-num">{{ doneRate }}%</span>
        <span class="wb-label">办结率</span>
        <span class="progress"><i :style="{ width: doneRate + '%' }"></i></span>
      </div>
    </div>

    <div class="grid">
      <section class="panel">
        <div class="wb-head">
          <span class="wb-title">报送日历</span>
          <div class="month-nav">
            <el-button link @click="shiftMonth(-1)"><el-icon><ArrowLeft /></el-icon></el-button>
            <span class="wb-num">{{ calYear }} / {{ String(calMonthNum).padStart(2, '0') }}</span>
            <el-button link @click="shiftMonth(1)"><el-icon><ArrowRight /></el-icon></el-button>
          </div>
        </div>
        <div class="calendar">
          <div class="week-head"><span v-for="w in weeks" :key="w">{{ w }}</span></div>
          <div class="day-grid">
            <div v-for="(cell, i) in calendarCells" :key="i" class="day-cell" :class="cellClass(cell)">
              <template v-if="cell">
                <span class="wb-num">{{ cell.day }}</span>
                <span v-if="isDeadline(cell)" class="day-mark deadline"></span>
                <span v-if="isPeriodDay(cell)" class="day-mark period"></span>
              </template>
            </div>
          </div>
          <div class="legend">
            <span><i class="legend-dot today"></i>今天</span>
            <span><i class="legend-dot deadline"></i>截止日</span>
            <span><i class="legend-dot period"></i>报送期次</span>
          </div>
        </div>
      </section>

      <section class="panel">
        <div class="wb-head">
          <span class="wb-title">待办任务</span>
          <el-button link @click="go('/workflow/task?moduleId=' + moduleId + '&tab=todo')">查看全部</el-button>
        </div>
        <div v-if="loading" class="skeleton-list">
          <div v-for="i in 4" :key="i" class="wb-skeleton sk-row"></div>
        </div>
        <template v-else>
          <button v-for="t in recentTodos" :key="t.id" class="list-row"
            @click="go('/workflow/task/data?modelId=' + (t.modelId || '') + '&period=' + (t.period || '') + '&instanceId=' + (t.instanceId || '') + '&taskId=' + (t.id || '') + '&name=' + encodeURIComponent(t.modelName || '') + '&moduleId=' + moduleId + '&tab=todo')">
            <span class="row-main">
              <span class="row-name">{{ t.modelName || t.nodeName || '报送事项' }}</span>
              <span class="row-meta wb-num">{{ t.period || '' }}</span>
            </span>
            <el-tag size="small" type="warning" effect="plain">{{ t.nodeName || '待处理' }}</el-tag>
          </button>
          <div v-if="!recentTodos.length" class="wb-empty">当期无待办</div>
        </template>
      </section>

      <section class="panel">
        <div class="wb-head">
          <span class="wb-title">校验与差错</span>
          <el-button link @click="go('/module/validate?moduleId=' + moduleId)">查看详情</el-button>
        </div>
        <div class="ratio">
          <span class="ratio-value wb-num">{{ passRate }}%</span>
          <span class="wb-label">校验通过率</span>
          <span class="ratio-track"><i :style="{ width: passRate + '%' }"></i></span>
          <span class="ratio-counts wb-num">{{ passCount }} / {{ failCount }} / {{ uncheckedCount }}</span>
        </div>
        <div class="sub-title">不通过规则</div>
        <div v-for="r in topFailed" :key="r.ruleCode" class="bar-row">
          <span class="bar-name" :title="r.ruleName">{{ r.ruleName }}</span>
          <span class="bar-track"><i :style="{ width: barWidth(r.errorCount) }"></i></span>
          <span class="bar-value wb-num">{{ r.errorCount }}</span>
        </div>
        <div v-if="!topFailed.length" class="wb-empty">当期无异常</div>
      </section>

      <section class="panel">
        <div class="wb-head">
          <span class="wb-title">我的关注</span>
          <el-dropdown @command="addWatch">
            <el-button link>添加<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-for="o in watchOptions" :key="o.key" :command="o" :disabled="watches.some(w => w.key === o.key)">{{ o.label }}</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
        <div class="watch-grid">
          <button v-for="w in watches" :key="w.key" class="watch-item" @click="watchGo(w)">
            <span class="watch-label">{{ w.label }}</span>
            <span class="watch-value wb-num">{{ watchValue(w) }}</span>
            <el-icon class="watch-remove" @click.stop="removeWatch(w)"><Close /></el-icon>
          </button>
          <div v-if="!watches.length" class="wb-empty">点击添加关注项</div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import request from '../../utils/request'

const route = useRoute(), router = useRouter()
const moduleId = ref(route.query.moduleId || sessionStorage.getItem('activeModuleId') || '')
const moduleInfo = ref({})
const moduleConfig = ref({})
const period = ref('')
const todoCount = ref(0), doneCount = ref(0)
const recentTodos = ref([])
const passCount = ref(0), failCount = ref(0), uncheckedCount = ref(0)
const topFailed = ref([])
const generatedCount = ref(0)
const reportCount = ref(0)
const loading = ref(true)
const error = ref('')
const calMonth = ref(new Date())

const weeks = ['一', '二', '三', '四', '五', '六', '日']
const cycleLabel = computed(() => ({ DAILY: '日报', MONTHLY: '月报', QUARTERLY: '季报', YEARLY: '年报' }[moduleInfo.value.reportCycle] || '月报'))
const regulatorLabel = computed(() => ({ NFRA: '国家金融监督管理总局', PBOC: '中国人民银行', SAFE: '国家外汇管理局' }[moduleInfo.value.regulator] || ''))
const deadline = computed(() => {
  const raw = String(moduleConfig.value.deadline || '')
  const n = parseInt(raw.match(/\d+/)?.[0] || '')
  return n >= 1 && n <= 31 ? n : 15
})
const doneRate = computed(() => {
  const total = todoCount.value + doneCount.value
  return total ? Math.round(doneCount.value * 100 / total) : 0
})
const passRate = computed(() => {
  const total = passCount.value + failCount.value
  return total ? Math.round(passCount.value * 100 / total) : 0
})
const calYear = computed(() => calMonth.value.getFullYear())
const calMonthNum = computed(() => calMonth.value.getMonth() + 1)
const calendarCells = computed(() => {
  const y = calYear.value, m = calMonth.value.getMonth()
  const offset = (new Date(y, m, 1).getDay() + 6) % 7
  const days = new Date(y, m + 1, 0).getDate()
  const cells = []
  for (let i = 0; i < offset; i++) cells.push(null)
  for (let d = 1; d <= days; d++) cells.push({ day: d, date: new Date(y, m, d) })
  return cells
})

const watchOptions = [
  { key: 'todo', label: '我的待办', type: 'metric' },
  { key: 'done', label: '已办事项', type: 'metric' },
  { key: 'failed', label: '校验不通过', type: 'metric' },
  { key: 'generated', label: '当期已生成', type: 'metric' },
  { key: 'reports', label: '报表总数', type: 'metric' },
  { key: 'shortcut-generate', label: '快捷入口·报表生成', type: 'shortcut', path: '/module/generate' },
  { key: 'shortcut-query', label: '快捷入口·报表查询', type: 'shortcut', path: '/module/query' },
  { key: 'shortcut-validate', label: '快捷入口·校验结果', type: 'shortcut', path: '/module/validate' }
]
const watches = ref([])
const storageKey = computed(() => 'cockpit_watch_' + moduleId.value)

function saveWatches() { sessionStorage.setItem(storageKey.value, JSON.stringify(watches.value)) }
function loadWatches() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(storageKey.value) || '[]')
    watches.value = Array.isArray(saved) && saved.length ? saved : watchOptions.slice(0, 3)
  } catch { watches.value = watchOptions.slice(0, 3) }
}
function addWatch(o) { if (!watches.value.some(w => w.key === o.key)) { watches.value.push({ ...o }); saveWatches() } }
function removeWatch(w) { watches.value = watches.value.filter(x => x.key !== w.key); saveWatches() }
function watchValue(w) {
  return ({ todo: todoCount.value, done: doneCount.value, failed: failCount.value, generated: generatedCount.value, reports: reportCount.value })[w.key] ?? '—'
}
function watchGo(w) {
  if (w.type === 'shortcut') go(w.path + '?moduleId=' + moduleId.value)
  else if (w.key === 'todo' || w.key === 'done') go('/workflow/task?moduleId=' + moduleId.value + '&tab=' + w.key)
  else if (w.key === 'failed') go('/module/validate?moduleId=' + moduleId.value)
}

function go(path) { router.push(path) }
function shiftMonth(n) { calMonth.value = new Date(calMonth.value.getFullYear(), calMonth.value.getMonth() + n, 1) }
function sameDay(a, b) { return a && b && a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate() }
function isToday(cell) { return sameDay(cell?.date, new Date()) }
function isDeadline(cell) { return cell && cell.date.getDate() === deadline.value }
function isPeriodDay(cell) {
  if (!cell || !period.value || period.value.length !== 8) return false
  const p = new Date(+period.value.slice(0, 4), +period.value.slice(4, 6) - 1, +period.value.slice(6, 8))
  return sameDay(cell.date, p)
}
function cellClass(cell) {
  if (!cell) return 'blank'
  const cls = []
  if (isToday(cell)) cls.push('today')
  if (isDeadline(cell)) cls.push('deadline')
  if (isPeriodDay(cell)) cls.push('period')
  return cls.join(' ')
}
function barWidth(n) {
  const max = Math.max(1, ...topFailed.value.map(r => r.errorCount))
  return Math.round(n * 100 / max) + '%'
}
function calcPeriod(cycle) {
  const now = new Date(), y = now.getFullYear(), m = now.getMonth() + 1
  const ymd = d => '' + d.getFullYear() + String(d.getMonth() + 1).padStart(2, '0') + String(d.getDate()).padStart(2, '0')
  if (cycle === 'DAILY') return ymd(new Date(y, m - 1, now.getDate() - 1))
  if (cycle === 'QUARTERLY') {
    const q = Math.ceil(m / 3), endMonth = q === 1 ? 12 : (q - 1) * 3, yy = q === 1 ? y - 1 : y
    return ymd(new Date(yy, endMonth, 0))
  }
  if (cycle === 'YEARLY') return ymd(new Date(y - 1, 11, 31))
  return ymd(new Date(y, m - 1, 0))
}

async function load() {
  if (!moduleId.value) return
  loading.value = true
  error.value = ''
  try {
    const [wbRes, configRes, modelRes] = await Promise.all([
      request.get('/portal/module/id/' + moduleId.value + '/workbench'),
      request.get('/meta/module/page', { params: { pageNum: 1, pageSize: 200 } }),
      request.get('/meta/model/list', { params: { parentField: 'moduleId', parentValue: moduleId.value } })
    ])
    moduleInfo.value = wbRes.data || {}
    moduleConfig.value = (configRes.data?.records || []).find(m => m.id === moduleId.value) || {}
    reportCount.value = (modelRes.data || []).length
    period.value = calcPeriod(moduleInfo.value.reportCycle)
  } catch (e) { error.value = e?.message || '模块信息加载失败' }

  try {
    const pr = await request.get('/validation/periods', { params: { moduleId: moduleId.value } })
    const periods = (pr.data || []).filter(Boolean).sort()
    if (periods.length) period.value = periods[periods.length - 1]
  } catch { error.value = error.value || '期次列表加载失败，已按报送周期推算' }

  const p = { moduleId: moduleId.value, pageNum: 1, pageSize: 1 }
  const p6 = { moduleId: moduleId.value, pageNum: 1, pageSize: 6 }
  try {
    const [todoRes, doneRes, recentRes] = await Promise.all([
      request.get('/workflow/task/page', { params: { ...p, status: 'PENDING' } }),
      request.get('/workflow/task/page', { params: p }),
      request.get('/workflow/task/page', { params: { ...p6, status: 'PENDING' } })
    ])
    todoCount.value = todoRes.data?.total || 0
    doneCount.value = doneRes.data?.total || 0
    recentTodos.value = recentRes.data?.records || []
  } catch { error.value = error.value || '待办统计加载失败' }

  if (period.value) {
    try {
      const [valRes, genRes] = await Promise.all([
        request.post('/validation/result/page', { moduleId: moduleId.value, period: period.value, pageNum: 1, pageSize: 500 }),
        request.get('/report/generate/list', { params: { moduleId: moduleId.value, period: period.value } })
      ])
      const rows = valRes.data?.records || []
      passCount.value = rows.filter(r => r.validationStatus === 'PASSED').length
      failCount.value = rows.filter(r => r.validationStatus === 'FAILED').length
      uncheckedCount.value = rows.filter(r => r.validationStatus === 'NOT_CHECKED').length
      topFailed.value = rows.filter(r => r.validationStatus === 'FAILED' && r.errorCount > 0)
        .sort((a, b) => b.errorCount - a.errorCount).slice(0, 4)
      generatedCount.value = (genRes.data || []).filter(g => g.status === 'COMPLETED').length
    } catch { error.value = error.value || '校验概览加载失败' }
  }
  loading.value = false
}

watch(() => route.query.moduleId, v => { if (v && v !== moduleId.value) { moduleId.value = v; loadWatches(); load() } })
onMounted(() => { loadWatches(); load() })
</script>

<style scoped>
.cockpit { padding: var(--wb-s6) var(--wb-s6) var(--wb-s8); background: transparent; min-height: 100%; }
.masthead { display: flex; align-items: flex-end; justify-content: space-between; gap: var(--wb-s6); padding: var(--wb-s5) var(--wb-s6); background: var(--wb-surface); border: 1px solid var(--wb-line); border-left: 3px solid var(--wb-brand); border-radius: var(--wb-radius-lg); }
.eyebrow { font-size: 12px; color: var(--wb-ink-3); letter-spacing: .04em; }
.masthead h1 { margin: var(--wb-s2) 0 var(--wb-s1); font-size: 24px; font-weight: 600; letter-spacing: -.02em; }
.masthead p { margin: 0; font-size: 12px; color: var(--wb-ink-3); }
.period { display: flex; flex-direction: column; align-items: flex-end; gap: var(--wb-s1); flex: none; }
.period-label { font-size: 12px; color: var(--wb-ink-3); }
.period-value { font-size: 28px; font-weight: 600; line-height: 1; color: var(--wb-brand); }

.metrics { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)) minmax(140px, 1.2fr); margin-top: var(--wb-s4); background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: var(--wb-radius-lg); }
.metric { padding: var(--wb-s4) var(--wb-s5); border-right: 1px solid var(--wb-line); display: flex; flex-direction: column; gap: var(--wb-s1); }
.metric:last-child { border-right: 0; }
.metric-num { font-size: 22px; font-weight: 600; line-height: 1; color: var(--wb-ink); }
.progress { display: block; width: 100%; height: 3px; margin-top: var(--wb-s2); background: var(--wb-bg-soft); }
.progress i { display: block; height: 100%; background: var(--wb-brand); }

.grid { display: grid; grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr); gap: var(--wb-s4); margin-top: var(--wb-s4); align-items: start; }
.panel { background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: var(--wb-radius-lg); padding: var(--wb-s5); min-width: 0; }
.skeleton-list { display: flex; flex-direction: column; gap: var(--wb-s3); margin-top: var(--wb-s4); }
.sk-row { height: 38px; }

.month-nav { display: flex; align-items: center; gap: var(--wb-s1); font-size: 13px; color: var(--wb-ink-2); }
.week-head, .day-grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; }
.week-head span { text-align: center; font-size: 12px; color: var(--wb-ink-3); padding-bottom: var(--wb-s2); }
.day-cell { position: relative; height: 38px; display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--wb-ink-2); background: var(--wb-surface-sunken); border-radius: var(--wb-radius); }
.day-cell.blank { background: transparent; }
.day-cell.today { outline: 1px solid var(--wb-brand); color: var(--wb-brand); font-weight: 600; }
.day-cell.deadline { color: var(--wb-danger); font-weight: 600; }
.day-mark { position: absolute; bottom: 4px; width: 4px; height: 4px; border-radius: 50%; }
.day-mark.deadline { background: var(--wb-danger); }
.day-mark.period { background: var(--wb-success); right: 8px; }
.legend { display: flex; gap: var(--wb-s5); margin-top: var(--wb-s3); font-size: 12px; color: var(--wb-ink-3); }
.legend-dot { display: inline-block; width: 6px; height: 6px; border-radius: 50%; margin-right: var(--wb-s1); }
.legend-dot.today { background: var(--wb-brand); }
.legend-dot.deadline { background: var(--wb-danger); }
.legend-dot.period { background: var(--wb-success); }

.list-row { width: 100%; display: flex; align-items: center; justify-content: space-between; gap: var(--wb-s3); padding: var(--wb-s3) var(--wb-s2); border: 0; border-bottom: 1px solid var(--wb-line); background: none; text-align: left; }
.list-row:last-child { border-bottom: 0; }
.list-row:hover { background: var(--wb-brand-soft); }
.row-main { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.row-name { font-size: 13px; color: var(--wb-ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.row-meta { font-size: 11px; color: var(--wb-ink-3); }

.ratio { display: flex; align-items: center; gap: var(--wb-s3); margin: var(--wb-s4) 0; }
.ratio-value { font-size: 26px; font-weight: 600; color: var(--wb-brand); }
.ratio-track { flex: 1; height: 4px; background: var(--wb-bg-soft); }
.ratio-track i { display: block; height: 100%; background: var(--wb-success); }
.ratio-counts { font-size: 12px; color: var(--wb-ink-3); }
.sub-title { font-size: 12px; color: var(--wb-ink-3); margin-bottom: var(--wb-s2); }
.bar-row { display: flex; align-items: center; gap: var(--wb-s2); margin-bottom: var(--wb-s2); }
.bar-name { width: 130px; flex: none; font-size: 12px; color: var(--wb-ink-2); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bar-track { flex: 1; height: 6px; background: var(--wb-bg-soft); }
.bar-track i { display: block; height: 100%; background: var(--wb-danger); }
.bar-value { width: 26px; text-align: right; font-size: 12px; color: var(--wb-danger); }

.watch-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: var(--wb-s2); }
.watch-item { position: relative; display: flex; flex-direction: column; gap: var(--wb-s2); padding: var(--wb-s4); border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: var(--wb-surface); text-align: left; }
.watch-item:hover { border-color: var(--wb-brand-line); background: var(--wb-brand-soft); }
.watch-label { font-size: 12px; color: var(--wb-ink-3); }
.watch-value { font-size: 22px; font-weight: 600; color: var(--wb-ink); }
.watch-remove { position: absolute; top: var(--wb-s2); right: var(--wb-s2); color: var(--wb-ink-4); font-size: 13px; }
.watch-remove:hover { color: var(--wb-danger); }

@media (max-width: 1100px) {
  .cockpit { padding: var(--wb-s4); }
  .masthead { flex-direction: column; align-items: flex-start; }
  .period { align-items: flex-start; }
  .metrics { grid-template-columns: repeat(2, 1fr); }
  .metric { border-bottom: 1px solid var(--wb-line); }
  .grid { grid-template-columns: 1fr; }
}
</style>
