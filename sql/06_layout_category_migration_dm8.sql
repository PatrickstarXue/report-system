-- ============================================================
-- 国产信创银行综合报送系统 - 门户布局重构增量脚本（达梦 DM8）
-- Schema: RSFITOPR
-- 覆盖：模块监管分类字段、9 大报送模块默认分类
-- 说明：本脚本可重复执行；不会删除任何业务数据
-- ============================================================

SET SCHEMA RSFITOPR;

-- ---------- 1. 增加监管分类字段（若不存在） ----------
DECLARE
    V_CNT INTEGER;
BEGIN
    SELECT COUNT(*) INTO V_CNT
      FROM USER_TAB_COLUMNS
     WHERE UPPER(TABLE_NAME) = 'SYS_META_MODULE'
       AND UPPER(COLUMN_NAME) = 'REGULATOR';
    IF V_CNT = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE SYS_META_MODULE ADD REGULATOR VARCHAR(64)';
    END IF;
END;
/

COMMENT ON COLUMN SYS_META_MODULE.REGULATOR IS '监管分类：NFRA/PBOC/SAFE/SYSTEM';

-- ---------- 2. 回填默认分类 ----------
UPDATE SYS_META_MODULE SET REGULATOR = 'SAFE' WHERE REGULATOR IS NULL;

UPDATE SYS_META_MODULE SET REGULATOR = 'SAFE'
 WHERE MODULE_CODE IN ('FIN_ASSET_LIAB', 'FCASH_DEPOSIT', 'FX_ACCOUNT',
                       'CARD_OVERSEAS_TXN', 'NONRESIDENT_TRANSFER', 'FX_SETTLEMENT_LARGE',
                       'SUSPECT_FX_VIOLATION');

UPDATE SYS_META_MODULE SET REGULATOR = 'PBOC'
 WHERE MODULE_CODE IN ('PERSONAL_BANK_ACCOUNT', 'TAX_ACCOUNT');

COMMIT;
