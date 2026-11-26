-- 每次预约关联一份训练计划，不改变预约、扣课与提成数据；历史预约默认未备课。
CREATE TABLE pt_training_plan (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    appointment_id BIGINT UNSIGNED NOT NULL COMMENT '私教预约ID',
    content MEDIUMTEXT NOT NULL COMMENT '白名单训练表单JSON，含可增减动作和有氧条目',
    version INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '乐观锁修改版本',
    created_by BIGINT UNSIGNED NOT NULL COMMENT '首次填写的登录账号',
    updated_by BIGINT UNSIGNED NOT NULL COMMENT '最后修改的登录账号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_appointment_id (appointment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='私教预约训练计划';
