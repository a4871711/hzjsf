-- 私教分期改为“逐期购买权益期限”。
-- 商品规则保存每一期的金额和有效天数；订单账单保存 duration_days 快照，
-- 后续即使管理员修改商品配置，也不会改变已经生成的会员账单。

ALTER TABLE `pt_installment_rule`
  ADD COLUMN `period_config` TEXT DEFAULT NULL COMMENT '逐期配置JSON：periodNo、durationDays、amount' AFTER `installment_interval_months`;

ALTER TABLE `pt_order_installment_bill`
  ADD COLUMN `duration_days` INT DEFAULT NULL COMMENT '本期支付后增加的权益有效天数快照' AFTER `due_amount`;
