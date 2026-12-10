#!/usr/bin/env node
/**
 * 报表模型与数据核对：按模块输出模型、字段数、数据行数，并抽样检查中文与数值
 * 用法：node scripts/verify-report-models.mjs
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

const login = await call('/auth/login', {
  method: 'POST',
  body: JSON.stringify({ username: 'admin', password: 'Admin@123456' })
})
token = login.data.token

const SKIP = ['DEMO_MODULE', 'bccs']
const modules = (await call('/meta/module/page?pageNum=1&pageSize=50')).data.records
  .filter(m => !SKIP.includes(m.moduleCode))
const models = (await call('/meta/model/list')).data
const batches = (await call('/report/batch/page?pageNum=1&pageSize=100')).data.records

let totalFields = 0
let totalRows = 0
let totalModels = 0

for (const mod of modules) {
  const own = models.filter(x => x.moduleId === mod.id)
  console.log(`\n[${mod.moduleName}]  分类=${mod.regulator}  模型=${own.length}`)
  for (const md of own) {
    const fields = (await call(`/meta/field/list?parentField=modelId&parentValue=${md.id}`)).data || []
    const batch = batches.find(b => b.moduleId === mod.id)
    let rows = 0
    if (batch) {
      const page = await call('/report/data/page', {
        method: 'POST',
        body: JSON.stringify({ batchId: batch.id, modelId: md.id, pageNum: 1, pageSize: 1 })
      })
      rows = page.data ? Number(page.data.total) : 0
    }
    totalFields += fields.length
    totalRows += rows
    totalModels += 1
    console.log(`  - ${md.modelName}  表=${md.tableName}  字段=${fields.length}  行=${rows}`)
  }
}

console.log(`\n合计: 模块 ${modules.length} / 模型 ${totalModels} / 字段 ${totalFields} / 数据行 ${totalRows}`)

const sample = models.find(x => x.modelCode === 'FAL_D04')
const batch = batches.find(b => b.moduleId === sample.moduleId)
const rows = (await call('/report/data/page', {
  method: 'POST',
  body: JSON.stringify({ batchId: batch.id, modelId: sample.id, pageNum: 1, pageSize: 3 })
})).data.records

console.log('\n抽样 RPT_FAL_D04_RECV:')
for (const r of rows) {
  console.log(`  ${r.OBJCODE} | ${r.D0401} | 上月末 ${r.D0406} | 本月末 ${r.D0407} | ${r.REMARK}`)
}
