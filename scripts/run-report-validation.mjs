#!/usr/bin/env node
/**
 * 对 9 个报送模块的演示批次执行一次全量校验，输出各模型的校验结论
 * 用法：node scripts/run-report-validation.mjs
 */
const BASE = process.env.API_BASE || 'http://127.0.0.1:8810/api'
let token = ''

async function call(path, options = {}) {
  const res = await fetch(BASE + path, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(options.headers || {})
    }
  })
  return JSON.parse(await res.text())
}
const post = (p, b) => call(p, { method: 'POST', body: JSON.stringify(b) })

const login = await post('/auth/login', { username: 'admin', password: 'Admin@123456' })
token = login.data.token

const SKIP = ['DEMO_MODULE', 'bccs']
const modules = (await call('/meta/module/page?pageNum=1&pageSize=50')).data.records
  .filter(m => !SKIP.includes(m.moduleCode))
const batches = (await call('/report/batch/page?pageNum=1&pageSize=100')).data.records

for (const mod of modules) {
  const batch = batches.find(b => b.moduleId === mod.id)
  if (!batch) {
    console.log(`${mod.moduleName}: 无批次，跳过`)
    continue
  }
  const res = await post('/validation/run', { batchId: batch.id })
  if (res.code !== 0) {
    console.log(`${mod.moduleName}: 校验失败 ${res.message}`)
    continue
  }
  const t = res.data || {}
  console.log(
    `${mod.moduleName.padEnd(24)} 期次=${batch.period} 扫描行=${t.totalCount ?? '-'} ` +
    `判定=${t.checkCount ?? '-'} 错误=${t.errorCount ?? 0} 警告=${t.warnCount ?? 0} ` +
    `提示=${t.infoCount ?? 0} 耗时=${t.costMs ?? '-'}ms`
  )
}
