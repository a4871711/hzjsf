-- 仅供问题文档的隔离集成测试使用，正式环境不执行此文件。
CREATE TABLE user_info (userId BIGINT PRIMARY KEY, nickname VARCHAR(255), phone VARCHAR(32));
CREATE TABLE fit_card (fitCardId BIGINT PRIMARY KEY, cardName VARCHAR(255), newUserPrice DECIMAL(10,2));
CREATE TABLE card_order (cardOrderId BIGINT PRIMARY KEY, userId BIGINT, status INT, paySum DECIMAL(10,2));
CREATE TABLE device (deviceId BIGINT PRIMARY KEY, devicePrice DECIMAL(10,2));
CREATE TABLE store (storeId BIGINT PRIMARY KEY, storeName VARCHAR(255));
CREATE TABLE store_address (storeAddrId BIGINT PRIMARY KEY, storeId BIGINT, storeName VARCHAR(255));
CREATE TABLE pt_product (id BIGINT PRIMARY KEY, product_name VARCHAR(255));
CREATE TABLE pt_coach (id BIGINT PRIMARY KEY, coach_name VARCHAR(255));
CREATE TABLE pt_private_appointment (id BIGINT PRIMARY KEY, appointment_no VARCHAR(64), member_id BIGINT,
    product_id BIGINT, coach_id BIGINT, store_id BIGINT, appointment_date DATE, start_time TIME, end_time TIME, appointment_status INT, deleted INT DEFAULT 0);
CREATE TABLE about_us (id BIGINT PRIMARY KEY, qrcode_valid INT DEFAULT 300, appointment_qr_enabled TINYINT NOT NULL DEFAULT 0);
CREATE TABLE sys_menu (menu_id BIGINT PRIMARY KEY AUTO_INCREMENT, parent_id BIGINT, name VARCHAR(255), url VARCHAR(255), perms VARCHAR(255), type INT, icon VARCHAR(255), order_num INT);
CREATE TABLE sys_user (user_id BIGINT PRIMARY KEY, username VARCHAR(255));
CREATE TABLE `constant` (id BIGINT PRIMARY KEY AUTO_INCREMENT, cId BIGINT, ckey VARCHAR(255), `constant` VARCHAR(255));
CREATE TABLE sys_coupon (sysCouponId BIGINT PRIMARY KEY, couponStatus BIGINT, validity BIGINT, couponPrice DECIMAL(10,2), limitPrice DECIMAL(10,2),
    couponTitle VARCHAR(100), couponNew BIGINT, storeAddrIds VARCHAR(255), fitCardIds VARCHAR(255), private_product_ids VARCHAR(255));
CREATE TABLE coupon (couponId BIGINT PRIMARY KEY AUTO_INCREMENT, userId BIGINT, sysCouponId BIGINT, couponTitle VARCHAR(100), couponPrice DECIMAL(10,2),
    limitPrice DECIMAL(10,2), couponType INT, couponNew BIGINT, storeAddrIds VARCHAR(255), fitCardIds VARCHAR(255), private_product_ids VARCHAR(255),
    couponStatus INT, createdDate DATETIME, validityTime DATETIME);
CREATE TABLE mk_coupon (id BIGINT PRIMARY KEY, coupon_name VARCHAR(100), coupon_type INT, discount_amount DECIMAL(10,2),
    discount_rate DECIMAL(10,2), max_discount_amount DECIMAL(10,2), use_threshold_amount DECIMAL(10,2), valid_days INT,
    scope_type INT DEFAULT 1, status INT DEFAULT 1, deleted INT DEFAULT 0, is_new_user_coupon INT DEFAULT 0);
CREATE TABLE mk_coupon_store_rel (coupon_id BIGINT, store_id BIGINT);
CREATE TABLE mk_coupon_product_rel (coupon_id BIGINT, biz_type INT, product_id BIGINT);
CREATE TABLE mk_member_coupon (id BIGINT PRIMARY KEY AUTO_INCREMENT, member_id BIGINT, coupon_id BIGINT, coupon_name VARCHAR(100),
    coupon_type INT, receive_time DATETIME, expire_time DATETIME, use_status INT);
CREATE TABLE income_pay_detail (incomePayDetailId BIGINT PRIMARY KEY AUTO_INCREMENT, userId BIGINT, orderNo VARCHAR(64), storeId BIGINT, payType INT, money DECIMAL(10,2));
INSERT INTO user_info VALUES (100, '测试会员甲', '13700000000'), (200, '测试会员乙', '13800000000'), (300, '券包测试会员', '13900000000');
INSERT INTO sys_user VALUES (1, 'admin'), (2, 'storeOperator');
INSERT INTO store VALUES (100, '门店甲'), (200, '门店乙'), (300, '无权限门店');
INSERT INTO store_address VALUES (10, 100, '门店甲'), (20, 200, '门店乙'), (30, 300, '无权限门店'), (31, 300, '同归属另一地址');
INSERT INTO fit_card VALUES (11, '季卡', 399);
INSERT INTO about_us (id, appointment_qr_enabled) VALUES (1, 0);
INSERT INTO sys_coupon VALUES (7, 1, 180, 60, 0, '高盛店60回归券', 0, '10', '11', NULL);
INSERT INTO mk_coupon (id, coupon_name, coupon_type, discount_amount, valid_days) VALUES (7, '其他营销券', 1, 20, 30);
INSERT INTO pt_product VALUES (1, '私教课程');
INSERT INTO pt_coach VALUES (1, '测试教练');
INSERT INTO pt_private_appointment VALUES (9, 'PA_test', 100, 1, 1, 20, '2026-10-12', '15:00', '16:00', 1, 0);
