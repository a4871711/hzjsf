-- 本次仅交付脚本。项目启动会由 Flyway 自动迁移，发布前须备份并验证；不回填历史资金流水。
CREATE TABLE pt_private_settlement_adjustment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  settlement_detail_id BIGINT NOT NULL COMMENT '被调整的结算明细',
  before_amount DECIMAL(14,2) NOT NULL,
  actual_amount DECIMAL(14,2) NOT NULL,
  operator_id BIGINT NOT NULL,
  remark VARCHAR(500) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(id),
  KEY idx_settlement_adjustment_detail(settlement_detail_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='私教实际结算金额调整记录';
CREATE TABLE pt_coach_income_adjustment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  coach_id BIGINT NOT NULL,
  request_no VARCHAR(64) NOT NULL COMMENT '一次表单提交固定的防重编号',
  sale_refund DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '销售提成退费，正数表示扣款',
  subsidy DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '补贴，正数表示收入',
  violation DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '违规扣款',
  leave_deduction DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '请假扣款',
  other_amount DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '其它收支，可正可负',
  net_amount DECIMAL(14,2) NOT NULL COMMENT '本次合计净收入',
  operator_id BIGINT NOT NULL,
  remark VARCHAR(500) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(id), UNIQUE KEY uk_coach_income_request(request_no),
  KEY idx_coach_income_created(coach_id,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='私教其它收入登记及操作审计';

-- 挂到现有报表菜单，独立资金写权限，不自动为角色增加资金操作权限。
INSERT INTO sys_menu(parent_id,name,perms,type,order_num)
SELECT m.menu_id,'调整实际结算金额','sys:privateSettlement:update',2,1
FROM sys_menu m WHERE m.url='modules/sys/privateReport.html'
  AND NOT EXISTS(SELECT 1 FROM sys_menu x WHERE x.perms='sys:privateSettlement:update');
INSERT INTO sys_menu(parent_id,name,perms,type,order_num)
SELECT m.menu_id,'登记教练其它收入','sys:privateSettlement:income',2,2
FROM sys_menu m WHERE m.url='modules/sys/privateReport.html'
  AND NOT EXISTS(SELECT 1 FROM sys_menu x WHERE x.perms='sys:privateSettlement:income');
