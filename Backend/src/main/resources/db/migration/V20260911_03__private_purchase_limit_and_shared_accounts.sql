-- 月限购默认NULL：旧商品保持原累计限购规则。
ALTER TABLE pt_product ADD COLUMN monthly_purchase_limit INT NULL COMMENT '每人每自然月限购次数，NULL不限';

-- 购买人仍由pt_private_order.member_id确定，只记录额外共享人；初始无共享记录。
CREATE TABLE pt_private_order_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL COMMENT '所属私教购买订单',
    member_id BIGINT NOT NULL COMMENT '额外可使用课时的注册账号',
    created_by BIGINT NULL COMMENT '后台关联操作人',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_private_order_member (order_id, member_id),
    KEY idx_private_account_member (member_id, order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='私教订单课时共享账号';
