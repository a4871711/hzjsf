-- 为企业团购卡增加独立编辑权限，不调整表结构和已有卡片数据。
SET @enterprise_menu=(SELECT MIN(menu_id) FROM sys_menu WHERE url='modules/sys/enterpriseCard.html');
INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT @enterprise_menu,'编辑团购订单',NULL,'sys:enterpriseCard:update',2,NULL,1 FROM dual
WHERE @enterprise_menu IS NOT NULL AND NOT EXISTS(SELECT 1 FROM sys_menu WHERE perms='sys:enterpriseCard:update');
-- 普通角色需在角色管理中明确授予此权限；详情沿用 sys:enterpriseCard:list。
