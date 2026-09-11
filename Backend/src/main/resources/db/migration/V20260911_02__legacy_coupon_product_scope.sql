-- 新增字段默认 NULL：原模板和已领券保留旧范围；新发券复制体验课范围。
ALTER TABLE sys_coupon ADD COLUMN private_product_ids VARCHAR(1000) NULL COMMENT '指定私教体验商品ID，逗号分隔';
ALTER TABLE coupon ADD COLUMN private_product_ids VARCHAR(1000) NULL COMMENT '发券时的体验商品范围快照',
    ADD COLUMN reserved_order_no VARCHAR(64) NULL COMMENT '占用该券的订单号',
    ADD UNIQUE KEY uk_coupon_reserved_order (reserved_order_no);
ALTER TABLE pt_private_order ADD COLUMN legacy_coupon_id BIGINT NULL COMMENT '使用的旧体系会员券ID';
-- 回退前须处理新增订单与占用券；不可直接删字段，否则丢失用券关联。
