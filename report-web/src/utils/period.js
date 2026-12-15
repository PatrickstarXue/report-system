// 前端期次兜底计算，口径与后端 report-common PeriodUtil.currentPeriod 保持一致：
// 日报取当日，月报取当月月末，季报取当季季末，年报取当年年末。
function ymd(d) {
  return '' + d.getFullYear() + String(d.getMonth() + 1).padStart(2, '0') + String(d.getDate()).padStart(2, '0')
}

export function calcPeriod(cycle, date = new Date()) {
  const y = date.getFullYear()
  const m = date.getMonth() + 1
  if (cycle === 'DAILY') return ymd(date)
  if (cycle === 'QUARTERLY') {
    const endMonth = Math.ceil(m / 3) * 3
    return ymd(new Date(y, endMonth, 0))
  }
  if (cycle === 'YEARLY') return ymd(new Date(y, 11, 31))
  return ymd(new Date(y, m, 0))
}

/** 期次区间组件值 → 后端 periodStart/periodEnd 查询参数 */
export function periodRangeParams(range, empty = '') {
  return { periodStart: range?.[0] || empty, periodEnd: range?.[1] || empty }
}
