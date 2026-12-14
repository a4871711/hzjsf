-- =====================================================================
-- 按节/特殊节次结算明细新增课时快照：结算当时的订单总课时、本节结算后剩余课时。
-- 之后后台再增减总课时，历史明细仍显示结算当时的值。
-- Flyway 自动迁移脚本（MySQL 5.7/8.0 幂等可重复执行）
-- =====================================================================

SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'order_total_lessons'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN order_total_lessons INT NULL COMMENT ''结算当时订单总课时快照'' AFTER order_unsettled_basis',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'remaining_lessons_after'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN remaining_lessons_after INT NULL COMMENT ''本节结算后剩余课时快照'' AFTER order_total_lessons',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 历史明细回填：没有当时快照，按迁移时的权益总课时及截至该节累计完成课时推算，一次性冻结。
UPDATE pt_private_settlement_detail d
INNER JOIN pt_private_appointment a ON a.id = d.appointment_id
INNER JOIN pt_member_private_benefit b ON b.order_id = d.order_id
SET d.order_total_lessons = b.total_lessons,
    d.remaining_lessons_after = GREATEST(b.total_lessons - (
        SELECT IFNULL(SUM(a2.lesson_count), 0) FROM pt_private_appointment a2
        WHERE a2.order_id = a.order_id AND a2.deleted = 0 AND a2.appointment_status = 3
          AND (a2.finish_at < a.finish_at OR (a2.finish_at = a.finish_at AND a2.id <= a.id))
    ), 0)
WHERE d.settlement_type IN (1, 3)
  AND d.order_total_lessons IS NULL
  AND b.lesson_limit_type = 1;
