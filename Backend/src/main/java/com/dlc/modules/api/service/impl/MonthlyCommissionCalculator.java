package com.dlc.modules.api.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 包月课程教练提成计算器。
 *
 * <p>以一个私教订单为结算周期。达标判断使用订单下全部教练的有效完课总数，
 * 每名教练只按自己的有效完课占比分配。</p>
 */
public final class MonthlyCommissionCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int CALCULATION_SCALE = 8;
    private static final int MONEY_SCALE = 2;

    private MonthlyCommissionCalculator() {
    }

    /**
     * 计算课包结束时，当前教练在该订单下最终应得的包月课时提成。
     *
     * @param netAmount             订单净实收（实付 - 累计退款）
     * @param coachFinishedLessons  当前教练在该订单下的有效完课课时
     * @param totalFinishedLessons  订单下全部教练的有效完课总课时
     * @param standardLessonCount   达到比例提成的标准课节数
     * @param commissionRate        达标后的提成比例
     * @param belowStandardFee      未达标时的固定单节提成
     */
    public static Result calculate(BigDecimal netAmount,
                                   int coachFinishedLessons,
                                   int totalFinishedLessons,
                                   int standardLessonCount,
                                   BigDecimal commissionRate,
                                   BigDecimal belowStandardFee) {
        if (coachFinishedLessons < 0 || totalFinishedLessons <= 0
                || coachFinishedLessons > totalFinishedLessons || standardLessonCount <= 0) {
            throw new IllegalArgumentException("包月提成课时参数非法");
        }
        if (commissionRate == null || commissionRate.compareTo(BigDecimal.ZERO) <= 0
                || commissionRate.compareTo(HUNDRED) > 0
                || belowStandardFee == null || belowStandardFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("包月提成配置不能为空");
        }

        BigDecimal safeNetAmount = netAmount == null
                ? BigDecimal.ZERO : netAmount.max(BigDecimal.ZERO);
        BigDecimal commission;
        BigDecimal originalAmount;
        Double percent = null;

        if (totalFinishedLessons < standardLessonCount) {
            commission = belowStandardFee.multiply(BigDecimal.valueOf(coachFinishedLessons));
            originalAmount = commission;
        } else {
            // 先按课时占比分配订单净实收，再乘教练规则比例；避免遗漏“提成金额基数”。
            originalAmount = safeNetAmount
                    .multiply(BigDecimal.valueOf(coachFinishedLessons))
                    .divide(BigDecimal.valueOf(totalFinishedLessons),
                            CALCULATION_SCALE, RoundingMode.HALF_UP);
            commission = originalAmount.multiply(commissionRate)
                    .divide(HUNDRED, CALCULATION_SCALE, RoundingMode.HALF_UP);
            percent = commissionRate.doubleValue();
        }
        return new Result(commission.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                originalAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP), percent);
    }

    public static final class Result {
        private final BigDecimal commission;
        private final BigDecimal originalAmount;
        private final Double percent;

        private Result(BigDecimal commission, BigDecimal originalAmount, Double percent) {
            this.commission = commission;
            this.originalAmount = originalAmount;
            this.percent = percent;
        }

        public BigDecimal getCommission() {
            return commission;
        }

        public BigDecimal getOriginalAmount() {
            return originalAmount;
        }

        public Double getPercent() {
            return percent;
        }
    }
}
