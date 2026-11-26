package com.dlc.modules.sys.service;

import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;

import java.util.List;
import java.util.Map;

/**
 * 教练提成规则 Service（扩展版，全系统唯一）。
 * matchFeeRuleByProductType 供交易域结算、运营域报表跨域复用。
 *
 * @author claude
 */
public interface SysCoachFeeRuleService {

    PtCoachFeeRuleEntity queryObject(Long id);

    List<PtCoachFeeRuleEntity> queryList(Map<String, Object> map);

    int queryTotal(Map<String, Object> map);

    List<PtCoachFeeRuleEntity> queryGroupedList(Map<String, Object> map);

    int queryGroupedTotal(Map<String, Object> map);

    boolean hasLegacyMonthlyLessonOrders();

    void save(PtCoachFeeRuleEntity entity);

    void update(PtCoachFeeRuleEntity entity);

    void deleteBatch(Long[] ids);

    void changeStatus(Long id, Integer status);

    void changeStatus(List<Long> ids, Integer status);

    /**
     * 按 4 级优先级匹配教练规则：
     * L1 教练+门店+商品类型 > L2 教练+商品类型 > L3 教练+门店 > L4 教练默认。
     * 命中返回规则，无匹配返回 null。
     *
     * @param productTypeId 订单购买时的商品类型快照，不能传商品ID
     * @param ruleType 1课时提成 2销售提成 3包月课时提成；为 null 表示不限类型
     */
    PtCoachFeeRuleEntity matchFeeRuleByProductType(Long coachId, Long productTypeId, Long storeId, Integer ruleType);
}
