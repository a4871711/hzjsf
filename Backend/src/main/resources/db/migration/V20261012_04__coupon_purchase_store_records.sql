ALTER TABLE mk_coupon_pack_order ADD COLUMN purchase_store_addr_id BIGINT UNSIGNED DEFAULT NULL COMMENT '购买归属门店，存量未留存时为NULL',
    ADD KEY idx_coupon_purchase_store (purchase_store_addr_id, order_status, id),
    ADD KEY idx_coupon_purchase_paid (member_id, order_status, id);

-- 存量按支付时已经留存的账务归属回填；一个账务门店对应多个地址时不猜测具体购买门店。
UPDATE mk_coupon_pack_order o
JOIN (SELECT orderNo, userId, MIN(storeId) AS storeId FROM income_pay_detail
    WHERE payType = 16 AND storeId IS NOT NULL GROUP BY orderNo, userId HAVING COUNT(DISTINCT storeId) = 1) i
    ON i.orderNo = o.order_no AND i.userId = o.member_id
JOIN (SELECT storeId, MIN(storeAddrId) AS storeAddrId FROM store_address
    GROUP BY storeId HAVING COUNT(*) = 1) s ON s.storeId = i.storeId
SET o.purchase_store_addr_id = s.storeAddrId
WHERE o.order_status = 1 AND o.purchase_store_addr_id IS NULL;

CREATE TABLE coupon_purchase_store_change (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    order_id BIGINT UNSIGNED NOT NULL,
    order_no VARCHAR(32) NOT NULL,
    member_id BIGINT UNSIGNED NOT NULL,
    member_name VARCHAR(255) DEFAULT NULL,
    phone VARCHAR(32) DEFAULT NULL,
    before_store_addr_id BIGINT UNSIGNED DEFAULT NULL,
    after_store_addr_id BIGINT UNSIGNED NOT NULL,
    before_store_name VARCHAR(255) DEFAULT NULL,
    after_store_name VARCHAR(255) NOT NULL,
    operator_id BIGINT NOT NULL,
    operator_account VARCHAR(255) NOT NULL,
    reason VARCHAR(500) NOT NULL DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id), KEY idx_coupon_change_order (order_id, id),
    KEY idx_coupon_change_before (before_store_addr_id, id), KEY idx_coupon_change_after (after_store_addr_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='优惠券购买门店变更记录';

SET @coupon_member_parent = (SELECT MIN(menu_id) FROM sys_menu WHERE name = '会员管理' AND parent_id = 0 AND type = 0);
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT COALESCE(@coupon_member_parent, 0), '优惠券购买记录', 'modules/sys/couponPurchase.html', 'sys:couponPurchase:list', 1, 'fa fa-ticket', 21 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'sys:couponPurchase:list');
SET @coupon_purchase_menu = (SELECT MIN(menu_id) FROM sys_menu WHERE perms = 'sys:couponPurchase:list');
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT @coupon_purchase_menu, '变更购买门店', NULL, 'sys:couponPurchase:changeStore', 2, NULL, 0 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'sys:couponPurchase:changeStore');
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT COALESCE(@coupon_member_parent, 0), '优惠券门店变更记录', 'modules/sys/couponStoreChange.html', 'sys:couponStoreChange:list', 1, 'fa fa-exchange', 22 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'sys:couponStoreChange:list');
