-- 仅扩展结算快照；不重算历史到账，不修改教练余额。旧记录保持 NULL，用于区分旧规则。
ALTER TABLE pt_private_settlement_detail
  ADD COLUMN course_rate DECIMAL(7,4) NULL COMMENT '按节课程分成比例快照；固定课时费时为空',
  ADD COLUMN course_amount DECIMAL(14,2) NULL COMMENT '按节课程分成金额；空表示旧结算口径',
  ADD COLUMN grade_amount DECIMAL(14,2) NULL COMMENT '按节等级提成金额，含分项舍入尾差';
