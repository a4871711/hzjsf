package com.dlc.modules.sys.dao;

import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 教练课时费/分成规则 Dao
 *
 * @author claude
 */
@Mapper
@Repository
public interface PtCoachFeeRuleDao extends BaseDao<PtCoachFeeRuleEntity> {

    /** 后台列表按同一次保存的规则合并，底层结算明细仍保持一组合一行 */
    List<PtCoachFeeRuleEntity> queryGroupedList(Map<String, Object> map);

    /** 合并列表的分页总数 */
    int queryGroupedTotal(Map<String, Object> map);

    /** 锁定教练主记录，串行化同一教练的分成规则写入，事务结束自动释放 */
    Long lockCoachForUpdate(@Param("coachId") Long coachId);

    /** 锁定待修改规则，避免编辑/启停并发覆盖 */
    PtCoachFeeRuleEntity queryObjectForUpdate(@Param("id") Long id);

    /** 查询整组规则，第一次只读用于确定锁顺序 */
    List<PtCoachFeeRuleEntity> queryByIds(@Param("ids") List<Long> ids);

    /** 按ID顺序锁定整组规则，避免编辑/启停并发覆盖 */
    List<PtCoachFeeRuleEntity> queryByIdsForUpdate(@Param("ids") List<Long> ids);

    /** 唯一键预检：同 coach+productType+store+ruleType 是否已存在（excludeId 为空=新增） */
    int countByUk(@Param("coachId") Long coachId, @Param("productTypeId") Long productTypeId,
                  @Param("storeId") Long storeId, @Param("ruleType") Integer ruleType,
                  @Param("excludeId") Long excludeId);

    /** 商品类型删除护栏；ruleType 为 null 时统计该类型全部分成规则。 */
    int countByProductType(@Param("productTypeId") Long productTypeId,
                       @Param("ruleType") Integer ruleType);

    /** 校验同一教练下，门店/商品类型作用范围有重叠时是否已启用另一种提成方式 */
    int countEnabledOtherType(@Param("coachId") Long coachId, @Param("productTypeId") Long productTypeId,
                              @Param("storeId") Long storeId, @Param("ruleType") Integer ruleType,
                              @Param("excludeId") Long excludeId);

    /** 未结束的历史按节包月订单仍可维护类型级兼容规则。 */
    int countLegacyMonthlyLessonOrders();

    /** 取某教练全部启用规则，供 matchFeeRuleByProductType 在内存按优先级匹配 */
    List<PtCoachFeeRuleEntity> queryEnabledByCoach(@Param("coachId") Long coachId,
                                                   @Param("ruleType") Integer ruleType);
}
