-- =============================================================
-- 32_message_synonyms_dm8.sql
-- 站内消息表 SYS_MESSAGE 新增后，补齐 service schema 同义词
-- 设计同 27_schema_synonyms_dm8.sql：服务按 schema 隔离，物理表统一在 RSFITOPR
-- 执行者：RSFITOPR；幂等，可重复执行
-- =============================================================

CREATE OR REPLACE SYNONYM RS_META.SYS_MESSAGE FOR RSFITOPR.SYS_MESSAGE;
CREATE OR REPLACE SYNONYM RS_DATA.SYS_MESSAGE FOR RSFITOPR.SYS_MESSAGE;
CREATE OR REPLACE SYNONYM RS_WF.SYS_MESSAGE FOR RSFITOPR.SYS_MESSAGE;
CREATE OR REPLACE SYNONYM RS_PORTAL.SYS_MESSAGE FOR RSFITOPR.SYS_MESSAGE;

COMMIT;
