-- 简化券包：一包一种券。0元保持原来的免费领券行为；付费券只能购买或由后台发放。
ALTER TABLE mk_coupon
  ADD COLUMN sale_price DECIMAL(10,2) UNSIGNED NOT NULL DEFAULT 0.00 COMMENT '券包售价，0表示不售卖' AFTER valid_days,
  ADD COLUMN pack_quantity SMALLINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '每包优惠券张数，1到100' AFTER sale_price;

CREATE TABLE mk_coupon_pack_order (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(32) NOT NULL COMMENT '微信付款订单号，后缀d',
  member_id BIGINT UNSIGNED NOT NULL,
  coupon_id BIGINT UNSIGNED NOT NULL,
  coupon_name VARCHAR(100) NOT NULL COMMENT '下单时券名称',
  coupon_type TINYINT UNSIGNED NOT NULL,
  valid_days INT UNSIGNED NOT NULL COMMENT '下单时每张券有效天数',
  pack_quantity SMALLINT UNSIGNED NOT NULL,
  payable_amount DECIMAL(10,2) UNSIGNED NOT NULL,
  order_status TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0待支付 1已支付且已发券',
  transaction_id VARCHAR(64) DEFAULT NULL,
  paid_time DATETIME DEFAULT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_coupon_pack_order_no (order_no),
  UNIQUE KEY uk_coupon_pack_transaction (transaction_id),
  KEY idx_coupon_pack_member (member_id, id),
  KEY idx_coupon_pack_coupon (coupon_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='优惠券包购买订单';

-- 每张购入券可追溯到订单；唯一键同时防止同一订单重复发放同一张券。
-- 存量及后台发放记录保持NULL，不受唯一键影响。
ALTER TABLE mk_member_coupon
  ADD COLUMN purchase_order_id BIGINT UNSIGNED DEFAULT NULL COMMENT '券包购买订单ID' AFTER coupon_id,
  ADD COLUMN purchase_seq SMALLINT UNSIGNED DEFAULT NULL COMMENT '包内券序号，从1开始' AFTER purchase_order_id,
  ADD UNIQUE KEY uk_member_coupon_purchase (purchase_order_id, purchase_seq);

-- 沿用收支用途字典，16为本功能独立用途，不混入会员卡/私教购买。
INSERT INTO `constant` (`cId`, `ckey`, `constant`)
SELECT 1, '16', '优惠券包购买' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `constant` WHERE `cId` = 1 AND `ckey` = '16');
