-- 本次未执行；下次启动时Flyway将自动迁移，须先备份并验证。旧订单version=0，不回填等级比例或重算历史到账。
ALTER TABLE pt_product
  ADD COLUMN settlement_mode TINYINT NOT NULL DEFAULT 1 COMMENT '1按节 2按周期',
  ADD COLUMN settlement_cycle_config TEXT NULL COMMENT '周期配置JSON，空为单周期包月',
  ADD COLUMN lesson_limit_type TINYINT NOT NULL DEFAULT 1 COMMENT '1限次数 2不限次数';
UPDATE pt_product SET settlement_mode=2 WHERE product_type_id=3;
ALTER TABLE pt_coach_level ADD COLUMN lesson_commission_rate DECIMAL(7,4) NULL COMMENT '等级授课提成百分比，需人工配置';
ALTER TABLE pt_private_order
  ADD COLUMN settlement_version INT NOT NULL DEFAULT 0,
  ADD COLUMN settlement_mode TINYINT NOT NULL DEFAULT 1,
  ADD COLUMN settlement_cycle_config TEXT NULL,
  ADD COLUMN lesson_limit_type TINYINT NOT NULL DEFAULT 1,
  ADD COLUMN settlement_started_at DATETIME NULL,
  ADD COLUMN settlement_closed_at DATETIME NULL;
ALTER TABLE pt_member_private_benefit ADD COLUMN lesson_limit_type TINYINT NOT NULL DEFAULT 1,
  MODIFY COLUMN effective_at DATETIME NULL COMMENT '周期合同首次正式上课前为空';
CREATE TABLE pt_private_settlement_cycle (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  benefit_id BIGINT NOT NULL,
  cycle_no INT NOT NULL,
  total_cycles INT NOT NULL,
  start_at DATETIME NOT NULL,
  end_at DATETIME NOT NULL COMMENT '左闭右开；结束后的次日零点起可结算',
  amount_percent DECIMAL(7,4) NOT NULL,
  period_amount DECIMAL(14,2) NOT NULL,
  standard_lesson_count INT NOT NULL,
  commission_rate DECIMAL(7,4) NOT NULL,
  below_standard_lesson_fee DECIMAL(14,2) NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待结算 1已结算 2退款关闭',
  settled_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY(id), UNIQUE KEY uk_order_cycle(order_id,cycle_no),
  KEY idx_cycle_due(status,end_at), KEY idx_cycle_benefit(benefit_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE pt_private_settlement_detail (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  benefit_id BIGINT NOT NULL,
  cycle_id BIGINT NULL,
  appointment_id BIGINT NULL,
  coach_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  lesson_count INT NOT NULL,
  settlement_type TINYINT NOT NULL COMMENT '1按节 2周期',
  grade_rate DECIMAL(7,4) NULL,
  theoretical_amount DECIMAL(14,2) NOT NULL,
  actual_amount DECIMAL(14,2) NOT NULL,
  trade_no VARCHAR(100) NOT NULL,
  remark VARCHAR(500) NULL,
  settled_at DATETIME NOT NULL,
  updated_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY(id), UNIQUE KEY uk_settlement_trade(trade_no),
  KEY idx_detail_order(order_id), KEY idx_detail_cycle(cycle_id),
  KEY idx_detail_coach(coach_id,settled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
