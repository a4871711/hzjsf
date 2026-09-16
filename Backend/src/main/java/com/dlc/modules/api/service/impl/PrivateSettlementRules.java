package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.common.exception.RRException;
import java.math.BigDecimal;

/** 配置与下单共用校验，金额百分比使用 BigDecimal，禁止浮点相加判断100%。 */
public final class PrivateSettlementRules {
    private PrivateSettlementRules() { }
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
            row.put("standardLessonCount",10); row.put("commissionRate",new BigDecimal("40"));
            row.put("belowStandardLessonFee",new BigDecimal("80")); rows.add(row);
        }
        if (rows.size()>120) throw new RRException("结算周期最多120期");
        BigDecimal sum = BigDecimal.ZERO;
        long totalDays = 0L;
        for (int i=0;i<rows.size();i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row==null) throw new RRException("结算周期不能为空");
            BigDecimal days=row.getBigDecimal("days"), lessons=row.getBigDecimal("standardLessonCount");
            if(days==null || days.scale()>0 || days.intValue()<=0 || days.compareTo(new BigDecimal("36500"))>0
                    || lessons==null || lessons.scale()>0 || lessons.intValue()<=0) throw new RRException("周期天数和达标课时必须为正整数");
            BigDecimal percent=row.getBigDecimal("amountPercent"), rate=row.getBigDecimal("commissionRate"), fee=row.getBigDecimal("belowStandardLessonFee");
            if(percent==null || percent.compareTo(BigDecimal.ZERO)<=0 || percent.compareTo(new BigDecimal("100"))>0
                    || percent.scale()>4 || !validRate(rate) || fee==null || fee.compareTo(BigDecimal.ZERO)<0 || fee.scale()>2
                    || fee.compareTo(new BigDecimal("99999999.99"))>0) throw new RRException("周期金额占比、提成比例或未达标单节金额不正确");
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
