-- 原登记时间和操作人保留；修改记录、原值及新值单独审计。
ALTER TABLE pt_coach_income_adjustment ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT '修改版本';
CREATE TABLE pt_coach_income_edit (
  id BIGINT NOT NULL AUTO_INCREMENT,
  income_id BIGINT NOT NULL,
  request_no VARCHAR(64) NOT NULL,
  before_snapshot MEDIUMTEXT NOT NULL,
  after_snapshot MEDIUMTEXT NOT NULL,
  operator_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY(id),
  UNIQUE KEY uk_income_edit_request(request_no),
  KEY idx_income_edit_income(income_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='其它收入修改审计';
