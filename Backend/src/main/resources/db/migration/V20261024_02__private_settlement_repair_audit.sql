-- 补差只追加带业务键的流水；原始到账流水不覆盖。每个目标、版本只能修复一次。
CREATE TABLE pt_private_settlement_repair (
  id BIGINT NOT NULL AUTO_INCREMENT,
  target_type TINYINT NOT NULL COMMENT '1课程结算明细 2待结销售收款',
  target_id BIGINT NOT NULL,
  repair_version VARCHAR(40) NOT NULL,
  plan_hash CHAR(64) NOT NULL,
  before_snapshot MEDIUMTEXT NOT NULL,
  after_snapshot MEDIUMTEXT NOT NULL,
  difference_amount DECIMAL(14,2) NOT NULL,
  trade_no VARCHAR(100) NOT NULL,
  operator_id BIGINT NOT NULL COMMENT '0表示经授权的维护任务',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(id),
  UNIQUE KEY uk_settlement_repair_target(target_type,target_id,repair_version),
  UNIQUE KEY uk_settlement_repair_trade(trade_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='私教结算补差快照与防重审计';

-- 补差是独立资金操作，不把已有向下调账权限自动扩展成补发权限，也不自动授予普通角色。
INSERT INTO sys_menu(parent_id,name,perms,type,order_num)
SELECT m.menu_id,'历史结算补差','sys:privateSettlement:repair',2,3
FROM sys_menu m WHERE m.url='modules/sys/privateReport.html'
  AND NOT EXISTS(SELECT 1 FROM sys_menu x WHERE x.perms='sys:privateSettlement:repair');
