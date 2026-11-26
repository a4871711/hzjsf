-- 分成规则只按商品类型配置，不再保留具体商品的特殊规则。
-- 部署前停止旧版本写入。先校验并构建新表，最后原子换表；原表完整保留供核对/回退。
-- 同一教练+类型+门店+提成类型下参数不一致时中止，禁止猜测应使用哪一份提成。
-- 需先执行 V20260830_01（统一包月分成字段）；本迁移由 Flyway 自动执行。
DELIMITER $$
DROP PROCEDURE IF EXISTS migrate_commission_product_type_20261031$$
CREATE PROCEDURE migrate_commission_product_type_20261031()
migration: BEGIN
    DECLARE next_rule_id BIGINT UNSIGNED;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema=DATABASE() AND table_name='pt_coach_fee_rule'
                 AND column_name='product_type_id') THEN
        LEAVE migration;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.tables
               WHERE table_schema=DATABASE()
                 AND table_name='pt_coach_fee_rule_product_backup_20261031') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='分成迁移备份已存在，请核对后再迁移，禁止覆盖备份';
    END IF;

    DROP TEMPORARY TABLE IF EXISTS tmp_commission_type_candidate;
    CREATE TEMPORARY TABLE tmp_commission_type_candidate AS
    SELECT f.*, CASE WHEN f.product_id=0 THEN CASE WHEN f.rule_type=3 THEN 3 ELSE 0 END
                     ELSE p.product_type_id END AS target_product_type_id, 0 AS legacy_snapshot
      FROM pt_coach_fee_rule f LEFT JOIN pt_product p ON p.id=f.product_id;

    -- 保留在履约订单的购买类型；复制原商品规则，不修改订单或已生成的结算快照。
    INSERT INTO tmp_commission_type_candidate
    SELECT f.*, o.product_type_id, 1
      FROM pt_coach_fee_rule f JOIN pt_product p ON p.id=f.product_id
      JOIN (SELECT DISTINCT product_id,product_type_id FROM pt_private_order
             WHERE deleted=0 AND order_status IN (1,2) AND settlement_closed_at IS NULL) o
        ON o.product_id=f.product_id
     WHERE f.product_id<>0 AND o.product_type_id<>p.product_type_id;

    IF EXISTS (SELECT 1 FROM tmp_commission_type_candidate f
               LEFT JOIN pt_product_type t ON t.id=f.target_product_type_id
               WHERE f.target_product_type_id IS NULL OR
                 (f.target_product_type_id<>0 AND (t.id IS NULL OR t.deleted<>0))
                 OR (f.legacy_snapshot=0 AND f.rule_type=3 AND f.target_product_type_id<>3)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='分成规则存在无效商品类型或包月类型不符，请先核对原规则';
    END IF;

    -- 缺失的购买类型不能从商品当前类型推测。
    IF EXISTS (SELECT 1 FROM tmp_commission_type_candidate f
               JOIN pt_private_order o ON o.product_id=f.product_id
               WHERE f.product_id<>0 AND o.deleted=0 AND o.order_status IN (1,2)
                 AND o.settlement_closed_at IS NULL
                 AND (o.product_type_id IS NULL OR o.product_type_id<=0)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='旧订单类型与商品当前类型不一致，请先核对分成迁移范围';
    END IF;

    IF EXISTS (
        SELECT 1 FROM tmp_commission_type_candidate
        GROUP BY coach_id,target_product_type_id,store_id,rule_type
        HAVING COUNT(DISTINCT CONCAT_WS('|',IFNULL(CAST(lesson_fee AS CHAR),'NULL'),
            IFNULL(CAST(commission_rate AS CHAR),'NULL'),
            IFNULL(CAST(standard_lesson_count AS CHAR),'NULL'),
            IFNULL(CAST(below_standard_lesson_fee AS CHAR),'NULL'),
            IFNULL(CAST(effective_time AS CHAR),'NULL'),CAST(status AS CHAR)))>1
    ) THEN
        SELECT coach_id,target_product_type_id,store_id,rule_type,
               GROUP_CONCAT(id ORDER BY id) AS conflicting_rule_ids
          FROM tmp_commission_type_candidate
         GROUP BY coach_id,target_product_type_id,store_id,rule_type
        HAVING COUNT(DISTINCT CONCAT_WS('|',IFNULL(CAST(lesson_fee AS CHAR),'NULL'),
            IFNULL(CAST(commission_rate AS CHAR),'NULL'),
            IFNULL(CAST(standard_lesson_count AS CHAR),'NULL'),
            IFNULL(CAST(below_standard_lesson_fee AS CHAR),'NULL'),
            IFNULL(CAST(effective_time AS CHAR),'NULL'),CAST(status AS CHAR)))>1;
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='同类型旧分成规则参数冲突，请统一冲突规则后重试迁移';
    END IF;

    DROP TABLE IF EXISTS pt_coach_fee_rule_type_stage_20261031;
    CREATE TABLE pt_coach_fee_rule_type_stage_20261031 LIKE pt_coach_fee_rule;
    ALTER TABLE pt_coach_fee_rule_type_stage_20261031
        CHANGE COLUMN product_id product_type_id BIGINT UNSIGNED NOT NULL DEFAULT 0
        COMMENT '商品类型ID，0=全部可适用类型；不再关联具体商品';

    -- 参数完全相同的重复规则合并，保留最小ID；原始全部行留在备份表。
    INSERT INTO pt_coach_fee_rule_type_stage_20261031
        (id,coach_id,product_type_id,store_id,rule_name,rule_type,lesson_fee,
         commission_rate,standard_lesson_count,below_standard_lesson_fee,
         effective_time,status,created_by,created_at,updated_by,updated_at)
    SELECT f.id,f.coach_id,g.target_product_type_id,f.store_id,f.rule_name,f.rule_type,f.lesson_fee,
           f.commission_rate,f.standard_lesson_count,f.below_standard_lesson_fee,
           f.effective_time,f.status,f.created_by,f.created_at,f.updated_by,f.updated_at
      FROM pt_coach_fee_rule f JOIN (
          SELECT MIN(id) AS id,target_product_type_id
            FROM tmp_commission_type_candidate
           WHERE legacy_snapshot=0
           GROUP BY coach_id,target_product_type_id,store_id,rule_type
      ) g ON g.id=f.id;

    -- 合并后不能复用被归档的旧ID，历史审计中的ruleId仍须可追溯。
    SELECT AUTO_INCREMENT INTO next_rule_id FROM information_schema.tables
     WHERE table_schema=DATABASE() AND table_name='pt_coach_fee_rule';
    SELECT GREATEST(IFNULL(next_rule_id,1),IFNULL(MAX(id)+1,1)) INTO next_rule_id
      FROM pt_coach_fee_rule;
    SET @commission_type_auto_increment = CONCAT(
        'ALTER TABLE pt_coach_fee_rule_type_stage_20261031 AUTO_INCREMENT=',next_rule_id);
    PREPARE commission_type_statement FROM @commission_type_auto_increment;
    EXECUTE commission_type_statement;
    DEALLOCATE PREPARE commission_type_statement;

    -- 兼容规则使用新ID；原ID及全部原始行仍保留在备份表。与主规则重复且参数一致时不重复插入。
    INSERT INTO pt_coach_fee_rule_type_stage_20261031
        (coach_id,product_type_id,store_id,rule_name,rule_type,lesson_fee,
         commission_rate,standard_lesson_count,below_standard_lesson_fee,
         effective_time,status,created_by,created_at,updated_by,updated_at)
    SELECT f.coach_id,g.target_product_type_id,f.store_id,f.rule_name,f.rule_type,f.lesson_fee,
           f.commission_rate,f.standard_lesson_count,f.below_standard_lesson_fee,
           f.effective_time,f.status,f.created_by,f.created_at,f.updated_by,f.updated_at
      FROM pt_coach_fee_rule f JOIN (
          SELECT MIN(id) AS id,target_product_type_id
            FROM tmp_commission_type_candidate WHERE legacy_snapshot=1
           GROUP BY coach_id,target_product_type_id,store_id,rule_type
      ) g ON g.id=f.id
     WHERE NOT EXISTS (SELECT 1 FROM pt_coach_fee_rule_type_stage_20261031 s
                       WHERE s.coach_id=f.coach_id AND s.store_id=f.store_id
                         AND s.rule_type=f.rule_type AND s.product_type_id=g.target_product_type_id)
     ORDER BY f.id,g.target_product_type_id;

    RENAME TABLE pt_coach_fee_rule TO pt_coach_fee_rule_product_backup_20261031,
                 pt_coach_fee_rule_type_stage_20261031 TO pt_coach_fee_rule;
    DROP TEMPORARY TABLE tmp_commission_type_candidate;
END$$
CALL migrate_commission_product_type_20261031()$$
DROP PROCEDURE migrate_commission_product_type_20261031$$
DELIMITER ;
