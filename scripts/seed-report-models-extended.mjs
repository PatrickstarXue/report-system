#!/usr/bin/env node
/**
 * 9 个报送模块各新增 2 张报表（18 → 36 张），全部通过页面同款 HTTP 接口完成：
 *   POST /api/meta/model/create  新增报表模型（建空 _R/_L 表）
 *   POST /api/meta/field/add     新增字段（ALTER _R/_L）
 *   POST /api/meta/proc          新增加工配置（完整存储过程 SQL，内含测试数据）
 *   POST /api/meta/proc/deploy/{id}  部署到 GBase
 *
 * 报表口径参考：
 *   - 人行《金融业综合统计》《金融统计制度》
 *   - 外汇局《金融机构外汇业务数据采集规范（1.4版）》Z01/E01/D05-2、银行卡境外交易采集规范、外汇账户数据采集规范
 *   - 人行《金融机构大额交易和可疑交易报告管理办法》（令〔2016〕3号）及报告要素
 *   - 税务总局《非居民金融账户涉税信息尽职调查管理办法》（公告2017年第14号）
 *   - 人行 RCPMIS 跨境人民币收付信息报送要求、个人银行账户 I/II/III 类报备要求
 *   - 财政部/税务总局/人行《财税库银税收收入电子缴库横向联网管理暂行办法》
 *
 * GBase 不可达时模型与字段元数据、加工配置仍会落库（接口降级），
 * 物理表/存储过程部署记为 pending；GBase 恢复后重跑本脚本自动补部署。
 *
 * 用法：node scripts/seed-report-models-extended.mjs
 */

const BASE = process.env.API_BASE || 'http://127.0.0.1:8810/api'
const USER = process.env.API_USER || 'admin'
const PASS = process.env.API_PASS || 'Admin@123456'

let token = ''
let gbaseOnline = true
const pending = []

async function call(path, options = {}) {
  const res = await fetch(BASE + path, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(options.headers || {})
    }
  })
  const text = await res.text()
  try {
    return JSON.parse(text)
  } catch (e) {
    return { code: res.status, message: text }
  }
}

const get = p => call(p)
const post = (p, body) => call(p, { method: 'POST', body: JSON.stringify(body) })

function newId(seed) {
  const base = (seed + Date.now().toString(36) + Math.random().toString(36).slice(2)).replace(/[^a-z0-9]/gi, '')
  return (base + '0'.repeat(32)).slice(0, 32).toUpperCase()
}

/** 字段定义：[编码, 中文名, 类型, 长度, 小数位] */
const f = (code, name, type = 'VARCHAR', len = 64, scale = null) => ({ code, name, type, len, scale })
const amt = (code, name) => f(code, name, 'DECIMAL', 18, 2)
const date = (code, name) => f(code, name, 'DATE', 0)

const MODULES = {
  FIN_ASSET_LIAB:         { id: 'M0000000000000000000000000000002', short: 'FAL' },
  FCASH_DEPOSIT:          { id: 'M0000000000000000000000000000003', short: 'FCASH' },
  CARD_OVERSEAS_TXN:      { id: 'M0000000000000000000000000000004', short: 'CARD' },
  FX_ACCOUNT:             { id: 'M0000000000000000000000000000005', short: 'FXACCT' },
  NONRESIDENT_TRANSFER:   { id: 'M0000000000000000000000000000006', short: 'NRA' },
  FX_SETTLEMENT_LARGE:    { id: 'M0000000000000000000000000000007', short: 'SETTLE' },
  SUSPECT_FX_VIOLATION:   { id: 'M0000000000000000000000000000008', short: 'VIO' },
  PERSONAL_BANK_ACCOUNT:  { id: 'M0000000000000000000000000000009', short: 'PBA' },
  TAX_ACCOUNT:            { id: 'M000000000000000000000000000000A', short: 'TAX' }
}

const DESIGNS = [
  // ===================== 1. 对外金融资产负债及交易统计（FAL） =====================
  {
    module: 'FIN_ASSET_LIAB', modelCode: 'FAL_D05_2',
    modelName: 'D05-2 非居民存款及非登记外债机构存款表',
    table: 'RPT_FAL_D05_2',
    remark: '《金融机构外汇业务数据采集规范（1.4版）》D05-2 表，月后10日内报送',
    fields: [
      f('OBJCODE', '申报主体代码', 'VARCHAR', 32), f('BUOCMONTH', '报告期', 'VARCHAR', 8),
      f('CURRENCY', '币种代码', 'VARCHAR', 3), f('DEPOSITOR_TYPE', '存款人类别', 'VARCHAR', 8),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 64), amt('BALANCE_BEGIN', '期初余额'),
      amt('BALANCE_END', '期末余额'), amt('INTEREST', '本期利息'),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { OBJCODE: '313100000001', BUOCMONTH: '202610', CURRENCY: 'USD', DEPOSITOR_TYPE: '1', ACCOUNT_NO: '310001100001', BALANCE_BEGIN: 1200000.00, BALANCE_END: 1365000.50, INTEREST: 2320.16, ACTIONTYPE: 'A', REMARK: '非居民个人存款' },
      { OBJCODE: '313100000002', BUOCMONTH: '202610', CURRENCY: 'CNY', DEPOSITOR_TYPE: '2', ACCOUNT_NO: '310001100002', BALANCE_BEGIN: 8900000.00, BALANCE_END: 8750120.00, INTEREST: 12680.00, ACTIONTYPE: 'A', REMARK: '非登记外债机构存款' }
    ]
  },
  {
    module: 'FIN_ASSET_LIAB', modelCode: 'FAL_E01_1',
    modelName: 'E01-1 货物出口及相关贸易信贷表',
    table: 'RPT_FAL_E01_1',
    remark: '《金融机构外汇业务数据采集规范（1.4版）》E01-1 表，按季度/年度报送',
    fields: [
      f('OBJCODE', '申报主体代码', 'VARCHAR', 32), f('BUOCMONTH', '报告期', 'VARCHAR', 8),
      f('COUNTRY_CODE', '交易对手国家/地区', 'VARCHAR', 8), f('CURRENCY', '币种代码', 'VARCHAR', 3),
      amt('EXPORT_AMT', '货物出口金额'), amt('RECV_AMT', '已收货款'),
      amt('ADVANCE_AMT', '预收货款'), amt('CREDIT_AMT', '贸易信贷余额'),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { OBJCODE: '313100000001', BUOCMONTH: '202610', COUNTRY_CODE: 'USA', CURRENCY: 'USD', EXPORT_AMT: 3560000.00, RECV_AMT: 3200000.00, ADVANCE_AMT: 180000.00, CREDIT_AMT: 360000.00, ACTIONTYPE: 'A', REMARK: '对美货物出口' },
      { OBJCODE: '313100000002', BUOCMONTH: '202610', COUNTRY_CODE: 'DEU', CURRENCY: 'EUR', EXPORT_AMT: 1280000.00, RECV_AMT: 1280000.00, ADVANCE_AMT: 0.00, CREDIT_AMT: 0.00, ACTIONTYPE: 'A', REMARK: '对德货物出口，货款已结清' }
    ]
  },

  // ===================== 2. 现金与存款统计（FCASH） =====================
  {
    module: 'FCASH_DEPOSIT', modelCode: 'FCASH_DEP_TERM',
    modelName: '存款期限结构统计表',
    table: 'RPT_FCASH_DEP_TERM',
    remark: '人行金融统计制度：按活期/定期/保证金等期限类别统计本外币存款',
    fields: [
      f('OBJCODE', '金融机构代码', 'VARCHAR', 32), f('BUOCMONTH', '报告期', 'VARCHAR', 8),
      f('CURRENCY', '币种代码', 'VARCHAR', 3), f('DEP_CATEGORY', '存款类别', 'VARCHAR', 16),
      amt('BALANCE', '期末余额'), amt('MONTH_AVG', '月平均余额'),
      amt('MONTH_CHANGE', '本月增减额'), amt('RATE', '加权平均利率'),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { OBJCODE: '313100000001', BUOCMONTH: '202610', CURRENCY: 'CNY', DEP_CATEGORY: 'CORP_DEMAND', BALANCE: 56800000.00, MONTH_AVG: 55120000.00, MONTH_CHANGE: 1680000.00, RATE: 0.20, ACTIONTYPE: 'A', REMARK: '单位活期存款' },
      { OBJCODE: '313100000001', BUOCMONTH: '202610', CURRENCY: 'CNY', DEP_CATEGORY: 'HH_TIME', BALANCE: 92300000.00, MONTH_AVG: 90150000.00, MONTH_CHANGE: 2150000.00, RATE: 1.85, ACTIONTYPE: 'A', REMARK: '个人定期存款' }
    ]
  },
  {
    module: 'FCASH_DEPOSIT', modelCode: 'FCASH_DEP_OWNER',
    modelName: '存款主体分类统计表',
    table: 'RPT_FCASH_DEP_OWNER',
    remark: '人行金融统计制度：按企业、财政、机关团体、住户、非居民等主体分类统计存款',
    fields: [
      f('OBJCODE', '金融机构代码', 'VARCHAR', 32), f('BUOCMONTH', '报告期', 'VARCHAR', 8),
      f('CURRENCY', '币种代码', 'VARCHAR', 3), f('OWNER_TYPE', '存款主体类别', 'VARCHAR', 16),
      amt('BALANCE', '期末余额'), amt('BEGIN_BALANCE', '期初余额'),
      amt('NEW_AMT', '本期存入'), amt('OUT_AMT', '本期支取'),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { OBJCODE: '313100000001', BUOCMONTH: '202610', CURRENCY: 'CNY', OWNER_TYPE: 'ENTERPRISE', BALANCE: 186000000.00, BEGIN_BALANCE: 181000000.00, NEW_AMT: 32400000.00, OUT_AMT: 27400000.00, ACTIONTYPE: 'A', REMARK: '企业存款' },
      { OBJCODE: '313100000001', BUOCMONTH: '202610', CURRENCY: 'CNY', OWNER_TYPE: 'HOUSEHOLD', BALANCE: 132500000.00, BEGIN_BALANCE: 129800000.00, NEW_AMT: 15600000.00, OUT_AMT: 12900000.00, ACTIONTYPE: 'A', REMARK: '住户存款' }
    ]
  },

  // ===================== 3. 银行卡境外交易（CARD） =====================
  {
    module: 'CARD_OVERSEAS_TXN', modelCode: 'CARD_REFUND',
    modelName: '境外消费退货与冲正明细表',
    table: 'RPT_CARD_REFUND',
    remark: '外汇局《银行卡境外交易数据采集规范》：退货/冲正以 C-修改、D-删除或负值交易报送',
    fields: [
      f('CARD_NO', '银行卡号', 'VARCHAR', 32), date('TXN_DATE', '交易日期'),
      f('AUTH_TIME', '授权时间', 'VARCHAR', 20), f('ORG_TXN_ID', '原交易流水号', 'VARCHAR', 64),
      f('MCHNT_NAME', '境外商户名称', 'VARCHAR', 128), f('MCHNT_COUNTRY', '商户所在国家/地区', 'VARCHAR', 8),
      f('CURRENCY', '原币币种', 'VARCHAR', 3), amt('ORG_AMT', '原交易金额'),
      amt('REFUND_AMT', '退货金额'), amt('CNY_AMT', '折人民币金额'),
      f('OP_TYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { CARD_NO: '6222021234567890001', TXN_DATE: '2026-11-24', AUTH_TIME: '2026-11-24 15:20:00', ORG_TXN_ID: 'TXN202611240001', MCHNT_NAME: 'TOKYO DUTY FREE', MCHNT_COUNTRY: 'JPN', CURRENCY: 'JPY', ORG_AMT: 18600.00, REFUND_AMT: -18600.00, CNY_AMT: -892.80, OP_TYPE: 'D', REMARK: '境外消费全额退货' },
      { CARD_NO: '6222021234567890002', TXN_DATE: '2026-11-25', AUTH_TIME: '2026-11-25 09:41:00', ORG_TXN_ID: 'TXN202611250012', MCHNT_NAME: 'LONDON HOTEL', MCHNT_COUNTRY: 'GBR', CURRENCY: 'GBP', ORG_AMT: 860.00, REFUND_AMT: -200.00, CNY_AMT: -1840.00, OP_TYPE: 'C', REMARK: '境外消费部分退货' }
    ]
  },
  {
    module: 'CARD_OVERSEAS_TXN', modelCode: 'CARD_OVERLIMIT',
    modelName: '境外提现限额监测表',
    table: 'RPT_CARD_OVERLIMIT',
    remark: '外汇局《关于规范银行卡境外大额提取现金交易的通知》：每人每年等值10万元、每卡每日等值1万元',
    fields: [
      f('CARD_NO', '银行卡号', 'VARCHAR', 32), f('HOLDER_NAME', '持卡人姓名', 'VARCHAR', 64),
      f('ID_NO', '身份证件号码', 'VARCHAR', 32), date('TXN_DATE', '交易日期'),
      amt('DAY_AMT_CNY', '当日提现折人民币'), amt('YEAR_AMT_CNY', '本年度累计折人民币'),
      amt('DAY_LIMIT', '单日限额'), amt('YEAR_LIMIT', '年度限额'),
      f('OVER_FLAG', '超限标志', 'VARCHAR', 1), f('OP_TYPE', '操作类型', 'VARCHAR', 1),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { CARD_NO: '6222021234567890003', HOLDER_NAME: 'ZHANG SAN', ID_NO: '310101199001011234', TXN_DATE: '2026-11-26', DAY_AMT_CNY: 6800.00, YEAR_AMT_CNY: 83200.00, DAY_LIMIT: 10000.00, YEAR_LIMIT: 100000.00, OVER_FLAG: 'N', OP_TYPE: 'A', REMARK: '未超限' },
      { CARD_NO: '6222021234567890004', HOLDER_NAME: 'LI SI', ID_NO: '310101199202022345', TXN_DATE: '2026-11-26', DAY_AMT_CNY: 10000.00, YEAR_AMT_CNY: 105600.00, DAY_LIMIT: 10000.00, YEAR_LIMIT: 100000.00, OVER_FLAG: 'Y', OP_TYPE: 'A', REMARK: '年度累计超限，纳入暂停名单' }
    ]
  },

  // ===================== 4. 外汇账户（FXACCT） =====================
  {
    module: 'FX_ACCOUNT', modelCode: 'FXACCT_CHANGE',
    modelName: '外汇账户开销户及变更明细表',
    table: 'RPT_FXACCT_CHANGE',
    remark: '外汇局《外汇账户数据采集规范》：账户开立、变更、关户信息按要素报送',
    fields: [
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('ACTIONDESC', '删除原因', 'VARCHAR', 128),
      f('BRANCH_CODE', '金融机构标识码', 'VARCHAR', 12), f('BRANCH_NAME', '金融机构名称', 'VARCHAR', 128),
      f('ACCOUNTNO', '账号', 'VARCHAR', 64), f('ACCOUNTSTAT', '账户状态', 'VARCHAR', 2),
      f('AMTYPE', '开户主体类型', 'VARCHAR', 2), f('EN_CODE', '开户主体代码', 'VARCHAR', 18),
      f('EN_NAME', '开户主体名称', 'VARCHAR', 128), f('ACCOUNT_TYPE', '账户性质代码', 'VARCHAR', 4),
      f('ACCOUNT_CATA', '账户类别', 'VARCHAR', 2), f('CURRENCY_CODE', '币种', 'VARCHAR', 3),
      date('BUSI_DATE', '业务发生日期'), f('APPROVE_NO', '外汇局批件号', 'VARCHAR', 64),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { ACTIONTYPE: 'A', ACTIONDESC: '', BRANCH_CODE: '313100000001', BRANCH_NAME: '中国工商银行北京市分行', ACCOUNTNO: 'FX10000000001', ACCOUNTSTAT: '01', AMTYPE: '10', EN_CODE: '91110000100000001X', EN_NAME: '北京示例贸易有限公司', ACCOUNT_TYPE: '1000', ACCOUNT_CATA: '01', CURRENCY_CODE: 'USD', BUSI_DATE: '2026-10-12', APPROVE_NO: '', REMARK: '经常项目外汇账户开户' },
      { ACTIONTYPE: 'C', ACTIONDESC: '', BRANCH_CODE: '313100000002', BRANCH_NAME: '中国银行上海市分行', ACCOUNTNO: 'FX10000000002', ACCOUNTSTAT: '02', AMTYPE: '10', EN_CODE: '91310000100000002Y', EN_NAME: '上海示例进出口有限公司', ACCOUNT_TYPE: '2103', ACCOUNT_CATA: '02', CURRENCY_CODE: 'EUR', BUSI_DATE: '2026-10-18', APPROVE_NO: 'SH20261018001', REMARK: '资本项目结算账户变更' }
    ]
  },
  {
    module: 'FX_ACCOUNT', modelCode: 'FXACCT_SETTLE',
    modelName: '外汇账户内结售汇数据表',
    table: 'RPT_FXACCT_SETTLE',
    remark: '外汇局《金融机构外汇业务数据采集规范》：账户内结汇、购汇交易逐笔报送',
    fields: [
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('BRANCH_CODE', '金融机构标识码', 'VARCHAR', 12),
      f('ACCOUNTNO', '账号', 'VARCHAR', 64), f('EN_CODE', '开户主体代码', 'VARCHAR', 18),
      f('EN_NAME', '开户主体名称', 'VARCHAR', 128), f('CURRENCY_CODE', '外币币种', 'VARCHAR', 3),
      f('SETTLE_TYPE', '结售汇类型', 'VARCHAR', 1), amt('TXN_AMT', '外币金额'),
      amt('RATE', '成交汇率'), amt('CNY_AMT', '折人民币金额'),
      f('PURPOSE', '结售汇用途', 'VARCHAR', 128), date('TXN_DATE', '交易日期'),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { ACTIONTYPE: 'A', BRANCH_CODE: '313100000001', ACCOUNTNO: 'FX10000000001', EN_CODE: '91110000100000001X', EN_NAME: '北京示例贸易有限公司', CURRENCY_CODE: 'USD', SETTLE_TYPE: '1', TXN_AMT: 250000.00, RATE: 7.1200, CNY_AMT: 1780000.00, PURPOSE: '货物贸易收汇结汇', TXN_DATE: '2026-10-15', REMARK: '经常项目结汇' },
      { ACTIONTYPE: 'A', BRANCH_CODE: '313100000002', ACCOUNTNO: 'FX10000000003', EN_CODE: '91310000100000002Y', EN_NAME: '上海示例进出口有限公司', CURRENCY_CODE: 'JPY', SETTLE_TYPE: '2', TXN_AMT: 12000000.00, RATE: 0.0480, CNY_AMT: 576000.00, PURPOSE: '进口付汇购汇', TXN_DATE: '2026-10-20', REMARK: '货物贸易购汇' }
    ]
  },

  // ===================== 5. 非居民账户（NRA） =====================
  {
    module: 'NONRESIDENT_TRANSFER', modelCode: 'NRA_CRS_PERSON',
    modelName: '非居民个人账户涉税信息表',
    table: 'RPT_NRA_CRS_PERSON',
    remark: '税务总局公告2017年第14号：非居民个人金融账户年末余额、利息及身份信息按年报送',
    fields: [
      f('HOLDER_NAME', '账户持有人姓名', 'VARCHAR', 128), date('BIRTH_DATE', '出生日期'),
      f('BIRTH_PLACE', '出生地', 'VARCHAR', 64), f('ADDR', '现居地址', 'VARCHAR', 200),
      f('TAX_RES', '税收居民国/地区', 'VARCHAR', 8), f('TIN', '居民国纳税人识别号', 'VARCHAR', 64),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 64), f('ACCOUNT_TYPE', '账户类型', 'VARCHAR', 16),
      f('CURRENCY', '币种', 'VARCHAR', 3), amt('YEAR_END_BAL', '年末余额'),
      amt('INTEREST_TOTAL', '全年利息总额'), f('ACTIONTYPE', '操作类型', 'VARCHAR', 1),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { HOLDER_NAME: 'JOHN SMITH', BIRTH_DATE: '1985-04-12', BIRTH_PLACE: 'USA', ADDR: 'New York, NY 10001', TAX_RES: 'USA', TIN: '123456789', ACCOUNT_NO: 'NRA2026000001', ACCOUNT_TYPE: 'DEPOSIT', CURRENCY: 'USD', YEAR_END_BAL: 256000.00, INTEREST_TOTAL: 1850.25, ACTIONTYPE: 'A', REMARK: 'CRS 个人账户年度报送' },
      { HOLDER_NAME: 'YUKO TANAKA', BIRTH_DATE: '1990-08-23', BIRTH_PLACE: 'JPN', ADDR: 'Tokyo 100-0001', TAX_RES: 'JPN', TIN: 'JP123456789', ACCOUNT_NO: 'NRA2026000002', ACCOUNT_TYPE: 'DEPOSIT', CURRENCY: 'JPY', YEAR_END_BAL: 1800000.00, INTEREST_TOTAL: 320.00, ACTIONTYPE: 'A', REMARK: 'CRS 个人账户年度报送' }
    ]
  },
  {
    module: 'NONRESIDENT_TRANSFER', modelCode: 'NRA_CRS_ORG',
    modelName: '非居民机构及控制人涉税信息表',
    table: 'RPT_NRA_CRS_ORG',
    remark: '税务总局公告2017年第14号：非居民机构账户及消极非金融机构控制人信息报送',
    fields: [
      f('ORG_NAME', '机构账户持有人名称', 'VARCHAR', 128), f('ORG_ADDR', '机构地址', 'VARCHAR', 200),
      f('TAX_RES', '税收居民国/地区', 'VARCHAR', 8), f('TIN', '机构纳税人识别号', 'VARCHAR', 64),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 64), f('CURRENCY', '币种', 'VARCHAR', 3),
      amt('YEAR_END_BAL', '年末余额'), f('PASSIVE_FLAG', '消极非金融机构标志', 'VARCHAR', 1),
      f('CTRL_NAME', '控制人姓名', 'VARCHAR', 128), f('CTRL_TAX_RES', '控制人税收居民国', 'VARCHAR', 8),
      f('CTRL_TIN', '控制人纳税人识别号', 'VARCHAR', 64), f('ACTIONTYPE', '操作类型', 'VARCHAR', 1),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { ORG_NAME: 'PACIFIC HOLDING LTD.', ORG_ADDR: 'George Town, Cayman Islands', TAX_RES: 'CYM', TIN: 'CYM-8899001', ACCOUNT_NO: 'NRAORG20260001', CURRENCY: 'USD', YEAR_END_BAL: 3200000.00, PASSIVE_FLAG: 'Y', CTRL_NAME: 'ROBERT BROWN', CTRL_TAX_RES: 'GBR', CTRL_TIN: 'GBR778899', ACTIONTYPE: 'A', REMARK: '消极非金融机构，需报送控制人' },
      { ORG_NAME: 'SINGAPORE TRADING PTE LTD', ORG_ADDR: 'Singapore 049318', TAX_RES: 'SGP', TIN: 'SGP2026000123', ACCOUNT_NO: 'NRAORG20260002', CURRENCY: 'SGD', YEAR_END_BAL: 860000.00, PASSIVE_FLAG: 'N', CTRL_NAME: '', CTRL_TAX_RES: '', CTRL_TIN: '', ACTIONTYPE: 'A', REMARK: '积极非金融机构' }
    ]
  },

  // ===================== 6. 跨境结算（SETTLE） =====================
  {
    module: 'FX_SETTLEMENT_LARGE', modelCode: 'SETTLE_CNY_IN',
    modelName: '人民币跨境收入信息表',
    table: 'RPT_SETTLE_CNY_IN',
    remark: '人行 RCPMIS：人民币跨境收入逐笔/小额批量报送，业务发生后5个工作日内',
    fields: [
      f('DECL_NO', '申报流水号', 'VARCHAR', 64), date('TXN_DATE', '收款日期'),
      f('PAYER_NAME', '付款人名称', 'VARCHAR', 128), f('PAYER_ACCT', '付款人账号', 'VARCHAR', 64),
      f('PAYER_COUNTRY', '付款人国家/地区', 'VARCHAR', 8), f('RECV_NAME', '收款人名称', 'VARCHAR', 128),
      f('RECV_ACCT', '收款人账号', 'VARCHAR', 64), f('CURRENCY', '币种', 'VARCHAR', 3),
      amt('TXN_AMT', '收款金额'), f('TRADE_CODE', '交易编码', 'VARCHAR', 16),
      f('TRADE_TYPE', '交易附言/类别', 'VARCHAR', 64), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { DECL_NO: 'RCPMISIN2026100001', TXN_DATE: '2026-10-16', PAYER_NAME: 'HONG KONG TRADING CO.', PAYER_ACCT: 'HK123456789', PAYER_COUNTRY: 'HKG', RECV_NAME: '深圳示例出口有限公司', RECV_ACCT: '755100000001', CURRENCY: 'CNY', TXN_AMT: 1280000.00, TRADE_CODE: '101010', TRADE_TYPE: '货物贸易', REMARK: '跨境人民币出口收汇' },
      { DECL_NO: 'RCPMISIN2026100002', TXN_DATE: '2026-10-22', PAYER_NAME: 'SINGAPORE INVESTMENT PTE', PAYER_ACCT: 'SG987654321', PAYER_COUNTRY: 'SGP', RECV_NAME: '上海示例科技有限公司', RECV_ACCT: '310100000002', CURRENCY: 'CNY', TXN_AMT: 5000000.00, TRADE_CODE: '621010', TRADE_TYPE: '外商直接投资', REMARK: '跨境人民币直接投资款' }
    ]
  },
  {
    module: 'FX_SETTLEMENT_LARGE', modelCode: 'SETTLE_CNY_OUT',
    modelName: '人民币跨境支出信息表',
    table: 'RPT_SETTLE_CNY_OUT',
    remark: '人行 RCPMIS：人民币跨境支出次工作日内报送',
    fields: [
      f('DECL_NO', '申报流水号', 'VARCHAR', 64), date('TXN_DATE', '付款日期'),
      f('PAYER_NAME', '付款人名称', 'VARCHAR', 128), f('PAYER_ACCT', '付款人账号', 'VARCHAR', 64),
      f('RECV_NAME', '收款人名称', 'VARCHAR', 128), f('RECV_ACCT', '收款人账号', 'VARCHAR', 64),
      f('RECV_COUNTRY', '收款人国家/地区', 'VARCHAR', 8), f('CURRENCY', '币种', 'VARCHAR', 3),
      amt('TXN_AMT', '付款金额'), f('TRADE_CODE', '交易编码', 'VARCHAR', 16),
      f('TRADE_TYPE', '交易附言/类别', 'VARCHAR', 64), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { DECL_NO: 'RCPMISOUT2026100001', TXN_DATE: '2026-10-17', PAYER_NAME: '深圳示例进口有限公司', PAYER_ACCT: '755100000003', RECV_NAME: 'TOKYO SUPPLY CO.', RECV_ACCT: 'JP1122334455', RECV_COUNTRY: 'JPN', CURRENCY: 'CNY', TXN_AMT: 860000.00, TRADE_CODE: '101020', TRADE_TYPE: '货物贸易', REMARK: '跨境人民币进口付汇' },
      { DECL_NO: 'RCPMISOUT2026100002', TXN_DATE: '2026-10-25', PAYER_NAME: '北京示例工程有限公司', PAYER_ACCT: '110100000004', RECV_NAME: 'DUBAI CONTRACTING LLC', RECV_ACCT: 'AE5566778899', RECV_COUNTRY: 'ARE', CURRENCY: 'CNY', TXN_AMT: 3200000.00, TRADE_CODE: '202010', TRADE_TYPE: '服务贸易', REMARK: '跨境人民币服务费支出' }
    ]
  },

  // ===================== 7. 可疑与违规交易（VIO） =====================
  {
    module: 'SUSPECT_FX_VIOLATION', modelCode: 'VIO_LARGE_TXN',
    modelName: '大额交易报告表',
    table: 'RPT_VIO_LARGE_TXN',
    remark: '人行令〔2016〕3号：现金5万/非自然人200万/自然人境内50万/跨境20万元以上的大额交易报告',
    fields: [
      f('RPT_ORG_CODE', '报告机构编码', 'VARCHAR', 32), f('BRANCH_CODE', '网点代码', 'VARCHAR', 12),
      f('CUST_NAME', '客户名称/姓名', 'VARCHAR', 128), f('ID_TYPE', '证件类型', 'VARCHAR', 8),
      f('ID_NO', '证件号码', 'VARCHAR', 32), f('CUST_NO', '客户号', 'VARCHAR', 32),
      f('ACCOUNT_TYPE', '账户类型', 'VARCHAR', 8), f('ACCOUNT_NO', '账号', 'VARCHAR', 64),
      f('TXN_TIME', '交易时间', 'VARCHAR', 20), f('TXN_PLACE', '交易发生地', 'VARCHAR', 64),
      f('FUND_FLAG', '资金收付标志', 'VARCHAR', 1), f('CURRENCY', '币种', 'VARCHAR', 3),
      amt('TXN_AMT', '交易金额'), f('LARGE_FEATURE', '大额交易特征代码', 'VARCHAR', 16),
      f('COUNTERPARTY', '交易对手名称', 'VARCHAR', 128), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { RPT_ORG_CODE: '313100000001', BRANCH_CODE: '313100000001', CUST_NAME: '北京示例商贸有限公司', ID_TYPE: '10', ID_NO: '91110000100000001X', CUST_NO: 'C000000001', ACCOUNT_TYPE: '01', ACCOUNT_NO: '110100000001', TXN_TIME: '2026-10-18 10:32:00', TXN_PLACE: '北京市朝阳区', FUND_FLAG: '1', CURRENCY: 'CNY', TXN_AMT: 2600000.00, LARGE_FEATURE: '020100', COUNTERPARTY: '上海示例设备有限公司', REMARK: '非自然人账户款项划转' },
      { RPT_ORG_CODE: '313100000002', BRANCH_CODE: '313100000002', CUST_NAME: '王五', ID_TYPE: '01', ID_NO: '310101198503031234', CUST_NO: 'C000000002', ACCOUNT_TYPE: '02', ACCOUNT_NO: '6217001234567890001', TXN_TIME: '2026-10-21 15:08:00', TXN_PLACE: '上海市浦东新区', FUND_FLAG: '1', CURRENCY: 'USD', TXN_AMT: 120000.00, LARGE_FEATURE: '040100', COUNTERPARTY: 'SINGAPORE TRADING CO.', REMARK: '自然人跨境款项划转' }
    ]
  },
  {
    module: 'SUSPECT_FX_VIOLATION', modelCode: 'VIO_STR',
    modelName: '可疑交易报告表',
    table: 'RPT_VIO_STR',
    remark: '人行令〔2016〕3号：可疑主体、报告基本信息与交易信息要素，确认后5个工作日内报送',
    fields: [
      f('RPT_ORG_CODE', '报告机构编码', 'VARCHAR', 32), f('BRANCH_CODE', '网点代码', 'VARCHAR', 12),
      f('SUSPECT_NAME', '可疑主体姓名/名称', 'VARCHAR', 128), f('ID_TYPE', '证件类型', 'VARCHAR', 8),
      f('ID_NO', '证件号码', 'VARCHAR', 32), f('URGENCY', '报告紧急程度', 'VARCHAR', 1),
      f('TRIGGER_POINT', '报告触发点', 'VARCHAR', 32), f('CRIME_TYPE', '疑似涉罪类型', 'VARCHAR', 32),
      f('SUS_FEATURE', '可疑交易特征代码', 'VARCHAR', 32), f('TXN_TIME', '交易时间', 'VARCHAR', 20),
      f('CURRENCY', '币种', 'VARCHAR', 3), amt('TXN_AMT', '交易金额'),
      f('ANALYSIS', '疑点分析', 'VARCHAR', 500), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { RPT_ORG_CODE: '313100000001', BRANCH_CODE: '313100000001', SUSPECT_NAME: '赵六', ID_TYPE: '01', ID_NO: '310101199408081234', URGENCY: '1', TRIGGER_POINT: '0201', CRIME_TYPE: '1900', SUS_FEATURE: '010203', TXN_TIME: '2026-10-19 11:20:00', CURRENCY: 'CNY', TXN_AMT: 980000.00, ANALYSIS: '短期内多笔分散转入后集中转出，与身份及经营规模明显不符', REMARK: '人工分析确认可疑' },
      { RPT_ORG_CODE: '313100000002', BRANCH_CODE: '313100000002', SUSPECT_NAME: '广州示例贸易有限公司', ID_TYPE: '10', ID_NO: '91440100100000005Z', URGENCY: '2', TRIGGER_POINT: '0302', CRIME_TYPE: '2100', SUS_FEATURE: '040506', TXN_TIME: '2026-10-23 14:05:00', CURRENCY: 'USD', TXN_AMT: 450000.00, ANALYSIS: '与高风险国家交易对手频繁往来，交易附言与实际业务不匹配', REMARK: '跨境可疑交易' }
    ]
  },

  // ===================== 8. 个人银行账户（PBA） =====================
  {
    module: 'PERSONAL_BANK_ACCOUNT', modelCode: 'PBA_CLASS',
    modelName: '个人银行账户分类标识报备表',
    table: 'RPT_PBA_CLASS',
    remark: '人行银发〔2016〕302号：I/II/III 类户有效区分标识并向人民币银行结算账户管理系统报备',
    fields: [
      f('ACCOUNT_NO', '账号', 'VARCHAR', 64), f('HOLDER_NAME', '户名', 'VARCHAR', 64),
      f('ID_TYPE', '证件类型', 'VARCHAR', 8), f('ID_NO', '证件号码', 'VARCHAR', 32),
      f('ACCOUNT_CLASS', '账户类别', 'VARCHAR', 1), f('OPEN_CHANNEL', '开户渠道', 'VARCHAR', 16),
      f('BIND_ACCT_NO', '绑定账户账号', 'VARCHAR', 64), f('MOBILE', '预留手机号', 'VARCHAR', 20),
      f('ACCOUNT_STATUS', '账户状态', 'VARCHAR', 2), date('REPORT_DATE', '报备日期'),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { ACCOUNT_NO: '6217001234567890001', HOLDER_NAME: '张三', ID_TYPE: '01', ID_NO: '310101199001011234', ACCOUNT_CLASS: '1', OPEN_CHANNEL: 'COUNTER', BIND_ACCT_NO: '', MOBILE: '13800000001', ACCOUNT_STATUS: '01', REPORT_DATE: '2026-10-11', ACTIONTYPE: 'A', REMARK: '柜面开立 I 类户' },
      { ACCOUNT_NO: '6217001234567890002', HOLDER_NAME: '李四', ID_TYPE: '01', ID_NO: '310101199202022345', ACCOUNT_CLASS: '2', OPEN_CHANNEL: 'E_BANK', BIND_ACCT_NO: '6217001234567890001', MOBILE: '13900000002', ACCOUNT_STATUS: '01', REPORT_DATE: '2026-10-15', ACTIONTYPE: 'A', REMARK: '电子渠道开立 II 类户' }
    ]
  },
  {
    module: 'PERSONAL_BANK_ACCOUNT', modelCode: 'PBA_AGENT',
    modelName: '个人银行账户代理开户登记表',
    table: 'RPT_PBA_AGENT',
    remark: '人民币银行结算账户管理办法：代理开户须登记代理人身份、授权委托书及核实标志',
    fields: [
      f('ACCOUNT_NO', '账号', 'VARCHAR', 64), f('HOLDER_NAME', '被代理人姓名', 'VARCHAR', 64),
      f('HOLDER_ID', '被代理人证件号码', 'VARCHAR', 32), f('AGENT_NAME', '代理人姓名', 'VARCHAR', 64),
      f('AGENT_ID', '代理人证件号码', 'VARCHAR', 32), f('AUTH_DOC_TYPE', '授权文件类型', 'VARCHAR', 16),
      f('RELATION', '代理关系', 'VARCHAR', 32), f('VERIFY_FLAG', '联系核实标志', 'VARCHAR', 1),
      date('OPEN_DATE', '开户日期'), f('BRANCH_CODE', '开户网点代码', 'VARCHAR', 12),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 1), f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { ACCOUNT_NO: '6217001234567890003', HOLDER_NAME: '陈七', HOLDER_ID: '310101194001011111', AGENT_NAME: '陈八', AGENT_ID: '310101197002022222', AUTH_DOC_TYPE: 'POA', RELATION: '亲属', VERIFY_FLAG: 'Y', OPEN_DATE: '2026-10-20', BRANCH_CODE: '313100000001', ACTIONTYPE: 'A', REMARK: '代理人持授权书办理' },
      { ACCOUNT_NO: '6217001234567890004', HOLDER_NAME: 'ANNA', HOLDER_ID: 'E12345678', AGENT_NAME: 'LI MING', AGENT_ID: '310101198803033333', AUTH_DOC_TYPE: 'POA_NOTARIZED', RELATION: '委托', VERIFY_FLAG: 'Y', OPEN_DATE: '2026-10-24', BRANCH_CODE: '313100000002', ACTIONTYPE: 'A', REMARK: '境外人士公证委托开户' }
    ]
  },

  // ===================== 9. 税收账户（TAX） =====================
  {
    module: 'TAX_ACCOUNT', modelCode: 'TAX_PAY',
    modelName: '电子缴款书税款缴纳明细表',
    table: 'RPT_TAX_PAY',
    remark: '财税库银横向联网：电子缴款书基本要素，含纳税人、缴款账户、预算科目、税种金额等',
    fields: [
      f('TAX_ORG_CODE', '征收机关代码', 'VARCHAR', 12), f('TAX_NO', '缴款书编号', 'VARCHAR', 64),
      date('PAY_DATE', '缴款日期'), f('TAXPAYER_NAME', '纳税人名称', 'VARCHAR', 128),
      f('TAXPAYER_ID', '纳税人识别号', 'VARCHAR', 32), f('PAYER_ACCT', '缴款人账号', 'VARCHAR', 64),
      f('PAYER_BANK', '开户银行', 'VARCHAR', 128), f('TREASURY', '收款国库', 'VARCHAR', 128),
      f('BUDGET_LEVEL', '预算级次', 'VARCHAR', 8), f('BUDGET_SUBJECT', '预算科目', 'VARCHAR', 32),
      f('TAX_TYPE', '税种', 'VARCHAR', 32), amt('TAX_AMT', '缴纳金额'),
      f('TAX_PERIOD', '所属时期', 'VARCHAR', 16), date('DUE_DATE', '限缴日期'),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { TAX_ORG_CODE: '311010000', TAX_NO: 'TAX202610000001', PAY_DATE: '2026-10-15', TAXPAYER_NAME: '上海示例制造有限公司', TAXPAYER_ID: '91310100100000001X', PAYER_ACCT: '310100000001', PAYER_BANK: '工商银行上海分行', TREASURY: '国家金库上海市分库', BUDGET_LEVEL: '01', BUDGET_SUBJECT: '1010101', TAX_TYPE: '增值税', TAX_AMT: 286000.00, TAX_PERIOD: '202609', DUE_DATE: '2026-10-25', REMARK: '电子缴税付款凭证' },
      { TAX_ORG_CODE: '311010000', TAX_NO: 'TAX202610000002', PAY_DATE: '2026-10-18', TAXPAYER_NAME: '上海示例服务有限公司', TAXPAYER_ID: '91310100100000002Y', PAYER_ACCT: '310100000002', PAYER_BANK: '中国银行上海分行', TREASURY: '国家金库上海市分库', BUDGET_LEVEL: '01', BUDGET_SUBJECT: '1010401', TAX_TYPE: '企业所得税', TAX_AMT: 540000.00, TAX_PERIOD: '202609', DUE_DATE: '2026-10-25', REMARK: '季度预缴' }
    ]
  },
  {
    module: 'TAX_ACCOUNT', modelCode: 'TAX_REFUND',
    modelName: '电子退库书登记表',
    table: 'RPT_TAX_REFUND',
    remark: '财税库银横向联网：电子退库书编号、收款人、退库金额、原缴款书编号与退库原因',
    fields: [
      f('REFUND_NO', '电子退库书编号', 'VARCHAR', 64), date('REFUND_DATE', '退库日期'),
      f('PAYEE_NAME', '收款人名称', 'VARCHAR', 128), f('PAYEE_BANK', '收款人开户银行', 'VARCHAR', 128),
      f('PAYEE_ACCT', '收款人账号', 'VARCHAR', 64), f('TAXPAYER_ID', '纳税人识别号', 'VARCHAR', 32),
      amt('REFUND_AMT', '退库金额'), f('BUDGET_LEVEL', '预算级次', 'VARCHAR', 8),
      f('BUDGET_SUBJECT', '预算科目', 'VARCHAR', 32), f('TREASURY', '退款国库', 'VARCHAR', 128),
      f('APPROVE_ORG', '审批机关', 'VARCHAR', 128), f('APPROVE_NO', '批准文号', 'VARCHAR', 64),
      f('ORIG_TAX_NO', '原缴款书编号', 'VARCHAR', 64), f('REFUND_REASON', '退库原因', 'VARCHAR', 200),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      { REFUND_NO: 'REF202610000001', REFUND_DATE: '2026-10-22', PAYEE_NAME: '上海示例制造有限公司', PAYEE_BANK: '工商银行上海分行', PAYEE_ACCT: '310100000001', TAXPAYER_ID: '91310100100000001X', REFUND_AMT: 18600.00, BUDGET_LEVEL: '01', BUDGET_SUBJECT: '1010101', TREASURY: '国家金库上海市分库', APPROVE_ORG: '上海市税务局', APPROVE_NO: 'SH2026100088', ORIG_TAX_NO: 'TAX202608000011', REFUND_REASON: '多缴税款退库', REMARK: '电子退库书' },
      { REFUND_NO: 'REF202610000002', REFUND_DATE: '2026-10-28', PAYEE_NAME: '上海示例进出口有限公司', PAYEE_BANK: '中国银行上海分行', PAYEE_ACCT: '310100000003', TAXPAYER_ID: '91310100100000003Z', REFUND_AMT: 92500.00, BUDGET_LEVEL: '01', BUDGET_SUBJECT: '1010101', TREASURY: '国家金库上海市分库', APPROVE_ORG: '上海市税务局', APPROVE_NO: 'SH2026100102', ORIG_TAX_NO: 'TAX202609000023', REFUND_REASON: '出口退税', REMARK: '电子退库书' }
    ]
  }
]

const SYS_COLS = ['ID', 'LOAD_DT', 'BATCH_ID', 'DELETED', 'CREATE_BY', 'CREATE_TIME', 'UPDATE_BY', 'UPDATE_TIME']

function sqlValue(field, value) {
  if (value === undefined || value === null || value === '') {
    return ['DECIMAL', 'INTEGER', 'BIGINT'].includes(field.type) ? '0' : "''"
  }
  if (['DECIMAL', 'INTEGER', 'BIGINT'].includes(field.type)) return String(value)
  return "'" + String(value).replace(/'/g, "''") + "'"
}

function buildProcSql(d) {
  const table = d.table + '_R'
  const proc = 'PROC_' + d.table.replace(/^RPT_/, '')
  const cols = [...d.fields, ...SYS_COLS.map(c => f(c, '', 'VARCHAR', 32))]
  const colList = cols.map(x => x.code).join(', ')
  const valueRows = d.rows.map((row, i) => {
    const vals = d.fields.map(fd => sqlValue(fd, row[fd.code]))
    vals.push("'SAMPLE" + (i + 1) + "'", 'p_load_dt', "''", '0', "'SYSTEM'",
      "'2026-01-01 00:00:00'", "'SYSTEM'", "'2026-01-01 00:00:00'")
    return '(' + vals.join(', ') + ')'
  })
  return `CREATE PROCEDURE ${proc}(IN p_load_dt DATE) BEGIN\n` +
    `  DELETE FROM ${table} WHERE LOAD_DT = p_load_dt;\n` +
    `  INSERT INTO ${table} (${colList}) VALUES\n    ` + valueRows.join(',\n    ') + `;\n` +
    `END`
}

async function login() {
  const r = await post('/auth/login', { username: USER, password: PASS })
  if (!r || !r.data || !r.data.token) throw new Error('登录失败: ' + JSON.stringify(r))
  token = r.data.token
}

function isGbaseError(msg) {
  return /gbase|connect|timeout|refused|通讯|连接|未连通|通信|系统内部错误/i.test(String(msg || ''))
}

/** 用现有报表的数据查看接口探测业务库是否可达（接口离线降级，不抛异常） */
async function probeGbase() {
  const r = await get('/report/data/todo-view?modelId=FALZ01MWYAZM6E0P8KHBAGC9EK000000&period=20261031')
  return !(r.data && r.data.offline === true)
}

async function saveModelMeta(d, moduleId) {
  const id = newId(d.modelCode)
  const r = await post('/meta/model', {
    id, moduleId, modelCode: d.modelCode, modelName: d.modelName,
    tableName: d.table, dataLayer: 'GBASE', status: 1, remark: d.remark,
    tableType: 'MAIN', sortNo: 1
  })
  if (r.code !== 0) throw new Error(`保存模型元数据失败 ${d.modelCode}: ${r.message}`)
  return id
}

async function ensureModel(d) {
  const moduleId = MODULES[d.module].id
  const list = await get(`/meta/model/list?parentField=moduleId&parentValue=${moduleId}`)
  const existing = (list.data || []).find(m => m.modelCode === d.modelCode)
  if (existing) return { id: existing.id, created: false, physical: gbaseOnline }

  // 优先走页面“新增”接口（会建空 _R/_L 表）
  if (gbaseOnline) {
    const r = await post('/meta/model/create', {
      model: {
        moduleId, modelCode: d.modelCode, modelName: d.modelName,
        tableName: d.table, dataLayer: 'GBASE', status: 1, remark: d.remark,
        tableType: 'MAIN', sortNo: 1
      },
      shortName: MODULES[d.module].short
    })
    if (r.code === 0) return { id: null, created: true, physical: true }
    if (!isGbaseError(r.message)) throw new Error(`新增模型失败 ${d.modelCode}: ${r.message}`)
    gbaseOnline = false
  }
  // GBase 不可达：回退到页面的模型保存接口，仅落元数据
  return { id: await saveModelMeta(d, moduleId), created: true, physical: false }
}

async function ensureFields(d, modelId) {
  let exist = new Set()
  if (modelId) {
    const list = await get(`/meta/field/list?parentField=modelId&parentValue=${modelId}`)
    exist = new Set((list.data || []).map(x => (x.fieldCode || '').toUpperCase()))
  }
  let added = 0, synced = 0
  for (let i = 0; i < d.fields.length; i++) {
    const fd = d.fields[i]
    if (exist.has(fd.code)) continue
    const body = {
      modelId, fieldCode: fd.code, fieldName: fd.name,
      dataType: fd.type, dataLength: fd.len || null, dataPrecision: fd.scale,
      nullable: 1, primaryKeyFlg: 0, sortNo: i + 1, status: 1
    }
    // 业务库在线走页面“字段定义”新增接口（同步 ALTER 物理表）；离线走通用保存仅落元数据，
    // 避免每个字段都等待一次 GBase 连接超时。
    const r = gbaseOnline
      ? await post('/meta/field/add', body)
      : await post('/meta/field', { ...body, id: newId(fd.code) })
    if (r.code !== 0) throw new Error(`新增字段失败 ${d.modelCode}.${fd.code}: ${r.message}`)
    added++
    if (r.data === true) synced++
  }
  return { added, synced }
}

/** GBase 在线时幂等补齐物理表（含字段）与默认过程；已存在的表忽略 CREATE IF NOT EXISTS */
async function ensurePhysical(d) {
  if (!gbaseOnline) return false
  const columns = [{ fieldCode: 'ID', dataType: 'VARCHAR', dataLength: 32, nullable: 0, primaryKey: 1 }]
  for (const fd of d.fields) {
    columns.push({
      fieldCode: fd.code, dataType: fd.type, dataLength: fd.len || null,
      decimalScale: fd.scale, nullable: 1, primaryKey: 0
    })
  }
  const r = await post('/meta/module/generate-table', {
    modelId: d.modelCode, tableName: d.table, dataLayer: 'GBASE',
    shortName: MODULES[d.module].short, columns, sampleRows: d.rows
  })
  if (r.code !== 0) {
    if (isGbaseError(r.message)) { gbaseOnline = false; return false }
    throw new Error(`建物理表失败 ${d.table}: ${r.message}`)
  }
  return true
}

/** 确保模块当期报送批次存在，用于装载初始数据到 _L */
async function ensureBatch(moduleCode) {
  const moduleId = MODULES[moduleCode].id
  const page = await get(`/report/batch/page?moduleId=${moduleId}&pageNum=1&pageSize=100`)
  const found = ((page.data || {}).records || []).find(b =>
    ['202610', '20261031', '20261126'].includes(b.period))
  if (found) return found.id
  const r = await post('/report/batch', { moduleId, period: '20261031', remark: '扩充报表测试数据装载批次' })
  if (r.code !== 0) throw new Error(`建批次失败 ${moduleCode}: ${r.message}`)
  return r.data
}

/** 走页面装载接口：写 _L → 调过程产 _R → 快照回 _L，使初始数据与现有报表一致 */
async function ensureInitialData(d, modelId) {
  if (!gbaseOnline) return 0
  const batchId = await ensureBatch(d.module)
  const existing = await post('/report/data/page', { batchId, modelId, pageNum: 1, pageSize: 1 })
  if (existing.data && Number(existing.data.total || 0) > 0) return -1
  const r = await post(`/report/load/import?batchId=${batchId}&modelId=${modelId}`, d.rows)
  if (r.code !== 0) throw new Error(`装载初始数据失败 ${d.modelCode}: ${r.message}`)
  return Number(r.data || 0)
}

async function ensureProc(d, modelId) {
  const procName = 'PROC_' + d.table.replace(/^RPT_/, '')
  const list = await get('/meta/proc/list')
  const old = (list.data || []).find(p => p.procCode === procName || p.procName === procName)
  const r = await post('/meta/proc?deploy=false', {
    id: old ? old.id : undefined,
    procCode: procName, procName, modelId, dbType: 'GBASE', status: 1,
    procSql: buildProcSql(d), remark: d.remark
  })
  if (r.code !== 0) throw new Error(`保存加工配置失败 ${d.modelCode}: ${r.message}`)
  const after = await get('/meta/proc/list')
  const saved = (after.data || []).find(p => p.procCode === procName || p.procName === procName)
  return saved
}

async function deployProc(proc) {
  if (!proc || !gbaseOnline) return false
  const r = await post('/meta/proc/deploy/' + proc.id, {})
  if (r.code === 0) return true
  if (isGbaseError(r.message)) { gbaseOnline = false; return false }
  throw new Error(`部署过程失败 ${proc.procName}: ${r.message}`)
}

async function main() {
  await login()
  gbaseOnline = await probeGbase()
  console.log(`业务库（GBase）：${gbaseOnline ? '在线' : '离线（仅落元数据，物理表/过程待部署）'}`)
  console.log(`开始通过接口扩充报表：${DESIGNS.length} 张新增\n`)
  let ok = 0
  for (const d of DESIGNS) {
    const m = await ensureModel(d)
    // /meta/model/create 由数据库生成 ID，回查一次
    let modelId = m.id
    if (!modelId) {
      const list = await get(`/meta/model/list?parentField=moduleId&parentValue=${MODULES[d.module].id}`)
      modelId = (list.data || []).find(x => x.modelCode === d.modelCode)?.id
    }
    if (!modelId) throw new Error(`未取得模型 ID: ${d.modelCode}`)
    const fstat = await ensureFields(d, modelId)
    const physical = await ensurePhysical(d)
    const proc = await ensureProc(d, modelId)
    const deployed = await deployProc(proc)
    const loaded = await ensureInitialData(d, modelId)
    if (!deployed && !(m.physical || physical)) pending.push({ table: d.table, proc: proc?.procName, modelId })
    ok++
    console.log(`${String(ok).padStart(2)}. ${d.modelCode.padEnd(16)} ${d.table.padEnd(20)} ` +
      `字段:${String(fstat.added).padStart(2)} 物理表:${(m.physical || physical) ? '已建' : '待建'} ` +
      `过程:${proc?.procName} 部署:${deployed ? '成功' : '待部署'} 初始数据:${loaded < 0 ? '已存在' : loaded + '行'}`)
  }
  const all = await get('/meta/model/list')
  const reportCount = (all.data || []).filter(x => String(x.tableName || '').startsWith('RPT_')).length
  console.log(`\n完成：报表模型 ${reportCount} 张（原 18 + 新增 ${DESIGNS.length}）`)
  if (pending.length) {
    console.log(`GBase 不可达，${pending.length} 张表的物理表/存储过程待部署；GBase 恢复后重跑本脚本即可自动补齐。`)
  }
}

main().catch(e => {
  console.error('执行失败:', e.message)
  process.exit(1)
})
