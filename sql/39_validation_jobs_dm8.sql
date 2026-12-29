-- ============================================================
-- 国产信创银行综合报送系统 - 预置校验 JAVA 作业（达梦 DM8）
-- Schema: RSFITOPR
-- 说明：将现有统一校验封装为可调度的 JAVA 作业，幂等可重复执行
-- ============================================================

SET SCHEMA RSFITOPR;

DECLARE
    V_CNT INTEGER;
BEGIN
    -- 1. 按「报表 + 期次」校验（作为计划作业运行时自动注入运行期次）
    SELECT COUNT(*) INTO V_CNT FROM SYS_JOB WHERE JOB_CODE = 'VALIDATION_PERIOD' AND DELETED = 0;
    IF V_CNT = 0 THEN
        INSERT INTO SYS_JOB (
            ID, JOB_CODE, JOB_NAME, JOB_TYPE, CATEGORY, JOB_DESC,
            PROC_NAME, JAVA_CODE, PARAM_DEF, DB_TYPE, STATUS,
            CREATE_BY, CREATE_TIME, UPDATE_BY, UPDATE_TIME, DELETED
        ) VALUES (
            'VALJOB01000000000000000000000000', 'VALIDATION_PERIOD', '跑校验（按报表+期次）', 'JAVA', '校验作业',
            '按报表与期次执行该报表全部启用校验规则，编排进计划时自动带入运行期次',
            'JAVA:validation:period', 'validation:period',
            '[{"name":"period","type":"VARCHAR","value":""},{"name":"modelIds","type":"VARCHAR","value":""}]',
            'JAVA', 1, 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP, 0
        );
    END IF;

    -- 2. 批量全量校验（按报送批次）
    SELECT COUNT(*) INTO V_CNT FROM SYS_JOB WHERE JOB_CODE = 'VALIDATION_ALL' AND DELETED = 0;
    IF V_CNT = 0 THEN
        INSERT INTO SYS_JOB (
            ID, JOB_CODE, JOB_NAME, JOB_TYPE, CATEGORY, JOB_DESC,
            PROC_NAME, JAVA_CODE, PARAM_DEF, DB_TYPE, STATUS,
            CREATE_BY, CREATE_TIME, UPDATE_BY, UPDATE_TIME, DELETED
        ) VALUES (
            'VALJOB02000000000000000000000000', 'VALIDATION_ALL', '跑校验（批量全量校验）', 'JAVA', '校验作业',
            '按报送批次执行统一校验引擎，校验该批次模块下全部启用规则',
            'JAVA:validation:run', 'validation:run',
            '[{"name":"batchId","type":"VARCHAR","value":""},{"name":"modelId","type":"VARCHAR","value":""}]',
            'JAVA', 1, 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP, 0
        );
    END IF;
END;
/

COMMIT;
