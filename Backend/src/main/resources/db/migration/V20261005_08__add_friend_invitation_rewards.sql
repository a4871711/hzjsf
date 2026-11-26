-- 邀请活动只允许一个上架；参与后的档位不可修改。无历史关系回填。
CREATE TABLE mk_invite_activity (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, title VARCHAR(100) NOT NULL,
 status TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0下架 1上架',
 active_slot TINYINT UNSIGNED DEFAULT NULL COMMENT '上架为1，下架为NULL，唯一约束限制单活动',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_invite_active(active_slot)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='邀请好友有礼活动';
CREATE TABLE mk_invite_tier (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, activity_id BIGINT UNSIGNED NOT NULL,
 threshold_count INT UNSIGNED NOT NULL, reward_days INT UNSIGNED NOT NULL DEFAULT 0,
 coupon_id BIGINT UNSIGNED DEFAULT NULL, coupon_quantity SMALLINT UNSIGNED NOT NULL DEFAULT 0,
 coupon_name VARCHAR(100) DEFAULT NULL, coupon_type TINYINT UNSIGNED DEFAULT NULL, valid_days INT UNSIGNED DEFAULT NULL,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_invite_threshold(activity_id,threshold_count), KEY idx_invite_coupon(coupon_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='每档达标只发一次，可天数和券同时奖励';
CREATE TABLE mk_invite_member (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, activity_id BIGINT UNSIGNED NOT NULL, member_id BIGINT UNSIGNED NOT NULL,
 invite_code CHAR(32) NOT NULL, processed_count INT UNSIGNED NOT NULL DEFAULT 0,
 last_error VARCHAR(200) DEFAULT NULL, next_attempt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_invite_member(activity_id,member_id), UNIQUE KEY uk_invite_code(invite_code),
 KEY idx_invite_retry(next_attempt,id), KEY idx_invite_member_user(member_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='活动邀请人及幂等进度';
CREATE TABLE mk_invite_relation (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, invite_member_id BIGINT UNSIGNED NOT NULL,
 invited_user_id BIGINT UNSIGNED NOT NULL,
 assessed_order_id BIGINT UNSIGNED DEFAULT NULL COMMENT '首次付费周期卡订单，只核对一次',
 assessment_note VARCHAR(100) DEFAULT NULL,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_invited_user(invited_user_id), KEY idx_invite_relation_member(invite_member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仅首次微信注册可绑定，一个新人全局只绑定一次';
CREATE TABLE mk_invite_event (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, invite_member_id BIGINT UNSIGNED NOT NULL,
 invited_user_id BIGINT UNSIGNED NOT NULL, order_id BIGINT UNSIGNED NOT NULL,
 phone_key CHAR(64) NOT NULL COMMENT '受邀者手机SHA256，不存明文',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_invite_event_user(invited_user_id), UNIQUE KEY uk_invite_event_order(order_id),
 UNIQUE KEY uk_invite_event_phone(phone_key), KEY idx_invite_event_member(invite_member_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='有效会员邀请，新人付费购月卡及以上的成功事件';
CREATE TABLE mk_invite_reward (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, invite_member_id BIGINT UNSIGNED NOT NULL, tier_id BIGINT UNSIGNED NOT NULL,
 member_id BIGINT UNSIGNED NOT NULL, threshold_count INT UNSIGNED NOT NULL,
 reward_days INT UNSIGNED NOT NULL DEFAULT 0, device_id BIGINT UNSIGNED DEFAULT NULL,
 before_expiry DATETIME DEFAULT NULL, after_expiry DATETIME DEFAULT NULL,
 coupon_id BIGINT UNSIGNED DEFAULT NULL, coupon_name VARCHAR(100) DEFAULT NULL,
 coupon_quantity SMALLINT UNSIGNED NOT NULL DEFAULT 0,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_invite_reward_tier(invite_member_id,tier_id), KEY idx_invite_reward_member(member_id,id),
 KEY idx_invite_reward_device(device_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实际奖励流水，发券和延时与此记录同事务';
ALTER TABLE mk_member_coupon ADD COLUMN invite_reward_id BIGINT UNSIGNED DEFAULT NULL,
 ADD COLUMN invite_reward_seq SMALLINT UNSIGNED DEFAULT NULL,
 ADD UNIQUE KEY uk_coupon_invite_reward(invite_reward_id,invite_reward_seq);
-- 锁定待支付订单时使用会员前缀，避免奖励处理扫描全表。
CREATE INDEX idx_card_order_invite_pending ON card_order(userId,status,cardOrderId);
INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT 0,'营销中心',NULL,NULL,0,'fa fa-gift',30 FROM dual
WHERE NOT EXISTS(SELECT 1 FROM sys_menu WHERE name='营销中心' AND parent_id=0 AND type=0);
SET @invite_parent=(SELECT MIN(menu_id) FROM sys_menu WHERE name='营销中心' AND parent_id=0 AND type=0);
INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT @invite_parent,'邀请好友有礼','modules/sys/friendInvite.html','sys:friendInvite:list',1,'fa fa-gift',30 FROM dual
WHERE NOT EXISTS(SELECT 1 FROM sys_menu WHERE url='modules/sys/friendInvite.html');
SET @invite_menu=(SELECT MIN(menu_id) FROM sys_menu WHERE url='modules/sys/friendInvite.html');
INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT @invite_menu,'配置邀请活动',NULL,'sys:friendInvite:save',2,NULL,1 FROM dual
WHERE NOT EXISTS(SELECT 1 FROM sys_menu WHERE perms='sys:friendInvite:save');
-- 不自动授予普通角色权限；运营人员通过角色管理分配新菜单及按钮。
