ALTER TABLE member_student_certification
    ADD COLUMN certified_date DATE DEFAULT NULL COMMENT '审核通过日期',
    ADD COLUMN expires_date DATE DEFAULT NULL COMMENT '认证到期日期，当日仍有效',
    ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '最后一次状态操作管理员',
    ADD COLUMN operated_at DATETIME DEFAULT NULL COMMENT '最后一次状态操作时间',
    MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1待审核 2通过 3驳回 4过期(派生) 5注销 6冻结 7拉黑',
    ADD KEY idx_status_expires_date (status, expires_date);

-- 历史认证从原审核日期起算一年，保留毕业日期作为申请资料。
UPDATE member_student_certification
SET certified_date = DATE(reviewed_at), expires_date = DATE_SUB(DATE_ADD(DATE(reviewed_at), INTERVAL 1 YEAR), INTERVAL 1 DAY)
WHERE status = 2 AND reviewed_at IS NOT NULL AND certified_date IS NULL;

SET @student_menu = (SELECT MIN(menu_id) FROM sys_menu WHERE perms = 'sys:studentCertification:list' AND type = 1);
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT @student_menu, '管理学生认证状态', NULL, 'sys:studentCertification:manage', 2, NULL, 2 FROM dual
WHERE @student_menu IS NOT NULL AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'sys:studentCertification:manage');
