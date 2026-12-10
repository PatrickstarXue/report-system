// 待办状态变更通知：待办处理/生成/重报/撤回后广播，由待办页与布局监听刷新
const KEY = 'todo-changed'

export function notifyTodoChanged() {
  try { window.dispatchEvent(new CustomEvent(KEY)) } catch { /* ignore */ }
}

export function onTodoChanged(handler) {
  window.addEventListener(KEY, handler)
  return () => window.removeEventListener(KEY, handler)
}
