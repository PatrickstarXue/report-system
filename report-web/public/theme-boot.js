// 首屏前应用已保存的主题与明暗，避免默认样式闪一下（外置以配合 CSP script-src 'self'）
(function () {
  try {
    var themes = ['classic', 'linear', 'glass', 'jade']
    var tones = ['light', 'dark', 'auto']
    var theme = localStorage.getItem('report-theme')
    var tone = localStorage.getItem('report-tone')
    var root = document.documentElement
    if (themes.indexOf(theme) > -1) root.setAttribute('data-theme', theme)
    if (theme === 'glass' && tones.indexOf(tone) > -1) root.setAttribute('data-tone', tone)
    // 跟随系统时，首屏就用系统外观，避免先浅后深闪一下
    if (theme === 'glass' && tone === 'auto' && window.matchMedia) {
      root.setAttribute('data-tone-auto', '1')
    }
    // 降低透明度：玻璃主题下生效，首屏前写入避免闪动
    root.setAttribute('data-reduce-transparency', localStorage.getItem('report-reduce-transparency') === '1' ? 'true' : 'false')
  } catch (e) { /* ignore */ }
})()
