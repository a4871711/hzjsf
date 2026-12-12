package com.dlc.modules.api.dao;

import org.apache.ibatis.annotations.Param;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** 周期、结算明细及关联状态共用的参数化SQL入口。 */
public interface PrivateSettlementDao {
    Map<String,Object> lockBenefitByOrder(@Param("orderId") Long orderId);
    List<Long> lockAppointments(@Param("orderId") Long orderId);
    List<Map<String,Object>> cycles(@Param("orderId") Long orderId);
    void insertCycle(Map<String,Object> cycle);
    void insertDetail(Map<String,Object> detail);
    BigDecimal gradeRate(@Param("coachId") Long coachId);
    List<Map<String,Object>> lessonStats(@Param("orderId") Long orderId, @Param("startAt") Date startAt, @Param("endAt") Date endAt);
    int pendingLessons(@Param("orderId") Long orderId, @Param("endAt") Date endAt);
    void startOrder(@Param("orderId") Long orderId, @Param("benefitId") Long benefitId, @Param("startAt") Date startAt, @Param("endAt") Date endAt);
    void finishCycle(@Param("id") Long id, @Param("status") int status);
    int countTrade(@Param("tradeNo") String tradeNo);
    List<Long> dueBenefitIds(@Param("now") Date now);
    void closeOrder(@Param("orderId") Long orderId);
    void cancelAppointments(@Param("orderId") Long orderId);
    void closeBenefits(@Param("orderId") Long orderId);
    void closeInstallments(@Param("orderId") Long orderId);
    void closeInstallmentBills(@Param("orderId") Long orderId);
    void extendPausedCycles(@Param("benefitIds") List<Long> benefitIds, @Param("endedAt") String endedAt);
    void accumulatePreStartPause(@Param("benefitIds") List<Long> benefitIds, @Param("endedAt") String endedAt);
    List<Map<String,Object>> lockFinalCycleAdjustments(@Param("benefitIds") List<Long> benefitIds);
    int adjustOrderCycleDays(@Param("benefitIds") List<Long> benefitIds, @Param("offsetDays") int offsetDays);
    int adjustFinalCycleEnd(@Param("benefitIds") List<Long> benefitIds, @Param("offsetDays") int offsetDays);
    int countMultiCycle(@Param("benefitIds") List<Long> benefitIds);
    void updateReceivedAmount(@Param("orderId") Long orderId, @Param("amount") BigDecimal amount);
    void updatePeriodAmount(@Param("id") Long id, @Param("amount") BigDecimal amount);
    BigDecimal sumSalesIncome(@Param("orderNo") String orderNo);
    BigDecimal sumSalesReceived(@Param("orderNo") String orderNo);
    BigDecimal sumSalesReceivedByRate(@Param("orderNo") String orderNo, @Param("coachId") Long coachId,
                                      @Param("rate") BigDecimal rate);
    BigDecimal sumSalesIncomeByRate(@Param("orderNo") String orderNo, @Param("coachId") Long coachId,
                                    @Param("rate") BigDecimal rate);
    Integer paidAccessDays(@Param("orderId") Long orderId);
    /** 按节结算历史累计已消耗本金（新明细直接取 settled_basis，历史明细按 course_amount ÷ course_rate 折算）。 */
    BigDecimal sumSettledBasis(@Param("orderId") Long orderId);
    /** 统计特殊节次套餐在当前周期窗口内已完成的先序课时数（排除当前预约）。 */
    int countSpecialCycleLessons(@Param("orderId") Long orderId, @Param("startDate") String startDate,
                                 @Param("endDate") String endDate, @Param("excludeAptId") Long excludeAptId);
    /** 首次完课记录特殊节次套餐结算起始时间。 */
    void markSettlementStarted(@Param("orderId") Long orderId, @Param("startAt") Date startAt);
}
