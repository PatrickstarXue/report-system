-- ============================================================
-- 元数据配置重构（达梦 DM8）
-- 1) SYS_META_MODEL 增加 PROC_ID 关联加工过程
-- 2) 新建 SYS_META_PROC 存储过程定义表
-- 3) 菜单调整：删除模块功能搭配/表单配置/校验规则/报文模板；数据模型改名报表模型；新增加工配置
-- 可重复执行
-- ============================================================

SET SCHEMA RSFITOPR;

-- ---------- 1. 模型表加工过程关联字段 ----------
ALTER TABLE SYS_META_MODEL ADD COLUMN IF NOT EXISTS PROC_ID VARCHAR(32);

-- ---------- 2. 存储过程定义表 ----------
CREATE TABLE IF NOT EXISTS SYS_META_PROC (
  ID            VARCHAR(32)  NOT NULL,
  PROC_CODE     VARCHAR(64)  NOT NULL,
  PROC_NAME     VARCHAR(128) NOT NULL,
  MODEL_ID      VARCHAR(32),
  DB_TYPE       VARCHAR(16)  DEFAULT 'GBASE',
  PROC_SQL      CLOB,
  STATUS        INTEGER      DEFAULT 1,
  REMARK        VARCHAR(500),
  CREATE_BY     VARCHAR(32),
  CREATE_TIME   TIMESTAMP,
  UPDATE_BY     VARCHAR(32),
  UPDATE_TIME   TIMESTAMP,
  DELETED       INTEGER      DEFAULT 0,
  PRIMARY KEY (ID)
);
COMMENT ON TABLE SYS_META_PROC IS '报表加工存储过程定义';
CREATE INDEX IF NOT EXISTS IDX_META_PROC_MODEL ON SYS_META_PROC (MODEL_ID);

-- ---------- 3. 菜单：移除 模块功能搭配(72)/表单配置(28)/校验规则(29)/报文模板(30) ----------
DELETE FROM SYS_ROLE_PERMISSION WHERE PERMISSION_ID IN ('28', '29', '30', '72');
DELETE FROM SYS_PERMISSION WHERE ID IN ('28', '29', '30', '72');

-- ---------- 4. 菜单：数据模型改名报表模型 ----------
UPDATE SYS_PERMISSION SET PERM_NAME = '报表模型' WHERE ID = '26';

-- ---------- 5. 菜单：新增加工配置 ----------
DELETE FROM SYS_ROLE_PERMISSION WHERE PERMISSION_ID = '34';
DELETE FROM SYS_PERMISSION WHERE ID = '34';
INSERT INTO SYS_PERMISSION (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH, ICON, SORT_NO, VISIBLE_FLAG, STATUS, CREATE_BY, CREATE_TIME, DELETED)
VALUES ('34', '24', 'menu:meta:proc', '加工配置', 'MENU', '/meta/proc', NULL, 'setting', 4, 1, 1, 'SYSTEM', CURRENT_TIMESTAMP, 0);
INSERT INTO SYS_ROLE_PERMISSION (ID, ROLE_ID, PERMISSION_ID)
SELECT 'RP' || LPAD(ID, 30, '0'), '1', ID FROM SYS_PERMISSION WHERE ID = '34';
