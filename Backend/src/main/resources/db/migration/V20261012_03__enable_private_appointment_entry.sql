-- 本次问题文档要求无会籍卡私教会员可凭有效预约入场；默认关闭会直接返回“未购卡”。
ALTER TABLE about_us MODIFY COLUMN appointment_qr_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '无会籍卡预约开门码：0关闭 1开启';
UPDATE about_us SET appointment_qr_enabled = 1 WHERE appointment_qr_enabled = 0;
