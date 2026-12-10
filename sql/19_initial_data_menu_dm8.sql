-- 初始数据菜单改指向 _L 跑批完成态页面；可重复执行
UPDATE SYS_PORTAL_FUNC SET MENU_PATH = '/report/initial?moduleId={moduleId}', REMARK = '跑批完成态数据查询与对比'
 WHERE FUNC_CODE = 'COLLECT_DATA' AND DELETED = 0;

UPDATE SYS_PERMISSION SET MENU_PATH = '/report/initial?moduleId={moduleId}'
 WHERE PERM_CODE = 'menu:function:COLLECT_DATA' AND DELETED = 0;
