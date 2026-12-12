-- =====================================================================
-- 抖音核销预计收入（商家货款 fund_amount.goods）自动回填
-- Flyway 自动迁移脚本（兼容 MySQL 5.6+ / 8.0+，全幂等）
--
-- 变更清单：
-- 1) coupon 新增 verify_cert_id（抖音验券返回的 certificate_id）
-- 2) coupon 新增 settle_sync_status（0待同步 1已同步预计收入 2超期放弃）
-- 3) coupon 新增索引 idx_coupon_settle_sync 加速定时任务扫描
-- =====================================================================

SET @col_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'coupon'
      AND COLUMN_NAME = 'verify_cert_id'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `verify_cert_id` VARCHAR(64) DEFAULT NULL COMMENT ''平台核销券ID(如抖音certificate_id)'' AFTER `verify_code`',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'coupon'
      AND COLUMN_NAME = 'settle_sync_status'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `settle_sync_status` TINYINT DEFAULT 0 COMMENT ''分账预计收入同步状态:0待同步 1已同步 2超期结束'' AFTER `amount_source`',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'coupon'
      AND INDEX_NAME = 'idx_coupon_settle_sync'
);
SET @ddl = IF(@idx_exists = 0,
    'ALTER TABLE `coupon` ADD KEY `idx_coupon_settle_sync` (`couponType`, `settle_sync_status`, `createdDate`)',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
