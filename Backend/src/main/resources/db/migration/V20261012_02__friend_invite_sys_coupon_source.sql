-- 旧档位继续发放营销券；新档位可关联优惠券管理中的 sys_coupon，禁止混用两张表的相同ID。
ALTER TABLE mk_invite_tier
    ADD COLUMN coupon_source VARCHAR(10) NOT NULL DEFAULT 'mk' COMMENT 'mk营销券或sys优惠券管理',
    ADD COLUMN legacy_snapshot LONGTEXT DEFAULT NULL COMMENT 'sys优惠券发放快照';
ALTER TABLE mk_invite_reward ADD COLUMN coupon_source VARCHAR(10) NOT NULL DEFAULT 'mk' COMMENT '发放优惠券来源';
ALTER TABLE coupon
    ADD COLUMN invite_reward_id BIGINT UNSIGNED DEFAULT NULL COMMENT '邀请奖励记录ID',
    ADD COLUMN invite_reward_seq SMALLINT UNSIGNED DEFAULT NULL COMMENT '同次奖励券序号',
    ADD UNIQUE KEY uk_coupon_invite_reward (invite_reward_id, invite_reward_seq);
