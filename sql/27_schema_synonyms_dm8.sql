-- =============================================================
-- 27_schema_synonyms_dm8.sql
-- P8：schema 名义隔离（服务拆 schema，数据不拆）
-- 执行者：RSFITOPR（实测有 DBA 权限，可 CREATE SCHEMA/SYNONYM）
-- 特性：幂等，可重复执行
--
-- 设计：
--   * 4 个服务 schema（RS_META/RS_DATA/RS_WF/RS_PORTAL）各自建【全量同义词】
--     指向 RSFITOPR 的物理表（单一数据源，数据零分叉）
--   * 服务是完整镜像，可能跨模块访问表，故每个 schema 建全部表的同义词
--   * 各服务 JDBC URL 末段 schema 改为对应 schema（username 仍 RSFITOPR）
--   * 回退：把 URL 改回 RSFITOPR 即可，秒级生效
--
-- 实际执行用 .workbuddy/tmp/BuildSchemaSynonyms.java（自动遍历全部表，
-- 比手写 256 条 CREATE SYNONYM 更可靠，新增表后重跑即自动覆盖）。
-- 本文件仅作设计与手工执行留档。
-- =============================================================

-- 示例（每个 schema 对每张表执行一条）：
-- CREATE SCHEMA RS_META;
-- CREATE OR REPLACE SYNONYM RS_META.SYS_META_MODEL FOR RSFITOPR.SYS_META_MODEL;
-- CREATE OR REPLACE SYNONYM RS_META.SYS_META_MODULE FOR RSFITOPR.SYS_META_MODULE;
-- ... 全量 64 张表 × 4 schema = 256 条（由 Java 工具自动生成）

-- 验证：
-- SELECT COUNT(*) FROM ALL_SYNONYMS WHERE OWNER='RS_META';   -- 应 = RSFITOPR 表数
-- SELECT COUNT(*) FROM SYS_META_MODEL;                       -- 从 RS_META 连接应返回真实行数

-- 回退（删除同义词，Java 工具 add "drop" 参数）：
-- DROP SYNONYM RS_META.SYS_META_MODEL; ...
