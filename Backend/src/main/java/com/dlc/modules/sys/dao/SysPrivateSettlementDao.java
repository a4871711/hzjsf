package com.dlc.modules.sys.dao;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

/** 结算报表与金额调整审计。权限范围由服务端转换为门店ID集合。 */
public interface SysPrivateSettlementDao {
    List<Map<String, Object>> queryOrders(Map<String, Object> params);
    int countOrders(Map<String, Object> params);
    List<Map<String, Object>> storeIncomeSummary(Map<String, Object> params);
    Map<String, Object> scopedStore(Map<String, Object> params);
    Map<String, Object> summary(Map<String, Object> params);
    Map<String, Object> settledSummary(Map<String, Object> params);
    List<Map<String, Object>> lessonDetails(Map<String, Object> params);
    int countLessonDetails(Map<String, Object> params);
    List<Map<String, Object>> specialLessonDetails(Map<String, Object> params);
    int countSpecialLessonDetails(Map<String, Object> params);
    List<Map<String, Object>> monthlyDetails(Map<String, Object> params);
    int countMonthlyDetails(Map<String, Object> params);
    List<Map<String, Object>> incomeAdjustments(Map<String, Object> params);
    int countIncomeAdjustments(Map<String, Object> params);
    Map<String, Object> scopedDetail(Map<String, Object> params);
    Map<String, Object> lockDetail(@Param("id") Long id);
    int updateActual(Map<String, Object> params);
    int saveSettlementAdjustment(Map<String, Object> params);
    List<Map<String, Object>> adjustmentHistory(Map<String, Object> params);
    Map<String, Object> scopedCoach(Map<String, Object> params);
    List<Map<String, Object>> coachOptions(Map<String, Object> params);
    Map<String, Object> findIncomeRequest(@Param("requestNo") String requestNo);
    Map<String, Object> scopedIncome(Map<String, Object> params);
    Map<String, Object> lockIncome(@Param("id") Long id);
    Map<String, Object> findIncomeEdit(@Param("requestNo") String requestNo);
    int updateIncome(Map<String, Object> params);
    int saveIncomeEdit(Map<String, Object> params);
    int saveIncomeAdjustment(Map<String, Object> params);
    List<Map<String,Object>> salesDetails(Map<String,Object> params);
    int countSalesDetails(Map<String,Object> params);
}
