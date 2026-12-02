-- =====================================================================
-- 管理端小程序全渠道营收统计 + 全系统门店数据隔离 + 团购核销金额采集
-- Flyway 自动迁移脚本（兼容 MySQL 5.6+ / 8.0+，全幂等，支持重复安全执行）
--
-- 变更清单：
-- 1) sys_coupon           新增 verify_price（团购核销参考价）
-- 2) coupon               新增 verify_store_addr_id / verify_amount / platform_original_amount
--                              verify_code / verify_deal_title / amount_source
--                         新增索引 idx_coupon_verify_stats + 回填历史单店核销记录
-- 3) card_pause_record    新增 store_addr_id + 索引 idx_pause_store_pay + 回填历史停卡归属门店
-- 4) vip_benefit_transfer 新增 from_store_addr_id + 索引 idx_vbt_from_store_addr + 回填发起门店
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. sys_coupon: 新增团购核销参考价 verify_price
-- ---------------------------------------------------------------------
SET @col_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_coupon'
      AND COLUMN_NAME = 'verify_price'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `sys_coupon` ADD COLUMN `verify_price` DECIMAL(10,2) DEFAULT NULL COMMENT ''团购核销参考价(元)'' AFTER `couponPrice`',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------
-- 2. coupon: 新增美团/抖音核销归属门店与金额采集列 + 统计索引 + 历史回填
-- ---------------------------------------------------------------------
SET @col_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'coupon'
      AND COLUMN_NAME = 'verify_store_addr_id'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `verify_store_addr_id` BIGINT DEFAULT NULL COMMENT ''核销归属门店(store_address.storeAddrId)''',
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
      AND COLUMN_NAME = 'verify_amount'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `verify_amount` DECIMAL(10,2) DEFAULT NULL COMMENT ''美团/抖音核销金额(元)''',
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
      AND COLUMN_NAME = 'platform_original_amount'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `platform_original_amount` DECIMAL(10,2) DEFAULT NULL COMMENT ''平台原价(元)''',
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
      AND COLUMN_NAME = 'verify_code'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `verify_code` VARCHAR(64) DEFAULT NULL COMMENT ''核销券码(脱敏)''',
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
      AND COLUMN_NAME = 'verify_deal_title'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `verify_deal_title` VARCHAR(128) CHARACTER SET utf8mb4 DEFAULT NULL COMMENT ''平台团购商品名称快照''',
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
      AND COLUMN_NAME = 'amount_source'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `coupon` ADD COLUMN `amount_source` TINYINT DEFAULT NULL COMMENT ''金额来源:1平台接口实付 2模板团购价 3抵扣面值兜底''',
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
      AND INDEX_NAME = 'idx_coupon_verify_stats'
);
SET @ddl = IF(@idx_exists = 0,
    'ALTER TABLE `coupon` ADD KEY `idx_coupon_verify_stats` (`couponType`, `verify_store_addr_id`, `createdDate`)',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2b. 回填单店历史抖音/美团核销记录的核销归属门店（仅回填空值，幂等）
UPDATE `coupon`
SET `verify_store_addr_id` = CAST(TRIM(`storeAddrIds`) AS UNSIGNED)
WHERE `couponType` IN (1, 2)
  AND `verify_store_addr_id` IS NULL
  AND `storeAddrIds` IS NOT NULL
  AND TRIM(`storeAddrIds`) REGEXP '^[1-9][0-9]{0,17}$';

-- ---------------------------------------------------------------------
-- 3. card_pause_record: 新增停卡归属门店快照 store_addr_id + 索引 + 历史回填
-- ---------------------------------------------------------------------
SET @col_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'card_pause_record'
      AND COLUMN_NAME = 'store_addr_id'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `card_pause_record` ADD COLUMN `store_addr_id` BIGINT DEFAULT NULL COMMENT ''停卡归属门店快照(store_address.storeAddrId)'' AFTER `card_order_id`',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'card_pause_record'
      AND INDEX_NAME = 'idx_pause_store_pay'
);
SET @ddl = IF(@idx_exists = 0,
    'ALTER TABLE `card_pause_record` ADD KEY `idx_pause_store_pay` (`store_addr_id`, `pause_type`, `pay_time`)',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3b. 回填历史停卡归属门店：优先取被停卡订单门店，其次取会员当前门店（忽略0）
UPDATE `card_pause_record` t
LEFT JOIN `card_order` co ON co.`cardOrderId` = t.`card_order_id`
LEFT JOIN `user_info` u ON u.`userId` = t.`user_id`
SET t.`store_addr_id` = COALESCE(NULLIF(co.`storeAddressId`, 0), NULLIF(u.`nowStoreId`, 0))
WHERE t.`store_addr_id` IS NULL
  AND COALESCE(NULLIF(co.`storeAddressId`, 0), NULLIF(u.`nowStoreId`, 0)) IS NOT NULL;

-- ---------------------------------------------------------------------
-- 4. vip_benefit_transfer: 新增发起方权益卡归属门店 from_store_addr_id + 索引 + 历史回填
-- ---------------------------------------------------------------------
SET @col_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'vip_benefit_transfer'
      AND COLUMN_NAME = 'from_store_addr_id'
);
SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `vip_benefit_transfer` ADD COLUMN `from_store_addr_id` BIGINT DEFAULT NULL COMMENT ''发起方权益卡归属门店(store_address.storeAddrId)'' AFTER `from_store_id`',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (
    SELECT COUNT(1)
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'vip_benefit_transfer'
      AND INDEX_NAME = 'idx_vbt_from_store_addr'
);
SET @ddl = IF(@idx_exists = 0,
    'ALTER TABLE `vip_benefit_transfer` ADD KEY `idx_vbt_from_store_addr` (`from_store_addr_id`, `status`, `created_date`)',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4b. 回填历史转让单发起门店：优先取 vip_benefit.store_addr_id，为空则按 store_id 映射 store_address
UPDATE `vip_benefit_transfer` t
LEFT JOIN `vip_benefit` b ON b.`vip_benefit_id` = t.`vip_benefit_id`
LEFT JOIN (
    SELECT `storeId`, MIN(`storeAddrId`) AS `storeAddrId`
    FROM `store_address`
    GROUP BY `storeId`
) sa ON sa.`storeId` = COALESCE(b.`store_id`, t.`from_store_id`)
SET t.`from_store_addr_id` = COALESCE(NULLIF(b.`store_addr_id`, 0), sa.`storeAddrId`)
WHERE t.`from_store_addr_id` IS NULL
  AND COALESCE(NULLIF(b.`store_addr_id`, 0), sa.`storeAddrId`) IS NOT NULL;
