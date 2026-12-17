-- ============================================================
-- 修正模块监管归属：银行卡境外交易→SAFE；个人银行账户→PBOC；
-- 银行资本保送系统更名为“银行资本报送系统”并补齐制度依据与时限
-- Schema: RSFITOPR，可重复执行
-- ============================================================
SET SCHEMA RSFITOPR;

UPDATE SYS_META_MODULE SET REGULATOR = 'SAFE'
 WHERE MODULE_CODE = 'CARD_OVERSEAS_TXN';

UPDATE SYS_META_MODULE SET REGULATOR = 'PBOC'
 WHERE MODULE_CODE = 'PERSONAL_BANK_ACCOUNT';

UPDATE SYS_META_MODULE
   SET MODULE_NAME = '银行资本报送系统',
       REGULATOR = 'SAFE',
       REG_BASIS = '金融机构外汇业务数据采集规范（1.2版）·银行自身资本项目业务数据',
       REPORT_CYCLE = 'DAILY',
       DEADLINE = 'T+1 12:00；月报第5/10工作日',
       RESP_ROLE = 'REPORTER'
 WHERE MODULE_CODE = 'bccs';

UPDATE SYS_PERMISSION SET PERM_NAME = '银行资本报送系统'
 WHERE PERM_CODE = 'menu:module:bccs';

COMMIT;
