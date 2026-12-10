-- ============================================================
-- 15 模块级功能权限初始化与存量迁移（可重复执行）
-- 目标：把原先"全局 7 条 menu:function:*"改为"每个模块 × 每个功能"
--       一条 func:<MODULE_CODE>:<FUNC_CODE>，作为模块菜单节点的子节点，
--       从而支持"整模块授权"或"只授权报表生成/待办等部分功能"。
-- 说明：
--   1) func 权限 visible_flag=0，不进入基础菜单树，仅在角色授权树中展示。
--   2) 存量迁移：角色原先拥有 menu:module:<CODE>（整模块授权）的，
--      自动授予该模块下全部 func 权限，保持原有可见行为不变。
--   3) 幂等：先清理 func 权限及其授权关联，再重建。
-- ============================================================

-- 1. 清理旧的模块级功能权限与关联
DELETE FROM SYS_ROLE_PERMISSION
 WHERE PERMISSION_ID IN (SELECT ID FROM SYS_PERMISSION WHERE PERM_CODE LIKE 'func:%');
DELETE FROM SYS_PERMISSION WHERE PERM_CODE LIKE 'func:%';

-- 2. 为"已有菜单权限节点"的每个启用模块 × 每个启用功能生成一条功能权限
INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(),
       mp.ID,
       'func:' || m.MODULE_CODE || ':' || f.FUNC_CODE,
       f.FUNC_NAME,
       'BUTTON',
       NULL, NULL, NULL,
       f.SORT_NO,
       0,   -- 不在基础菜单树显示
       1,
       '模块级功能权限（可逐项授权）',
       0,
       'SYSTEM',
       SYSDATE
  FROM SYS_META_MODULE m
  JOIN SYS_PERMISSION mp
    ON mp.PERM_CODE = 'menu:module:' || m.MODULE_CODE AND mp.DELETED = 0
  CROSS JOIN SYS_PORTAL_FUNC f
 WHERE m.STATUS = 1 AND m.DELETED = 0
   AND f.STATUS = 1 AND f.DELETED = 0;

-- 3. 存量迁移：拥有模块权限的角色，授予该模块下全部功能权限（等价原"整模块授权"）
INSERT INTO SYS_ROLE_PERMISSION (ID, ROLE_ID, PERMISSION_ID)
SELECT SYS_GUID(), rp.ROLE_ID, fp.ID
  FROM SYS_ROLE_PERMISSION rp
  JOIN SYS_PERMISSION mp
    ON mp.ID = rp.PERMISSION_ID AND mp.PERM_CODE LIKE 'menu:module:%' AND mp.DELETED = 0
  JOIN SYS_META_MODULE m
    ON 'menu:module:' || m.MODULE_CODE = mp.PERM_CODE AND m.STATUS = 1 AND m.DELETED = 0
  JOIN SYS_PERMISSION fp
    ON fp.PERM_CODE LIKE 'func:' || m.MODULE_CODE || ':%' AND fp.DELETED = 0
 WHERE NOT EXISTS (
       SELECT 1 FROM SYS_ROLE_PERMISSION x
        WHERE x.ROLE_ID = rp.ROLE_ID AND x.PERMISSION_ID = fp.ID
   );

COMMIT;
