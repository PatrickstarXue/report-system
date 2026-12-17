/*
 * 主题管理：切换 <html data-theme>（风格）与 data-tone（明暗）。
 * 偏好持久化在 localStorage；首屏防闪烁由 index.html 内联脚本完成（键名须与此处一致）。
 */
export const THEME_KEY = 'report-theme'
export const TONE_KEY = 'report-tone'
export const REDUCE_TRANSPARENCY_KEY = 'report-reduce-transparency'
export const DEFAULT_THEME = 'classic'
/* 默认跟随系统：Web 应用没有 macOS 那种系统级外观 API，
   让外观默认听 prefers-color-scheme，比强制一套明暗更接近 HIG 的主张 */
export const DEFAULT_TONE = 'auto'

export const THEMES = [
  { value: 'classic', label: '经典深蓝', desc: '深蓝侧栏 · 政务稳重', tone: false },
  { value: 'linear', label: 'Linear', desc: '杂志排版 · 衬线留白', tone: false },
  { value: 'glass', label: '玻璃拟态', desc: '磨砂质感 · 明暗双模', tone: true },
  { value: 'jade', label: '青瓷', desc: '墨绿侧栏 · 薄荷通透', tone: false }
]

export const TONES = [
  { value: 'auto', label: '跟随系统' },
  { value: 'light', label: '浅色' },
  { value: 'dark', label: '深色' }
]

const VALID = THEMES.map(t => t.value)
const VALID_TONE = TONES.map(t => t.value)

function themeMeta(value) {
  return THEMES.find(t => t.value === value) || THEMES[0]
}

export function themeSupportsTone(theme) {
  return Boolean(themeMeta(theme).tone)
}

function safeGet(key, fallback) {
  try { return localStorage.getItem(key) || fallback } catch { return fallback }
}

export function readTheme() {
  const saved = safeGet(THEME_KEY, DEFAULT_THEME)
  return VALID.includes(saved) ? saved : DEFAULT_THEME
}

export function readTone() {
  const saved = safeGet(TONE_KEY, DEFAULT_TONE)
  return VALID_TONE.includes(saved) ? saved : DEFAULT_TONE
}

function paint(theme, tone) {
  const root = document.documentElement
  let effective = themeSupportsTone(theme) ? tone : DEFAULT_TONE
  // 跟随系统：在这里解析成真正的 light/dark，避免 CSS 里再维护一份深色变量
  if (effective === 'auto') effective = resolveAutoTone()
  root.setAttribute('data-theme', theme)
  root.setAttribute('data-tone', effective)
  root.setAttribute('data-reduce-transparency', readReduceTransparency() ? 'true' : 'false')
}

function resolveAutoTone() {
  try {
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
  } catch {
    return 'light'
  }
}

/* 系统外观变化时，如果用户选的是「跟随系统」就即时切换 */
if (typeof window !== 'undefined' && window.matchMedia) {
  const mq = window.matchMedia('(prefers-color-scheme: dark)')
  const sync = () => { if (readTone() === 'auto') paint(currentTheme(), 'auto') }
  if (mq.addEventListener) mq.addEventListener('change', sync)
  else if (mq.addListener) mq.addListener(sync)
}

export function applyTone(tone) {
  const next = VALID_TONE.includes(tone) ? tone : DEFAULT_TONE
  paint(currentTheme(), next)
  try { localStorage.setItem(TONE_KEY, next) } catch { /* 隐私模式忽略 */ }
  return next
}
export function applyTheme(theme) {
  const next = VALID.includes(theme) ? theme : DEFAULT_THEME
  paint(next, readTone())
  try { localStorage.setItem(THEME_KEY, next) } catch { /* 隐私模式忽略 */ }
  return next
}

export function currentTheme() {
  const attr = document.documentElement.getAttribute('data-theme')
  return VALID.includes(attr) ? attr : DEFAULT_THEME
}

export function currentTone() {
  // 返回的是「当前实际外观」；要判断用户选的是哪一档，用 readTone()
  const attr = document.documentElement.getAttribute('data-tone')
  return attr === 'dark' ? 'dark' : 'light'
}

/* 用户选的档位（可能是 auto），用于在切换面板里高亮正确的那一项 */
export function selectedTone() {
  return readTone()
}

/* 降低透明度：仅玻璃主题生效，写入 html[data-reduce-transparency] */
export function readReduceTransparency() {
  try { return localStorage.getItem(REDUCE_TRANSPARENCY_KEY) === '1' } catch { return false }
}

export function applyReduceTransparency(value) {
  try { localStorage.setItem(REDUCE_TRANSPARENCY_KEY, value ? '1' : '0') } catch { /* 隐私模式忽略 */ }
  paint(currentTheme(), readTone())
  return Boolean(value)
}
