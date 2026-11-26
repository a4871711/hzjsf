CREATE TABLE pt_member_private_benefit (
  id BIGINT PRIMARY KEY, benefit_no VARCHAR(40), order_id BIGINT, member_id BIGINT,
  product_id BIGINT, store_id BIGINT, coach_id BIGINT, total_lessons INT DEFAULT 8,
  used_lessons INT DEFAULT 0, frozen_lessons INT DEFAULT 0, remaining_lessons INT DEFAULT 8,
  effective_at DATETIME, expire_at DATETIME, pause_started_at DATETIME, pause_ends_at DATETIME,
  lesson_limit_type INT DEFAULT 1, status INT DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE pt_private_order (
  id BIGINT PRIMARY KEY, order_no VARCHAR(40), order_source INT DEFAULT 0, coach_id BIGINT,
  product_type_id BIGINT, product_type_name VARCHAR(80), settlement_mode INT DEFAULT 1,
  settlement_cycle_config TEXT, settlement_adjust_days INT DEFAULT 0, paid_at DATETIME,
  settlement_version INT DEFAULT 1, settlement_closed_at DATETIME, settlement_started_at DATETIME,
  settlement_pause_seconds BIGINT DEFAULT 0, deleted INT DEFAULT 0,
  pay_status INT DEFAULT 2, paid_amount DECIMAL(10,2) DEFAULT 100, payable_amount DECIMAL(10,2) DEFAULT 100
);
CREATE TABLE pt_product (id BIGINT PRIMARY KEY, product_name VARCHAR(80));
CREATE TABLE user_info (userId BIGINT PRIMARY KEY, nickname VARCHAR(80), phone VARCHAR(30));
CREATE TABLE store_address (storeAddrId BIGINT PRIMARY KEY, storeId BIGINT);
CREATE TABLE store (storeId BIGINT PRIMARY KEY, storeName VARCHAR(80));
CREATE TABLE pt_coach (id BIGINT PRIMARY KEY, coach_name VARCHAR(80));
CREATE TABLE pt_member_private_benefit_coach_rel (benefit_id BIGINT, coach_id BIGINT);
CREATE TABLE pt_private_appointment (id BIGINT PRIMARY KEY, benefit_id BIGINT, deleted INT, appointment_status INT);
CREATE TABLE pt_private_settlement_cycle (
  id BIGINT PRIMARY KEY, benefit_id BIGINT, order_id BIGINT, cycle_no INT, total_cycles INT,
  start_at DATETIME, end_at DATETIME, status INT DEFAULT 0
);
