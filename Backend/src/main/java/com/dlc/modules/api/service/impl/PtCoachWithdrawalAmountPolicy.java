package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 私教提现金额规则。
 * 金额计算单独抽出，保证申请冻结和审核扣减使用同一套边界判断。
 */
public final class PtCoachWithdrawalAmountPolicy {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private PtCoachWithdrawalAmountPolicy() {
    }

    public static BigDecimal availableAmount(BigDecimal incomeTotal,
                                             BigDecimal settledAmount,
                                             BigDecimal frozenAmount) {
        requirePresent(incomeTotal, "累计收入");
        requireNonNegative(settledAmount, "已结算金额");
        requireNonNegative(frozenAmount, "冻结金额");
        BigDecimal available = money(incomeTotal)
                .subtract(money(settledAmount))
                .subtract(money(frozenAmount));
        // 退费、违规扣款可以让净收入小于已提现金额；保留真实账单，可再次申请的金额最低为零。
        return available.max(ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    public static void validateRequestedAmount(BigDecimal requestedAmount, BigDecimal availableAmount) {
        requirePositive(requestedAmount, "提现金额");
        requireNonNegative(availableAmount, "可提现金额");
        if (money(requestedAmount).compareTo(money(availableAmount)) > 0) {
            throw new RRException("提现金额不能超过可提现金额");
        }
    }

    public static void validateApprovalAmount(BigDecimal availableBefore,
                                              BigDecimal currentFrozen,
                                              BigDecimal actualSettlementAmount) {
        requirePresent(availableBefore, "审核前净余额");
        requireNonNegative(currentFrozen, "当前冻结金额");
        requirePositive(actualSettlementAmount, "实际结算金额");
        // 审核必须传未截断的净余额。只加回当前申请冻结额，防止扣款后仍按原冻结金额超额结算。
        BigDecimal max = money(availableBefore).add(money(currentFrozen));
        if (money(actualSettlementAmount).compareTo(max) > 0) {
            throw new RRException("实际结算金额超过可用余额");
        }
    }

    public static void requirePositive(BigDecimal value, String fieldName) {
        if (value == null || money(value).compareTo(ZERO) <= 0) {
            throw new RRException(fieldName + "必须大于0");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw new RRException(fieldName + "最多保留两位小数");
        }
    }

    public static void requireNonNegative(BigDecimal value, String fieldName) {
        if (value == null || money(value).compareTo(ZERO) < 0) {
            throw new RRException(fieldName + "不能为负数或空值");
        }
    }

    private static void requirePresent(BigDecimal value, String fieldName) {
        if (value == null) {
            throw new RRException(fieldName + "不能为空");
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
