-- 教练端待完善需求：伴练类型、教练主页资料、赠课回收审计、预约来源与取消人。

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_coach'
     AND CONSTRAINT_NAME = 'chk_pt_coach_type') > 0,
  'ALTER TABLE `pt_coach` DROP CHECK `chk_pt_coach_type`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

ALTER TABLE `pt_coach`
  MODIFY COLUMN `coach_type` TINYINT NOT NULL DEFAULT 1 COMMENT '教练类型：1私教 2自由教练 3伴练';

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_coach'
     AND COLUMN_NAME = 'lesson_count_base') = 0,
  'ALTER TABLE `pt_coach` ADD COLUMN `lesson_count_base` INT NOT NULL DEFAULT 0 COMMENT ''教练主页累计上课基础值'' AFTER `certificate_urls`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_coach'
     AND COLUMN_NAME = 'student_cases_json') = 0,
  'ALTER TABLE `pt_coach` ADD COLUMN `student_cases_json` LONGTEXT NULL COMMENT ''学员案例JSON文本，仅含训前图、训后图和说明'' AFTER `lesson_count_base`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

-- MySQL 5.6 不支持可执行的 CHECK 约束，由服务层统一校验；MySQL 8 及以上补充数据库约束。
SET @ddl_sql = IF(
  CAST(SUBSTRING_INDEX(VERSION(), '.', 1) AS UNSIGNED) >= 8
    AND (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
         WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_coach'
           AND CONSTRAINT_NAME = 'chk_pt_coach_type') = 0,
  'ALTER TABLE `pt_coach` ADD CONSTRAINT `chk_pt_coach_type` CHECK (`coach_type` IN (1, 2, 3))',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_order'
     AND COLUMN_NAME = 'reclaimed_at') = 0,
  'ALTER TABLE `pt_private_order` ADD COLUMN `reclaimed_at` DATETIME NULL COMMENT ''赠课回收时间'' AFTER `gift_request_no`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_order'
     AND COLUMN_NAME = 'reclaimed_by') = 0,
  'ALTER TABLE `pt_private_order` ADD COLUMN `reclaimed_by` BIGINT NULL COMMENT ''赠课回收操作教练账号'' AFTER `reclaimed_at`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_appointment'
     AND COLUMN_NAME = 'source_type') = 0,
  'ALTER TABLE `pt_private_appointment` ADD COLUMN `source_type` TINYINT NOT NULL DEFAULT 1 COMMENT ''预约来源：1会员端 2教练端 3系统端 4后台端'' AFTER `auto_process`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_appointment'
     AND COLUMN_NAME = 'cancel_actor_type') = 0,
  'ALTER TABLE `pt_private_appointment` ADD COLUMN `cancel_actor_type` TINYINT NULL COMMENT ''取消人类型：1会员 2教练 3系统 4后台'' AFTER `cancel_reason`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

SET @ddl_sql = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_appointment'
     AND COLUMN_NAME = 'cancel_actor_id') = 0,
  'ALTER TABLE `pt_private_appointment` ADD COLUMN `cancel_actor_id` BIGINT NULL COMMENT ''取消人账号ID，系统取消为空'' AFTER `cancel_actor_type`',
  'SELECT 1'
);
PREPARE ddl_stmt FROM @ddl_sql;
EXECUTE ddl_stmt;
DEALLOCATE PREPARE ddl_stmt;

UPDATE `pt_private_appointment` AS a
LEFT JOIN `pt_coach` AS c ON c.id = a.coach_id
SET a.`source_type` = CASE
  WHEN a.`created_by` = a.`member_id` THEN 1
  WHEN a.`created_by` = c.`user_id` THEN 2
  ELSE 4
END
WHERE a.`created_by` IS NOT NULL;
