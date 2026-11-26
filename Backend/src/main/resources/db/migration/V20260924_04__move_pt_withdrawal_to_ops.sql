-- 提现审核属于私教运营；通过 URL 精确定位，保留原菜单 ID 和角色授权。
UPDATE sys_menu withdrawal
JOIN sys_menu ops ON ops.name = '私教运营' AND ops.parent_id = 0 AND ops.type = 0
SET withdrawal.parent_id = ops.menu_id,
    withdrawal.order_num = 10
WHERE withdrawal.url = 'modules/sys/ptCoachWithdrawal.html'
  AND withdrawal.type = 1
  AND withdrawal.parent_id <> ops.menu_id;
