package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

/** 只用合成订单与内存 DAO，验证真实结算入口的分项快照和到账金额。 */
public class LessonCommissionSettlementTest {
    private PrivateSettlementServiceImpl service;
    private PtPrivateOrderEntity order;
    private PtPrivateAppointmentEntity appointment;
    private PtCoachFeeRuleEntity rule;
    private BigDecimal grade;
    private final List<Map<String,Object>> details = new ArrayList<>();
    private final List<SysCoachTradeDetailEntity> trades = new ArrayList<>();

    @Before public void setup() throws Exception {
        service = new PrivateSettlementServiceImpl();
        order = new PtPrivateOrderEntity(); order.setId(1L); order.setOrderNo("SYNTHETIC_LESSON");
        order.setSettlementVersion(1); order.setSettlementMode(1); order.setProductId(21L); order.setProductTypeId(2L);
        order.setStoreId(79L); order.setLessonCount(4); order.setPaidAmount(new BigDecimal("1400"));
        appointment = new PtPrivateAppointmentEntity(); appointment.setId(2L); appointment.setOrderId(1L);
        appointment.setBenefitId(3L); appointment.setCoachId(4L); appointment.setStoreId(87L);
        appointment.setLessonCount(1);
        rule = new PtCoachFeeRuleEntity(); rule.setCommissionRate(new BigDecimal("40"));
        grade = new BigDecimal("1");
        inject("orderDao",proxy(PtPrivateOrderDao.class,(method,args)->order));
        inject("benefitDao",proxy(PtMemberPrivateBenefitDao.class,(method,args)->new PtMemberPrivateBenefitEntity()));
        inject("dao",proxy(PrivateSettlementDao.class,(method,args)->{
            if ("gradeRate".equals(method)) return grade;
            if ("sumSettledBasis".equals(method)) return BigDecimal.ZERO;
            if ("insertDetail".equals(method)) { details.add((Map<String,Object>)args[0]); return null; }
            throw new AssertionError(method);
        }));
        inject("coachFeeRuleService",proxy(SysCoachFeeRuleService.class,(method,args)->{
            assertEquals("matchFeeRuleByProductType",method);
            assertArrayEquals(new Object[]{4L,order.getProductTypeId(),87L,1},args); // 必须匹配上课门店，而非购买门店79。
            return rule;
        }));
        inject("tradeService",proxy(SysCoachTradeDetailService.class,(method,args)->{
            assertEquals("save",method); trades.add((SysCoachTradeDetailEntity)args[0]); return null;
        }));
    }

    @Test public void conflictingHistoricalOrderExplainsProblemWithoutPostingIncome() {
        order.setProductTypeId(3L);
        rule = null;
        try {
            service.completeLesson(appointment);
            fail("应阻止历史包月商品按节结算");
        } catch (RRException e) {
            assertTrue(e.getMessage().contains("历史按节结算"));
        }
        assertTrue(details.isEmpty());
        assertTrue(trades.isEmpty());
    }

    @Test public void newlyCreatedProductUsesTheSameTypeRuleWithoutProductConfiguration() {
        order.setProductId(999L);
        service.completeLesson(appointment);
        assertEquals(1,trades.size());
        assertEquals(new BigDecimal("143.50"),trades.get(0).getMoney());
    }

    @Test public void historicalMonthlyProductUsesExplicitLessonRule() {
        order.setProductTypeId(3L);
        assertTrue(service.completeLesson(appointment));
        assertMoney("143.50", trades.get(0).getMoney());
    }

    @Test public void courseAndGradeAreAddedAndBothPersisted() {
        assertTrue(service.completeLesson(appointment));
        assertMoney("140.00",details.get(0).get("courseAmount"));
        assertMoney("3.50",details.get(0).get("gradeAmount"));
        assertMoney("143.50",details.get(0).get("theoreticalAmount"));
        assertMoney("40",details.get(0).get("courseRate"));
        assertMoney("1",details.get(0).get("gradeRate"));
        assertMoney("143.50",trades.get(0).getMoney());
        assertEquals(Double.valueOf(41),trades.get(0).getPercent());
    }

    @Test public void subtotalRoundingAlwaysMatchesCombinedPercentageTotal() {
        order.setPaidAmount(new BigDecimal("1")); order.setLessonCount(3);
        rule.setCommissionRate(new BigDecimal("1.5")); grade = new BigDecimal("1.5");
        service.completeLesson(appointment);
        assertMoney("0.01",details.get(0).get("theoreticalAmount"));
        BigDecimal sum=((BigDecimal)details.get(0).get("courseAmount")).add((BigDecimal)details.get(0).get("gradeAmount"));
        assertMoney("0.01",sum); assertMoney("0.01",trades.get(0).getMoney());
    }

    @Test public void zeroGradeStillPaysTheCourseCommission() {
        grade = BigDecimal.ZERO; service.completeLesson(appointment);
        assertMoney("140.00",trades.get(0).getMoney());
        assertMoney("0.00",details.get(0).get("gradeAmount"));
    }

    @Test public void historicalFixedFeeAddsTheGradeReward() {
        rule.setCommissionRate(BigDecimal.ZERO); rule.setLessonFee(new BigDecimal("80"));
        service.completeLesson(appointment);
        assertMoney("80",details.get(0).get("courseAmount"));
        assertMoney("83.50",trades.get(0).getMoney());
        assertNull(details.get(0).get("courseRate")); assertNull(trades.get(0).getPercent());
    }

    @Test public void missingCourseRuleCannotSilentlyPayOnlyTheGrade() {
        rule = null; expectFailure("课程分成规则");
    }

    @Test public void missingGradeCannotSilentlyPayOnlyTheCourse() {
        grade = null; expectFailure("等级授课提成");
    }

    @Test public void invalidCourseRateIsRejected() {
        rule.setCommissionRate(new BigDecimal("101")); expectFailure("课程分成比例不正确");
    }

    @Test public void negativeCourseRateCannotFallThroughToAFixedFee() {
        rule.setCommissionRate(new BigDecimal("-1"));rule.setLessonFee(new BigDecimal("80"));
        expectFailure("课程分成比例不正确");
    }

    @Test public void giftOrdersDoNotGenerateEitherCommission() {
        order.setOrderSource(1); assertTrue(service.completeLesson(appointment));
        assertTrue(details.isEmpty()); assertTrue(trades.isEmpty());
    }

    @Test public void legacyOrdersRemainOnTheirExistingSettlementPath() {
        order.setSettlementVersion(0); assertFalse(service.completeLesson(appointment));
        assertTrue(details.isEmpty()); assertTrue(trades.isEmpty());
    }

    private void expectFailure(String message) {
        try { service.completeLesson(appointment); fail("应拒绝不完整或错误的分成配置"); }
        catch (RRException ex) { assertTrue(ex.getMessage(),ex.getMessage().contains(message)); }
        assertTrue(details.isEmpty()); assertTrue(trades.isEmpty());
    }

    private void assertMoney(String expected,Object actual) {
        assertNotNull(actual); assertEquals(0,new BigDecimal(expected).compareTo((BigDecimal)actual));
    }

    private void inject(String name,Object value) throws Exception {
        Field field=PrivateSettlementServiceImpl.class.getDeclaredField(name); field.setAccessible(true); field.set(service,value);
    }

    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type,Call call) {
        return (T)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{type},
                (proxy,method,args)->call.invoke(method.getName(),args));
    }
    private interface Call { Object invoke(String method,Object[] args); }
}
