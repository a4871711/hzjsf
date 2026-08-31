-- 将普通课时、销售和包月课时提成统一到 pt_coach_fee_rule。
-- 旧 pt_coach_monthly_commission_rule 保留，只迁移数据，不删除，便于历史追溯和回滚。

SET @fee_rule_table_exists = (
  SELECT COUNT(1)
  FROM information_schema.tables
  WHERE table_schema = DATABASE() AND table_name = 'pt_coach_fee_rule'
);

SET @standard_column_exists = (
  SELECT COUNT(1)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'pt_coach_fee_rule'
    AND column_name = 'standard_lesson_count'
);
SET @add_standard_column_sql = IF(
  @fee_rule_table_exists > 0 AND @standard_column_exists = 0,
  'ALTER TABLE `pt_coach_fee_rule` ADD COLUMN `standard_lesson_count` INT NULL COMMENT ''包月课达到比例提成所需的订单累计有效课时'' AFTER `commission_rate`',
  'SELECT 1'
);
PREPARE add_standard_column_stmt FROM @add_standard_column_sql;
EXECUTE add_standard_column_stmt;
DEALLOCATE PREPARE add_standard_column_stmt;

SET @below_fee_column_exists = (
  SELECT COUNT(1)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'pt_coach_fee_rule'
    AND column_name = 'below_standard_lesson_fee'
);
SET @add_below_fee_column_sql = IF(
  @fee_rule_table_exists > 0 AND @below_fee_column_exists = 0,
  'ALTER TABLE `pt_coach_fee_rule` ADD COLUMN `below_standard_lesson_fee` DECIMAL(10,2) NULL COMMENT ''包月课未达到标准时的固定单节提成'' AFTER `standard_lesson_count`',
  'SELECT 1'
);
PREPARE add_below_fee_column_stmt FROM @add_below_fee_column_sql;
EXECUTE add_below_fee_column_stmt;
DEALLOCATE PREPARE add_below_fee_column_stmt;

SET @update_rule_type_comment_sql = IF(
  @fee_rule_table_exists > 0,
  'ALTER TABLE `pt_coach_fee_rule` MODIFY COLUMN `rule_type` TINYINT NOT NULL DEFAULT 1 COMMENT ''提成类型：1课时提成 2销售提成 3包月课时提成''',
  'SELECT 1'
);
PREPARE update_rule_type_comment_stmt FROM @update_rule_type_comment_sql;
EXECUTE update_rule_type_comment_stmt;
DEALLOCATE PREPARE update_rule_type_comment_stmt;

SET @legacy_monthly_table_exists = (
  SELECT COUNT(1)
  FROM information_schema.tables
  WHERE table_schema = DATABASE()
    AND table_name = 'pt_coach_monthly_commission_rule'
);

SET @migrate_legacy_monthly_sql = IF(
  @fee_rule_table_exists > 0 AND @legacy_monthly_table_exists > 0,
  'INSERT INTO `pt_coach_fee_rule`
      (`coach_id`, `product_id`, `store_id`, `rule_name`, `rule_type`, `lesson_fee`,
       `commission_rate`, `standard_lesson_count`, `below_standard_lesson_fee`,
       `effective_time`, `status`, `created_by`, `created_at`, `updated_by`, `updated_at`)
   SELECT m.coach_id, m.product_id, 0,
          LEFT(CONCAT(''包月课时提成-'', COALESCE(p.product_name, CAST(m.product_id AS CHAR))), 100),
          3, 0, m.commission_rate, m.standard_lesson_count, m.below_standard_lesson_fee,
          COALESCE(m.created_at, NOW()), 1, NULL, COALESCE(m.created_at, NOW()),
          NULL, COALESCE(m.updated_at, m.created_at, NOW())
   FROM pt_coach_monthly_commission_rule m
   LEFT JOIN pt_product p ON p.id = m.product_id
   WHERE NOT EXISTS (
       SELECT 1
       FROM pt_coach_fee_rule f
       WHERE f.coach_id = m.coach_id
         AND f.product_id = m.product_id
         AND f.store_id = 0
         AND f.rule_type = 3
   )',
  'SELECT 1'
);
PREPARE migrate_legacy_monthly_stmt FROM @migrate_legacy_monthly_sql;
EXECUTE migrate_legacy_monthly_stmt;
DEALLOCATE PREPARE migrate_legacy_monthly_stmt;
