-- 周期总上限与单日上限分别配置；旧商品按本次需求默认每天最多 1 节。
SET @day_limit_column_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_product'
    AND COLUMN_NAME = 'max_lessons_per_day'
);
SET @day_limit_column_sql = IF(@day_limit_column_exists = 0,
  'ALTER TABLE `pt_product` ADD COLUMN `max_lessons_per_day` INT NOT NULL DEFAULT 1 COMMENT ''每名会员同一权益每天最多上课节数'' AFTER `daily_lesson_limit`',
  'SELECT 1');
PREPARE day_limit_column_stmt FROM @day_limit_column_sql;
EXECUTE day_limit_column_stmt;
DEALLOCATE PREPARE day_limit_column_stmt;
