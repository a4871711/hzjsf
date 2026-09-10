-- 仅修改展示名称，保留原菜单ID、路由和权限。
UPDATE sys_menu SET name = '私教合同'
WHERE url = 'modules/sys/memberBenefit.html' AND name = '会员私教权益';
