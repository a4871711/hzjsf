package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.common.exception.RRException;
import org.apache.commons.lang.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 特殊节次套餐（含体验服务与特殊节次套餐）阶梯周期提成计算器。
 * 规则：第 K 结算周期内（X 天），前 Y 节课每节 Z 元，超出 Y 节后每节 A 元；
 * 若合同有效期发生延长或调整，更新的有效期全部并入最后一个结算周期。
 * 阿里规约：金额全程使用 BigDecimal，日期使用 java.time.LocalDate。
 */
public final class SpecialPackageCommissionCalculator {
    private static final BigDecimal MAX_FEE = new BigDecimal("99999999.99");

    private SpecialPackageCommissionCalculator() { }

    public static String normalizeJson(String configJson) {
        List<CycleRule> rules = parseAndValidate(configJson);
        JSONArray array = new JSONArray();
        for (CycleRule rule : rules) {
            JSONObject obj = new JSONObject(true);
            obj.put("days", rule.getDays());
            obj.put("thresholdLessons", rule.getThresholdLessons());
            obj.put("inThresholdFee", rule.getInThresholdFee());
            obj.put("overThresholdFee", rule.getOverThresholdFee());
            array.add(obj);
        }
        return array.toJSONString();
    }

    public static List<CycleRule> parseAndValidate(String configJson) {
        if (StringUtils.isBlank(configJson)) {
            throw new RRException("请至少配置一个特殊节次套餐结算周期");
        }
        JSONArray rows;
        try {
            rows = JSON.parseArray(configJson);
        } catch (RuntimeException ex) {
            throw new RRException("特殊节次套餐周期配置格式不正确");
        }
        if (rows == null || rows.isEmpty()) {
            throw new RRException("请至少配置一个特殊节次套餐结算周期");
        }
        if (rows.size() > 120) {
            throw new RRException("特殊节次套餐结算周期最多配置120个");
        }
        List<CycleRule> result = new ArrayList<CycleRule>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row == null) {
                throw new RRException("第" + (i + 1) + "结算周期不能为空");
            }
            int days = parsePositiveInt(row.get("days"), "第" + (i + 1) + "结算周期天数", 1, 36500);
            int thresholdLessons = parseNonNegativeInt(row.get("thresholdLessons"), "第" + (i + 1) + "结算周期阶梯课节数");
            BigDecimal inFee = parseFee(row.get("inThresholdFee"), "第" + (i + 1) + "结算周期前" + thresholdLessons + "节单价");
            BigDecimal overFee = parseFee(row.get("overThresholdFee"), "第" + (i + 1) + "结算周期超出后单价");
            result.add(new CycleRule(days, thresholdLessons, inFee, overFee));
        }
        return result;
    }

    /**
     * 定位某节上课日期所在的结算周期。
     * 最后一个周期的结束日期返回 null（无上界），从而使有效期发生变更/顺延时全部并入最后一个结算周期。
     */
    public static CycleMatch resolveCycle(LocalDate anchorDate, LocalDate lessonDate, List<CycleRule> cycles) {
        if (anchorDate == null || lessonDate == null || cycles == null || cycles.isEmpty()) {
            throw new RRException("特殊节次套餐周期定位参数异常");
        }
        LocalDate cursor = anchorDate;
        for (int i = 0; i < cycles.size(); i++) {
            CycleRule rule = cycles.get(i);
            boolean isLast = (i == cycles.size() - 1);
            if (isLast) {
                return new CycleMatch(i + 1, cursor, null, rule);
            }
            LocalDate nextStart = cursor.plusDays(rule.getDays());
            if (lessonDate.isBefore(nextStart)) {
                return new CycleMatch(i + 1, cursor, nextStart, rule);
            }
            cursor = nextStart;
        }
        CycleRule last = cycles.get(cycles.size() - 1);
        return new CycleMatch(cycles.size(), cursor, null, last);
    }

    /**
     * 根据周期内已完成先序课时数，计算本次授课应得提成金额。
     */
    public static BigDecimal calculateFee(CycleRule rule, int priorLessonsInCycle, int thisLessonCount) {
        if (rule == null || priorLessonsInCycle < 0 || thisLessonCount <= 0) {
            throw new RRException("特殊节次套餐课时计算参数异常");
        }
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (int i = 1; i <= thisLessonCount; i++) {
            int seq = priorLessonsInCycle + i;
            BigDecimal fee = seq <= rule.getThresholdLessons()
                    ? rule.getInThresholdFee()
                    : rule.getOverThresholdFee();
            total = total.add(fee);
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private static int parsePositiveInt(Object raw, String label, int min, int max) {
        if (raw == null || StringUtils.isBlank(String.valueOf(raw))) {
            throw new RRException(label + "不能为空");
        }
        try {
            BigDecimal num = new BigDecimal(String.valueOf(raw).trim());
            if (num.stripTrailingZeros().scale() > 0) {
                throw new NumberFormatException();
            }
            int value = num.intValueExact();
            if (value < min || value > max) {
                throw new RRException(label + "须为" + min + "至" + max + "之间的整数");
            }
            return value;
        } catch (RRException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RRException(label + "须为正整数");
        }
    }

    private static int parseNonNegativeInt(Object raw, String label) {
        if (raw == null || StringUtils.isBlank(String.valueOf(raw))) {
            throw new RRException(label + "不能为空");
        }
        try {
            BigDecimal num = new BigDecimal(String.valueOf(raw).trim());
            if (num.stripTrailingZeros().scale() > 0) {
                throw new NumberFormatException();
            }
            int value = num.intValueExact();
            if (value < 0 || value > 100000) {
                throw new RRException(label + "须为0至100000之间的整数");
            }
            return value;
        } catch (RRException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RRException(label + "须为非负整数");
        }
    }

    private static BigDecimal parseFee(Object raw, String label) {
        if (raw == null || StringUtils.isBlank(String.valueOf(raw))) {
            throw new RRException(label + "不能为空");
        }
        try {
            BigDecimal fee = new BigDecimal(String.valueOf(raw).trim());
            if (fee.compareTo(BigDecimal.ZERO) < 0 || fee.compareTo(MAX_FEE) > 0
                    || fee.stripTrailingZeros().scale() > 2) {
                throw new RRException(label + "须为不小于0的金额，最多两位小数");
            }
            return fee.setScale(2, RoundingMode.HALF_UP);
        } catch (RRException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RRException(label + "格式不正确");
        }
    }

    public static final class CycleRule {
        private final int days;
        private final int thresholdLessons;
        private final BigDecimal inThresholdFee;
        private final BigDecimal overThresholdFee;

        public CycleRule(int days, int thresholdLessons, BigDecimal inThresholdFee, BigDecimal overThresholdFee) {
            this.days = days;
            this.thresholdLessons = thresholdLessons;
            this.inThresholdFee = inThresholdFee;
            this.overThresholdFee = overThresholdFee;
        }

        public int getDays() { return days; }
        public int getThresholdLessons() { return thresholdLessons; }
        public BigDecimal getInThresholdFee() { return inThresholdFee; }
        public BigDecimal getOverThresholdFee() { return overThresholdFee; }
    }

    public static final class CycleMatch {
        private final int cycleNo;
        private final LocalDate cycleStart;
        private final LocalDate cycleEnd;
        private final CycleRule rule;

        public CycleMatch(int cycleNo, LocalDate cycleStart, LocalDate cycleEnd, CycleRule rule) {
            this.cycleNo = cycleNo;
            this.cycleStart = cycleStart;
            this.cycleEnd = cycleEnd;
            this.rule = rule;
        }

        public int getCycleNo() { return cycleNo; }
        public LocalDate getCycleStart() { return cycleStart; }
        public LocalDate getCycleEnd() { return cycleEnd; }
        public CycleRule getRule() { return rule; }
    }
}
