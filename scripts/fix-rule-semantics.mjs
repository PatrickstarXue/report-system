#!/usr/bin/env node
/**
 * 校验规则口径迁移：由「满足表达式即通过」改为「满足表达式即不通过」。
 *
 * 背景：规则表达式原先描述的是「合规条件」，命中则通过；现改为描述「不合规条件」，
 * 命中即判为校验不通过，从而可直接筛出校验不通过的记录条数与明细。
 *
 * 迁移策略：
 *  1) 已知的初始化规则按语义给出等价的反向表达式（如 = 改 <>、NOT_NULL 改 IS_NULL）；
 *  2) 其余规则：简写表达式（">= 0" 这类）翻转比较符，完整表达式包一层 NOT(...)；
 *  3) 已带 NOT( 前缀的视为已迁移，跳过，保证可重复执行。
 *
 * 用法：node scripts/fix-rule-semantics.mjs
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

/** 初始化规则的反向表达式 */
const KNOWN = {
  FAL_D04_BALANCE: 'D0406 + D0408 + D0409 <> D0407',
  FAL_D04_CURRENCY: 'IS_NULL(D0405)',
  FCASH_HAS_BIZ: 'EXCHANGE_AMT + DEPOSIT_AMT + PURCHASE_CASH_AMT + WITHDRAW_AMT <= 0',
  CARD_PURCHASE_THRESHOLD: '< 1000',
  FXACCT_BALANCE: 'BEGIN_BALANCE + INCOME_TOTAL - EXPENSE_TOTAL <> END_BALANCE',
  NRA_TXN_CODE: 'IS_NULL(TRANSACTION_CODE)',
  SETTLE_AMOUNT_POSITIVE: '<= 0',
  VIO_AMOUNT_POSITIVE: '<= 0',
  PBA_FILING_DATE: 'IS_NULL(FILING_DATE)',
  TAX_PARTY_ACCOUNT: 'IS_NULL(PAY_ACCOUNT)'
}

const FLIP = { '>': '<=', '>=': '<', '<': '>=', '<=': '>', '=': '<>', '==': '<>', '!=': '=', '<>': '=' }

function negate(expression) {
  const expr = (expression || '').trim()
  if (!expr) return expr
  if (/^NOT\s*\(/i.test(expr)) return expr
  const m = /^(>=|<=|!=|<>|==|=|>|<)\s*([\s\S]+)$/.exec(expr)
  if (m) return `${FLIP[m[1]]} ${m[2]}`
  return `NOT(${expr})`
}

const login = await post('/auth/login', { username: 'admin', password: 'Admin@123456' })
token = login.data.token

const rules = (await get('/meta/rule/list')).data || []
let changed = 0
for (const rule of rules) {
  const target = KNOWN[rule.ruleCode] || negate(rule.expression)
  if (!target || target === rule.expression) {
    console.log(`跳过: ${rule.ruleCode}`)
    continue
  }
  const res = await post('/meta/rule', { ...rule, expression: target })
  if (res.code !== 0) throw new Error(`更新失败 ${rule.ruleCode}: ${res.message}`)
  changed += 1
  console.log(`已迁移: ${rule.ruleCode}  ${rule.expression}  ->  ${target}`)
}
console.log(`\n迁移完成：更新 ${changed} 条，共 ${rules.length} 条规则`)
