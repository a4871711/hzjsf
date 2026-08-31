-- 预约记录增加后台备注，并把备注维护权限追加到预约记录菜单。
-- 字段允许为空，历史预约无需补数据；脚本重复执行时不会重复加列或权限。
SET @appointment_remark_exists := (
  SELECT COUNT(*)
  FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'pt_private_appointment'
    AND COLUMN_NAME = 'remark'
);

SET @appointment_remark_ddl := IF(
  @appointment_remark_exists = 0,
  'ALTER TABLE `pt_private_appointment` ADD COLUMN `remark` VARCHAR(500) DEFAULT NULL COMMENT ''后台预约备注'' AFTER `cancel_reason`',
  'SELECT 1'
);

PREPARE appointment_remark_stmt FROM @appointment_remark_ddl;
EXECUTE appointment_remark_stmt;
DEALLOCATE PREPARE appointment_remark_stmt;

UPDATE sys_menu
SET perms = CONCAT_WS(',',
  NULLIF(TRIM(BOTH ',' FROM perms), ''),
  IF(IFNULL(FIND_IN_SET('sys:privateAppointment:remark', perms), 0) = 0,
     'sys:privateAppointment:remark', NULL)
)
WHERE url = 'modules/sys/appointment.html';
