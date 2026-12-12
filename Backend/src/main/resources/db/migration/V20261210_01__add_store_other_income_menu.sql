-- =====================================================================
-- 门店管理菜单下新增「其他收入和退费」子菜单并同步现有门店管理角色权限
-- Flyway 自动迁移脚本（幂等可重复执行）
-- =====================================================================

SET @store_manage_parent = (
    SELECT MIN(menu_id)
    FROM sys_menu
    WHERE name = '门店管理' AND type = 0
);
SET @store_manage_parent = COALESCE(
    @store_manage_parent,
    (SELECT parent_id FROM sys_menu WHERE url = 'modules/sys/store.html' ORDER BY menu_id ASC LIMIT 1),
    0
);

INSERT INTO sys_menu (parent_id, name, url, perms, type, icon, order_num)
SELECT
    @store_manage_parent,
    '其他收入和退费',
    'modules/sys/storeOtherIncome.html',
    'sys:otherIncome:list,sys:otherIncome:save,sys:otherIncome:update,sys:otherIncome:delete',
    1,
    'fa fa-money',
    99
FROM dual
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE url = 'modules/sys/storeOtherIncome.html'
);

SET @other_income_menu_id = (
    SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/storeOtherIncome.html'
);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, @other_income_menu_id
FROM sys_role_menu rm
INNER JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE @other_income_menu_id IS NOT NULL
  AND (m.url = 'modules/sys/store.html' OR m.menu_id = @store_manage_parent)
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_menu exist
      WHERE exist.role_id = rm.role_id AND exist.menu_id = @other_income_menu_id
  );
