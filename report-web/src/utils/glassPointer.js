/*
 * Z3 表镜控件的指针追光：仅在 glass 主题下，给悬停的玻璃控件写入 --mx / --my，
 * 由 CSS 的 radial-gradient 在指针处亮起柔和蓝光。每帧最多更新一次。
 */
const TARGET = [
  '.el-button',
  '.theme-trigger',
  '.bell-trigger',
  '.tabs-bar .tab'
].join(',')

let raf = 0
let pending = null

function flush() {
  raf = 0
  if (!pending) return
  const { el, x, y } = pending
  pending = null
  const rect = el.getBoundingClientRect()
  el.style.setProperty('--mx', (x - rect.left) + 'px')
  el.style.setProperty('--my', (y - rect.top) + 'px')
}

export function installGlassPointer() {
  if (typeof window === 'undefined') return
  document.addEventListener('pointermove', (e) => {
    if (document.documentElement.getAttribute('data-theme') !== 'glass') return
    const target = e.target
    const el = target && target.closest ? target.closest(TARGET) : null
    if (!el) return
    pending = { el, x: e.clientX, y: e.clientY }
    if (!raf) raf = requestAnimationFrame(flush)
  }, { passive: true })
}
