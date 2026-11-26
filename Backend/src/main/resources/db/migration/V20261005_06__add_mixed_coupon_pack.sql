-- 会员卡管理中的优惠券商品，独立于健身卡权益及营销券模板。
CREATE TABLE mk_coupon_pack (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  coupon_name VARCHAR(100) NOT NULL COMMENT '优惠券商品名称',
  sale_price DECIMAL(10,2) UNSIGNED NOT NULL COMMENT '整包单价',
  original_price DECIMAL(10,2) UNSIGNED NOT NULL COMMENT '整包原价',
  status TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1上架 2下架，与会员卡管理一致',
  is_deleted TINYINT UNSIGNED NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id), KEY idx_pack_status (is_deleted, status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组合优惠券商品';
CREATE TABLE mk_coupon_pack_item (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  pack_id BIGINT UNSIGNED NOT NULL,
  coupon_id BIGINT UNSIGNED NOT NULL,
  quantity SMALLINT UNSIGNED NOT NULL COMMENT '该种券发放张数',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id), UNIQUE KEY uk_pack_coupon (pack_id, coupon_id), KEY idx_item_coupon (coupon_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='券包关联券种及数量';
ALTER TABLE mk_coupon_pack_order
  ADD COLUMN pack_id BIGINT UNSIGNED DEFAULT NULL COMMENT '组合商品ID；NULL为旧版单券订单',
  ADD KEY idx_order_pack_member (pack_id, member_id, order_status);
CREATE TABLE mk_coupon_pack_order_item (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  order_id BIGINT UNSIGNED NOT NULL,
  coupon_id BIGINT UNSIGNED NOT NULL,
  coupon_name VARCHAR(100) NOT NULL,
  coupon_type TINYINT UNSIGNED NOT NULL,
  valid_days INT UNSIGNED NOT NULL,
  quantity SMALLINT UNSIGNED NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id), UNIQUE KEY uk_order_coupon (order_id, coupon_id), KEY idx_order_item_coupon (coupon_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='下单时关联优惠券快照';
-- 如上一版已配置售卖，保留为单券组合商品；不变更旧订单的发放含义。
INSERT INTO mk_coupon_pack (id, coupon_name, sale_price, original_price, status)
SELECT id, coupon_name, sale_price, sale_price, IF(status = 1, 1, 2)
FROM mk_coupon WHERE sale_price > 0 AND deleted = 0;
INSERT INTO mk_coupon_pack_item (pack_id, coupon_id, quantity)
SELECT id, id, pack_quantity FROM mk_coupon WHERE sale_price > 0 AND deleted = 0;
