-- 旧预约默认0，保留人工核销/原爽约规则；仅新版创建的预约写1。
-- 回退代码前需先处理新预约的待确认状态，不能直接删列或丢弃冻结课时。
ALTER TABLE pt_private_appointment
    ADD COLUMN auto_process TINYINT NOT NULL DEFAULT 0 COMMENT '自动处理规则：0旧预约，1确认后自动销课',
    ADD INDEX idx_pt_appointment_auto (auto_process, appointment_status, appointment_date);
