-- ============================================================
-- 26 监控预警功能权限（可重复执行）
-- 目标：把预警监控/差错处理的细粒度操作权限挂到 menu:monitor 节点下，
--      供角色授权树逐项勾选；超管默认全授。
-- 说明：AuthInterceptor 已把 monitor:* 放进 LEGACY_BIZ_CODES 兜底放行，
--      这里补齐权限数据是为了后续可精确到「谁能扫描/谁能关闭」。
-- ============================================================

DELETE FROM SYS_PERMISSION WHERE PERM_CODE IN (
    'monitor:alert:query', 'monitor:alert:handle', 'monitor:alert:rule', 'monitor:alert:scan',
    'monitor:error:query', 'monitor:error:edit', 'monitor:error:handle'
);

-- ---------- 预警监控（挂在 menu:monitor:alert 下） ----------
INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:alert:query', '查看预警', 'BUTTON', NULL, NULL,
       NULL, 1, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:alert' AND p.DELETED = 0;

INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:alert:handle', '处理预警', 'BUTTON', NULL, NULL,
       NULL, 2, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:alert' AND p.DELETED = 0;

INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:alert:rule', '配置指标', 'BUTTON', NULL, NULL,
       NULL, 3, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:alert' AND p.DELETED = 0;

INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:alert:scan', '执行扫描', 'BUTTON', NULL, NULL,
       NULL, 4, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:alert' AND p.DELETED = 0;

-- ---------- 差错处理（挂在 menu:monitor:error 下） ----------
INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:error:query', '查看差错', 'BUTTON', NULL, NULL,
       NULL, 1, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:error' AND p.DELETED = 0;

INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:error:edit', '登记差错', 'BUTTON', NULL, NULL,
       NULL, 2, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:error' AND p.DELETED = 0;

INSERT INTO SYS_PERMISSION
    (ID, PARENT_ID, PERM_CODE, PERM_NAME, PERM_TYPE, MENU_PATH, COMPONENT_PATH,
     ICON, SORT_NO, VISIBLE_FLAG, STATUS, REMARK, DELETED, CREATE_BY, CREATE_TIME)
SELECT SYS_GUID(), p.ID, 'monitor:error:handle', '处理差错', 'BUTTON', NULL, NULL,
       NULL, 3, 0, 1, NULL, 0, 'SYSTEM', SYSDATE
  FROM SYS_PERMISSION p WHERE p.PERM_CODE = 'menu:monitor:error' AND p.DELETED = 0;

-- ---------- 授超管 ----------
INSERT INTO SYS_ROLE_PERMISSION (ID, ROLE_ID, PERMISSION_ID)
SELECT SYS_GUID(), '1', p.ID
  FROM SYS_PERMISSION p
 WHERE p.PERM_CODE IN ('monitor:alert:query', 'monitor:alert:handle', 'monitor:alert:rule',
                       'monitor:alert:scan', 'monitor:error:query', 'monitor:error:edit',
                       'monitor:error:handle')
   AND p.DELETED = 0
   AND NOT EXISTS (SELECT 1 FROM SYS_ROLE_PERMISSION rp
                    WHERE rp.ROLE_ID = '1' AND rp.PERMISSION_ID = p.ID);

COMMIT;
