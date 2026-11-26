-- coach_id 仍是权益默认服务人；本表只保存后来增加的服务人员。
-- 不回填历史数据，旧权益继续通过 coach_id 授权，避免改变既有归属。
CREATE TABLE pt_member_private_benefit_coach_rel (
  benefit_id BIGINT UNSIGNED NOT NULL,
  coach_id BIGINT UNSIGNED NOT NULL,
  created_by BIGINT UNSIGNED DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (benefit_id, coach_id),
  KEY idx_benefit_service_coach (coach_id, benefit_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='私教合同额外服务人员';
