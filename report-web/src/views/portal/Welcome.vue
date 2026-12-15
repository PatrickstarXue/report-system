<template>
  <div class="welcome wb-enter">
    <header class="top">
      <div class="top-main">
        <div class="eyebrow">工作台 · {{ dateText }}</div>
        <h1>{{ greeting }}，{{ userInfo.realName || '用户' }}</h1>
        <p class="sub">本期需处理 {{ stats[2].value }} 项待办，共 {{ stats[0].value }} 个模块可用</p>
      </div>
      <div class="metrics">
        <button v-for="s in stats" :key="s.label" class="metric" :class="{ 'metric-link': !!s.path }"
          @click="s.path && go(s.path)">
          <span class="metric-num wb-num">{{ loading ? '—' : s.value }}</span>
          <span class="metric-label">{{ s.label }}</span>
        </button>
      </div>
    </header>

    <div v-if="error" class="wb-error" style="margin-top:var(--wb-s5)">{{ error }}</div>

    <div class="grid">
      <section class="panel">
        <div class="wb-head">
          <span class="wb-title">我的待办</span>
          <el-button link @click="go('/workflow/task?tab=todo')">查看全部</el-button>
        </div>
        <div v-if="loading" class="skeleton-list">
          <div v-for="i in 4" :key="i" class="wb-skeleton sk-row"></div>
        </div>
        <template v-else>
          <button v-for="t in todos" :key="t.id" class="todo-row" @click="openTodo(t)">
            <span class="todo-mark"></span>
            <span class="todo-main">
              <span class="todo-name">{{ t.modelName || t.instanceTitle || '报送事项' }}</span>
              <span class="todo-meta">
                <span v-if="t.period" class="wb-num">{{ t.period }}</span>
                <span v-if="t.orgName">{{ t.orgName }}</span>
                <span v-if="moduleNameOf(t.moduleId)">{{ moduleNameOf(t.moduleId) }}</span>
              </span>
            </span>
            <el-tag size="small" type="warning" effect="plain">{{ t.nodeName || '待处理' }}</el-tag>
            <el-icon class="row-arrow"><ArrowRight /></el-icon>
          </button>
          <div v-if="!todos.length" class="wb-empty">暂无待办，进入待办事项查看全部任务</div>
        </template>
      </section>

      <section class="panel">
        <div class="wb-head">
          <span class="wb-title">快捷进入</span>
          <span class="wb-label">按报送模块</span>
        </div>
        <div v-if="loading" class="skeleton-list">
          <div v-for="i in 5" :key="i" class="wb-skeleton sk-row"></div>
        </div>
        <template v-else>
          <button v-for="m in modules" :key="m.id" class="module-row" @click="goModule(m.id)">
            <el-icon class="module-icon"><component :is="iconOf(m.icon)" /></el-icon>
            <span class="module-name">{{ m.name }}</span>
            <span v-if="m.cycleLabel" class="cycle">{{ m.cycleLabel }}</span>
          </button>
          <div v-if="!modules.length" class="wb-empty">暂无可用模块</div>
        </template>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '../../utils/request'
import { loadTodoCounts, loadPendingTodos } from '../../utils/todo'

const router = useRouter()
const modules = ref([])
const loading = ref(true)
const error = ref('')
const userInfo = computed(() => {
  try { return JSON.parse(sessionStorage.getItem('userInfo') || '{}') } catch { return {} }
})
const greeting = computed(() => {
  const h = new Date().getHours()
  return h < 6 ? '夜深了' : h < 11 ? '早上好' : h < 14 ? '中午好' : h < 18 ? '下午好' : '晚上好'
})
const dateText = computed(() => {
  const d = new Date()
  const week = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'][d.getDay()]
  return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 ${week}`
})
const stats = ref([
  { label: '可用模块', value: 0 },
  { label: '报表模型', value: 0 },
  { label: '我的待办', value: 0, path: '/workflow/task?tab=todo' }
])
const todos = ref([])

const iconMap = {
  compass: 'Compass', setting: 'Setting', system: 'Setting', files: 'Files',
  document: 'Document', edit: 'Edit', bell: 'Bell', 'circle-check': 'CircleCheck',
  refresh: 'Refresh', search: 'Search', warning: 'Warning', 'data-line': 'DataLine',
  grid: 'Grid', 'office-building': 'OfficeBuilding', user: 'User',
  'user-settings': 'UserSettings', lock: 'Lock', collection: 'Collection'
}
const iconOf = name => iconMap[name] || 'Grid'

function goModule(id) {
  if (!id) return
  sessionStorage.setItem('activeModuleId', id)
  router.push('/module/home?moduleId=' + id)
}
function go(path) { router.push(path) }
function moduleNameOf(id) { return modules.value.find(m => m.id === id)?.name || '' }
function openTodo(t) {
  if (t.moduleId) sessionStorage.setItem('activeModuleId', t.moduleId)
  go('/workflow/task?tab=todo' + (t.moduleId ? '&moduleId=' + t.moduleId : ''))
}

async function load() {
  loading.value = true
  try {
    const [menuRes, modelRes, todoPage, todoCounts] = await Promise.all([
      request.get('/portal/map'),
      request.get('/system/model-permission/my-models'),
      loadPendingTodos({ status: 'PENDING', pageNum: 1, pageSize: 6 }),
      loadTodoCounts()
    ])
    const list = []
    for (const cat of (menuRes.data?.categories || [])) {
      if (cat.code === 'SYSTEM') continue
      for (const item of (cat.children || [])) {
        if (item.allowed === false || !item.moduleId) continue
        list.push({ id: item.moduleId, moduleId: item.moduleId, name: item.name, icon: item.icon, cycleLabel: item.cycleLabel })
      }
    }
    modules.value = list
    stats.value[0].value = list.length
    stats.value[1].value = (modelRes.data || []).length
    stats.value[2].value = todoCounts.total || 0
    todos.value = todoPage.records || []
  } catch (e) {
    modules.value = []
    todos.value = []
    error.value = e?.message || '数据加载失败'
  } finally { loading.value = false }
}
onMounted(load)
</script>

<style scoped>
.welcome { min-height: 100%; padding: var(--wb-s8) var(--wb-s8) var(--wb-s10); background: transparent; }
.top { display: flex; align-items: flex-end; justify-content: space-between; gap: var(--wb-s8); padding: 0 0 var(--wb-s6); border-bottom: 1px solid var(--wb-line-strong); }
.top-main { min-width: 0; }
.eyebrow { font-size: 12px; letter-spacing: .08em; color: var(--wb-ink-3); }
.top h1 { margin: var(--wb-s2) 0 var(--wb-s1); font-size: 26px; font-weight: 600; letter-spacing: -.02em; color: var(--wb-ink); }
.sub { margin: 0; font-size: 13px; color: var(--wb-ink-2); }
.metrics { display: flex; flex: none; }
.metric { min-width: 108px; padding: 0 var(--wb-s6); display: flex; flex-direction: column; align-items: flex-start; gap: 2px; background: none; border: 0; border-left: 1px solid var(--wb-line); text-align: left; }
.metric:first-child { border-left: 0; }
.metric-link { cursor: pointer; }
.metric-link:hover .metric-num { color: var(--wb-brand); }
.metric-num { font-size: 26px; font-weight: 600; color: var(--wb-ink); line-height: 1.1; }
.metric-label { font-size: 12px; color: var(--wb-ink-3); }

.grid { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr); gap: var(--wb-s5); margin-top: var(--wb-s6); align-items: start; }
.panel { background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: var(--wb-radius-lg); padding: var(--wb-s5); }
.skeleton-list { display: flex; flex-direction: column; gap: var(--wb-s3); padding-top: var(--wb-s4); }
.sk-row { height: 46px; }

.todo-row { width: 100%; display: flex; align-items: center; gap: var(--wb-s3); padding: var(--wb-s3) var(--wb-s2); background: none; border: 0; border-bottom: 1px solid var(--wb-line); text-align: left; }
.todo-row:last-child { border-bottom: 0; }
.todo-row:hover { background: var(--wb-brand-soft); }
.todo-mark { width: 3px; height: 30px; flex: none; background: var(--wb-brand); border-radius: 2px; }
.todo-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.todo-name { font-size: 13px; font-weight: 500; color: var(--wb-ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.todo-meta { display: flex; gap: var(--wb-s3); font-size: 12px; color: var(--wb-ink-3); }
.row-arrow { color: var(--wb-ink-4); font-size: 14px; }

.module-row { width: 100%; display: flex; align-items: center; gap: var(--wb-s3); padding: 10px var(--wb-s2); background: none; border: 0; border-bottom: 1px solid var(--wb-line); text-align: left; }
.module-row:last-child { border-bottom: 0; }
.module-row:hover { background: var(--wb-brand-soft); }
.module-icon { color: var(--wb-brand); font-size: 16px; }
.module-name { flex: 1; font-size: 13px; color: var(--wb-ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cycle { font-size: 12px; color: var(--wb-ink-3); }

@media (max-width: 1000px) {
  .welcome { padding: var(--wb-s5) var(--wb-s4); }
  .top { flex-direction: column; align-items: stretch; }
  .metrics { border-top: 1px solid var(--wb-line); padding-top: var(--wb-s4); }
  .metric:first-child { padding-left: 0; border-left: 0; }
  .grid { grid-template-columns: 1fr; }
}
</style>
