-- ============================================================
-- 国产信创银行综合报送系统 - 计划管理频率调整增量脚本（达梦 DM8）
-- Schema: RSFITOPR
-- 覆盖：频率精简为按日(DAILY)/按月(MONTHLY)，新增每月执行日字段
-- 说明：本脚本可重复执行；不会删除任何业务数据
-- ============================================================

SET SCHEMA RSFITOPR;

-- ---------- 1. 增加每月执行日字段（若不存在） ----------
DECLARE
    V_CNT INTEGER;
BEGIN
    SELECT COUNT(*) INTO V_CNT
      FROM USER_TAB_COLUMNS
     WHERE UPPER(TABLE_NAME) = 'SYS_JOB_PLAN'
       AND UPPER(COLUMN_NAME) = 'DAY_OF_MONTH';
    IF V_CNT = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE SYS_JOB_PLAN ADD DAY_OF_MONTH INTEGER';
    END IF;
END;
/

COMMENT ON COLUMN SYS_JOB_PLAN.DAY_OF_MONTH IS '每月执行日 1-31；月末天数不足时自动取当月最后一天';
COMMENT ON COLUMN SYS_JOB_PLAN.FREQ_TYPE IS '执行频率：DAILY=按日、MONTHLY=按月';

-- ---------- 2. 历史非日/月频率统一回退为按日 ----------
UPDATE SYS_JOB_PLAN
   SET FREQ_TYPE    = 'DAILY',
       RUN_TIME     = COALESCE(RUN_TIME, '02:30'),
       INTERVAL_VALUE = NULL
 WHERE FREQ_TYPE IS NULL
    OR FREQ_TYPE NOT IN ('DAILY', 'MONTHLY');

COMMIT;
