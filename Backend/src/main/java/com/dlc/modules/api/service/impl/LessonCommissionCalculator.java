package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** 按节课程分成与等级奖励相加；阿里规约：金额全程使用 BigDecimal。 */
public final class LessonCommissionCalculator {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private LessonCommissionCalculator() { }

    public static Result calculate(BigDecimal paidAmount, int totalLessons,
                                   PtCoachFeeRuleEntity rule, BigDecimal gradeRate) {
        if (totalLessons <= 0 || paidAmount == null || paidAmount.signum() < 0) {
            throw new RRException("订单实收或总课时异常，无法结算");
        }
        BigDecimal basis = paidAmount.divide(BigDecimal.valueOf(totalLessons), 8, RoundingMode.HALF_UP);
        return calculateFromBasis(basis, 1, rule, gradeRate);
    }

    /**
     * 基于单节待结本金（未结算总金额 ÷ 剩余课时）计算本次课程分成和等级提成。
     * 当订单课时加减或结算金额修改时，单节本金动态调整，实现整单闭环。
     */
    public static Result calculateFromBasis(BigDecimal unitBasis, int lessonCount,
                                            PtCoachFeeRuleEntity rule, BigDecimal gradeRate) {
        if (lessonCount <= 0 || unitBasis == null || unitBasis.signum() < 0) {
            throw new RRException("订单结算基数或课时异常，无法结算");
        }
        if (!PrivateSettlementRules.validRate(gradeRate)) {
            throw new RRException("教练等级授课提成比例未配置或不正确");
        }
        if (rule == null) {
            throw new RRException("缺少该教练在上课门店的课程分成规则，请先配置");
        }
        BigDecimal basis = unitBasis.multiply(BigDecimal.valueOf(lessonCount));
        BigDecimal courseRate = rule.getCommissionRate();
        if (courseRate != null && courseRate.signum() < 0) {
            throw new RRException("课程分成比例不正确");
        }
        BigDecimal course;
        if (courseRate != null && courseRate.signum() > 0) {
            if (!PrivateSettlementRules.validRate(courseRate)) {
                throw new RRException("课程分成比例不正确");
            }
            course = basis.multiply(courseRate).divide(HUNDRED);
        } else if (rule.getLessonFee() != null && rule.getLessonFee().signum() > 0) {
            // 既有固定课时费规则继续作为课程分成，等级奖励仍按单节待结基数计算。
            courseRate = null;
            course = rule.getLessonFee().multiply(BigDecimal.valueOf(lessonCount));
        } else {
            throw new RRException("课程分成规则的提成比例或固定课时费不正确");
        }
        BigDecimal grade = basis.multiply(gradeRate).divide(HUNDRED);
        BigDecimal total = course.add(grade).setScale(2, RoundingMode.HALF_UP);
        BigDecimal courseAmount = course.setScale(2, RoundingMode.HALF_UP);
        // 总额按合计比例舍入一次；分项尾差计入等级金额，保证两列之和等于本次结算金额。
        return new Result(basis, courseRate, gradeRate, courseAmount, total.subtract(courseAmount), total);
    }

    public static final class Result {
        private final BigDecimal basis;
        private final BigDecimal courseRate;
        private final BigDecimal gradeRate;
        private final BigDecimal courseAmount;
        private final BigDecimal gradeAmount;
        private final BigDecimal total;

        private Result(BigDecimal basis, BigDecimal courseRate, BigDecimal gradeRate,
                       BigDecimal courseAmount, BigDecimal gradeAmount, BigDecimal total) {
            this.basis = basis;
            this.courseRate = courseRate;
            this.gradeRate = gradeRate;
            this.courseAmount = courseAmount;
            this.gradeAmount = gradeAmount;
            this.total = total;
        }

        public BigDecimal getBasis() { return basis; }
        public BigDecimal getCourseRate() { return courseRate; }
        public BigDecimal getGradeRate() { return gradeRate; }
        public BigDecimal getCourseAmount() { return courseAmount; }
        public BigDecimal getGradeAmount() { return gradeAmount; }
        public BigDecimal getTotal() { return total; }
    }
}
