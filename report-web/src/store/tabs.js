import { reactive } from 'vue'

const STORAGE_KEY = 'report-tabs'
const HOME_KEY = '/welcome'

const state = reactive({
  tabs: [],
  activeKey: HOME_KEY
})

/** query 排序后生成稳定 key，避免顺序不同产生重复窗口 */
export function routeKey(route) {
  const path = route.path || '/'
  const q = route.query || {}
  const parts = Object.keys(q)
    .filter(k => q[k] !== undefined && q[k] !== null && q[k] !== '')
    .sort()
    .map(k => k + '=' + q[k])
  return parts.length ? path + '?' + parts.join('&') : path
}

function titleFor(route) {
  if (route.path === HOME_KEY) return '首页'
  if (route.path === '/workflow/task') return route.query.tab === 'done' ? '已办事项' : '待办事项'
  return route.meta?.title || route.path.split('/').filter(Boolean).pop() || '页面'
}

function persist() {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify({
      tabs: state.tabs.map(t => ({ key: t.key, title: t.title, closable: t.closable })),
      activeKey: state.activeKey
    }))
  } catch { /* ignore */ }
}

export function restoreTabs(validPaths) {
  try {
    const raw = JSON.parse(sessionStorage.getItem(STORAGE_KEY) || 'null')
    if (!raw || !Array.isArray(raw.tabs)) return
    const valid = new Set(validPaths || [])
    state.tabs = raw.tabs
      .filter(t => t && t.key && valid.has(String(t.key).split('?')[0]))
      .map(t => ({ key: t.key, title: t.title || '页面', closable: t.closable !== false }))
    if (!state.tabs.some(t => t.key === HOME_KEY)) {
      state.tabs.unshift({ key: HOME_KEY, title: '首页', closable: false })
    }
    state.activeKey = state.tabs.some(t => t.key === raw.activeKey) ? raw.activeKey : HOME_KEY
  } catch { /* ignore */ }
}

export function ensureTab(route) {
  const key = routeKey(route)
  if (!state.tabs.some(t => t.key === key)) {
    state.tabs.push({
      key,
      title: titleFor(route),
      closable: key !== HOME_KEY
    })
  }
  state.activeKey = key
  persist()
}

/** 关闭指定窗口，返回应跳转到的 key（调用方负责 router.push） */
function doClose(key) {
  const idx = state.tabs.findIndex(t => t.key === key)
  if (idx < 0) return null
  if (!state.tabs[idx].closable) return null
  state.tabs.splice(idx, 1)
  if (state.activeKey === key) {
    const next = state.tabs[Math.min(idx, state.tabs.length - 1)]
    state.activeKey = next ? next.key : HOME_KEY
  }
  persist()
  return state.activeKey
}

export function closeTab(key) { return doClose(key) }

export function closeCurrent() { return doClose(state.activeKey) }

export function closeOthers(key) {
  state.tabs = state.tabs.filter(t => !t.closable || t.key === key)
  state.activeKey = key
  persist()
  return key
}

export function closeAll() {
  state.tabs = state.tabs.filter(t => !t.closable)
  state.activeKey = HOME_KEY
  persist()
  return HOME_KEY
}

export function clearTabs() {
  state.tabs = []
  state.activeKey = HOME_KEY
  try { sessionStorage.removeItem(STORAGE_KEY) } catch { /* ignore */ }
}

export function useTabs() {
  return state
}
