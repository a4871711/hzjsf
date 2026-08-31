-- 私教权益后台请假：status=5 表示请假中，pause_started_at 记录本轮请假的起点。
-- 结束请假时按该时间与当前时间的实际间隔顺延 expire_at；长期权益的 expire_at 仍保持 NULL。
SET @pause_column_exists = (
    SELECT COUNT(1)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'pt_member_private_benefit'
      AND COLUMN_NAME = 'pause_started_at'
);

SET @pause_column_sql = IF(
    @pause_column_exists = 0,
    'ALTER TABLE `pt_member_private_benefit` ADD COLUMN `pause_started_at` DATETIME DEFAULT NULL COMMENT ''后台发起私教权益请假的时间；非请假状态为空'' AFTER `expire_at`',
    'SELECT 1'
);

PREPARE pause_column_stmt FROM @pause_column_sql;
EXECUTE pause_column_stmt;
DEALLOCATE PREPARE pause_column_stmt;
