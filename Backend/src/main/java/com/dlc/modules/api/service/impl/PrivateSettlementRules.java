package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.common.exception.RRException;
import java.math.BigDecimal;

/** 配置与下单共用校验，金额百分比使用 BigDecimal，禁止浮点相加判断100%。 */
public final class PrivateSettlementRules {
    private PrivateSettlementRules() { }
    /** 商品分类与分成规则共用口径；阿里规约：显式校验，禁止冲突配置流入订单。 */
    public static int resolveProductMode(Long productTypeId, Integer mode) {
        int expected;
        if (Long.valueOf(3L).equals(productTypeId)) {
            expected = 2;
        } else if (Long.valueOf(1L).equals(productTypeId) || Long.valueOf(7L).equals(productTypeId)) {
            expected = 3;
        } else {
            expected = 1;
        }
        int resolved = mode == null ? expected : mode;
        if (resolved != 1 && resolved != 2 && resolved != 3) {
            throw new RRException("课程结算方式不正确");
        }
        if (productTypeId != null && resolved != expected) {
            throw new RRException("商品类型与结算方式不一致：包月服务须按周期结算，体验服务和特殊节次套餐须按特殊节次阶梯周期结算，其他课程须按节结算");
        }
        return resolved;
    }

    public static JSONArray periods(Integer mode, String config, Integer validityDays) {
        JSONArray rows;
        try { rows = config == null || config.trim().isEmpty() ? new JSONArray() : JSON.parseArray(config); }
        catch (RuntimeException ex) { throw new RRException("结算周期配置格式不正确"); }
        if (rows == null) throw new RRException("结算周期配置不能为空对象");
        if (!Integer.valueOf(2).equals(mode)) {
            if (!rows.isEmpty()) throw new RRException("按节课程不能配置结算周期");
            return rows;
        }
        if (validityDays == null || validityDays <= 0) throw new RRException("周期课程必须设置正整数有效天数");
        boolean custom = !rows.isEmpty();
        if (custom && rows.size()<2) throw new RRException("自定义多周期至少需要两期");
        if (rows.isEmpty()) {
            JSONObject row = new JSONObject();
            row.put("days",validityDays); row.put("amountPercent",new BigDecimal("100"));
            rows.add(row);
        }
        if (rows.size()>120) throw new RRException("结算周期最多120期");
        BigDecimal sum = BigDecimal.ZERO;
        long totalDays = 0L;
        for (int i=0;i<rows.size();i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row==null) throw new RRException("结算周期不能为空");
            BigDecimal days=row.getBigDecimal("days");
            if(days==null || days.scale()>0 || days.intValue()<=0 || days.compareTo(new BigDecimal("36500"))>0)
                throw new RRException("周期天数必须为正整数");
            BigDecimal percent=row.getBigDecimal("amountPercent"), rate=row.getBigDecimal("commissionRate"), fee=row.getBigDecimal("belowStandardLessonFee");
            if(percent==null || percent.compareTo(BigDecimal.ZERO)<=0 || percent.compareTo(new BigDecimal("100"))>0
                    || percent.scale()>4) throw new RRException("周期实付占比不正确");
            // 旧订单快照保留原有结算参数；新商品只保存天数和占比，结算时匹配教练规则。
            if (row.containsKey("standardLessonCount") || row.containsKey("commissionRate") || row.containsKey("belowStandardLessonFee")) {
                BigDecimal lessons=row.getBigDecimal("standardLessonCount");
                if (lessons==null || lessons.scale()>0 || lessons.intValue()<=0 || !validRate(rate)
                        || fee==null || fee.compareTo(BigDecimal.ZERO)<0 || fee.scale()>2
                        || fee.compareTo(new BigDecimal("99999999.99"))>0)
                    throw new RRException("历史周期分成配置不正确");
            }
            sum=sum.add(percent); totalDays += days.longValue();
        }
        if(sum.compareTo(new BigDecimal("100"))!=0) throw new RRException("所有周期结算订单金额占比合计必须等于100%");
        if (totalDays != validityDays.longValue()) throw new RRException("所有周期天数合计必须等于商品有效天数");
        return rows;
    }
    public static boolean validRate(BigDecimal rate) {
        return rate!=null && rate.compareTo(BigDecimal.ZERO)>=0 && rate.compareTo(new BigDecimal("100"))<=0 && rate.scale()<=4;
    }
}
