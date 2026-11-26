-- 学生身份独立于 user_info.userType；历史会员和订单保持未认证、无学生价。
-- Flyway 随应用启动执行，部署前备份数据库；DDL 不能依靠事务自动回滚。
CREATE TABLE IF NOT EXISTS member_student_certification (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '申请ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    real_name VARCHAR(50) NOT NULL COMMENT '姓名',
    school_name VARCHAR(100) NOT NULL COMMENT '学校',
    graduation_date DATE NOT NULL COMMENT '审核确认的毕业日期，当日仍有效',
    photo_key VARCHAR(100) NOT NULL COMMENT '受限证件图片标识',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1待审核 2通过 3驳回；4过期为查询派生状态',
    pending_user_id BIGINT DEFAULT NULL COMMENT '待审核时等于会员ID，审核后清空，用唯一索引防重复申请',
    reject_reason VARCHAR(500) DEFAULT NULL COMMENT '驳回原因',
    reviewer_id BIGINT DEFAULT NULL COMMENT '审核管理员ID',
    reviewed_at DATETIME DEFAULT NULL COMMENT '审核时间',
    create_time DATETIME NOT NULL COMMENT '提交时间',
    update_time DATETIME NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_pending_user_id (pending_user_id),
    KEY idx_user_id_id (user_id, id),
    KEY idx_status_graduation_date (status, graduation_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员学生认证申请历史';

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'fit_card' AND COLUMN_NAME = 'studentPrice') = 0,
    'ALTER TABLE fit_card ADD COLUMN studentPrice DECIMAL(10,2) NULL COMMENT ''学生价，NULL表示不启用'' AFTER newUserPrice', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'card_order' AND COLUMN_NAME = 'studentBasePrice') = 0,
    'ALTER TABLE card_order ADD COLUMN studentBasePrice DECIMAL(10,2) NULL COMMENT ''学生优惠及用券前报价快照'' AFTER paySum', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'device' AND COLUMN_NAME = 'studentBasePrice') = 0,
    'ALTER TABLE device ADD COLUMN studentBasePrice DECIMAL(10,2) NULL COMMENT ''续费基础价快照，防止学生优惠过期后沿用实付价'' AFTER devicePrice', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 动态菜单由后端注册；如缺少会员管理分组，则建立同名分组。
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT 0, '会员管理', NULL, NULL, 0, 'fa fa-users', 20 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE name = '会员管理' AND parent_id = 0 AND type = 0);
SET @student_parent = (SELECT MIN(menu_id) FROM sys_menu WHERE name = '会员管理' AND parent_id = 0 AND type = 0);
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT @student_parent, '学生认证', 'modules/sys/studentCertification.html',
       'sys:studentCertification:list', 1, 'fa fa-graduation-cap', 20 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE url = 'modules/sys/studentCertification.html');
SET @student_menu = (SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/studentCertification.html');
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT @student_menu, '查看认证资料', NULL, 'sys:studentCertification:info', 2, NULL, 0 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'sys:studentCertification:info');
INSERT INTO sys_menu(parent_id, name, url, perms, type, icon, order_num)
SELECT @student_menu, '审核学生认证', NULL, 'sys:studentCertification:review', 2, NULL, 1 FROM dual
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'sys:studentCertification:review');
-- 不向现有普通角色自动授予证件查看及审核权限；超级管理员按项目原有规则访问。
-- 上线后在角色管理中为负责审核的运营人员分配菜单和两个按钮权限。
