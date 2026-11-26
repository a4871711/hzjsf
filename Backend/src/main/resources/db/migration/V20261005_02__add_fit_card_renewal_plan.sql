-- 先执行迁移再发布后端。旧卡默认采用原普通账号模板，后续可逐卡修改。
-- 已签约协议及扣款数据不变；回滚应用时可保留此列，不应删除已配置的模板数据。
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'fit_card' AND COLUMN_NAME = 'renewalPlanId') = 0,
    'ALTER TABLE fit_card ADD COLUMN renewalPlanId VARCHAR(20) NULL COMMENT ''微信自动续费模板ID''', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE fit_card SET renewalPlanId = CASE WHEN cardType = 0 THEN '190490' ELSE '190491' END
WHERE renewalPlanId IS NULL;
