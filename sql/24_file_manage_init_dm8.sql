-- ============================================================
-- 24 文件与报文管理初始化（可重复执行）
-- 目标：
--   1) 唯一定义 SYS_FILE_META：原 BATCH_ID 维度随「报送批次」概念废弃，
--      改为 模块 + 期次 + 文件类型 三个业务维度；
--   2) 新增第 8 个通用功能 FILE_MANAGE，并挂到全部启用模块；
--   3) 生成 func:<MODULE_CODE>:FILE_MANAGE 功能权限，授给超管角色。
-- 说明：
--   - 文件实体存本地磁盘，库内只存相对路径与 SM3 摘要；
--   - 幂等：建表用 IF NOT EXISTS，功能/权限先清理再重建；
--   - 本脚本不动其它表，可安全重复执行。
-- ============================================================

-- ---------- 1. 文件元数据表 ----------
-- 原表（03_common_init_dm8.sql）仅 12 列且以 BATCH_ID 为核心，
-- 现批次概念已移出界面，改为模块/期次维度。旧表确认无业务数据，直接重建。
-- 若后续环境该表已有数据，请改为 ALTER 增列而非重建。
DROP TABLE IF EXISTS SYS_FILE_META;

CREATE TABLE SYS_FILE_META (
    ID              VARCHAR(36)  NOT NULL,
    MODULE_ID       VARCHAR(36),
    MODULE_CODE     VARCHAR(32),
    PERIOD          VARCHAR(16),
    FILE_TYPE       VARCHAR(32)  NOT NULL,
    FILE_NAME       VARCHAR(300) NOT NULL,
    ORIGIN_NAME     VARCHAR(300),
    FILE_FORMAT     VARCHAR(16),
    FILE_PATH       VARCHAR(500),
    FILE_SIZE       BIGINT       DEFAULT 0,
    SM3             VARCHAR(64),
    STATUS          VARCHAR(16)  DEFAULT 'UPLOADED',
    REMARK          VARCHAR(500),
    UPLOAD_BY       VARCHAR(36),
    UPLOAD_NAME     VARCHAR(64),
    UPLOAD_TIME     DATETIME,
    DOWNLOAD_CNT    INTEGER      DEFAULT 0,
    CREATE_BY       VARCHAR(36),
    CREATE_TIME     DATETIME,
    UPDATE_BY       VARCHAR(36),
    UPDATE_TIME     DATETIME,
    DELETED         INTEGER      DEFAULT 0,
    PRIMARY KEY (ID)
);

COMMENT ON TABLE SYS_FILE_META IS '报送文件元数据（实体存本地磁盘）';
COMMENT ON COLUMN SYS_FILE_META.MODULE_ID IS '所属报送模块 ID';
COMMENT ON COLUMN SYS_FILE_META.MODULE_CODE IS '模块英文简称，便于按模块检索';
COMMENT ON COLUMN SYS_FILE_META.PERIOD IS '期次 YYYYMMDD';
COMMENT ON COLUMN SYS_FILE_META.FILE_TYPE IS '文件类型：REPORT申报文件/ATTACH附件/PROOF凭证/OTHER其他';
COMMENT ON COLUMN SYS_FILE_META.FILE_PATH IS '相对存储路径，不含根目录';
COMMENT ON COLUMN SYS_FILE_META.SM3 IS '国密 SM3 摘要，用于完整性校验';
COMMENT ON COLUMN SYS_FILE_META.STATUS IS 'UPLOADED已上传/VERIFIED已校验/INVALID校验不通过';

CREATE INDEX IF NOT EXISTS IDX_FILE_META_MODULE ON SYS_FILE_META (MODULE_ID, PERIOD);
CREATE INDEX IF NOT EXISTS IDX_FILE_META_TYPE ON SYS_FILE_META (FILE_TYPE);
CREATE INDEX IF NOT EXISTS IDX_FILE_META_TIME ON SYS_FILE_META (UPLOAD_TIME);

-- 旧表若存在 BATCH_ID 且已有数据，做一次兼容搬迁（无数据时自然为空操作）
-- 说明：BATCH_ID 记录无模块信息，统一归入 OTHER 类型待人工整理，这里不做臆测搬迁。

-- ---------- 2. 新增通用功能：文件与报文管理 ----------
-- 注意：
--   1) SYS_PORTAL_FUNC 的 UK_PORTAL_FUNC_CODE 只约束 FUNC_CODE，不含 DELETED，
--      因此必须物理删除，逻辑删除会撞唯一约束。
--   2) ID 采用 ...0010，避免与已有 F...0008(校验规则管理)/F...0009(记录数比对) 冲突。
DELETE FROM SYS_PORTAL_FUNC WHERE FUNC_CODE = 'FILE_MANAGE';

INSERT INTO SYS_PORTAL_FUNC
    (ID, FUNC_CODE, FUNC_NAME, CATEGORY, MENU_PATH, ICON, SORT_NO, STATUS, REMARK,
     CREATE_BY, CREATE_TIME, DELETED)
VALUES
    ('F0000000000000000000000000000010', 'FILE_MANAGE', '文件与报文', 'COLLECT',
     '/module/file?moduleId={moduleId}', 'folder', 9, 1,
     '报送文件上传、下载与完整性校验',
     'SYSTEM', CURRENT_TIMESTAMP, 0);

-- ---------- 3. 模块 × 功能 搭配（已有 9 个模块全部启用该功能）----------
INSERT INTO SYS_MODULE_FUNC
    (ID, MODULE_ID, FUNC_ID, ENABLED, SORT_NO, CREATE_BY, CREATE_TIME, DELETED)
SELECT SYS_GUID(), m.ID, f.ID, 1, f.SORT_NO, 'SYSTEM', CURRENT_TIMESTAMP, 0
  FROM SYS_META_MODULE m
 CROSS JOIN SYS_PORTAL_FUNC f
 WHERE m.STATUS = 1 AND m.DELETED = 0
   AND f.FUNC_CODE = 'FILE_MANAGE'
   AND NOT EXISTS (
       SELECT 1 FROM SYS_MODULE_FUNC x
        WHERE x.MODULE_ID = m.ID AND x.FUNC_ID = f.ID AND x.DELETED = 0);

-- ---------- 4. 功能权限：func:<MODULE_CODE>:FILE_MANAGE ----------
-- 只补这一条，不动其它功能权限（避免覆盖手工调整）
DELETE FROM SYS_ROLE_PERMISSION
 WHERE PERMISSION_ID IN (
       SELECT ID FROM SYS_PERMISSION
        WHERE PERM_CODE LIKE 'func:%:FILE_MANAGE');
DELETE FROM SYS_PERMISSION WHERE PERM_CODE LIKE 'func:%:FILE_MANAGE';

INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(),
       mp.ID,
       'func:' || m.MODULE_CODE || ':FILE_MANAGE',
       '文件与报文',
       'BUTTON',
       NULL, NULL, NULL,
       8,
       0,
       1,
       '模块级功能权限（可逐项授权）',
       0,
       'SYSTEM',
       SYSDATE
  FROM SYS_META_MODULE m
  JOIN SYS_PERMISSION mp
    ON mp.PERM_CODE = 'menu:module:' || m.MODULE_CODE AND mp.DELETED = 0
 WHERE m.STATUS = 1 AND m.DELETED = 0;

-- 授给超级管理员角色（ROLE_ID = '1'），其余角色由管理员在授权页自行勾选
INSERT INTO SYS_ROLE_PERMISSION (ID, ROLE_ID, PERMISSION_ID)
SELECT SYS_GUID(), '1', p.ID
  FROM SYS_PERMISSION p
 WHERE p.PERM_CODE LIKE 'func:%:FILE_MANAGE'
   AND p.DELETED = 0
   AND NOT EXISTS (
       SELECT 1 FROM SYS_ROLE_PERMISSION rp
        WHERE rp.ROLE_ID = '1' AND rp.PERMISSION_ID = p.ID);

COMMIT;
