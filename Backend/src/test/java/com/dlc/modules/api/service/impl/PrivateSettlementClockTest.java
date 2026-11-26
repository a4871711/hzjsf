package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import static org.junit.Assert.*;

/** 只使用合成订单和内存DAO；推进时钟，不等待真实周期或写入实际收入。 */
public class PrivateSettlementClockTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private PrivateSettlementServiceImpl service;
    private PtPrivateOrderEntity order;
    private PtMemberPrivateBenefitEntity benefit;
    private Map<String,Object> cycle;
    private final List<SysCoachTradeDetailEntity> trades = new ArrayList<>();
    private final List<Map<String,Object>> details = new ArrayList<>();
    private List<Map<String,Object>> lessonStats;
    private PtCoachFeeRuleEntity rule;
    private BigDecimal grade = new BigDecimal("1");
    private int periodUpdates;
    private int pendingLessons;
    private boolean noLessons;
    private Date queryTime;
    private Date statisticsEnd;

    @Before public void setup() throws Exception {
        service = new PrivateSettlementServiceImpl();
        order = new PtPrivateOrderEntity(); order.setId(7L); order.setOrderNo("TEST_CLOCK_ORDER");
        order.setProductId(3L); order.setProductTypeId(3L); order.setSettlementVersion(1); order.setSettlementMode(2);
        order.setValidityDays(30); order.setPayStatus(2); order.setPaidAmount(new BigDecimal("1000"));
        order.setPayableAmount(new BigDecimal("1000"));
        benefit = new PtMemberPrivateBenefitEntity(); benefit.setId(1L); benefit.setOrderId(7L); benefit.setStatus(1);
        cycle = new LinkedHashMap<>(); cycle.put("id",9L); cycle.put("benefitId",1L);
        cycle.put("cycleNo",1); cycle.put("totalCycles",1); cycle.put("status",0);
        cycle.put("startAt",date("2026-09-12T00:00:00")); cycle.put("endAt",date("2026-10-12T00:00:00"));
        cycle.put("amountPercent",new BigDecimal("100")); cycle.put("periodAmount",new BigDecimal("1000"));
        lessonStats=Collections.singletonList(stat(20L,2));
        rule=new PtCoachFeeRuleEntity();rule.setStandardLessonCount(2);
        rule.setCommissionRate(new BigDecimal("40"));rule.setBelowStandardLessonFee(new BigDecimal("40"));
        inject("benefitDao",proxy(PtMemberPrivateBenefitDao.class,(method,args)->benefit));
        inject("orderDao",proxy(PtPrivateOrderDao.class,(method,args)->order));
        inject("dao",proxy(PrivateSettlementDao.class,(method,args)->{
            switch (method) {
                case "cycles": return Collections.singletonList(cycle);
                case "pendingLessons": return pendingLessons;
                case "lessonStats":
                    statisticsEnd=(Date)args[2];
                    if (noLessons) return Collections.emptyList();
                    return lessonStats;
                case "updatePeriodAmount": periodUpdates++;return null;
                case "insertDetail": details.add((Map<String,Object>)args[0]);return null;
                case "finishCycle": cycle.put("status",args[1]); return null;
                case "gradeRate": return grade;
                case "dueBenefitIds": queryTime=(Date)args[0]; return Collections.singletonList(1L);
                default: throw new AssertionError(method);
            }
        }));
        inject("tradeService",proxy(SysCoachTradeDetailService.class,(method,args)->{
            assertEquals("save",method); trades.add((SysCoachTradeDetailEntity)args[0]); return null;
        }));
        inject("coachFeeRuleService",proxy(SysCoachFeeRuleService.class,(method,args)->{
            assertEquals("matchFeeRuleByProductType",method);assertEquals(3L,args[1]);assertEquals(3,args[3]);return rule;
        }));
    }

    @Test public void endOfPeriodCanBeReachedImmediatelyAndRepeatedRunsDoNotDuplicateIncome() throws Exception {
        at("2026-10-11T23:59:59"); service.settleDue(1L); assertTrue(trades.isEmpty());
        at("2026-10-12T00:00:00"); service.settleDue(1L); service.settleDue(1L);
        assertEquals(1,trades.size()); assertEquals(new BigDecimal("410.00"),trades.get(0).getMoney());
        money("400",details.get(0).get("courseAmount"));money("10",details.get(0).get("gradeAmount"));
        money("1",details.get(0).get("gradeRate"));assertEquals(Double.valueOf(41),trades.get(0).getPercent());
        assertEquals(date("2026-10-12T00:00:00"),trades.get(0).getTransactionTime());
    }

    @Test public void pauseShiftedEndWaitsUntilTheNextMidnight() throws Exception {
        cycle.put("endAt",date("2026-10-12T10:45:00"));
        at("2026-10-12T23:59:59"); service.settleDue(1L); assertTrue(trades.isEmpty());
        at("2026-10-13T00:00:00"); service.settleDue(1L); assertEquals(1,trades.size());
    }

    @Test public void partiallyPaidPeriodsDoNotSettleEvenAfterTimeAdvances() throws Exception {
        at("2026-11-12T00:00:00"); order.setPayStatus(1); order.setPaidAmount(new BigDecimal("500"));
        service.settleDue(1L); assertTrue(trades.isEmpty()); assertEquals(0,cycle.get("status"));
    }

    @Test public void unsignedLessonsBlockSettlementUntilTheyAreCompleted() throws Exception {
        at("2026-10-12T00:00:00"); pendingLessons=1; service.settleDue(1L); assertTrue(trades.isEmpty());
        pendingLessons=0; service.settleDue(1L); assertEquals(1,trades.size());
    }

    @Test public void pauseChecksUseTheSameFixedTimeAsTheCycleChecks() throws Exception {
        at("2026-10-12T00:00:00"); benefit.setPauseStartedAt(date("2026-10-11T23:30:00"));
        service.settleDue(1L); assertTrue(trades.isEmpty());
        benefit.setPauseStartedAt(date("2026-10-12T01:00:00"));
        service.settleDue(1L); assertEquals(1,trades.size());
    }

    @Test public void savedCourseParametersArePreservedButGradeIsAddedInsteadOfMultiplied() throws Exception {
        at("2026-10-12T00:00:00"); cycle.put("standardLessonCount",2);
        cycle.put("commissionRate",new BigDecimal("50")); cycle.put("belowStandardLessonFee",new BigDecimal("40"));
        service.settleDue(1L); assertEquals(new BigDecimal("510.00"),trades.get(0).getMoney());
        money("500",details.get(0).get("courseAmount"));money("10",details.get(0).get("gradeAmount"));
    }

    @Test public void belowStandardSettlesWithoutConfiguration() throws Exception { assertBelowStandardFixedFee(); }
    private void assertBelowStandardFixedFee() throws Exception {
        at("2026-10-12T00:00:00");rule.setStandardLessonCount(10);
        service.settleDue(1L);money("80",details.get(0).get("courseAmount"));money("0",details.get(0).get("gradeAmount"));
        money("80",trades.get(0).getMoney());assertEquals(1,cycle.get("status"));
        assertTrue(trades.get(0).getReason().contains("NO_GRADE_BELOW_STANDARD"));
    }
    @Test public void legacyActualShareConfigurationCannotEnableBelowStandardGrade() throws Exception {
        inject("monthlyGradeBasis","ACTUAL_SHARE");assertBelowStandardFixedFee();
    }
    @Test public void legacyStandardLessonConfigurationCannotEnableBelowStandardGrade() throws Exception {
        inject("monthlyGradeBasis","STANDARD_LESSONS");assertBelowStandardFixedFee();
    }

    @Test public void zeroGradeHasNoAmbiguousBonusAndCanSettleTheFixedFee() throws Exception {
        at("2026-10-12T00:00:00");rule.setStandardLessonCount(10);grade=BigDecimal.ZERO;
        service.settleDue(1L);money("80",trades.get(0).getMoney());money("0",details.get(0).get("gradeAmount"));
    }

    @Test public void splitStoresDoNotIncreaseTheCoachTotalThroughRepeatedRounding() throws Exception {
        at("2026-10-12T00:00:00");order.setPaidAmount(new BigDecimal("0.10"));order.setPayableAmount(new BigDecimal("0.10"));
        lessonStats=Arrays.asList(stat(20L,1),stat(21L,1),stat(22L,1));
        service.settleDue(1L);BigDecimal total=BigDecimal.ZERO;
        for(SysCoachTradeDetailEntity trade:trades)total=total.add(trade.getMoney());money("0.04",total);
        for(Map<String,Object> detail:details)money(((BigDecimal)detail.get("theoreticalAmount")).toPlainString(),
                ((BigDecimal)detail.get("courseAmount")).add((BigDecimal)detail.get("gradeAmount")));
    }

    @Test public void missingSecondStoreRuleCannotProduceAPartiallyPaidCycle() throws Exception {
        at("2026-10-12T00:00:00");lessonStats=Arrays.asList(stat(20L,1),stat(21L,1));
        inject("coachFeeRuleService",proxy(SysCoachFeeRuleService.class,(method,args)->Long.valueOf(21).equals(args[2])?null:rule));
        try {service.settleDue(1L);fail("缺门店规则应整期拒绝");}catch(RRException ex){assertTrue(ex.getMessage().contains("门店21"));}
        assertTrue(trades.isEmpty());assertTrue(details.isEmpty());assertEquals(0,periodUpdates);assertEquals(0,cycle.get("status"));
    }

    @Test public void zeroLessonPeriodClosesWithoutInventingCoachIncome() throws Exception {
        at("2026-10-12T00:00:00"); noLessons=true; service.settleDue(1L);
        assertEquals(1,cycle.get("status")); assertTrue(trades.isEmpty());
    }

    @Test public void databaseCandidateSelectionReceivesTheSameFixedTime() throws Exception {
        at("2026-11-12T00:00:00"); assertEquals(Collections.singletonList(1L),service.dueBenefitIds());
        assertEquals(date("2026-11-12T00:00:00"),queryTime);
    }

    @Test public void finalCycleIncludesTheWholeContractExpirationDate() throws Exception {
        benefit.setExpireAt(date("2026-10-12T20:11:49"));
        at("2026-10-12T23:59:59"); service.settleDue(1L);
        assertTrue(trades.isEmpty()); assertEquals(0,cycle.get("status"));
        at("2026-10-13T00:00:00"); service.settleDue(1L);
        assertEquals(1,cycle.get("status")); assertEquals(1,trades.size());
        assertEquals(date("2026-10-13T00:00:00"),statisticsEnd);
    }

    @Test public void intermediateCycleKeepsItsOriginalBoundary() throws Exception {
        cycle.put("totalCycles",2); benefit.setExpireAt(date("2026-11-12T20:11:49"));
        at("2026-10-12T00:00:00"); service.settleDue(1L);
        assertEquals(1,cycle.get("status"));
        assertEquals(date("2026-10-12T00:00:00"),statisticsEnd);
    }

    private void at(String time) throws Exception { inject("clock",Clock.fixed(date(time).toInstant(),ZONE)); }
    private Date date(String time) { return Date.from(LocalDateTime.parse(time).atZone(ZONE).toInstant()); }
    private Map<String,Object> stat(Long storeId,int count) {
        Map<String,Object> row=new HashMap<>();row.put("coachId",11L);row.put("storeId",storeId);row.put("lessonCount",count);return row;
    }
    private void money(String value,Object actual) {assertNotNull(actual);assertEquals(0,new BigDecimal(value).compareTo((BigDecimal)actual));}
    private void inject(String name,Object value) throws Exception {
        Field field=PrivateSettlementServiceImpl.class.getDeclaredField(name); field.setAccessible(true); field.set(service,value);
    }
    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type, Result result) {
        return (T)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{type},(proxy,method,args)->result.get(method.getName(),args));
    }
    private interface Result { Object get(String method,Object[] args); }
}
