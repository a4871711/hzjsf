-- 微信小程序登录日志表 + 后台独立菜单「小程序登录日志」
-- 幂等脚本：可安全重复执行（Flyway 自动迁移）。

CREATE TABLE IF NOT EXISTS wx_mini_login_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID(user_info.userId)',
    nickname VARCHAR(128) DEFAULT '' COMMENT '会员昵称快照',
    phone VARCHAR(32) DEFAULT '' COMMENT '手机号',
    open_id VARCHAR(128) DEFAULT '' COMMENT '微信小程序openId',
    login_type TINYINT NOT NULL DEFAULT 2 COMMENT '登录类型: 1=首次登录 2=重新登录',
    ip VARCHAR(64) DEFAULT '' COMMENT '登录IP',
    login_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
    PRIMARY KEY (id),
    KEY idx_wx_mini_login_time (login_time, id),
    KEY idx_wx_mini_login_user (user_id, login_time),
    KEY idx_wx_mini_login_phone (phone, login_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='微信小程序登录日志';

-- 紧随「系统日志」菜单注册独立菜单「小程序登录日志」，并同步已拥有「系统日志」权限的角色。
START TRANSACTION;
SET @log_menu_id = NULL;
SET @log_parent_id = NULL;
SET @log_order = NULL;
SELECT menu_id, parent_id, COALESCE(order_num, 0)
INTO @log_menu_id, @log_parent_id, @log_order
FROM sys_menu
WHERE url = 'modules/sys/log.html' AND type = 1
ORDER BY menu_id LIMIT 1;

SET @fallback_parent_id = (
    SELECT MIN(menu_id) FROM sys_menu WHERE name = '系统管理' AND parent_id = 0 AND type = 0
);
SET @target_parent_id = COALESCE(@log_parent_id, @fallback_parent_id, 0);
SET @target_order = COALESCE(@log_order + 1, 99);
SET @mini_login_menu_id = (
    SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/miniLoginLog.html'
);

UPDATE sys_menu
SET order_num = order_num + 1
WHERE @log_menu_id IS NOT NULL
  AND @mini_login_menu_id IS NULL
  AND parent_id = @log_parent_id
  AND order_num > @log_order;

INSERT INTO sys_menu (parent_id, name, url, perms, type, icon, order_num)
SELECT @target_parent_id, '小程序登录日志', 'modules/sys/miniLoginLog.html',
       'sys:miniLoginLog:list', 1, 'fa fa-sign-in', @target_order
FROM dual
WHERE @mini_login_menu_id IS NULL;

SET @mini_login_menu_id = (
    SELECT MIN(menu_id) FROM sys_menu WHERE url = 'modules/sys/miniLoginLog.html'
);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, @mini_login_menu_id
FROM sys_role_menu rm
WHERE @log_menu_id IS NOT NULL
  AND @mini_login_menu_id IS NOT NULL
  AND rm.menu_id = @log_menu_id
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_menu existing
      WHERE existing.role_id = rm.role_id AND existing.menu_id = @mini_login_menu_id
  );
COMMIT;
