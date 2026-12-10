#!/usr/bin/env node
/**
 * 报送模块报表模型与演示数据初始化
 *
 * 依据各监管机构官方报送要求，为 9 个报送模块各设计 2 张报表（合计 18 张）：
 *   1. 建元数据模型（SYS_META_MODEL）
 *   2. 建字段（SYS_META_FIELD）
 *   3. 动态建物理表（/meta/module/generate-table）
 *   4. 建当期报送批次
 *   5. 写入演示数据（走 /report/data/save，受校验引擎接管）
 *
 * 幂等：模型/字段/批次/数据均已存在时跳过；表已存在时忽略建表报错。
 *
 * 用法：node scripts/seed-report-models.mjs
 */

const BASE = process.env.API_BASE || 'http://127.0.0.1:8810/api'
const USER = process.env.API_USER || 'admin'
const PASS = process.env.API_PASS || 'Admin@123456'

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

/** 字段定义：[字段编码, 中文名, 类型, 长度, 小数位] */
const f = (code, name, type = 'VARCHAR', len = 64, scale = null) => ({ code, name, type, len, scale })

const SHORT_NAMES = {
  FIN_ASSET_LIAB: 'FAL',
  FCASH_DEPOSIT: 'FCASH',
  CARD_OVERSEAS_TXN: 'CARD',
  FX_ACCOUNT: 'FXACCT',
  NONRESIDENT_TRANSFER: 'NRA',
  FX_SETTLEMENT_LARGE: 'SETTLE',
  SUSPECT_FX_VIOLATION: 'VIO',
  PERSONAL_BANK_ACCOUNT: 'PBA',
  TAX_ACCOUNT: 'TAX'
}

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

const BATCH_PERIOD = {
  CARD_OVERSEAS_TXN: '20261126'
}
const DEFAULT_PERIOD = '202610'

const DESIGNS = [
  // ===================== 1. 对外金融资产负债及交易统计 =====================
  {
    module: 'FIN_ASSET_LIAB',
    modelCode: 'FAL_Z01',
    modelName: 'Z01 申报主体基本情况表',
    table: 'RPT_FAL_Z01_BASE',
    remark: '依据《对外金融资产负债及交易统计制度》，月后10日内报送，零报送制度；每月均须报送Z01/Z02表',
    fields: [
      f('OBJCODE', '申报主体代码', 'VARCHAR', 32),
      f('BUOCMONTH', '报告期', 'VARCHAR', 8),
      f('Z0101NAME', '申报主体名称', 'VARCHAR', 200),
      f('Z0101TYPE', '申报主体类别', 'VARCHAR', 8),
      f('Z0102', '证照类别', 'VARCHAR', 8),
      f('Z0103', '证照号码', 'VARCHAR', 64),
      f('Z0104', '金融机构代码', 'VARCHAR', 32),
      f('Z0110', 'SWIFT代码', 'VARCHAR', 16),
      f('Z0111', '经济类型', 'VARCHAR', 8),
      f('Z0112', '所属行业标识码', 'VARCHAR', 8),
      f('Z0113', '注册地国家/地区代码', 'VARCHAR', 8),
      f('ACTIONTYPE', '操作类型', 'VARCHAR', 8),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        OBJCODE: '313100000001', BUOCMONTH: '202610', Z0101NAME: '中国工商银行股份有限公司北京市分行',
        Z0101TYPE: 'F', Z0102: '10', Z0103: '91110000100000001X', Z0104: '313100000001',
        Z0110: 'ICBKCNBJ', Z0111: '10', Z0112: 'J66', Z0113: 'CHN', ACTIONTYPE: 'A',
        REMARK: '月度常规报送'
      },
      {
        OBJCODE: '313100000002', BUOCMONTH: '202610', Z0101NAME: '中国银行股份有限公司上海市分行',
        Z0101TYPE: 'F', Z0102: '10', Z0103: '91310000100000002Y', Z0104: '313100000002',
        Z0110: 'BKCHCNBJ300', Z0111: '10', Z0112: 'J66', Z0113: 'CHN', ACTIONTYPE: 'A',
        REMARK: '月度常规报送'
      },
      {
        OBJCODE: '313100000003', BUOCMONTH: '202610', Z0101NAME: '招商银行股份有限公司深圳市分行',
        Z0101TYPE: 'F', Z0102: '10', Z0103: '91440300100000003Z', Z0104: '313100000003',
        Z0110: 'CMBCCNBS', Z0111: '10', Z0112: 'J66', Z0113: 'CHN', ACTIONTYPE: 'A',
        REMARK: '当月无对外业务，零报送'
      }
    ]
  },
  {
    module: 'FIN_ASSET_LIAB',
    modelCode: 'FAL_D04',
    modelName: 'D04 应收款及预付款表（资产）',
    table: 'RPT_FAL_D04_RECV',
    remark: 'D04表：应收款及预付款（不含应收利息和货物贸易应收/预付款）。校验关系：本月末余额-上月末余额=非交易变动+净发生额',
    fields: [
      f('OBJCODE', '申报主体代码', 'VARCHAR', 32),
      f('BUOCMONTH', '报告期', 'VARCHAR', 8),
      f('SNOCODE', '数据自编码', 'VARCHAR', 32),
      f('D0401', '对方国家/地区代码', 'VARCHAR', 8),
      f('D0402', '对方部门代码', 'VARCHAR', 8),
      f('D0403', '对方与本机构关系', 'VARCHAR', 8),
      f('D0404', '原始期限', 'VARCHAR', 8),
      f('D0405', '原始币种', 'VARCHAR', 8),
      f('D0406', '上月末余额', 'DECIMAL', 18, 2),
      f('D0407', '本月末余额', 'DECIMAL', 18, 2),
      f('D0408', '本月非交易变动', 'DECIMAL', 18, 2),
      f('D0409', '本月净发生额', 'DECIMAL', 18, 2),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        OBJCODE: '313100000001', BUOCMONTH: '202610', SNOCODE: 'D04-0001', D0401: 'USA', D0402: '2',
        D0403: '0', D0404: 'S', D0405: 'USD', D0406: 12500000.00, D0407: 13250000.00,
        D0408: 50000.00, D0409: 700000.00, REMARK: '境外同业拆放应收款'
      },
      {
        OBJCODE: '313100000001', BUOCMONTH: '202610', SNOCODE: 'D04-0002', D0401: 'HKG', D0402: '3',
        D0403: '0', D0404: 'L', D0405: 'USD', D0406: 8600000.00, D0407: 8600000.00,
        D0408: 0.00, D0409: 0.00, REMARK: '境外子公司长期应收款'
      },
      {
        OBJCODE: '313100000002', BUOCMONTH: '202610', SNOCODE: 'D04-0003', D0401: 'SGP', D0402: '2',
        D0403: '1', D0404: 'S', D0405: 'USD', D0406: 3200000.00, D0407: 2950000.00,
        D0408: -20000.00, D0409: -230000.00, REMARK: '联行往来应收款'
      }
    ]
  },

  // ===================== 2. 机构外币现钞存取报送 =====================
  {
    module: 'FCASH_DEPOSIT',
    modelCode: 'FCASH_DETAIL',
    modelName: '机构外币现钞存取明细表',
    table: 'RPT_FCASH_DETAIL',
    remark: '依据汇发〔2019〕1号，报送范围：机构外币现钞结汇、存入账户、购汇后直接提钞、从外汇账户提钞',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('BIZ_NO', '业务编号', 'VARCHAR', 32),
      f('TXN_DATE', '交易日期', 'DATE'),
      f('BIZ_TYPE', '业务类型代码', 'VARCHAR', 16),
      f('CURRENCY', '现钞币种', 'VARCHAR', 8),
      f('CASH_AMOUNT', '现钞金额', 'DECIMAL', 18, 2),
      f('USD_AMOUNT', '折美元金额', 'DECIMAL', 18, 2),
      f('CASH_SOURCE_CODE', '现钞来源代码', 'VARCHAR', 8),
      f('CASH_USE_CODE', '现钞用途代码', 'VARCHAR', 8),
      f('ACCOUNT_TYPE_CODE', '账户性质代码', 'VARCHAR', 8),
      f('ACCOUNT_NO', '外汇账号', 'VARCHAR', 40),
      f('CLIENT_NAME', '客户名称', 'VARCHAR', 200),
      f('CLIENT_ID', '客户证件号码', 'VARCHAR', 40),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', BIZ_NO: 'CS2026100001', TXN_DATE: '2026-10-09', BIZ_TYPE: 'CASH_EXCHANGE',
        CURRENCY: 'USD', CASH_AMOUNT: 20000.00, USD_AMOUNT: 20000.00, CASH_SOURCE_CODE: '01',
        CASH_USE_CODE: '', ACCOUNT_TYPE_CODE: '', ACCOUNT_NO: '', CLIENT_NAME: '中远海运国际贸易有限公司',
        CLIENT_ID: '91310000100012345A', REMARK: '汇路不畅国家货物贸易收钞结汇'
      },
      {
        ORG_CODE: '313100000001', BIZ_NO: 'CS2026100002', TXN_DATE: '2026-10-14', BIZ_TYPE: 'CASH_DEPOSIT',
        CURRENCY: 'USD', CASH_AMOUNT: 15000.00, USD_AMOUNT: 15000.00, CASH_SOURCE_CODE: '03',
        CASH_USE_CODE: '', ACCOUNT_TYPE_CODE: '1101', ACCOUNT_NO: '110100987654321',
        CLIENT_NAME: '上海远洋渔业有限公司', CLIENT_ID: '91310000100054321B', REMARK: '已提取未使用完现钞存回原账户'
      },
      {
        ORG_CODE: '313100000002', BIZ_NO: 'CS2026100003', TXN_DATE: '2026-10-21', BIZ_TYPE: 'CASH_PURCHASE',
        CURRENCY: 'USD', CASH_AMOUNT: 30000.00, USD_AMOUNT: 30000.00, CASH_SOURCE_CODE: '',
        CASH_USE_CODE: '04', ACCOUNT_TYPE_CODE: '', ACCOUNT_NO: '', CLIENT_NAME: '中交第三航务工程局有限公司',
        CLIENT_ID: '91310100100067890C', REMARK: '公务出国团组提取现钞，人均1万美元以内'
      },
      {
        ORG_CODE: '313100000002', BIZ_NO: 'CS2026100004', TXN_DATE: '2026-10-26', BIZ_TYPE: 'CASH_WITHDRAW',
        CURRENCY: 'HKD', CASH_AMOUNT: 80000.00, USD_AMOUNT: 10256.41, CASH_SOURCE_CODE: '',
        CASH_USE_CODE: '02', ACCOUNT_TYPE_CODE: '1101', ACCOUNT_NO: '110100123456789',
        CLIENT_NAME: '深圳市免税商品经营有限公司', CLIENT_ID: '91440300100011111D', REMARK: '免税店找零备用金提取'
      }
    ]
  },
  {
    module: 'FCASH_DEPOSIT',
    modelCode: 'FCASH_SUMMARY',
    modelName: '机构外币现钞存取汇总表',
    table: 'RPT_FCASH_SUMMARY',
    remark: '按机构、报告期、币种汇总，合计校验：结汇+存钞+购汇提钞+账户提钞=折美元合计',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('PERIOD', '报告期', 'VARCHAR', 8),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('EXCHANGE_AMT', '现钞结汇金额', 'DECIMAL', 18, 2),
      f('DEPOSIT_AMT', '存钞金额', 'DECIMAL', 18, 2),
      f('PURCHASE_CASH_AMT', '购汇提钞金额', 'DECIMAL', 18, 2),
      f('WITHDRAW_AMT', '账户提钞金额', 'DECIMAL', 18, 2),
      f('USD_TOTAL', '折美元合计', 'DECIMAL', 18, 2),
      f('BIZ_COUNT', '业务笔数', 'INTEGER', null),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', PERIOD: '202610', CURRENCY: 'USD', EXCHANGE_AMT: 20000.00,
        DEPOSIT_AMT: 15000.00, PURCHASE_CASH_AMT: 0.00, WITHDRAW_AMT: 0.00,
        USD_TOTAL: 35000.00, BIZ_COUNT: 2, REMARK: '北京分行现钞汇总'
      },
      {
        ORG_CODE: '313100000002', PERIOD: '202610', CURRENCY: 'USD', EXCHANGE_AMT: 0.00,
        DEPOSIT_AMT: 0.00, PURCHASE_CASH_AMT: 30000.00, WITHDRAW_AMT: 0.00,
        USD_TOTAL: 30000.00, BIZ_COUNT: 1, REMARK: '上海分行公务出国提钞'
      },
      {
        ORG_CODE: '313100000002', PERIOD: '202610', CURRENCY: 'HKD', EXCHANGE_AMT: 0.00,
        DEPOSIT_AMT: 0.00, PURCHASE_CASH_AMT: 0.00, WITHDRAW_AMT: 80000.00,
        USD_TOTAL: 10256.41, BIZ_COUNT: 1, REMARK: '免税店备用金'
      }
    ]
  },

  // ===================== 3. 银行卡境外交易报送 =====================
  {
    module: 'CARD_OVERSEAS_TXN',
    modelCode: 'CARD_CASH',
    modelName: '银行卡境外提现明细表',
    table: 'RPT_CARD_CASH',
    remark: '依据汇发〔2017〕29号，采集范围：境内银行卡在境外金融机构柜台和ATM发生的全部提现交易，T+1报送',
    fields: [
      f('ISSUER_CODE', '发卡行标识码', 'VARCHAR', 32),
      f('CARD_NO', '银行卡号（脱敏）', 'VARCHAR', 32),
      f('TXN_SERIAL', '交易流水号', 'VARCHAR', 40),
      f('TXN_TIME', '交易日期时间', 'TIMESTAMP'),
      f('TXN_AMOUNT', '交易金额', 'DECIMAL', 18, 2),
      f('TXN_CURRENCY', '交易币种', 'VARCHAR', 8),
      f('CNY_AMOUNT', '折人民币金额', 'DECIMAL', 18, 2),
      f('COUNTRY_CODE', '交易国家/地区代码', 'VARCHAR', 8),
      f('WITHDRAW_CHANNEL', '提现渠道', 'VARCHAR', 16),
      f('CLEAR_CHANNEL', '银行卡清算渠道', 'VARCHAR', 16),
      f('ACQUIRER_ID', '收单机构标识', 'VARCHAR', 32),
      f('CARDHOLDER_TYPE', '持卡人类型', 'VARCHAR', 8),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ISSUER_CODE: '313100000001', CARD_NO: '622202******1234', TXN_SERIAL: 'CW202611260001',
        TXN_TIME: '2026-11-26 09:12:35', TXN_AMOUNT: 50000.00, TXN_CURRENCY: 'JPY',
        CNY_AMOUNT: 2385.50, COUNTRY_CODE: 'JPN', WITHDRAW_CHANNEL: 'ATM',
        CLEAR_CHANNEL: 'UNIONPAY', ACQUIRER_ID: 'JPMUFG0001', CARDHOLDER_TYPE: 'PERSONAL', REMARK: '东京三菱UFJ ATM取现'
      },
      {
        ISSUER_CODE: '313100000001', CARD_NO: '622202******5678', TXN_SERIAL: 'CW202611260002',
        TXN_TIME: '2026-11-26 14:40:02', TXN_AMOUNT: 1000.00, TXN_CURRENCY: 'USD',
        CNY_AMOUNT: 7120.00, COUNTRY_CODE: 'USA', WITHDRAW_CHANNEL: 'COUNTER',
        CLEAR_CHANNEL: 'VISA', ACQUIRER_ID: 'BOFAUS3N', CARDHOLDER_TYPE: 'PERSONAL', REMARK: '纽约柜台取现'
      },
      {
        ISSUER_CODE: '313100000002', CARD_NO: '622202******9012', TXN_SERIAL: 'CW202611260003',
        TXN_TIME: '2026-11-26 20:05:47', TXN_AMOUNT: 3000.00, TXN_CURRENCY: 'HKD',
        CNY_AMOUNT: 2760.00, COUNTRY_CODE: 'HKG', WITHDRAW_CHANNEL: 'ATM',
        CLEAR_CHANNEL: 'MASTERCARD', ACQUIRER_ID: 'HSBCHKHH', CARDHOLDER_TYPE: 'PERSONAL', REMARK: '香港ATM取现'
      }
    ]
  },
  {
    module: 'CARD_OVERSEAS_TXN',
    modelCode: 'CARD_PURCHASE',
    modelName: '银行卡境外消费明细表',
    table: 'RPT_CARD_PURCHASE',
    remark: '采集范围：境内银行卡在境外实体和网络特约商户发生的单笔等值1000元人民币（不含）以上消费交易',
    fields: [
      f('ISSUER_CODE', '发卡行标识码', 'VARCHAR', 32),
      f('CARD_NO', '银行卡号（脱敏）', 'VARCHAR', 32),
      f('TXN_SERIAL', '交易流水号', 'VARCHAR', 40),
      f('TXN_TIME', '交易日期时间', 'TIMESTAMP'),
      f('TXN_AMOUNT', '交易金额', 'DECIMAL', 18, 2),
      f('TXN_CURRENCY', '交易币种', 'VARCHAR', 8),
      f('CNY_AMOUNT', '折人民币金额', 'DECIMAL', 18, 2),
      f('COUNTRY_CODE', '交易国家/地区代码', 'VARCHAR', 8),
      f('MERCHANT_NAME', '商户名称', 'VARCHAR', 200),
      f('MCC', '商户类别码', 'VARCHAR', 8),
      f('TXN_CHANNEL', '交易渠道', 'VARCHAR', 16),
      f('CLEAR_CHANNEL', '银行卡清算渠道', 'VARCHAR', 16),
      f('REFUND_FLAG', '是否退货', 'VARCHAR', 4),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ISSUER_CODE: '313100000001', CARD_NO: '622202******1234', TXN_SERIAL: 'CP202611260001',
        TXN_TIME: '2026-11-26 11:23:10', TXN_AMOUNT: 2380.00, TXN_CURRENCY: 'EUR',
        CNY_AMOUNT: 18360.00, COUNTRY_CODE: 'FRA', MERCHANT_NAME: 'GALERIES LAFAYETTE',
        MCC: '5311', TXN_CHANNEL: 'POS', CLEAR_CHANNEL: 'UNIONPAY', REFUND_FLAG: 'N', REMARK: '巴黎老佛爷百货'
      },
      {
        ISSUER_CODE: '313100000001', CARD_NO: '622202******5678', TXN_SERIAL: 'CP202611260002',
        TXN_TIME: '2026-11-26 16:02:44', TXN_AMOUNT: 520.00, TXN_CURRENCY: 'USD',
        CNY_AMOUNT: 3702.40, COUNTRY_CODE: 'USA', MERCHANT_NAME: 'AMAZON.COM',
        MCC: '5969', TXN_CHANNEL: 'ONLINE', CLEAR_CHANNEL: 'VISA', REFUND_FLAG: 'N', REMARK: '网络消费'
      },
      {
        ISSUER_CODE: '313100000002', CARD_NO: '622202******9012', TXN_SERIAL: 'CP202611260003',
        TXN_TIME: '2026-11-26 21:15:09', TXN_AMOUNT: 8800.00, TXN_CURRENCY: 'HKD',
        CNY_AMOUNT: 8096.00, COUNTRY_CODE: 'HKG', MERCHANT_NAME: '周大福珠寶銅鑼灣店',
        MCC: '5944', TXN_CHANNEL: 'POS', CLEAR_CHANNEL: 'MASTERCARD', REFUND_FLAG: 'N', REMARK: '珠宝首饰消费'
      }
    ]
  },

  // ===================== 4. 外汇账户数据报送 =====================
  {
    module: 'FX_ACCOUNT',
    modelCode: 'FXACCT_OPEN',
    modelName: '外汇账户开销户信息表',
    table: 'RPT_FXACCT_OPEN',
    remark: '依据外汇账户数据采集要求，报送境内非银行机构、境外机构及境外个人外汇账户的开户、关户信息',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 40),
      f('ACCOUNT_NAME', '账户名称', 'VARCHAR', 200),
      f('DEPOSITOR_NAME', '存款人名称', 'VARCHAR', 200),
      f('DEPOSITOR_CODE', '存款人代码', 'VARCHAR', 32),
      f('ACCOUNT_TYPE_CODE', '账户性质代码', 'VARCHAR', 8),
      f('ACCOUNT_CATEGORY', '账户类别', 'VARCHAR', 16),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('OPEN_DATE', '开户日期', 'DATE'),
      f('CLOSE_DATE', '关户日期', 'DATE'),
      f('SAFE_APPROVAL_NO', '外汇局批件号/备案表号', 'VARCHAR', 40),
      f('ACCOUNT_STATUS', '账户状态', 'VARCHAR', 8),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: '110100987654321', ACCOUNT_NAME: '中远海运国际贸易有限公司',
        DEPOSITOR_NAME: '中远海运国际贸易有限公司', DEPOSITOR_CODE: '91310000100012345A',
        ACCOUNT_TYPE_CODE: '1101', ACCOUNT_CATEGORY: 'FX_SETTLE', CURRENCY: 'USD',
        OPEN_DATE: '2026-10-08', ACCOUNT_STATUS: 'OPEN', SAFE_APPROVAL_NO: 'N/A', REMARK: '经常项目外汇结算账户'
      },
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: 'NRA110100555666777', ACCOUNT_NAME: 'HONGKONG TRADING CO., LIMITED',
        DEPOSITOR_NAME: 'HONGKONG TRADING CO., LIMITED', DEPOSITOR_CODE: 'SPC0000123456',
        ACCOUNT_TYPE_CODE: '3400', ACCOUNT_CATEGORY: 'NRA', CURRENCY: 'USD',
        OPEN_DATE: '2026-10-12', ACCOUNT_STATUS: 'OPEN', SAFE_APPROVAL_NO: 'N/A', REMARK: '境外机构境内外汇账户'
      },
      {
        ORG_CODE: '313100000002', ACCOUNT_NO: '110100123456789', ACCOUNT_NAME: '深圳市免税商品经营有限公司',
        DEPOSITOR_NAME: '深圳市免税商品经营有限公司', DEPOSITOR_CODE: '91440300100011111D',
        ACCOUNT_TYPE_CODE: '1101', ACCOUNT_CATEGORY: 'FX_SETTLE', CURRENCY: 'HKD',
        OPEN_DATE: '2025-06-01', CLOSE_DATE: '2026-10-20', ACCOUNT_STATUS: 'CLOSED',
        SAFE_APPROVAL_NO: 'N/A', REMARK: '企业迁址销户'
      }
    ]
  },
  {
    module: 'FX_ACCOUNT',
    modelCode: 'FXACCT_DAILY',
    modelName: '外汇账户每日余额及收支表',
    table: 'RPT_FXACCT_DAILY',
    remark: '采集开户、关户、每日余额、每日收入合计、每日支出合计；校验：日终余额=期初余额+收入-支出',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 40),
      f('DATA_DATE', '数据日期', 'DATE'),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('BEGIN_BALANCE', '期初余额', 'DECIMAL', 18, 2),
      f('INCOME_TOTAL', '当日收入合计', 'DECIMAL', 18, 2),
      f('EXPENSE_TOTAL', '当日支出合计', 'DECIMAL', 18, 2),
      f('END_BALANCE', '日终余额', 'DECIMAL', 18, 2),
      f('INCOME_COUNT', '收入笔数', 'INTEGER', null),
      f('EXPENSE_COUNT', '支出笔数', 'INTEGER', null),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: '110100987654321', DATA_DATE: '2026-10-31', CURRENCY: 'USD',
        BEGIN_BALANCE: 1250000.00, INCOME_TOTAL: 320000.00, EXPENSE_TOTAL: 180000.00,
        END_BALANCE: 1390000.00, INCOME_COUNT: 12, EXPENSE_COUNT: 8, REMARK: '月末日终'
      },
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: 'NRA110100555666777', DATA_DATE: '2026-10-31', CURRENCY: 'USD',
        BEGIN_BALANCE: 480000.00, INCOME_TOTAL: 150000.00, EXPENSE_TOTAL: 90000.00,
        END_BALANCE: 540000.00, INCOME_COUNT: 5, EXPENSE_COUNT: 3, REMARK: 'NRA账户月末日终'
      },
      {
        ORG_CODE: '313100000002', ACCOUNT_NO: '110100123456789', DATA_DATE: '2026-10-19', CURRENCY: 'HKD',
        BEGIN_BALANCE: 260000.00, INCOME_TOTAL: 40000.00, EXPENSE_TOTAL: 300000.00,
        END_BALANCE: 0.00, INCOME_COUNT: 2, EXPENSE_COUNT: 3, REMARK: '销户前最后一日'
      }
    ]
  },

  // ===================== 5. 非居民机构账户间境内划转报送 =====================
  {
    module: 'NONRESIDENT_TRANSFER',
    modelCode: 'NRA_TRANSFER',
    modelName: '非居民账户境内划转明细表',
    table: 'RPT_NRA_TRANSFER',
    remark: '依据境内划转数据采集要求，付款行报送基础信息与管理信息；同名账户划转交易编码929010，结汇待支付划转929070',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('DECLARE_NO', '申报号码', 'VARCHAR', 32),
      f('BIZ_NO', '业务编号', 'VARCHAR', 40),
      f('TXN_DATE', '划转日期', 'DATE'),
      f('PAYER_ACCOUNT', '付款人账号', 'VARCHAR', 40),
      f('PAYER_NAME', '付款人名称', 'VARCHAR', 200),
      f('PAYER_ACCOUNT_TYPE', '付款账户性质代码', 'VARCHAR', 8),
      f('PAYEE_ACCOUNT', '收款人账号', 'VARCHAR', 40),
      f('PAYEE_NAME', '收款人名称', 'VARCHAR', 200),
      f('PAYEE_ACCOUNT_TYPE', '收款账户性质代码', 'VARCHAR', 8),
      f('CURRENCY', '划转币种', 'VARCHAR', 8),
      f('AMOUNT', '划转金额', 'DECIMAL', 18, 2),
      f('CNY_AMOUNT', '折人民币金额', 'DECIMAL', 18, 2),
      f('TRANSACTION_CODE', '交易编码', 'VARCHAR', 8),
      f('MEMO', '交易附言', 'VARCHAR', 200),
      f('SAME_NAME_FLAG', '是否同名划转', 'VARCHAR', 4)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', DECLARE_NO: '31310000000120261012001', BIZ_NO: 'NRT20261012001',
        TXN_DATE: '2026-10-12', PAYER_ACCOUNT: 'NRA110100555666777', PAYER_NAME: 'HONGKONG TRADING CO., LIMITED',
        PAYER_ACCOUNT_TYPE: '3400', PAYEE_ACCOUNT: 'NRA110100555666888',
        PAYEE_NAME: 'HONGKONG TRADING CO., LIMITED', PAYEE_ACCOUNT_TYPE: '3400',
        CURRENCY: 'USD', AMOUNT: 200000.00, CNY_AMOUNT: 1424000.00,
        TRANSACTION_CODE: '929010', MEMO: '同名账户资金转出', SAME_NAME_FLAG: 'Y'
      },
      {
        ORG_CODE: '313100000001', DECLARE_NO: '31310000000120261018002', BIZ_NO: 'NRT20261018002',
        TXN_DATE: '2026-10-18', PAYER_ACCOUNT: 'NRA110100555666777', PAYER_NAME: 'HONGKONG TRADING CO., LIMITED',
        PAYER_ACCOUNT_TYPE: '3400', PAYEE_ACCOUNT: '110100987654321',
        PAYEE_NAME: '中远海运国际贸易有限公司', PAYEE_ACCOUNT_TYPE: '1101',
        CURRENCY: 'USD', AMOUNT: 85000.00, CNY_AMOUNT: 605200.00,
        TRANSACTION_CODE: '929070', MEMO: '支付境内货款', SAME_NAME_FLAG: 'N'
      },
      {
        ORG_CODE: '313100000002', DECLARE_NO: '31310000000220261025003', BIZ_NO: 'NRT20261025003',
        TXN_DATE: '2026-10-25', PAYER_ACCOUNT: 'NRA110100999888777', PAYER_NAME: 'GLOBAL SOURCING PTE. LTD.',
        PAYER_ACCOUNT_TYPE: '3400', PAYEE_ACCOUNT: '110100123456789',
        PAYEE_NAME: '深圳市免税商品经营有限公司', PAYEE_ACCOUNT_TYPE: '1101',
        CURRENCY: 'HKD', AMOUNT: 320000.00, CNY_AMOUNT: 294400.00,
        TRANSACTION_CODE: '929070', MEMO: '支付境内服务费', SAME_NAME_FLAG: 'N'
      }
    ]
  },
  {
    module: 'NONRESIDENT_TRANSFER',
    modelCode: 'NRA_SUMMARY',
    modelName: '非居民账户境内划转汇总表',
    table: 'RPT_NRA_SUMMARY',
    remark: '按报告期、机构、账户性质、划转方向汇总笔数与金额，用于与明细表勾稽',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('PERIOD', '报告期', 'VARCHAR', 8),
      f('ACCOUNT_TYPE_CODE', '账户性质代码', 'VARCHAR', 8),
      f('DIRECTION', '划转方向', 'VARCHAR', 16),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('BIZ_COUNT', '笔数', 'INTEGER', null),
      f('AMOUNT_TOTAL', '金额合计', 'DECIMAL', 18, 2),
      f('USD_TOTAL', '折美元合计', 'DECIMAL', 18, 2),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', PERIOD: '202610', ACCOUNT_TYPE_CODE: '3400', DIRECTION: 'OUT',
        CURRENCY: 'USD', BIZ_COUNT: 2, AMOUNT_TOTAL: 285000.00, USD_TOTAL: 285000.00, REMARK: 'NRA账户转出'
      },
      {
        ORG_CODE: '313100000001', PERIOD: '202610', ACCOUNT_TYPE_CODE: '3400', DIRECTION: 'IN',
        CURRENCY: 'USD', BIZ_COUNT: 1, AMOUNT_TOTAL: 200000.00, USD_TOTAL: 200000.00, REMARK: 'NRA同名划转转入'
      },
      {
        ORG_CODE: '313100000002', PERIOD: '202610', ACCOUNT_TYPE_CODE: '3400', DIRECTION: 'OUT',
        CURRENCY: 'HKD', BIZ_COUNT: 1, AMOUNT_TOTAL: 320000.00, USD_TOTAL: 41025.64, REMARK: 'NRA支付境内服务费'
      }
    ]
  },

  // ===================== 6. 机构大额结售汇报送 =====================
  {
    module: 'FX_SETTLEMENT_LARGE',
    modelCode: 'SETTLE_LARGE',
    modelName: '大额结售汇交易明细表',
    table: 'RPT_SETTLE_LARGE',
    remark: '依据《银行结售汇统计制度》（汇发〔2019〕26号）P02表大额结售汇交易情况，按日统计、月后5日内报送',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('TXN_DATE', '交易日期', 'DATE'),
      f('TXN_TYPE', '交易类型', 'VARCHAR', 8),
      f('CLIENT_NAME', '客户名称', 'VARCHAR', 200),
      f('CLIENT_CODE', '客户代码', 'VARCHAR', 32),
      f('SUBJECT_TYPE', '交易主体类型', 'VARCHAR', 16),
      f('STAT_ITEM_CODE', '统计项目代码', 'VARCHAR', 8),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('AMOUNT', '交易金额', 'DECIMAL', 18, 2),
      f('USD_AMOUNT', '折美元金额', 'DECIMAL', 18, 2),
      f('FUND_USE', '资金来源/用途', 'VARCHAR', 200),
      f('TRANSACTION_CODE', '涉外收支交易编码', 'VARCHAR', 8),
      f('COUNTRY_CODE', '对方国家/地区代码', 'VARCHAR', 8),
      f('BIZ_NO', '业务编号', 'VARCHAR', 40)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', TXN_DATE: '2026-10-15', TXN_TYPE: 'SETTLE', CLIENT_NAME: '中远海运国际贸易有限公司',
        CLIENT_CODE: '91310000100012345A', SUBJECT_TYPE: 'RESIDENT', STAT_ITEM_CODE: '121010',
        CURRENCY: 'USD', AMOUNT: 5000000.00, USD_AMOUNT: 5000000.00, FUND_USE: '出口收汇结汇',
        TRANSACTION_CODE: '121010', COUNTRY_CODE: 'USA', BIZ_NO: 'SL20261015001'
      },
      {
        ORG_CODE: '313100000001', TXN_DATE: '2026-10-18', TXN_TYPE: 'SELL', CLIENT_NAME: '上海远洋渔业有限公司',
        CLIENT_CODE: '91310000100054321B', SUBJECT_TYPE: 'RESIDENT', STAT_ITEM_CODE: '121010',
        CURRENCY: 'USD', AMOUNT: 3200000.00, USD_AMOUNT: 3200000.00, FUND_USE: '进口付汇购汇',
        TRANSACTION_CODE: '121010', COUNTRY_CODE: 'NOR', BIZ_NO: 'SL20261018002'
      },
      {
        ORG_CODE: '313100000002', TXN_DATE: '2026-10-22', TXN_TYPE: 'SETTLE', CLIENT_NAME: 'HONGKONG TRADING CO., LIMITED',
        CLIENT_CODE: 'SPC0000123456', SUBJECT_TYPE: 'NON_RESIDENT', STAT_ITEM_CODE: '822030',
        CURRENCY: 'USD', AMOUNT: 1500000.00, USD_AMOUNT: 1500000.00, FUND_USE: '非居民结汇，人民币用于境内支付',
        TRANSACTION_CODE: '822030', COUNTRY_CODE: 'HKG', BIZ_NO: 'SL20261022003'
      }
    ]
  },
  {
    module: 'FX_SETTLEMENT_LARGE',
    modelCode: 'SETTLE_MONTH',
    modelName: '结售汇统计月报表（S01-S08）',
    table: 'RPT_SETTLE_MONTH',
    remark: '即期结售汇及衍生品履约报表按月统计、零报送；居民按外汇资金来源/用途统计，非居民按人民币资金用途/来源统计',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('PERIOD', '报告期', 'VARCHAR', 8),
      f('STAT_ITEM_CODE', '统计项目代码', 'VARCHAR', 8),
      f('STAT_ITEM_NAME', '统计项目名称', 'VARCHAR', 200),
      f('SETTLE_AMOUNT', '结汇金额（折美元）', 'DECIMAL', 18, 2),
      f('SALE_AMOUNT', '售汇金额（折美元）', 'DECIMAL', 18, 2),
      f('SETTLE_COUNT', '结汇笔数', 'INTEGER', null),
      f('SALE_COUNT', '售汇笔数', 'INTEGER', null),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', PERIOD: '202610', STAT_ITEM_CODE: '121010', STAT_ITEM_NAME: '货物贸易',
        SETTLE_AMOUNT: 86000000.00, SALE_AMOUNT: 42000000.00, SETTLE_COUNT: 320, SALE_COUNT: 180, REMARK: '货物贸易项下'
      },
      {
        ORG_CODE: '313100000001', PERIOD: '202610', STAT_ITEM_CODE: '228000', STAT_ITEM_NAME: '服务贸易',
        SETTLE_AMOUNT: 5200000.00, SALE_AMOUNT: 3100000.00, SETTLE_COUNT: 96, SALE_COUNT: 74, REMARK: '服务贸易项下'
      },
      {
        ORG_CODE: '313100000001', PERIOD: '202610', STAT_ITEM_CODE: '822030', STAT_ITEM_NAME: '境外存入款项/调出',
        SETTLE_AMOUNT: 1500000.00, SALE_AMOUNT: 600000.00, SETTLE_COUNT: 8, SALE_COUNT: 5, REMARK: '非居民项下'
      }
    ]
  },

  // ===================== 7. 涉嫌外汇违规账户报送 =====================
  {
    module: 'SUSPECT_FX_VIOLATION',
    modelCode: 'VIO_CLUE',
    modelName: '涉嫌外汇违规账户线索表',
    table: 'RPT_VIO_CLUE',
    remark: '依据《外汇管理条例》及大额可疑外汇资金交易报告要求，记录分拆结售汇、地下钱庄、虚假贸易等线索',
    fields: [
      f('CLUE_NO', '线索编号', 'VARCHAR', 32),
      f('FIND_DATE', '发现日期', 'DATE'),
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('ACCOUNT_NO', '账户号码', 'VARCHAR', 40),
      f('ACCOUNT_NAME', '账户名称', 'VARCHAR', 200),
      f('SUBJECT_TYPE', '主体类型', 'VARCHAR', 16),
      f('ID_NUMBER', '证件号码/主体标识码', 'VARCHAR', 40),
      f('VIOLATION_TYPE', '涉嫌违规类型', 'VARCHAR', 32),
      f('INVOLVED_AMOUNT', '涉及金额', 'DECIMAL', 18, 2),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('USD_AMOUNT', '折美元金额', 'DECIMAL', 18, 2),
      f('FEATURE_DESC', '可疑特征描述', 'VARCHAR', 500),
      f('FUND_COUNTRY', '资金来源国家/地区代码', 'VARCHAR', 8),
      f('REPORT_DATE', '报送日期', 'DATE'),
      f('HANDLER', '经办人', 'VARCHAR', 32)
    ],
    rows: [
      {
        CLUE_NO: 'CLUE202610001', FIND_DATE: '2026-10-09', ORG_CODE: '313100000001',
        ACCOUNT_NO: '622202******1234', ACCOUNT_NAME: '张某某', SUBJECT_TYPE: 'PERSONAL',
        ID_NUMBER: '110101199001011234', VIOLATION_TYPE: 'SPLIT_SETTLE',
        INVOLVED_AMOUNT: 285000.00, CURRENCY: 'USD', USD_AMOUNT: 285000.00,
        FEATURE_DESC: '同一账户7日内收到5名以上不同个人购汇汇款，符合个人分拆结售汇特征',
        FUND_COUNTRY: 'USA', REPORT_DATE: '2026-10-10', HANDLER: 'admin'
      },
      {
        CLUE_NO: 'CLUE202610002', FIND_DATE: '2026-10-16', ORG_CODE: '313100000001',
        ACCOUNT_NO: 'NRA110100555666777', ACCOUNT_NAME: 'HONGKONG TRADING CO., LIMITED', SUBJECT_TYPE: 'INSTITUTION',
        ID_NUMBER: 'SPC0000123456', VIOLATION_TYPE: 'FAKE_TRADE',
        INVOLVED_AMOUNT: 1800000.00, CURRENCY: 'USD', USD_AMOUNT: 1800000.00,
        FEATURE_DESC: '合同发票金额与海关报关单严重不符，资金快进快出，账户留存余额极低',
        FUND_COUNTRY: 'HKG', REPORT_DATE: '2026-10-17', HANDLER: 'admin'
      },
      {
        CLUE_NO: 'CLUE202610003', FIND_DATE: '2026-10-24', ORG_CODE: '313100000002',
        ACCOUNT_NO: '110100123456789', ACCOUNT_NAME: '深圳市免税商品经营有限公司', SUBJECT_TYPE: 'INSTITUTION',
        ID_NUMBER: '91440300100011111D', VIOLATION_TYPE: 'ILLEGAL_CASH',
        INVOLVED_AMOUNT: 80000.00, CURRENCY: 'HKD', USD_AMOUNT: 10256.41,
        FEATURE_DESC: '短期内频繁提取外币现钞，用途说明与实际经营规模明显不符',
        FUND_COUNTRY: 'HKG', REPORT_DATE: '2026-10-25', HANDLER: 'admin'
      }
    ]
  },
  {
    module: 'SUSPECT_FX_VIOLATION',
    modelCode: 'VIO_TRACK',
    modelName: '违规账户处置跟踪表',
    table: 'RPT_VIO_TRACK',
    remark: '线索处置全过程跟踪：核查中→已上报→已立案→已处罚/已排除，保留外汇局反馈与处罚金额',
    fields: [
      f('CLUE_NO', '线索编号', 'VARCHAR', 32),
      f('STAGE', '处置阶段', 'VARCHAR', 16),
      f('MEASURE', '处置措施', 'VARCHAR', 200),
      f('SAFE_FEEDBACK', '外汇局反馈', 'VARCHAR', 500),
      f('PENALTY_AMOUNT', '处罚金额（万元）', 'DECIMAL', 18, 2),
      f('HANDLE_DATE', '处置日期', 'DATE'),
      f('HANDLER', '经办人', 'VARCHAR', 32),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        CLUE_NO: 'CLUE202610001', STAGE: 'REPORTED', MEASURE: '已冻结账户非柜面交易并上报外汇局',
        SAFE_FEEDBACK: '外汇局已受理，要求补充提供购汇资金来源证明材料',
        PENALTY_AMOUNT: 0.00, HANDLE_DATE: '2026-10-12', HANDLER: 'admin', REMARK: '待补充材料'
      },
      {
        CLUE_NO: 'CLUE202610002', STAGE: 'INVESTIGATING', MEASURE: '调取近12个月账户流水及贸易单据',
        SAFE_FEEDBACK: '暂未反馈', PENALTY_AMOUNT: 0.00, HANDLE_DATE: '2026-10-18',
        HANDLER: 'admin', REMARK: '核查中'
      },
      {
        CLUE_NO: 'CLUE202610003', STAGE: 'PENALIZED', MEASURE: '限制现钞提取并纳入关注名单',
        SAFE_FEEDBACK: '外汇局认定违规，责令改正并处罚款',
        PENALTY_AMOUNT: 30.00, HANDLE_DATE: '2026-10-28', HANDLER: 'admin', REMARK: '已结案'
      }
    ]
  },

  // ===================== 8. 个人银行账户报送 =====================
  {
    module: 'PERSONAL_BANK_ACCOUNT',
    modelCode: 'PBA_OPEN',
    modelName: '个人银行账户开户备案表',
    table: 'RPT_PBA_OPEN',
    remark: '依据《人民币银行结算账户管理办法》，个人账户开户后5个工作日内向人民银行当地分支行备案',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 40),
      f('ACCOUNT_NAME', '账户名称', 'VARCHAR', 100),
      f('HOLDER_NAME', '存款人姓名', 'VARCHAR', 64),
      f('ID_TYPE', '证件类型', 'VARCHAR', 8),
      f('ID_NUMBER', '证件号码', 'VARCHAR', 40),
      f('ACCOUNT_TYPE', '账户性质', 'VARCHAR', 16),
      f('OPEN_DATE', '开户日期', 'DATE'),
      f('BANK_CODE', '开户银行代码', 'VARCHAR', 32),
      f('PHONE', '联系电话', 'VARCHAR', 32),
      f('ADDRESS', '住所/户籍地址', 'VARCHAR', 200),
      f('OCCUPATION', '职业', 'VARCHAR', 32),
      f('FILING_DATE', '备案日期', 'DATE'),
      f('FILING_STATUS', '备案状态', 'VARCHAR', 16)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: '6217001234567890', ACCOUNT_NAME: '张伟', HOLDER_NAME: '张伟',
        ID_TYPE: '01', ID_NUMBER: '110101199001011234', ACCOUNT_TYPE: 'PERSONAL_SETTLE',
        OPEN_DATE: '2026-10-09', BANK_CODE: '313100000001', PHONE: '13800001234',
        ADDRESS: '北京市西城区金融大街1号', OCCUPATION: 'ENGINEER', FILING_DATE: '2026-10-10',
        FILING_STATUS: 'FILED'
      },
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: '6217001234567891', ACCOUNT_NAME: '李娜', HOLDER_NAME: '李娜',
        ID_TYPE: '01', ID_NUMBER: '310101199205052345', ACCOUNT_TYPE: 'PERSONAL_SETTLE',
        OPEN_DATE: '2026-10-14', BANK_CODE: '313100000001', PHONE: '13900002345',
        ADDRESS: '上海市浦东新区世纪大道100号', OCCUPATION: 'TEACHER', FILING_DATE: '2026-10-15',
        FILING_STATUS: 'FILED'
      },
      {
        ORG_CODE: '313100000002', ACCOUNT_NO: '6217001234567892', ACCOUNT_NAME: '陈志强', HOLDER_NAME: '陈志强',
        ID_TYPE: '01', ID_NUMBER: '440301198808083456', ACCOUNT_TYPE: 'PERSONAL_SETTLE',
        OPEN_DATE: '2026-10-26', BANK_CODE: '313100000002', PHONE: '13700003456',
        ADDRESS: '深圳市福田区深南大道2000号', OCCUPATION: 'SALES', FILING_STATUS: 'PENDING'
      }
    ]
  },
  {
    module: 'PERSONAL_BANK_ACCOUNT',
    modelCode: 'PBA_CHANGE',
    modelName: '个人银行账户变更撤销表',
    table: 'RPT_PBA_CHANGE',
    remark: '账户信息变更、撤销及久悬管理：变更2个工作日内报告，撤销后账户档案保管10年',
    fields: [
      f('ORG_CODE', '银行机构代码', 'VARCHAR', 32),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 40),
      f('CHANGE_TYPE', '变更/撤销类型', 'VARCHAR', 16),
      f('CHANGE_ITEM', '变更项目', 'VARCHAR', 64),
      f('BEFORE_VALUE', '变更前内容', 'VARCHAR', 200),
      f('AFTER_VALUE', '变更后内容', 'VARCHAR', 200),
      f('CHANGE_DATE', '变更日期', 'DATE'),
      f('CANCEL_REASON', '撤销原因', 'VARCHAR', 200),
      f('CANCEL_DATE', '撤销日期', 'DATE'),
      f('DORMANT_FLAG', '久悬标识', 'VARCHAR', 4),
      f('FILING_DATE', '备案日期', 'DATE'),
      f('REMARK', '备注', 'VARCHAR', 200)
    ],
    rows: [
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: '6217001234567890', CHANGE_TYPE: 'CHANGE',
        CHANGE_ITEM: '联系电话', BEFORE_VALUE: '13800001234', AFTER_VALUE: '13800005678',
        CHANGE_DATE: '2026-10-16', FILING_DATE: '2026-10-17', DORMANT_FLAG: 'N', REMARK: '客户主动变更'
      },
      {
        ORG_CODE: '313100000001', ACCOUNT_NO: '6217001234567899', CHANGE_TYPE: 'CANCEL',
        CHANGE_DATE: '2026-10-20', CANCEL_REASON: '客户主动销户', CANCEL_DATE: '2026-10-20',
        DORMANT_FLAG: 'N', FILING_DATE: '2026-10-21', REMARK: '余额已结清'
      },
      {
        ORG_CODE: '313100000002', ACCOUNT_NO: '6217001234500001', CHANGE_TYPE: 'CANCEL',
        CANCEL_REASON: '超过一年未发生收付活动，转久悬未取专户', CANCEL_DATE: '2026-10-30',
        DORMANT_FLAG: 'Y', FILING_DATE: '2026-10-31', REMARK: '久悬账户'
      }
    ]
  },

  // ===================== 9. 税局账户数据报送 =====================
  {
    module: 'TAX_ACCOUNT',
    modelCode: 'TAX_DEPOSIT',
    modelName: '纳税人存款账户报告表',
    table: 'RPT_TAX_DEPOSIT',
    remark: '依据《税收征收管理法》第十七条，纳税人开立或变更基本存款账户和其他存款账户后15日内向税务机关报告全部账号',
    fields: [
      f('TAXPAYER_ID', '纳税人识别号', 'VARCHAR', 32),
      f('TAXPAYER_NAME', '纳税人名称', 'VARCHAR', 200),
      f('ACCOUNT_NO', '账号', 'VARCHAR', 40),
      f('ACCOUNT_NAME', '账户名称', 'VARCHAR', 200),
      f('OPEN_DATE', '开户日期', 'DATE'),
      f('REGION', '行政区划', 'VARCHAR', 64),
      f('BANK_TYPE', '银行行别', 'VARCHAR', 64),
      f('BANK_NAME', '开户银行', 'VARCHAR', 200),
      f('BANK_NO', '开户行行号', 'VARCHAR', 20),
      f('ACCOUNT_TYPE', '账户性质', 'VARCHAR', 32),
      f('CURRENCY', '币种', 'VARCHAR', 8),
      f('PRIMARY_FLAG', '首选缴税账户', 'VARCHAR', 4),
      f('REFUND_FLAG', '一般退税账户', 'VARCHAR', 4),
      f('REPORT_DATE', '报告日期', 'DATE')
    ],
    rows: [
      {
        TAXPAYER_ID: '91310000100012345A', TAXPAYER_NAME: '中远海运国际贸易有限公司',
        ACCOUNT_NO: '110100987654321', ACCOUNT_NAME: '中远海运国际贸易有限公司', OPEN_DATE: '2025-03-12',
        REGION: '上海市浦东新区', BANK_TYPE: '中国工商银行', BANK_NAME: '中国工商银行上海市分行营业部',
        BANK_NO: '102290000001', ACCOUNT_TYPE: 'BASIC', CURRENCY: 'CNY',
        PRIMARY_FLAG: 'Y', REFUND_FLAG: 'N', REPORT_DATE: '2025-03-20'
      },
      {
        TAXPAYER_ID: '91310000100012345A', TAXPAYER_NAME: '中远海运国际贸易有限公司',
        ACCOUNT_NO: '110100987654999', ACCOUNT_NAME: '中远海运国际贸易有限公司', OPEN_DATE: '2026-10-08',
        REGION: '上海市浦东新区', BANK_TYPE: '中国银行', BANK_NAME: '中国银行上海市分行',
        BANK_NO: '104290000002', ACCOUNT_TYPE: 'GENERAL', CURRENCY: 'CNY',
        PRIMARY_FLAG: 'N', REFUND_FLAG: 'Y', REPORT_DATE: '2026-10-15'
      },
      {
        TAXPAYER_ID: '91440300100011111D', TAXPAYER_NAME: '深圳市免税商品经营有限公司',
        ACCOUNT_NO: '110100123456789', ACCOUNT_NAME: '深圳市免税商品经营有限公司', OPEN_DATE: '2024-11-05',
        REGION: '深圳市福田区', BANK_TYPE: '招商银行', BANK_NAME: '招商银行深圳分行营业部',
        BANK_NO: '308584000001', ACCOUNT_TYPE: 'BASIC', CURRENCY: 'CNY',
        PRIMARY_FLAG: 'Y', REFUND_FLAG: 'N', REPORT_DATE: '2024-11-18'
      }
    ]
  },
  {
    module: 'TAX_ACCOUNT',
    modelCode: 'TAX_PARTY',
    modelName: '银税三方协议表',
    table: 'RPT_TAX_PARTY',
    remark: '税库银三方（委托）划缴协议：协议号、纳税人识别号、开户行行号、清算行行号、缴款账号、批扣标志、协议状态',
    fields: [
      f('AGREEMENT_NO', '三方协议号', 'VARCHAR', 32),
      f('TAXPAYER_ID', '纳税人识别号', 'VARCHAR', 32),
      f('TAXPAYER_NAME', '纳税人名称', 'VARCHAR', 200),
      f('BANK_NAME', '开户银行', 'VARCHAR', 200),
      f('BANK_NO', '开户行行号', 'VARCHAR', 20),
      f('CLEARING_BANK_NO', '清算行行号', 'VARCHAR', 20),
      f('PAY_ACCOUNT', '缴款账号', 'VARCHAR', 40),
      f('PAY_ACCOUNT_NAME', '缴款账号名称', 'VARCHAR', 200),
      f('DEDUCT_FLAG', '批扣标志', 'VARCHAR', 16),
      f('STATUS', '协议状态', 'VARCHAR', 16),
      f('SIGN_DATE', '签订日期', 'DATE'),
      f('VERIFY_DATE', '验证日期', 'DATE'),
      f('TERMINATE_DATE', '终止日期', 'DATE')
    ],
    rows: [
      {
        AGREEMENT_NO: 'TAX2025000001', TAXPAYER_ID: '91310000100012345A', TAXPAYER_NAME: '中远海运国际贸易有限公司',
        BANK_NAME: '中国工商银行上海市分行营业部', BANK_NO: '102290000001', CLEARING_BANK_NO: '102290000000',
        PAY_ACCOUNT: '110100987654321', PAY_ACCOUNT_NAME: '中远海运国际贸易有限公司', DEDUCT_FLAG: 'ALL',
        STATUS: 'ACTIVE', SIGN_DATE: '2025-03-21', VERIFY_DATE: '2025-03-21'
      },
      {
        AGREEMENT_NO: 'TAX2026000012', TAXPAYER_ID: '91310000100012345A', TAXPAYER_NAME: '中远海运国际贸易有限公司',
        BANK_NAME: '中国银行上海市分行', BANK_NO: '104290000002', CLEARING_BANK_NO: '104290000000',
        PAY_ACCOUNT: '110100987654999', PAY_ACCOUNT_NAME: '中远海运国际贸易有限公司', DEDUCT_FLAG: 'ALL',
        STATUS: 'ACTIVE', SIGN_DATE: '2026-10-16', VERIFY_DATE: '2026-10-16'
      },
      {
        AGREEMENT_NO: 'TAX2024000033', TAXPAYER_ID: '91440300100011111D', TAXPAYER_NAME: '深圳市免税商品经营有限公司',
        BANK_NAME: '招商银行深圳分行营业部', BANK_NO: '308584000001', CLEARING_BANK_NO: '308584000000',
        PAY_ACCOUNT: '110100123456789', PAY_ACCOUNT_NAME: '深圳市免税商品经营有限公司', DEDUCT_FLAG: 'ALL',
        STATUS: 'TERMINATED', SIGN_DATE: '2024-11-19', VERIFY_DATE: '2024-11-19', TERMINATE_DATE: '2026-10-21'
      }
    ]
  }
]

async function login() {
  const r = await post('/auth/login', { username: USER, password: PASS })
  if (!r || !r.data || !r.data.token) throw new Error('登录失败: ' + JSON.stringify(r))
  token = r.data.token
}

async function ensureModel(d) {
  const list = await get(`/meta/model/list?parentField=moduleId&parentValue=${MODULES[d.module]}`)
  const existing = (list.data || []).find(m => m.modelCode === d.modelCode)
  const body = {
    id: existing ? existing.id : newId(d.modelCode),
    moduleId: MODULES[d.module],
    modelCode: d.modelCode,
    modelName: d.modelName,
    tableType: 'MAIN',
    tableName: d.table,
    dataLayer: 'GBASE',
    sortNo: 1,
    status: 1,
    remark: d.remark
  }
  // 存量模型若表名/数据层与本次设计不一致，重新 POST（saveOrUpdate）更新
  if (existing && existing.dataLayer === 'GBASE' && existing.tableName === d.table) return existing.id
  const r = await post('/meta/model', body)
  if (r.code !== 0) throw new Error(`建模型失败 ${d.modelCode}: ${r.message}`)
  return body.id
}

async function ensureFields(modelId, fields) {
  const list = await get(`/meta/field/list?parentField=modelId&parentValue=${modelId}`)
  const exist = new Set((list.data || []).map(x => (x.fieldCode || '').toUpperCase()))
  let sort = exist.size
  for (const fd of fields) {
    if (exist.has(fd.code)) continue
    sort += 1
    const body = {
      id: newId(fd.code),
      modelId,
      fieldCode: fd.code,
      fieldName: fd.name,
      dataType: fd.type,
      dataLength: fd.len || null,
      dataPrecision: fd.scale,
      nullable: 1,
      primaryKeyFlg: 0,
      sortNo: sort,
      status: 1
    }
    const r = await post('/meta/field', body)
    if (r.code !== 0) throw new Error(`建字段失败 ${d.modelCode}.${fd.code}: ${r.message}`)
  }
}

async function ensureTable(d) {
  const columns = [{ fieldCode: 'ID', dataType: 'VARCHAR', dataLength: 32, nullable: 0, primaryKey: 1 }]
  for (const fd of d.fields) {
    columns.push({
      fieldCode: fd.code,
      dataType: fd.type,
      dataLength: fd.len || null,
      decimalScale: fd.scale,
      nullable: 1,
      primaryKey: 0
    })
  }
  const r = await post('/meta/module/generate-table', {
    modelId: d.modelCode,
    tableName: d.table,
    dataLayer: 'GBASE',
    shortName: SHORT_NAMES[d.module],
    columns,
    // 数据加工存储过程写死的样例数据（与演示数据一致，只有日期不同）
    sampleRows: d.rows || []
  })
  if (r.code !== 0) {
    const msg = String(r.message || '')
    if (/exist|已存在|-2124|对象/i.test(msg)) return 'exists'
    throw new Error(`建表失败 ${d.table}: ${msg}`)
  }
  return 'ok'
}

async function ensureBatch(moduleCode, period) {
  const moduleId = MODULES[moduleCode]
  const page = await get(`/report/batch/page?moduleId=${moduleId}&pageNum=1&pageSize=50`)
  const found = (page.data && page.data.records || []).find(b => b.period === period)
  if (found) return found.id
  const r = await post('/report/batch', { moduleId, period, remark: '按官方报送要求生成的演示批次' })
  if (r.code !== 0) throw new Error(`建批次失败 ${moduleCode}/${period}: ${r.message}`)
  return r.data
}

async function dataCount(batchId, modelId) {
  const r = await post('/report/data/page', { batchId, modelId, pageNum: 1, pageSize: 1 })
  return r.data ? Number(r.data.total || 0) : 0
}

async function main() {
  await login()
  console.log('登录成功，开始初始化 18 张报表\n')
  let created = 0
  for (const d of DESIGNS) {
    const modelId = await ensureModel(d)
    await ensureFields(modelId, d.fields)
    const tableState = await ensureTable(d)
    const period = BATCH_PERIOD[d.module] || DEFAULT_PERIOD
    const batchId = await ensureBatch(d.module, period)
    const exists = await dataCount(batchId, modelId)
    let inserted = 0
    // GBase 双表：把演示数据作为跑批明细写入 LOAD 表，再调存储过程装载到 REPORT 表
    if (exists === 0 && d.rows && d.rows.length) {
      const r = await post(`/report/load/import?batchId=${batchId}&modelId=${modelId}`, d.rows)
      if (r.code !== 0) throw new Error(`装载数据失败 ${d.modelCode}: ${r.message}`)
      inserted = Number(r.data || 0)
    }
    created += 1
    console.log(
      `${String(created).padStart(2)}. ${d.module.padEnd(22)} ${d.modelCode.padEnd(15)} ` +
      `${d.table.padEnd(22)} 字段${String(d.fields.length).padStart(2)} 建表:${tableState === 'created' ? '新建' : '就绪'} ` +
      `期次:${period} 数据:${exists || inserted} 条${inserted ? `（本次装载${inserted}）` : ''}`
    )
  }
  console.log('\n全部完成：9 个模块 / 18 张报表')
}

main().catch(e => {
  console.error('执行失败:', e.message)
  process.exit(1)
})
