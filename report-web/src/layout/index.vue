<template>
  <el-container class="layout">
    <el-aside v-if="route.path !== '/welcome'" :width="collapsed ? '64px' : '220px'" class="aside" :class="{ 'is-collapsed': collapsed }">
      <div class="logo" title="返回首页" @click="$router.push('/welcome')">
        <span class="logo-mark">报</span>
        <span class="logo-text">报送系统</span>
      </div>

      <button class="module-card" type="button" :title="collapsed ? '打开总地图（当前模块：' + activeModuleName + '）' : '打开总地图'" @click="openMap">
        <span class="module-card-text">
          <span class="module-card-label">当前模块</span>
          <span class="module-card-name">{{ activeModuleName }}</span>
        </span>
        <el-icon class="module-card-icon"><Grid /></el-icon>
      </button>

      <div class="menu-wrap" @click.capture="onMenuClickCapture">
      <!-- 收缩态：仅显示图标，悬停向右弹出子菜单浮层 -->
      <nav v-if="collapsed" class="rail" aria-label="功能导航">
        <template v-for="item in railItems" :key="item.key">
          <el-popover
            v-if="item.hasChildren"
            :visible="flyoutVisibleOf(item.key)"
            placement="right-start"
            trigger="hover"
            :width="236"
            :offset="12"
            :show-after="90"
            :hide-after="160"
            popper-class="side-flyout-popper"
            @update:visible="v => onFlyoutUpdate(item.key, v)"
            @show="onFlyoutShow(item.key)"
          >
            <template #reference>
              <button class="rail-item" type="button" :class="{ active: isFuncActive(item.func) }"
                :aria-label="item.func.name" @click="onRailClick(item.func)">
                <el-icon><component :is="iconFor(item.func)" /></el-icon>
                <span v-if="badgeOf(item.func)" class="rail-badge">{{ badgeOf(item.func) }}</span>
              </button>
            </template>
            <div class="flyout" @mouseleave="unlockFlyout">
              <div class="flyout-head">
                <el-icon><component :is="iconFor(item.func)" /></el-icon>
                <span>{{ item.func.name }}</span>
              </div>
              <div class="flyout-body">
                <template v-for="child in item.func.children" :key="child.id || child.path">
                  <div v-if="child.children && child.children.length" class="flyout-group">
                    <div class="flyout-group-title">{{ child.name }}</div>
                    <button v-for="sub in child.children" :key="sub.id || sub.path" type="button"
                      class="flyout-item" :class="{ active: isExactActive(sub.path) }"
                      @click="flyoutGo(sub.path, item.key)">
                      <el-icon><component :is="iconFor(sub)" /></el-icon>
                      <span class="flyout-label" :title="sub.name">{{ sub.name }}</span>
                      <span v-if="badgeOf(sub)" class="flyout-badge">{{ badgeOf(sub) }}</span>
                    </button>
                  </div>
                  <button v-else type="button" class="flyout-item" :class="{ active: isExactActive(child.path) }"
                    @click="flyoutGo(child.path, item.key)">
                    <el-icon><component :is="iconFor(child)" /></el-icon>
                    <span class="flyout-label" :title="child.name">{{ child.name }}</span>
                    <span v-if="badgeOf(child)" class="flyout-badge">{{ badgeOf(child) }}</span>
                  </button>
                </template>
              </div>
            </div>
          </el-popover>
          <el-tooltip v-else :content="item.func.name" placement="right" :show-after="200" :hide-after="0">
            <button class="rail-item" type="button" :class="{ active: isFuncActive(item.func) }"
              :aria-label="item.func.name" @click="onRailClick(item.func)">
              <el-icon><component :is="iconFor(item.func)" /></el-icon>
              <span v-if="badgeOf(item.func)" class="rail-badge">{{ badgeOf(item.func) }}</span>
            </button>
          </el-tooltip>
        </template>
      </nav>
      <el-menu v-else ref="menuRef" :default-active="route.fullPath" router background-color="var(--wb-side-bg)" text-color="var(--wb-side-text)" active-text-color="var(--wb-side-text-strong)">
        <template v-for="func in activeFunctions" :key="func.id || func.code || func.path">
          <el-sub-menu v-if="func.children && func.children.length" :index="'group-' + func.code" :data-menu-index="'group-' + func.code">
            <template #title>
              <el-icon :title="collapsed ? func.name : undefined"><component :is="iconFor(func)" /></el-icon>
              <span>{{ func.name }}</span>
              <span v-if="badgeOf(func)" class="menu-badge">{{ badgeOf(func) }}</span>
            </template>
            <template v-for="child in func.children" :key="child.id || child.path">
              <el-sub-menu v-if="child.children && child.children.length" :index="'sub-' + child.code">
                <template #title>
                  <el-icon><component :is="iconFor(child)" /></el-icon>
                  <span>{{ child.name }}</span>
                </template>
                <el-menu-item v-for="sub in child.children" :key="sub.id || sub.path" :index="sub.path">
                  <el-icon><component :is="iconFor(sub)" /></el-icon>
                  <span>{{ sub.name }}</span>
                </el-menu-item>
              </el-sub-menu>
              <el-menu-item v-else :index="child.path">
                <el-icon><component :is="iconFor(child)" /></el-icon>
                <span>{{ child.name }}</span>
                <span v-if="badgeOf(child)" class="menu-badge">{{ badgeOf(child) }}</span>
              </el-menu-item>
            </template>
          </el-sub-menu>
          <el-menu-item v-else :index="func.path" :data-menu-index="func.path" :title="collapsed ? func.name : undefined">
            <el-icon :title="collapsed ? func.name : undefined"><component :is="iconFor(func)" /></el-icon>
            <span>{{ func.name }}</span>
            <span v-if="badgeOf(func)" class="menu-badge">{{ badgeOf(func) }}</span>
          </el-menu-item>
        </template>
        <div v-if="!activeFunctions.length" class="empty-func">当前模块暂无可用功能</div>
      </el-menu>
      </div>

      <div class="aside-foot">
        <button class="collapse-btn" type="button" :title="collapsed ? '展开菜单' : '收起菜单'" :aria-label="collapsed ? '展开菜单' : '收起菜单'" :aria-expanded="!collapsed" @click="toggleCollapsed">
          <el-icon><component :is="collapsed ? 'Expand' : 'Fold'" /></el-icon>
          <span v-if="!collapsed">收起菜单</span>
        </button>
      </div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <div v-if="route.path === '/welcome'" class="logo-inline" @click="$router.push('/welcome')">报送系统</div>
          <el-button link type="primary" @click="openMap">总地图</el-button>
          <span v-if="route.path !== '/welcome'" class="divider">/</span>
          <div v-if="route.path !== '/welcome'" class="breadcrumb">{{ activeModuleName }}{{ pageTitle ? ' · ' + pageTitle : '' }}</div>
        </div>
        <div class="user">
          <button class="bell-trigger" type="button" title="AI 助手" @click="aiOpen = true">
            <el-icon><ChatDotRound /></el-icon>
          </button>
          <el-popover placement="bottom-end" :width="340" trigger="click" popper-class="theme-popover" @show="loadMessages">
            <template #reference>
              <button class="bell-trigger" type="button" title="消息中心">
                <el-icon><Bell /></el-icon>
                <span v-if="msgUnread > 0" class="bell-badge">{{ msgUnread > 99 ? '99+' : msgUnread }}</span>
              </button>
            </template>
            <div class="msg-panel">
              <div class="msg-panel-head">
                <span>消息</span>
                <button class="msg-more" type="button" @click="goMessage">查看全部</button>
              </div>
              <div v-if="!recentMessages.length" class="msg-empty">暂无消息</div>
              <button v-for="m in recentMessages" :key="m.id" type="button" class="msg-item" @click="openMessage(m)">
                <span class="msg-item-title">{{ m.title }}</span>
                <span class="msg-item-time">{{ fmtTime(m.createTime) }}</span>
              </button>
            </div>
          </el-popover>
          <el-popover placement="bottom-end" :width="268" trigger="click" popper-class="theme-popover">
            <template #reference>
              <button class="theme-trigger" type="button" title="切换界面风格">
                <el-icon><Brush /></el-icon>
                <span>{{ themeLabel }}</span>
                <el-icon class="theme-caret"><ArrowDown /></el-icon>
              </button>
            </template>
            <div class="theme-panel">
              <div class="theme-panel-label">界面风格</div>
              <button v-for="item in THEMES" :key="item.value" type="button" class="theme-card"
                :class="{ active: item.value === theme }" @click="switchTheme(item.value)">
                <span class="theme-card-main">
                  <span class="theme-card-label">{{ item.label }}</span>
                  <span class="theme-card-desc">{{ item.desc }}</span>
                </span>
                <el-icon v-if="item.value === theme" class="theme-card-check"><Check /></el-icon>
              </button>
              <template v-if="themeSupportsTone(theme)">
                <div class="theme-panel-label theme-panel-label-sub">外观</div>
                <div class="tone-switch">
                  <button v-for="item in TONES" :key="item.value" type="button" class="tone-item"
                    :class="{ active: item.value === tone }" @click="switchTone(item.value)">
                    <el-icon><component :is="TONE_ICON[item.value]" /></el-icon>
                    <span>{{ item.label }}</span>
                  </button>
                </div>
                <div class="theme-panel-row">
                  <span class="theme-panel-row-label">降低透明度</span>
                  <el-switch v-model="reduceTransparency" size="small" @change="switchReduceTransparency" />
                </div>
              </template>
            </div>
          </el-popover>
          <span>{{ userInfo.realName || '管理员' }}</span>
          <el-button type="text" @click="logout">退出</el-button>
        </div>
      </el-header>
      <el-main ref="mainRef" class="main" :class="{ 'map-expanded': mapOpen, 'home-main': route.path === '/welcome', 'with-tabs': route.path !== '/welcome' }">
        <TabsView v-if="route.path !== '/welcome'" />
        <router-view v-slot="{ Component }">
          <keep-alive :max="20">
            <component :is="Component" :key="routeKey(route)" />
          </keep-alive>
        </router-view>
        <transition name="map-expand">
          <div v-if="mapOpen" class="map-expand" :style="mapExpandStyle" @click.self="mapOpen = false">
            <div class="map-panel">
              <div class="map-panel-head">
                <span>报送系统总地图</span>
                <el-button link type="primary" @click="mapOpen = false">收起</el-button>
              </div>
              <div class="map-panel-body" v-loading="mapLoading">
                <div v-for="category in mapCategories" :key="category.code" class="map-category">
                  <div class="map-category-title">{{ category.name }}</div>
                  <div class="map-items">
                    <button v-for="item in category.children || []" :key="item.id" class="map-item"
                      :class="{ disabled: !moduleAllowed(item) }" :disabled="!moduleAllowed(item)"
                      @click="chooseModule(item)">
                      <span>{{ item.name }}</span>
                      <span v-if="item.cycleLabel" class="map-cycle">{{ item.cycleLabel }}</span>
                    </button>
                  </div>
                </div>
                <el-empty v-if="!mapCategories.length && !mapLoading" description="暂无模块" :image-size="60" />
              </div>
            </div>
          </div>
        </transition>
      </el-main>
    </el-container>
    <AiAssistant v-model="aiOpen" />
  </el-container>
</template>

<script setup>
import { computed, reactive, ref, nextTick, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox, ElMessage } from 'element-plus'
import request from '../utils/request'
import AiAssistant from '../components/AiAssistant.vue'
import TabsView from '../components/TabsView.vue'
import { onTodoChanged } from '../utils/todoBus'
import { ensureTab, restoreTabs, clearTabs, routeKey } from '../store/tabs'
import { THEMES, TONES, applyTheme, applyTone, currentTheme, selectedTone, themeSupportsTone, applyReduceTransparency, readReduceTransparency } from '../utils/theme'

const route = useRoute()
const router = useRouter()
const menus = ref([])
const activeModuleId = ref(sessionStorage.getItem('activeModuleId') || '')
const userInfo = computed(() => {
  try { return JSON.parse(sessionStorage.getItem('userInfo') || '{}') } catch { return {} }
})

const theme = ref(currentTheme())
const tone = ref(selectedTone())
const themeLabel = computed(() => THEMES.find(t => t.value === theme.value)?.label || '经典深蓝')
function switchTheme(value) {
  theme.value = applyTheme(value)
  tone.value = selectedTone()
  ElMessage.success({ message: `已切换为「${themeLabel.value}」风格`, duration: 1200 })
}
const TONE_ICON = { auto: 'Monitor', light: 'Sunny', dark: 'Moon' }
const TONE_LABEL = { auto: '跟随系统', light: '浅色', dark: '深色' }
function switchTone(value) {
  tone.value = applyTone(value)
  ElMessage.success({ message: `外观：${TONE_LABEL[value] || value}`, duration: 1200 })
}
const reduceTransparency = ref(readReduceTransparency())
function switchReduceTransparency(value) {
  reduceTransparency.value = applyReduceTransparency(value)
  ElMessage.success({ message: value ? '已降低透明度' : '已恢复玻璃通透', duration: 1200 })
}

const mapOpen = ref(false)
const mainRef = ref(null)
const mapExpandStyle = ref({})
function syncMapRect() {
  const el = mainRef.value?.$el || mainRef.value
  if (!el || !el.getBoundingClientRect) return
  const r = el.getBoundingClientRect()
  mapExpandStyle.value = {
    top: r.top + 'px',
    left: r.left + 'px',
    right: (window.innerWidth - r.right) + 'px',
    bottom: (window.innerHeight - r.bottom) + 'px'
  }
}
function onMapResize() { if (mapOpen.value) syncMapRect() }
const mapLoading = ref(false)
const mapCategories = ref([])
const aiOpen = ref(false)

/** 侧栏收缩：仅保留图标，点击图标展开；偏好本地持久化 */
const SIDEBAR_COLLAPSED_KEY = 'report-sidebar-collapsed'
const collapsed = ref(readSidebarCollapsed())
const menuRef = ref(null)
function readSidebarCollapsed() {
  try { return localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === '1' } catch { return false }
}
function setCollapsed(value) {
  collapsed.value = value
  try { localStorage.setItem(SIDEBAR_COLLAPSED_KEY, value ? '1' : '0') } catch { /* 隐私模式忽略 */ }
}
function toggleCollapsed() { setCollapsed(!collapsed.value) }

/** 收缩态下点击图标：展开侧栏；点击分组则展开并展开该分组，点击叶子项则跳转对应页面 */
function onMenuClickCapture(e) {
  if (!collapsed.value) return
  const title = e.target.closest('.el-sub-menu__title')
  const item = e.target.closest('.el-menu-item')
  if (!title && !item) return
  e.preventDefault()
  e.stopPropagation()
  setCollapsed(false)
  if (title) {
    const index = title.parentElement?.getAttribute('data-menu-index')
    if (index) nextTick(() => menuRef.value?.open(index))
  } else if (item) {
    const index = item.getAttribute('data-menu-index')
    if (index && index !== route.fullPath) router.push(index)
  }
}

/** 待办角标：按当前模块统计，待办事项显示总数，数据处理父级汇总待办数 */
const taskCounts = ref({ total: 0, operate: 0, review: 0 })
function badgeOf(node) {
  const code = (node.code || '').split(':').pop()
  if (code === 'PROCESS_TODO') return taskCounts.value.total || 0
  if (code === 'PROCESS_DONE') return 0
  // 数据处理父级：汇总其下待办事项的待办数
  if (code === 'group-PROCESS') return taskCounts.value.total || 0
  return 0
}
async function loadTaskCounts() {
  const mid = activeModuleId.value && !['system','schedule','meta','monitor','menu-message-center','overview','ai'].includes(activeModuleId.value)
    ? activeModuleId.value : ''
  try {
    const res = await request.get('/workflow/task/counts', { params: mid ? { moduleId: mid } : {} })
    taskCounts.value = res.data || { total: 0, operate: 0, review: 0 }
  } catch { taskCounts.value = { total: 0, operate: 0, review: 0 } }
}

/** 消息中心：铃铛角标 + 最近消息 */
const msgUnread = ref(0)
const recentMessages = ref([])
const fmtTime = v => (v ? String(v).replace('T', ' ').slice(5, 16) : '')
async function loadUnread() {
  try { msgUnread.value = (await request.get('/message/unread-count')).data || 0 } catch { msgUnread.value = 0 }
}
async function loadMessages() {
  await loadUnread()
  try { recentMessages.value = ((await request.get('/message/page', { params: { pageNum: 1, pageSize: 6, msgType: 'SITE', unreadOnly: true } })).data?.records) || [] } catch { recentMessages.value = [] }
}
async function openMessage(m) {
  if (!m.readFlag) {
    try { await request.post(`/message/read/${m.id}`) } catch {}
  }
  await loadUnread()
  if (m.linkUrl) router.push(m.linkUrl)
  else router.push('/message?type=SITE')
}
function goMessage() { router.push('/message?type=SITE') }

const iconMap = {
  compass: 'Compass', setting: 'Setting', system: 'Setting', files: 'Files',
  document: 'Document', edit: 'Edit', bell: 'Bell', 'circle-check': 'CircleCheck',
  refresh: 'Refresh', search: 'Search', warning: 'Warning', 'data-line': 'DataLine',
  grid: 'Grid', 'office-building': 'OfficeBuilding', user: 'User',
  'user-settings': 'UserFilled', lock: 'Lock', collection: 'Collection',
  'magic-stick': 'MagicStick', 'data-analysis': 'DataAnalysis', monitor: 'Monitor'
}
/** 库里未配置图标时，按功能编码/路径兜底，保证每条菜单都有图标 */
const codeIcons = {
  'group-COLLECT': 'Download',
  'group-PROCESS': 'Operation',
  'group-QUERY': 'Search',
  'group-VALIDATE': 'CircleCheck',
  COLLECT_REPORT: 'DocumentAdd',
  COLLECT_DATA: 'EditPen',
  PROCESS_TODO: 'Bell',
  PROCESS_DONE: 'CircleCheck',
  PROCESS_REAPPLY: 'Refresh',
  QUERY_REPORT: 'Search',
  VALIDATE_RESULT: 'Warning',
  VALIDATE_RULE: 'SetUp',
  RECORD_COUNT_COMPARE: 'Sort',
  module: 'Grid',
  model: 'Document',
  field: 'Tickets',
  proc: 'Setting',
  datawarehouse: 'Files',
  job: 'Setting',
  plan: 'Bell',
  monitor: 'Monitor',
  org: 'OfficeBuilding',
  user: 'User',
  role: 'UserFilled',
  permission: 'Lock',
  dict: 'Collection',
  audit: 'Document'
}
const pathIcons = {
  '/report/initial': 'EditPen',
  '/report/record-compare': 'Sort',
  '/module/generate': 'DocumentAdd',
  '/module/validate': 'Warning',
  '/module/rule-manage': 'SetUp',
  '/module/reapply': 'Refresh',
  '/module/query': 'Search'
}
function iconFor(node) {
  if (!node) return 'Document'
  if (node.icon && iconMap[node.icon]) return iconMap[node.icon]
  const code = node.code || ''
  if (codeIcons[code]) return codeIcons[code]
  const tail = code.split(':').pop()
  if (codeIcons[tail]) return codeIcons[tail]
  const path = node.path || ''
  const hit = Object.keys(pathIcons).find(key => path.includes(key))
  return hit ? pathIcons[hit] : (node.icon || 'Document')
}

const activeModule = computed(() => menus.value.find(item => item.id === activeModuleId.value) || null)
const activeModuleName = computed(() => route.path === '/welcome' ? '首页' : (activeModule.value?.name || '首页'))
const activeFunctions = computed(() => activeModule.value?.children || [])

/** 收缩态图标导航 + 悬停子菜单浮层 */
const railItems = computed(() => activeFunctions.value.map((func, i) => ({
  key: func.id || func.code || func.path || ('func-' + i),
  func,
  hasChildren: !!(func.children && func.children.length)
})))
const flyoutVisible = reactive({})
const flyoutLocked = ref(false)
let unlockTimer = null
watch(railItems, items => {
  items.forEach(it => { if (typeof flyoutVisible[it.key] !== 'boolean') flyoutVisible[it.key] = false })
}, { immediate: true })
function flyoutVisibleOf(key) {
  return !flyoutLocked.value && !!flyoutVisible[key]
}
function onFlyoutUpdate(key, val) {
  if (flyoutLocked.value) return
  flyoutVisible[key] = val
}
function onFlyoutShow(key) {
  Object.keys(flyoutVisible).forEach(k => { if (k !== key) flyoutVisible[k] = false })
}
function unlockFlyout() {
  flyoutLocked.value = false
  if (unlockTimer) { clearTimeout(unlockTimer); unlockTimer = null }
}
function collectPaths(node) {
  const out = node.path ? [node.path] : []
  ;(node.children || []).forEach(c => out.push(...collectPaths(c)))
  return out
}
function isExactActive(path) {
  if (!path) return false
  if ((route.fullPath || '') === path) return true
  return !path.includes('?') && (route.path || '') === path
}
function isFuncActive(func) {
  return collectPaths(func).some(p => {
    if (!p) return false
    if (isExactActive(p)) return true
    const base = String(p).split('?')[0]
    const cur = route.path || ''
    return !!base && (cur === base || cur.startsWith(base + '/'))
  })
}
function flyoutGo(path, key) {
  flyoutLocked.value = true
  flyoutVisible[key] = false
  if (unlockTimer) clearTimeout(unlockTimer)
  unlockTimer = setTimeout(unlockFlyout, 800)
  if (path && !isExactActive(path)) router.push(path)
}
/** 收缩态点击图标：展开侧栏；分组展开并展开该分组，叶子项直接跳转 */
function onRailClick(func) {
  setCollapsed(false)
  if (func.children && func.children.length) {
    nextTick(() => menuRef.value?.open('group-' + func.code))
  } else if (func.path && !isExactActive(func.path)) {
    nextTick(() => router.push(func.path))
  }
}

/** 待办/已办共用同一路由，按 tab 参数区分标题 */
const pageTitle = computed(() => {
  if (route.path === '/welcome') return ''
  if (route.path === '/workflow/task') return route.query.tab === 'done' ? '已办事项' : '待办事项'
  return route.meta.title || ''
})

function persistActive(id) {
  activeModuleId.value = id
  sessionStorage.setItem('activeModuleId', id)
}

function detectModuleId() {
  const queryModuleId = route.query.moduleId
  if (queryModuleId && menus.value.some(item => item.id === queryModuleId)) {
    return queryModuleId
  }
  const path = route.path || ''
  if (path.startsWith('/message')) return 'menu-message-center'
  if (path.startsWith('/portal/overview') || path.startsWith('/system/dict')) return 'overview'
  if (path.startsWith('/ai')) return 'ai'
  if (path.startsWith('/system')) return 'system'
  if (path.startsWith('/meta')) return 'meta'
  if (path.startsWith('/schedule') || path.startsWith('/report/batch')) return 'schedule'
  if (path.startsWith('/monitor')) return 'monitor'
  if (menus.value.some(item => item.id === activeModuleId.value)) return activeModuleId.value
  return menus.value.length ? menus.value[0].id : ''
}

async function loadMenus() {
  try { menus.value = (await request.get('/portal/my-menu')).data || [] }
  catch { menus.value = [] }
  const detected = detectModuleId()
  if (detected) persistActive(detected)
}

function switchModule(id) {
  const target = menus.value.find(item => item.id === id)
  if (!target?.path) return
  persistActive(id)
  router.push(target.path)
}

async function openMap() {
  syncMapRect()
  mapOpen.value = true
  mapLoading.value = true
  try { mapCategories.value = (await request.get('/portal/map')).data?.categories || [] }
  catch { mapCategories.value = [] }
  finally { mapLoading.value = false }
}
function moduleAllowed(item) {
  if (item.allowed === false) return false
  return !item.moduleId || menus.value.some(m => m.id === item.moduleId)
}
function chooseModule(item) {
  if (!moduleAllowed(item)) return
  mapOpen.value = false
  if (menus.value.some(m => m.id === item.id)) switchModule(item.id)
  else if (item.path) router.push(item.path)
}
function onKeydown(e) { if (e.key === 'Escape') mapOpen.value = false }

async function logout() {
  try {
    await ElMessageBox.confirm('确认退出登录？', '提示', { type: 'warning' })
  } catch { return }
  try { await request.post('/auth/logout') } catch { /* ignore */ }
  sessionStorage.removeItem('token')
  sessionStorage.removeItem('userInfo')
  sessionStorage.removeItem('activeModuleId')
  clearTabs()
  router.push('/login')
}

watch(() => route.fullPath, () => {
  if (route.path !== '/welcome') ensureTab(route)
  const detected = detectModuleId()
  if (detected && detected !== activeModuleId.value) persistActive(detected)
})
watch(activeModuleId, () => loadTaskCounts())
let offTodoChanged = null
onMounted(() => {
  restoreTabs(router.getRoutes().map(r => r.path))
  if (route.path !== '/welcome') ensureTab(route)
  loadMenus()
  loadTaskCounts()
  loadUnread()
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('resize', onMapResize)
  offTodoChanged = onTodoChanged(() => { loadTaskCounts(); loadUnread() })
})
onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('resize', onMapResize)
  if (offTodoChanged) offTodoChanged()
  if (unlockTimer) clearTimeout(unlockTimer)
})
</script>

<style scoped>
.layout { height: 100%; }
.aside { display: flex; flex-direction: column; background: var(--wb-side-bg); border-right: 1px solid var(--wb-side-border); overflow: hidden; transition: width var(--wb-dur) var(--wb-ease); }
.menu-wrap { flex: 1; min-height: 0; display: flex; flex-direction: column; }
.aside :deep(.el-menu) { flex: 1; min-height: 0; overflow-y: auto; overflow-x: hidden; padding: 2px 8px 18px; border-right: none; }
.aside-foot { flex: none; padding: 8px 12px 12px; border-top: 1px solid var(--wb-side-border); }
.collapse-btn { width: 100%; height: 36px; display: flex; align-items: center; justify-content: center; gap: 8px; padding: 0 8px; border: 1px solid transparent; border-radius: var(--wb-radius); background: transparent; color: var(--wb-side-text); font-family: inherit; font-size: 13px; cursor: pointer; transition: background-color var(--wb-dur) var(--wb-ease), color var(--wb-dur) var(--wb-ease); }
.collapse-btn:hover { background: var(--wb-side-tint); color: var(--wb-side-text-strong); }
.collapse-btn:focus-visible { outline: 2px solid var(--wb-side-text-strong); outline-offset: 1px; }
.collapse-btn .el-icon { font-size: 15px; }
/* 收缩态：仅展示图标，点击图标即展开 */
.aside.is-collapsed .logo { padding: 0; justify-content: center; gap: 0; }
.aside.is-collapsed .logo-text,
.aside.is-collapsed .module-card-text { display: none; }
.aside.is-collapsed .module-card { width: 40px; height: 40px; margin: 2px auto 10px; padding: 0; justify-content: center; }
.aside.is-collapsed .module-card-icon { margin: 0; }
.aside.is-collapsed .aside-foot { padding: 8px 8px 12px; }
.aside.is-collapsed .collapse-btn { padding: 0; }
.aside.is-collapsed :deep(.el-menu) { padding: 2px 8px 12px; }
.aside.is-collapsed :deep(.el-menu-item),
.aside.is-collapsed :deep(.el-sub-menu__title) { padding: 0 !important; justify-content: center; position: relative; }
.aside.is-collapsed :deep(.el-icon) { margin-right: 0; }
.aside.is-collapsed :deep(.el-menu--inline) { display: none; }
.aside.is-collapsed :deep(.el-sub-menu__icon-arrow) { display: none; }
.aside.is-collapsed :deep(.el-menu-item > span:not(.menu-badge)),
.aside.is-collapsed :deep(.el-sub-menu__title > span:not(.menu-badge)) { display: none; }
.aside.is-collapsed :deep(.menu-badge) { position: absolute; top: 5px; left: calc(50% + 7px); min-width: 8px; width: 8px; height: 8px; padding: 0; margin: 0; overflow: hidden; border-radius: 50%; font-size: 0; line-height: 1; color: transparent; }
/* 收缩态：图标导航条 */
.rail { flex: 1; min-height: 0; display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 10px 0 12px; overflow-y: auto; overflow-x: hidden; scrollbar-width: none; }
.rail::-webkit-scrollbar { width: 0; }
.rail-item { position: relative; flex: none; width: 40px; height: 40px; display: grid; place-items: center; border: 1px solid transparent; border-radius: 10px; background: transparent; color: var(--wb-side-text); cursor: pointer; transition: background-color var(--wb-dur) var(--wb-ease), color var(--wb-dur) var(--wb-ease), transform var(--wb-dur) var(--wb-ease); }
.rail-item:hover { background: var(--wb-side-tint-strong); color: var(--wb-side-text-strong); }
.rail-item.active { background: var(--wb-side-tint-strong); color: var(--wb-side-text-strong); }
.rail-item.active::before { content: ''; position: absolute; left: -12px; top: 50%; width: 3px; height: 20px; border-radius: 0 3px 3px 0; background: var(--wb-side-text-strong); transform: translateY(-50%); }
.rail-item .el-icon { font-size: 17px; }
.rail-badge { position: absolute; top: 2px; right: 2px; min-width: 15px; height: 15px; padding: 0 3px; border-radius: 8px; background: #f56c6c; color: #fff; font-size: 10px; line-height: 15px; text-align: center; box-shadow: 0 0 0 1px var(--wb-side-bg); }
.logo { flex: none; height: 60px; display: flex; align-items: center; gap: 10px; padding: 0 18px; color: var(--wb-side-text-strong); cursor: pointer; }
.logo-mark { flex: none; width: 24px; height: 24px; display: grid; place-items: center; border-radius: var(--wb-radius); background: var(--wb-side-mark-bg); border: 1px solid var(--wb-side-mark-border); color: var(--wb-side-mark-ink, var(--wb-side-text-strong)); font-size: 13px; font-weight: 600; }
.logo-text { font-size: 16px; font-weight: 600; letter-spacing: .04em; }
.logo-inline { color: var(--wb-brand); font-size: 18px; font-weight: bold; letter-spacing: 1px; cursor: pointer; }
.module-card { flex: none; width: calc(100% - 24px); margin: 2px 12px 10px; padding: 10px 12px; display: flex; align-items: center; justify-content: space-between; gap: 8px; border: 1px solid transparent; border-radius: var(--wb-radius-lg); background: var(--wb-side-tint); color: var(--wb-side-text-strong); text-align: left; cursor: pointer; }
.module-card:hover { background: var(--wb-side-tint-strong); }
.module-card:focus-visible { outline: 2px solid var(--wb-side-text-strong); outline-offset: 2px; }
.module-card-text { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.module-card-label { font-size: 11px; line-height: 1; letter-spacing: .08em; color: var(--wb-side-text); }
.module-card-name { font-size: 14px; font-weight: 600; line-height: 1.25; text-align: center; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; word-break: break-all; }
.module-card-icon { flex: none; font-size: 14px; color: var(--wb-side-text); }
.aside :deep(.el-menu-item), .aside :deep(.el-sub-menu__title) { height: 40px; line-height: 40px; margin: 2px 0; border-radius: var(--wb-radius); }
.aside :deep(.el-menu-item:hover), .aside :deep(.el-sub-menu__title:hover) { background: var(--wb-side-tint); }
.aside :deep(.el-icon) { margin-right: 8px; font-size: 15px; }
.aside :deep(.el-sub-menu .el-menu-item) { height: 36px; line-height: 36px; font-size: 13px; }
.empty-func { color: var(--wb-side-text); font-size: 12px; text-align: center; padding: 24px 8px; }
.header { background: var(--wb-surface); border-bottom: 1px solid var(--wb-line); display: flex; align-items: center; justify-content: space-between; }
/* 玻璃主题下顶栏交给材质层（glass.css 的 .el-header 规则）绘制，这里只让位 */
:global([data-theme="glass"]) .header { background: transparent; box-shadow: none; }
.header-left { display: flex; align-items: center; gap: 8px; }
.divider { color: var(--wb-ink-4); }
.breadcrumb { font-size: 16px; font-weight: 600; color: var(--wb-ink); }
.user { display: flex; align-items: center; gap: 12px; color: var(--wb-ink-2); font-size: 14px; }
.theme-trigger { display: inline-flex; align-items: center; gap: 6px; height: 30px; padding: 0 10px; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: var(--wb-surface-sunken, var(--wb-surface)); color: var(--wb-ink-2); font-size: 13px; font-family: inherit; cursor: pointer; }
.theme-trigger:hover { border-color: var(--wb-line-strong); color: var(--wb-ink); background: var(--wb-bg-soft); }
.theme-trigger .el-icon { font-size: 14px; }
.theme-caret { color: var(--wb-ink-4); }
.theme-panel { display: flex; flex-direction: column; gap: 6px; }
.theme-panel-label { font-size: 11px; letter-spacing: .08em; color: var(--wb-ink-3); padding: 2px 2px 4px; }
.theme-panel-label-sub { padding-top: 10px; border-top: 1px solid var(--wb-line); margin-top: 4px; }
.theme-card { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 8px 10px; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: transparent; text-align: left; cursor: pointer; font-family: inherit; }
.theme-card:hover { border-color: var(--wb-line-strong); background: var(--wb-bg-soft); }
.theme-card.active { border-color: var(--wb-brand-line); background: var(--wb-brand-soft); }
.theme-card-main { display: flex; flex-direction: column; gap: 2px; }
.theme-card-label { font-size: 13px; color: var(--wb-ink); }
.theme-card.active .theme-card-label { font-weight: 600; }
.theme-card-desc { font-size: 11px; color: var(--wb-ink-3); }
.theme-card-check { color: var(--wb-brand); font-size: 14px; }
.tone-switch { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; }
.tone-item { display: inline-flex; align-items: center; justify-content: center; gap: 6px; height: 32px; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: transparent; color: var(--wb-ink-2); font-size: 12px; font-family: inherit; cursor: pointer; }
.tone-item:hover { border-color: var(--wb-line-strong); }
.tone-item.active { border-color: var(--wb-brand-line); background: var(--wb-brand-soft); color: var(--wb-ink); font-weight: 600; }
.theme-panel-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 8px 2px 0; }
.theme-panel-row-label { font-size: 12px; color: var(--wb-ink-2); }
.main { position: relative; background: var(--wb-bg); padding: 16px; overflow-y: auto; }
.main.home-main { padding: 0; }
.main.map-expanded { overflow: hidden; }

/* 总地图改为 fixed 并按 main 视口矩形定位，避免页面滚动时抽屉随之偏移 */
.map-expand { position: fixed; top: 60px; left: 220px; right: 0; bottom: 0; z-index: 20; background: var(--wb-scrim); display: flex; align-items: stretch; justify-content: flex-start; }
.map-panel { width: 80%; height: 100%; display: flex; flex-direction: column; overflow: hidden; border-right: 1px solid var(--wb-line); background: var(--wb-surface); }
.map-panel-head { height: 56px; flex: none; display: flex; align-items: center; justify-content: space-between; padding: 0 20px; font-size: 17px; font-weight: 600; color: var(--wb-brand); border-bottom: 1px solid var(--wb-line); }
.map-panel-body { flex: 1; overflow-y: auto; padding: 18px 20px 28px; }
.map-category { margin-bottom: 20px; }
.map-category-title { font-size: 15px; font-weight: 600; color: var(--wb-brand); margin-bottom: 10px; padding-left: 8px; border-left: 3px solid var(--wb-brand); }
.map-items { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 10px; }
.map-item { min-height: 52px; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: var(--wb-surface); color: var(--wb-ink); cursor: pointer; display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 8px 12px; font-size: 14px; text-align: left; }
.map-item:hover:not(:disabled) { border-color: var(--wb-brand-line); background: var(--wb-brand-soft); }
.map-item.disabled { color: var(--wb-ink-4); background: var(--wb-surface-sunken); border-color: var(--wb-line); cursor: not-allowed; }
.map-cycle { flex: none; font-size: 12px; color: var(--wb-ink-3); }
.map-expand-enter-active, .map-expand-leave-active { transition: opacity var(--wb-dur) var(--wb-ease); }
.map-expand-enter-from, .map-expand-leave-to { opacity: 0; }
.map-expand-enter-active .map-panel, .map-expand-leave-active .map-panel { transition: transform var(--wb-dur) var(--wb-ease); }
.map-expand-enter-from .map-panel, .map-expand-leave-to .map-panel { transform: translateX(-16px); }
@media (orientation: portrait) {
  .map-panel { width: 100%; height: 100%; border-radius: 0; }
}
.menu-badge { margin-left: auto; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 8px; background: #f56c6c; color: #fff; font-size: 11px; line-height: 16px; text-align: center; }
.bell-trigger { position: relative; display: inline-flex; align-items: center; justify-content: center; width: 32px; height: 30px; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: var(--wb-surface-sunken, var(--wb-surface)); color: var(--wb-ink-2); cursor: pointer; }
.bell-trigger:hover { border-color: var(--wb-line-strong); color: var(--wb-ink); }
.bell-trigger .el-icon { font-size: 16px; }
.bell-badge { position: absolute; top: -6px; right: -6px; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 8px; background: #f56c6c; color: #fff; font-size: 10px; line-height: 16px; text-align: center; }
.msg-panel { display: flex; flex-direction: column; gap: 2px; }
.msg-panel-head { display: flex; justify-content: space-between; align-items: center; font-weight: 600; color: var(--wb-ink); padding: 0 2px 8px; border-bottom: 1px solid var(--wb-line); }
.msg-more { border: 0; background: none; color: var(--wb-brand); font-size: 12px; cursor: pointer; font-family: inherit; }
.msg-empty { color: var(--wb-ink-4); font-size: 13px; text-align: center; padding: 20px 0; }
.msg-item { display: flex; justify-content: space-between; gap: 10px; align-items: center; padding: 9px 6px; border: 0; border-bottom: 1px solid var(--wb-line); background: none; cursor: pointer; font-family: inherit; text-align: left; }
.msg-item:hover { background: var(--wb-bg-soft); }
.msg-item-title { font-size: 13px; color: var(--wb-ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.msg-item-time { flex: none; font-size: 11px; color: var(--wb-ink-4); }
</style>

<style>
/* 收缩态悬停子菜单浮层（popper 挂载于 body，需全局样式） */
.side-flyout-popper.el-popper { padding: 0; border-radius: var(--wb-radius-lg); overflow: hidden; }
.side-flyout-popper .flyout { animation: side-flyout-in 160ms var(--wb-ease) both; }
@keyframes side-flyout-in {
  from { opacity: 0; transform: translateX(-6px); }
  to { opacity: 1; transform: translateX(0); }
}
.side-flyout-popper .flyout-head { display: flex; align-items: center; gap: 8px; padding: 11px 14px; font-size: 13px; font-weight: 600; color: var(--wb-ink); background: var(--wb-brand-soft); border-bottom: 1px solid var(--wb-line); }
.side-flyout-popper .flyout-head .el-icon { flex: none; font-size: 15px; color: var(--wb-brand); }
.side-flyout-popper .flyout-body { padding: 6px; max-height: min(68vh, 520px); overflow-y: auto; }
.side-flyout-popper .flyout-group { margin-bottom: 4px; }
.side-flyout-popper .flyout-group:last-child { margin-bottom: 0; }
.side-flyout-popper .flyout-group-title { padding: 7px 10px 4px; font-size: 11px; font-weight: 600; letter-spacing: .04em; color: var(--wb-ink-3); }
.side-flyout-popper .flyout-item { width: 100%; display: flex; align-items: center; gap: 8px; height: 36px; padding: 0 10px; border: 0; border-radius: var(--wb-radius); background: transparent; color: var(--wb-ink-2); font-size: 13px; font-family: inherit; text-align: left; cursor: pointer; transition: background-color 140ms var(--wb-ease), color 140ms var(--wb-ease); }
.side-flyout-popper .flyout-item:hover { background: var(--wb-bg-soft); color: var(--wb-ink); }
.side-flyout-popper .flyout-item.active { background: var(--wb-brand-soft); color: var(--wb-brand); font-weight: 600; }
.side-flyout-popper .flyout-item .el-icon { flex: none; font-size: 14px; color: var(--wb-ink-3); }
.side-flyout-popper .flyout-item:hover .el-icon,
.side-flyout-popper .flyout-item.active .el-icon { color: var(--wb-brand); }
.side-flyout-popper .flyout-label { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.side-flyout-popper .flyout-badge { flex: none; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 8px; background: #f56c6c; color: #fff; font-size: 11px; line-height: 16px; text-align: center; }
</style>
