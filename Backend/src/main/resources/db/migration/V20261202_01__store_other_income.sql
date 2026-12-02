-- =====================================================================
-- 门店自定义「其他收入(+)」与「自定义退费(-)」逐笔账本 + 凭证图片 + 修改审计日志
-- Flyway 自动迁移脚本（兼容 MySQL 5.6+ / 8.0+，幂等可重复执行）
-- =====================================================================

CREATE TABLE IF NOT EXISTS `store_other_income` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `record_type` TINYINT NOT NULL DEFAULT 1 COMMENT '记录类型:1其他收入(+) 2自定义退费(-)',
    `store_addr_id` BIGINT NOT NULL COMMENT '归属门店ID(store_address.storeAddrId)',
    `amount` DECIMAL(12,2) NOT NULL COMMENT '金额(元，正数；由record_type区分加减)',
    `pay_method` VARCHAR(64) NOT NULL COMMENT '收款/退费方式(手动填写，如现金/门店二维码/POS/小程序原路返回/线下转账)',
    `item_name` VARCHAR(128) NOT NULL COMMENT '收入/退费项目(手动填写)',
    `income_time` DATETIME NOT NULL COMMENT '入账/退费时间(精确到时分秒)',
    `remark` VARCHAR(500) DEFAULT '' COMMENT '备注说明',
    `voucher_urls` VARCHAR(1000) DEFAULT '' COMMENT '凭证图片key列表(逗号分隔，最多3张)',
    `edit_count` INT NOT NULL DEFAULT 0 COMMENT '修改次数',
    `operator_id` BIGINT NOT NULL COMMENT '录入人sys_user.user_id',
    `operator_name` VARCHAR(64) DEFAULT '' COMMENT '录入人姓名快照',
    `updated_by` BIGINT DEFAULT NULL COMMENT '最后修改人sys_user.user_id',
    `updated_by_name` VARCHAR(64) DEFAULT '' COMMENT '最后修改人姓名快照',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除:0正常 1已删除',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_soi_type_store_time` (`deleted`, `record_type`, `store_addr_id`, `income_time`),
    KEY `idx_soi_type_time` (`deleted`, `record_type`, `income_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='门店自定义其他收入与退费记录';

CREATE TABLE IF NOT EXISTS `store_other_income_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `income_id` BIGINT NOT NULL COMMENT '关联store_other_income.id',
    `record_type` TINYINT NOT NULL DEFAULT 1 COMMENT '记录类型:1其他收入 2自定义退费',
    `store_addr_id` BIGINT NOT NULL COMMENT '所属门店ID',
    `action_type` VARCHAR(16) NOT NULL COMMENT '操作类型:UPDATE/DELETE',
    `before_amount` DECIMAL(12,2) DEFAULT NULL COMMENT '修改前金额',
    `after_amount` DECIMAL(12,2) DEFAULT NULL COMMENT '修改后金额',
    `before_pay_method` VARCHAR(64) DEFAULT '' COMMENT '修改前方式',
    `after_pay_method` VARCHAR(64) DEFAULT '' COMMENT '修改后方式',
    `before_item_name` VARCHAR(128) DEFAULT '' COMMENT '修改前项目',
    `after_item_name` VARCHAR(128) DEFAULT '' COMMENT '修改后项目',
    `before_income_time` DATETIME DEFAULT NULL COMMENT '修改前时间',
    `after_income_time` DATETIME DEFAULT NULL COMMENT '修改后时间',
    `before_remark` VARCHAR(500) DEFAULT '' COMMENT '修改前备注',
    `after_remark` VARCHAR(500) DEFAULT '' COMMENT '修改后备注',
    `before_voucher_urls` VARCHAR(1000) DEFAULT '' COMMENT '修改前凭证',
    `after_voucher_urls` VARCHAR(1000) DEFAULT '' COMMENT '修改后凭证',
    `change_summary` VARCHAR(1000) DEFAULT '' COMMENT '人类可读变更摘要',
    `operator_id` BIGINT NOT NULL COMMENT '修改人sys_user.user_id',
    `operator_name` VARCHAR(64) DEFAULT '' COMMENT '修改人姓名快照',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_soil_income_id` (`income_id`, `id`),
    KEY `idx_soil_store_time` (`store_addr_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='门店自定义收支修改与删除审计日志';
