package com.dlc.modules.sys.vo;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 私教收入报表汇总 VO。
 * 销售字段按订单购买时间统计；消课字段按预约完成时间统计，两者不混用。
 *
 * @author claude
 */
public class PrivateReportSummaryVo implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 有效销售订单数（不含赠送单） */
    private Long salesOrderCount;
    /** 已退款订单数（状态为已退款或存在退款登记金额的订单） */
    private Long refundOrderCount;
    /** 产生销售收款的购买门店数 */
    private Long storeCount;
    /** 实收总额（退款前的累计收款） */
    private BigDecimal paidAmount;
    /** 累计退款登记 */
    private BigDecimal refundAmount;
    /** 净收入 = 实收总额 - 退款登记 */
    private BigDecimal netAmount;

    /** 核销课时（本次完成课时合计） */
    private Long totalLessons;
    /** 收入金额（净实收按行折算后 SUM） */
    private BigDecimal income;
    /** 已确定的提成成本；未确定行由costUnknownCount单独标记，不据其计算完整毛利 */
    private BigDecimal cost;
    /** 成本尚未确定的完成预约数量；大于0时毛利及毛利率为NULL。 */
    private Long costUnknownCount;
    /** 毛利 = income - cost */
    private BigDecimal grossProfit;
    /** 毛利率(%) = grossProfit/income*100，income=0 显示 0 */
    private BigDecimal grossRate;

    public Long getSalesOrderCount() { return salesOrderCount; }
    public void setSalesOrderCount(Long salesOrderCount) { this.salesOrderCount = salesOrderCount; }

    /** 获取已退款订单数 */
    public Long getRefundOrderCount() { return refundOrderCount; }
    /** 设置已退款订单数 */
    public void setRefundOrderCount(Long refundOrderCount) { this.refundOrderCount = refundOrderCount; }

    public Long getStoreCount() { return storeCount; }
    public void setStoreCount(Long storeCount) { this.storeCount = storeCount; }

    public BigDecimal getPaidAmount() { return paidAmount; }
    public void setPaidAmount(BigDecimal paidAmount) { this.paidAmount = paidAmount; }

    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }

    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal netAmount) { this.netAmount = netAmount; }

    public Long getTotalLessons() { return totalLessons; }
    public void setTotalLessons(Long totalLessons) { this.totalLessons = totalLessons; }

    public BigDecimal getIncome() { return income; }
    public void setIncome(BigDecimal income) { this.income = income; }

    public BigDecimal getCost() { return cost; }
    public void setCost(BigDecimal cost) { this.cost = cost; }

    public Long getCostUnknownCount() { return costUnknownCount; }
    public void setCostUnknownCount(Long costUnknownCount) { this.costUnknownCount = costUnknownCount; }

    public BigDecimal getGrossProfit() { return grossProfit; }
    public void setGrossProfit(BigDecimal grossProfit) { this.grossProfit = grossProfit; }

    public BigDecimal getGrossRate() { return grossRate; }
    public void setGrossRate(BigDecimal grossRate) { this.grossRate = grossRate; }
}
