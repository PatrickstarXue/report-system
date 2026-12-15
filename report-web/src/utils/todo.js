import request from './request'

// 待办取数公共逻辑。口径约定：
// - counts：角标/统计口径，按「当前用户 + PENDING + 表级权限」统计，可带 moduleId 过滤。
//   返回 { total, operate, review }。Welcome 的「我的待办」与 Task 的阶段角标统一用此口径。
// - pendingPage：列表口径，带 status/stage/筛选条件，返回 { records, total }。
//   首页取前 6 条、待办页分页列表都走这里；分页 total 反映当前筛选结果，与角标口径不同。
const EMPTY_COUNTS = { total: 0, operate: 0, review: 0 }

const GLOBAL_MODULES = ['system', 'schedule', 'meta', 'monitor', 'menu-message-center', 'overview']

function countParams(moduleId) {
  // 系统级/非业务模块不属于任何报送模块，不计入 moduleId 过滤，视为全局待办。
  return moduleId && !GLOBAL_MODULES.includes(moduleId) ? { moduleId } : {}
}

export async function loadTodoCounts(moduleId) {
  try {
    const res = await request.get('/workflow/task/counts', { params: countParams(moduleId) })
    return res.data || EMPTY_COUNTS
  } catch {
    return EMPTY_COUNTS
  }
}

export async function loadPendingTodos(params = {}) {
  try {
    const res = await request.get('/workflow/task/page', { params })
    return res.data || { records: [], total: 0 }
  } catch {
    return { records: [], total: 0 }
  }
}
