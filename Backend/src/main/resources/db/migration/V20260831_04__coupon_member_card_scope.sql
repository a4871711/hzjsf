-- 优惠券指定商品支持多业务商品，并接通会员卡订单的营销券快照与状态追踪。
-- biz_type：1 私教商品(pt_product)，2 会员卡(fit_card)。存量关系全部按私教商品处理。
ALTER TABLE `mk_coupon_product_rel`
  ADD COLUMN `biz_type` TINYINT NOT NULL DEFAULT 1 COMMENT '商品业务类型：1私教商品 2会员卡' AFTER `coupon_id`,
  DROP INDEX `uk_mk_coupon_product`,
  ADD UNIQUE KEY `uk_mk_coupon_product` (`coupon_id`, `biz_type`, `product_id`),
  ADD KEY `idx_mk_coupon_product_biz` (`biz_type`, `product_id`);

-- used_order_id 可能来自私教订单或会员卡订单，必须记录订单所属业务，避免跨表同 ID 时追溯错误。
ALTER TABLE `mk_member_coupon`
  ADD COLUMN `used_order_type` TINYINT NOT NULL DEFAULT 1 COMMENT '使用订单类型：1私教订单 2会员卡订单' AFTER `used_order_id`,
  ADD KEY `idx_mk_member_coupon_used_order` (`used_order_type`, `used_order_id`);

-- 会员卡订单保存营销券实例与抵扣快照；旧 couponId 字段继续服务旧优惠券体系。
ALTER TABLE `card_order`
  ADD COLUMN `memberCouponId` BIGINT UNSIGNED DEFAULT NULL COMMENT '营销域会员券实例ID(mk_member_coupon.id)' AFTER `couponId`,
  ADD COLUMN `couponName` VARCHAR(100) DEFAULT NULL COMMENT '营销券名称快照' AFTER `memberCouponId`,
  ADD COLUMN `couponDiscountAmount` DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '营销券抵扣金额' AFTER `couponName`,
  ADD KEY `idx_card_order_member_coupon` (`memberCouponId`);
