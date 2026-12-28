-- =============================================================
-- 00_schema_init.sql
-- 微服务化：为每个服务创建独立 schema（同一 DM 实例）
-- 执行者：DBA 账号（SYSDBA），只需执行一次
-- =============================================================
--
-- 说明：
--   1. 达梦创建用户时，若未指定同名模式，会自动创建与用户名同名的 schema，
--      因此这里建用户即建 schema，不单独 CREATE SCHEMA。
--   2. P6(E-7)：本脚本不再包含任何明文/默认口令。
--      口令必须由密钥管理系统（Vault / K8s Secret / 部署平台）生成并注入，
--      使用 scripts/init-schema-users.py 从环境变量渲染建用户 SQL：
--        export RS_SYS_PASSWORD='...' 等 5 个变量（≥12 位，含大小写/数字/特殊字符）
--        python scripts/init-schema-users.py --out /tmp/00_schema_users.sql
--      脚本生成的 SQL 含明文口令，执行后请立即删除且禁止提交到版本库。
--   3. 每个服务用自己的 schema 账号连接，禁止共用一个高权限账号。
--
-- 服务 → schema 对应关系：
--   report-sys    → RS_SYS     （用户/角色/权限/机构/字典/参数/审计）
--   report-meta   → RS_META    （模块/模型/字段/表单/模板/过程/规则）
--   report-data   → RS_DATA    （报表生成/批次/校验任务结果/调度作业/数仓策略）
--   report-wf     → RS_WF      （流程定义/版本/节点/实例/任务/意见/轨迹/委托/模块审批配置）
--   report-portal → RS_PORTAL  （门户功能/模块功能/表级权限）
-- =============================================================

-- -------------------------------------------------------------
-- 建用户模板（口令由 DBA 从密钥管理系统获取后替换 <VAULT_PWD>，不要在脚本里写死）
-- -------------------------------------------------------------
-- 系统管理
-- CREATE USER RS_SYS IDENTIFIED BY "<VAULT_PWD_RS_SYS>";
-- GRANT RESOURCE TO RS_SYS;
-- GRANT VTI TO RS_SYS;
-- GRANT PUBLIC TO RS_SYS;

-- 元数据
-- CREATE USER RS_META IDENTIFIED BY "<VAULT_PWD_RS_META>";
-- GRANT RESOURCE TO RS_META;
-- GRANT VTI TO RS_META;
-- GRANT PUBLIC TO RS_META;

-- 报表/校验/调度
-- CREATE USER RS_DATA IDENTIFIED BY "<VAULT_PWD_RS_DATA>";
-- GRANT RESOURCE TO RS_DATA;
-- GRANT VTI TO RS_DATA;
-- GRANT PUBLIC TO RS_DATA;

-- 审批流
-- CREATE USER RS_WF IDENTIFIED BY "<VAULT_PWD_RS_WF>";
-- GRANT RESOURCE TO RS_WF;
-- GRANT VTI TO RS_WF;
-- GRANT PUBLIC TO RS_WF;

-- 门户
-- CREATE USER RS_PORTAL IDENTIFIED BY "<VAULT_PWD_RS_PORTAL>";
-- GRANT RESOURCE TO RS_PORTAL;
-- GRANT VTI TO RS_PORTAL;
-- GRANT PUBLIC TO RS_PORTAL;

-- -------------------------------------------------------------
-- 用户注释（不含口令，可直接执行）
-- -------------------------------------------------------------
COMMENT ON USER RS_SYS IS '综合报送-系统管理服务';
COMMENT ON USER RS_META IS '综合报送-元数据服务';
COMMENT ON USER RS_DATA IS '综合报送-报表数据服务';
COMMENT ON USER RS_WF IS '综合报送-审批流服务';
COMMENT ON USER RS_PORTAL IS '综合报送-门户服务';

-- -------------------------------------------------------------
-- 迁移期兼容：老 schema 保留 30 天，供回退与双跑对账
-- 到期后由 DBA 手工 DROP USER RSFITOPR CASCADE;
-- -------------------------------------------------------------
