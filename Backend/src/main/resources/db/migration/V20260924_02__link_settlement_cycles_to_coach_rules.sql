-- 新订单的结算周期只保存天数与实付占比；旧周期保留原分成字段作历史快照。
-- NULL 表示结算时按实际授课教练、商品和门店匹配包月课时分成规则。
ALTER TABLE pt_private_settlement_cycle
  MODIFY COLUMN standard_lesson_count INT NULL,
  MODIFY COLUMN commission_rate DECIMAL(7,4) NULL,
  MODIFY COLUMN below_standard_lesson_fee DECIMAL(14,2) NULL;

-- 首次上课前调整有效期时还没有周期记录，增减天数先记在订单上，建周期时计入最后一期。
ALTER TABLE pt_private_order
  ADD COLUMN settlement_adjust_days INT NOT NULL DEFAULT 0 COMMENT '管理端增减有效期天数，仅作用于最后结算周期',
  ADD COLUMN settlement_pause_seconds BIGINT NOT NULL DEFAULT 0 COMMENT '首次上课前累计请假秒数，仅作用于最后结算周期';
