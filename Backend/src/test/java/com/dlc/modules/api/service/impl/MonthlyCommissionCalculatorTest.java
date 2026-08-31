package com.dlc.modules.api.service.impl;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** 包月课包结束后的多教练提成口径回归测试。 */
public class MonthlyCommissionCalculatorTest {

    @Test
    public void shouldUseFixedFeeWhenOrderTotalIsBelowStandard() {
        MonthlyCommissionCalculator.Result result = MonthlyCommissionCalculator.calculate(
                new BigDecimal("5000"), 4, 9, 10,
                new BigDecimal("20"), new BigDecimal("50"));

        assertEquals(new BigDecimal("200.00"), result.getCommission());
        assertEquals(new BigDecimal("200.00"), result.getOriginalAmount());
        assertNull(result.getPercent());
    }

    @Test
    public void shouldAllocateNetAmountByAllCoachesFinishedLessonsAfterStandard() {
        MonthlyCommissionCalculator.Result coachA = MonthlyCommissionCalculator.calculate(
                new BigDecimal("5000"), 6, 11, 10,
                new BigDecimal("20"), new BigDecimal("50"));
        MonthlyCommissionCalculator.Result coachB = MonthlyCommissionCalculator.calculate(
                new BigDecimal("5000"), 5, 11, 10,
                new BigDecimal("20"), new BigDecimal("50"));

        assertEquals(new BigDecimal("545.45"), coachA.getCommission());
        assertEquals(new BigDecimal("2727.27"), coachA.getOriginalAmount());
        assertEquals(new BigDecimal("454.55"), coachB.getCommission());
        assertEquals(new BigDecimal("2272.73"), coachB.getOriginalAmount());
        assertEquals(new BigDecimal("1000.00"),
                coachA.getCommission().add(coachB.getCommission()));
        assertEquals(Double.valueOf(20D), coachA.getPercent());
    }

    @Test
    public void shouldTreatRefundedBeyondPaidAsZeroNetAmount() {
        MonthlyCommissionCalculator.Result result = MonthlyCommissionCalculator.calculate(
                new BigDecimal("-100"), 6, 11, 10,
                new BigDecimal("20"), new BigDecimal("50"));

        assertEquals(new BigDecimal("0.00"), result.getCommission());
        assertEquals(new BigDecimal("0.00"), result.getOriginalAmount());
        assertEquals(Double.valueOf(20D), result.getPercent());
    }

    @Test(expected = IllegalArgumentException.class)
    public void shouldRejectCoachLessonsGreaterThanOrderTotal() {
        MonthlyCommissionCalculator.calculate(
                new BigDecimal("5000"), 12, 11, 10,
                new BigDecimal("20"), new BigDecimal("50"));
    }
}
