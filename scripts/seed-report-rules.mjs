#!/usr/bin/env node
/**
 * 报送业务校验规则初始化
 *
 * 规则口径来自各监管制度中的勾稽关系与报送门槛，例如：
 *  - 对外金融资产负债 D04：本月末余额 = 上月末余额 + 本月非交易变动 + 本月净发生额
 *  - 外汇账户每日余额：日终余额 = 期初余额 + 当日收入 - 当日支出
 *  - 银行卡境外消费：单笔折人民币不低于 1000 元才纳入采集
 *
 * 幂等：按 ruleCode 判重。
 *
 * 规则口径：表达式描述的是「校验不通过」条件 —— 满足表达式即判为不通过。
 * 例如 "CNY_AMOUNT < 1000" 表示金额低于采集门槛时该行不通过。
 *
 * 用法：node scripts/seed-report-rules.mjs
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
const get = p => call(p)
const post = (p, b) => call(p, { method: 'POST', body: JSON.stringify(b) })

function newId(seed) {
  const base = (seed + Date.now().toString(36) + Math.random().toString(36).slice(2)).replace(/[^a-z0-9]/gi, '')
  return (base + '0'.repeat(32)).slice(0, 32).toUpperCase()
}

const RULES = [
  {
    module: 'FIN_ASSET_LIAB', model: 'FAL_D04', code: 'FAL_D04_BALANCE',
    name: 'D04 应收款余额勾稽', level: 'ROW',
    expr: 'D0406 + D0408 + D0409 <> D0407', errorLevel: 'ERROR',
    msg: '本月末余额应等于上月末余额加本月非交易变动加本月净发生额'
  },
  {
    module: 'FIN_ASSET_LIAB', model: 'FAL_D04', code: 'FAL_D04_CURRENCY',
    name: 'D04 币种必填', level: 'FIELD', target: 'D0405',
    expr: 'IS_NULL(D0405)', errorLevel: 'ERROR',
    msg: '原始币种不能为空'
  },
  {
    module: 'FCASH_DEPOSIT', model: 'FCASH_SUMMARY', code: 'FCASH_HAS_BIZ',
    name: '现钞汇总需有实际业务', level: 'ROW',
    expr: 'EXCHANGE_AMT + DEPOSIT_AMT + PURCHASE_CASH_AMT + WITHDRAW_AMT <= 0',
    errorLevel: 'WARN', msg: '当月无外币现钞业务，不应报送该币种汇总行'
  },
  {
    module: 'CARD_OVERSEAS_TXN', model: 'CARD_PURCHASE', code: 'CARD_PURCHASE_THRESHOLD',
    name: '境外消费采集门槛', level: 'FIELD', target: 'CNY_AMOUNT',
    expr: '< 1000', errorLevel: 'WARN',
    msg: '境外消费单笔折人民币 1000 元（不含）以上才纳入采集范围'
  },
  {
    module: 'FX_ACCOUNT', model: 'FXACCT_DAILY', code: 'FXACCT_BALANCE',
    name: '每日余额收支平衡', level: 'ROW',
    expr: 'BEGIN_BALANCE + INCOME_TOTAL - EXPENSE_TOTAL <> END_BALANCE',
    errorLevel: 'ERROR', msg: '日终余额与期初余额加当日收支合计不符'
  },
  {
    module: 'NONRESIDENT_TRANSFER', model: 'NRA_TRANSFER', code: 'NRA_TXN_CODE',
    name: '境内划转交易编码必填', level: 'FIELD', target: 'TRANSACTION_CODE',
    expr: 'IS_NULL(TRANSACTION_CODE)', errorLevel: 'ERROR',
    msg: '境内划转必须填报涉外收支交易编码'
  },
  {
    module: 'FX_SETTLEMENT_LARGE', model: 'SETTLE_LARGE', code: 'SETTLE_AMOUNT_POSITIVE',
    name: '结售汇金额为正', level: 'FIELD', target: 'AMOUNT',
    expr: '<= 0', errorLevel: 'ERROR', msg: '结售汇交易金额必须大于 0'
  },
  {
    module: 'SUSPECT_FX_VIOLATION', model: 'VIO_CLUE', code: 'VIO_AMOUNT_POSITIVE',
    name: '涉案金额为正', level: 'FIELD', target: 'INVOLVED_AMOUNT',
    expr: '<= 0', errorLevel: 'ERROR', msg: '涉嫌违规涉及金额必须大于 0'
  },
  {
    module: 'PERSONAL_BANK_ACCOUNT', model: 'PBA_OPEN', code: 'PBA_FILING_DATE',
    name: '个人账户备案日期必填', level: 'FIELD', target: 'FILING_DATE',
    expr: 'IS_NULL(FILING_DATE)', errorLevel: 'WARN',
    msg: '个人账户应在开户后 5 个工作日内完成备案并填写备案日期'
  },
  {
    module: 'TAX_ACCOUNT', model: 'TAX_PARTY', code: 'TAX_PARTY_ACCOUNT',
    name: '三方协议缴款账号必填', level: 'FIELD', target: 'PAY_ACCOUNT',
    expr: 'IS_NULL(PAY_ACCOUNT)', errorLevel: 'ERROR',
    msg: '银税三方协议必须填写缴款账号'
  }
]

const MODULES = {
  FIN_ASSET_LIAB: 'M0000000000000000000000000000002',
  FCASH_DEPOSIT: 'M0000000000000000000000000000003',
  CARD_OVERSEAS_TXN: 'M0000000000000000000000000000004',
  FX_ACCOUNT: 'M0000000000000000000000000000005',
  NONRESIDENT_TRANSFER: 'M0000000000000000000000000000006',
  FX_SETTLEMENT_LARGE: 'M0000000000000000000000000000007',
  SUSPECT_FX_VIOLATION: 'M0000000000000000000000000000008',
  PERSONAL_BANK_ACCOUNT: 'M0000000000000000000000000000009',
  TAX_ACCOUNT: 'M000000000000000000000000000000A'
}

const login = await post('/auth/login', { username: 'admin', password: 'Admin@123456' })
token = login.data.token

const models = (await get('/meta/model/list')).data
const existing = new Set(((await get('/meta/rule/list')).data || []).map(r => r.ruleCode))

let created = 0
for (const r of RULES) {
  if (existing.has(r.code)) {
    console.log(`跳过（已存在）: ${r.code}`)
    continue
  }
  const model = models.find(m => m.modelCode === r.model)
  if (!model) throw new Error(`模型不存在: ${r.model}`)
  const res = await post('/meta/rule', {
    id: newId(r.code),
    moduleId: MODULES[r.module],
    modelId: model.id,
    ruleCode: r.code,
    ruleName: r.name,
    ruleLevel: r.level,
    targetField: r.target || null,
    expression: r.expr,
    errorMessage: r.msg,
    errorLevel: r.errorLevel,
    priority: 10,
    scriptType: 'EXPR',
    version: '1.0',
    status: 1,
    remark: `依据监管报送口径：${r.name}`
  })
  if (res.code !== 0) throw new Error(`建规则失败 ${r.code}: ${res.message}`)
  created += 1
  console.log(`已创建: ${r.code}  ${r.name}`)
}
console.log(`\n规则初始化完成：新建 ${created} 条，总计 ${RULES.length} 条`)
