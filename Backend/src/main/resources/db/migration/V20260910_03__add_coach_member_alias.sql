-- 教练给自己负责的会员设置专属称呼；同一会员可分别被不同教练备注。
CREATE TABLE IF NOT EXISTS `pt_coach_member_alias` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `coach_id` BIGINT UNSIGNED NOT NULL COMMENT '私教教练ID',
  `member_id` BIGINT UNSIGNED NOT NULL COMMENT '会员 user_info.userId',
  `alias_name` VARCHAR(64) NOT NULL COMMENT '教练专属称呼',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pt_coach_member_alias` (`coach_id`, `member_id`),
  KEY `idx_pt_coach_member_alias_member` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='教练专属会员称呼';
