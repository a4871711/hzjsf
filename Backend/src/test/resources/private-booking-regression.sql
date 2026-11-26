CREATE TABLE pt_coach (id BIGINT PRIMARY KEY, coach_name VARCHAR(80), mobile VARCHAR(30), avatar_url VARCHAR(200), coach_level VARCHAR(40), intro VARCHAR(200), sort_no INT DEFAULT 0, coach_type INT DEFAULT 1, status INT DEFAULT 1, deleted INT DEFAULT 0);
CREATE TABLE pt_coach_store_rel (coach_id BIGINT, store_id BIGINT);
CREATE TABLE pt_coach_schedule (coach_id BIGINT, store_id BIGINT, weekday INT, start_time TIME, end_time TIME, is_enabled INT);
CREATE TABLE pt_product (
    id BIGINT PRIMARY KEY, product_no VARCHAR(30), product_name VARCHAR(80), duration_minutes INT,
    listing_status INT DEFAULT 0, deleted INT DEFAULT 0, sort_no INT DEFAULT 0,
    service_type INT, booking_gap_minutes INT, booking_capacity INT, lesson_limit_period_days INT,
    daily_lesson_limit INT, max_lessons_per_day INT, latest_booking_hours INT, latest_free_cancel_hours INT,
    no_show_deduct INT, coach_confirm_required TINYINT NOT NULL DEFAULT 0
);
CREATE TABLE pt_product_store_rel (product_id BIGINT, store_id BIGINT);
CREATE TABLE pt_product_coach_rel (product_id BIGINT, coach_id BIGINT);
CREATE TABLE store (storeId BIGINT PRIMARY KEY, storeName VARCHAR(80), status INT DEFAULT 1, hours VARCHAR(80), storeImgUrl VARCHAR(200));
CREATE TABLE store_address (storeAddrId BIGINT PRIMARY KEY, storeId BIGINT, storeName VARCHAR(80), status INT DEFAULT 1, storeAddrDetail VARCHAR(200), phone VARCHAR(30));
CREATE TABLE user_info (userId BIGINT PRIMARY KEY, nickname VARCHAR(80), phone VARCHAR(30), nowStoreId BIGINT, isDel INT DEFAULT 0, createdDate DATETIME, headImgUrl VARCHAR(200));
CREATE TABLE pt_member_private_benefit (id BIGINT PRIMARY KEY, benefit_no VARCHAR(40), order_id BIGINT, member_id BIGINT, product_id BIGINT, store_id BIGINT, coach_id BIGINT, total_lessons INT, used_lessons INT DEFAULT 0, frozen_lessons INT DEFAULT 0, remaining_lessons INT, effective_at DATETIME, expire_at DATETIME, lesson_limit_type INT DEFAULT 1, status INT DEFAULT 1, created_at DATETIME DEFAULT CURRENT_TIMESTAMP, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE pt_member_private_benefit_coach_rel (benefit_id BIGINT, coach_id BIGINT, created_by BIGINT);
CREATE TABLE pt_coach_member_alias (coach_id BIGINT, member_id BIGINT, alias_name VARCHAR(80));
CREATE TABLE pt_private_order (id BIGINT PRIMARY KEY, product_name VARCHAR(80), settlement_version INT DEFAULT 1, product_type_id BIGINT, settlement_mode INT DEFAULT 1);
INSERT INTO store (storeId, storeName) VALUES (1,'门店一'),(2,'门店二'),(3,'门店三');
INSERT INTO store_address (storeAddrId,storeId) VALUES (10,1),(20,2),(30,3);
INSERT INTO pt_coach (id,coach_name,status) VALUES (1,'销售和默认服务人',1),(2,'其他授课教练',1),(3,'跨店额外服务人',1),(4,'停用教练',0),(5,'未排班教练',1);
INSERT INTO pt_coach_store_rel VALUES (1,10),(2,20),(3,30),(4,20),(5,20);
INSERT INTO pt_coach_schedule VALUES (1,10,1,'09:00','21:00',1),(2,20,1,'09:00','21:00',1),(3,30,1,'09:00','21:00',1),(4,20,1,'09:00','21:00',1);
INSERT INTO pt_product (id,product_no,product_name,duration_minutes) VALUES (1,'P1','已购下架商品',60);
INSERT INTO pt_product (id,product_no,product_name,duration_minutes,coach_confirm_required) VALUES (2,'P2','需确认商品',60,1);
INSERT INTO pt_product_store_rel VALUES (1,10),(1,20),(1,30);
INSERT INTO pt_product_coach_rel VALUES (1,1);
INSERT INTO user_info (userId,nickname,phone,nowStoreId,createdDate) VALUES (100,'跨店会员','13900000001',999,NOW()),(101,'过期会员','13900000002',20,NOW()),(102,'无权益会员','13900000003',20,NOW());
INSERT INTO pt_member_private_benefit (id,benefit_no,order_id,member_id,product_id,store_id,coach_id,total_lessons,remaining_lessons,expire_at) VALUES (7,'B7',70,100,1,10,1,10,10,DATE_ADD(NOW(),INTERVAL 30 DAY)),(8,'B8',80,101,1,20,1,10,10,DATE_SUB(NOW(),INTERVAL 1 DAY));
INSERT INTO pt_member_private_benefit_coach_rel VALUES (7,3,1);
INSERT INTO pt_private_order (id,product_name) VALUES (70,'已购下架商品');
