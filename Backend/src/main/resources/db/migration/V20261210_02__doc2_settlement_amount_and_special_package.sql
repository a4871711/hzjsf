-- =====================================================================
-- 文档2：订单结算金额、按节结算本金快照、特殊节次套餐及阶梯周期提成规则、权限按钮
-- Flyway 自动迁移脚本（MySQL 5.7/8.0 幂等可重复执行）
-- =====================================================================

-- 1. pt_private_order 新增 settlement_amount（结算金额）
SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_order' AND COLUMN_NAME = 'settlement_amount'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_order ADD COLUMN settlement_amount DECIMAL(12,2) NULL COMMENT ''结算金额（默认等于实付/售卖金额，可修改，可大于或小于商品售卖金额）'' AFTER paid_amount',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 历史已结清/已退款订单默认回填结算金额为实付金额；活跃分期单保持 NULL 由 COALESCE(settlement_amount, paid_amount) 动态随累计实付生效
UPDATE pt_private_order
SET settlement_amount = paid_amount
WHERE settlement_amount IS NULL
  AND paid_amount IS NOT NULL
  AND order_status IN (2, 4);

-- 2. pt_private_settlement_detail 新增按节闭环本金快照与特殊节次周期信息
SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'settled_basis'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN settled_basis DECIMAL(12,2) NULL COMMENT ''本次消耗订单结算本金''',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'order_settled_basis_total'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN order_settled_basis_total DECIMAL(12,2) NULL COMMENT ''本单累计已结算本金快照''',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'order_unsettled_basis'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN order_unsettled_basis DECIMAL(12,2) NULL COMMENT ''本单剩余未结算本金快照''',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'cycle_no'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN cycle_no INT NULL COMMENT ''特殊节次套餐所属结算周期序号''',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_private_settlement_detail' AND COLUMN_NAME = 'cycle_lesson_seq'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_private_settlement_detail ADD COLUMN cycle_lesson_seq INT NULL COMMENT ''特殊节次套餐周期内第几节课''',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. pt_coach_fee_rule 新增 special_cycle_config（特殊节次套餐阶梯周期提成配置）
SET @col_exists = (
    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pt_coach_fee_rule' AND COLUMN_NAME = 'special_cycle_config'
);
SET @sql_stmt = IF(@col_exists = 0,
    'ALTER TABLE pt_coach_fee_rule ADD COLUMN special_cycle_config TEXT NULL COMMENT ''特殊节次套餐阶梯周期提成配置JSON（rule_type=4使用）''',
    'SELECT 1'
);
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. 将「包月以上服务」(id=7) 重命名为「特殊节次套餐」，并与「体验服务」(id=1) 统一采用 settlement_mode=3
UPDATE pt_product_type
SET type_name = '特殊节次套餐'
WHERE (id = 7 OR type_name = '包月以上服务')
  AND deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM (
          SELECT id FROM pt_product_type WHERE type_name = '特殊节次套餐' AND deleted = 0
      ) existing_special
  );

UPDATE pt_product
SET settlement_mode = 3
WHERE product_type_id IN (1, 7)
  AND settlement_mode = 1;

UPDATE pt_private_order
SET settlement_mode = 3
WHERE settlement_version = 1
  AND product_type_id IN (1, 7)
  AND settlement_mode = 1;

-- 5. 购买记录增加独立「修改结算金额」按钮权限（普通角色可在角色管理中按需授权，超级管理员默认拥有）
SET @purchase_menu = (
    SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/purchase.html'
);
INSERT INTO sys_menu (parent_id, name, url, perms, type, icon, order_num)
SELECT @purchase_menu, '修改结算金额', NULL, 'sys:privateOrder:editSettlementAmount', 2, NULL, 10
FROM dual
WHERE @purchase_menu IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM sys_menu WHERE perms = 'sys:privateOrder:editSettlementAmount'
  );
