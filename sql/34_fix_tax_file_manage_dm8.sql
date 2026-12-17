-- ============================================================
-- 修复税局账户数据报送模块缺失「文件与报文」菜单：
-- 元数据配置里取消勾选菜单功能时会级联逻辑删除功能权限，
-- 之后无法在页面上重新勾回，导致左侧菜单与角色授权都看不到该功能。
-- Schema: RSFITOPR，可重复执行
-- ============================================================
SET SCHEMA RSFITOPR;

-- 1) 恢复模块与「文件与报文」功能的搭配关系
INSERT INTO SYS_MODULE_FUNC (ID, MODULE_ID, FUNC_ID, ENABLED, SORT_NO, CREATE_BY, CREATE_TIME, DELETED)
SELECT 'MF000A0010FIX000001', m.ID, f.ID, 1, f.SORT_NO, 'SYSTEM', SYSDATE, 0
  FROM SYS_META_MODULE m, SYS_PORTAL_FUNC f
 WHERE m.MODULE_CODE = 'TAX_ACCOUNT'
   AND f.FUNC_CODE = 'FILE_MANAGE'
   AND NOT EXISTS (SELECT 1 FROM SYS_MODULE_FUNC x
                    WHERE x.MODULE_ID = m.ID AND x.FUNC_ID = f.ID AND x.DELETED = 0);

-- 2) 恢复被逻辑删除的 func:TAX_ACCOUNT:FILE_MANAGE 权限节点
UPDATE SYS_PERMISSION
   SET DELETED = 0, STATUS = 1
 WHERE PERM_CODE = 'func:TAX_ACCOUNT:FILE_MANAGE';

-- 3) 给超级管理员角色补授权
INSERT INTO SYS_ROLE_PERMISSION (ID, ROLE_ID, PERMISSION_ID)
SELECT 'RP_TAX_FILE_MANAGE_FIX1', '1', p.ID
  FROM SYS_PERMISSION p
 WHERE p.PERM_CODE = 'func:TAX_ACCOUNT:FILE_MANAGE'
   AND p.DELETED = 0
   AND NOT EXISTS (SELECT 1 FROM SYS_ROLE_PERMISSION rp
                    WHERE rp.ROLE_ID = '1' AND rp.PERMISSION_ID = p.ID);
