-- 前提：已执行 V20260924_03__add_private_admin_change_log.sql。
-- 新菜单紧随私教合同，同级后续菜单顺延；复用合同详情权限，不改变业务数据。
START TRANSACTION;
SET @contract_menu_id = NULL;
SET @contract_parent_id = NULL;
SET @contract_order = NULL;
SELECT menu_id, parent_id, COALESCE(order_num, 0)
INTO @contract_menu_id, @contract_parent_id, @contract_order
FROM sys_menu WHERE url = 'modules/sys/memberBenefit.html' AND type = 1
ORDER BY menu_id LIMIT 1;
SET @change_menu_id = (SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/memberBenefitChangeLog.html');
UPDATE sys_menu SET order_num = order_num + 1
WHERE @contract_menu_id IS NOT NULL AND @change_menu_id IS NULL
  AND parent_id = @contract_parent_id AND order_num > @contract_order;
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT @contract_parent_id, '私教合同变更记录', 'modules/sys/memberBenefitChangeLog.html',
       'sys:memberBenefit:info', 1, 'fa fa-history', @contract_order + 1
FROM dual WHERE @contract_menu_id IS NOT NULL AND @change_menu_id IS NULL;
SET @change_menu_id = (SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/memberBenefitChangeLog.html');
INSERT INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT rm.role_id, @change_menu_id FROM sys_role_menu rm
WHERE rm.menu_id = @contract_menu_id AND @change_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu existing WHERE existing.role_id = rm.role_id AND existing.menu_id = @change_menu_id);
COMMIT;
