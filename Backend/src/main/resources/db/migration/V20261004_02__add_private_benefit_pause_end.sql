-- 开始时间沿用 pause_started_at：status=1 为计划，status=5 为已开始。
-- 历史请假不回填结束时间，仍由后台手动结束；新请假必须提供起止时间。
-- 回滚应用前须先处理新建的待开始请假，不能让旧代码忽略计划而放行预约。
ALTER TABLE pt_member_private_benefit
    ADD COLUMN pause_ends_at DATETIME DEFAULT NULL COMMENT '计划请假结束时间；历史手动请假为空' AFTER pause_started_at,
    ADD INDEX idx_benefit_pause_scan (pause_started_at, pause_ends_at, status);
