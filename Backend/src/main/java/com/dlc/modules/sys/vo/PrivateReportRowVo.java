package com.dlc.modules.sys.vo;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 私教收入报表 · 分组行 VO（门店销售/教练消课/课程消课通用）。
 * groupName 按分组维度落值：门店报表=门店名，教练报表=教练姓名，课程报表=课程名。
 * coachStoreName 仅教练报表用（教练所属门店，可空）。
 *
 * @author claude
 */
public class PrivateReportRowVo implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 分组名称：门店名/教练姓名/课程名 */
    private String groupName;
    /** 购买门店 ID（仅门店销售报表填充） */
    private Long storeId;
    /** 销售订单数（仅门店销售报表填充） */
    private Long orderCount;
    /** 实收总额（仅门店销售报表填充） */
    private BigDecimal paidAmount;
    /** 退款登记（仅门店销售报表填充） */
    private BigDecimal refundAmount;
    /** 净收入（仅门店销售报表填充） */
    private BigDecimal netAmount;
    /** 教练所属门店（仅教练报表填充） */
    private String coachStoreName;
    /** 完成课时（本次完成课时合计） */
    private Long finishLessons;
    /** 收入 */
    private BigDecimal income;
    /** 成本 */
    private BigDecimal cost;
    /** 成本尚未确定的完成预约数量；大于0时毛利及毛利率为NULL。 */
    private Long costUnknownCount;
    /** 毛利 = income - cost */
    private BigDecimal grossProfit;
    /** 毛利率(%)，income=0 显示 0 */
    private BigDecimal grossRate;

    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }

    public Long getStoreId() { return storeId; }
    public void setStoreId(Long storeId) { this.storeId = storeId; }

    public Long getOrderCount() { return orderCount; }
    public void setOrderCount(Long orderCount) { this.orderCount = orderCount; }

    public BigDecimal getPaidAmount() { return paidAmount; }
    public void setPaidAmount(BigDecimal paidAmount) { this.paidAmount = paidAmount; }

    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }

    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal netAmount) { this.netAmount = netAmount; }

    public String getCoachStoreName() { return coachStoreName; }
    public void setCoachStoreName(String coachStoreName) { this.coachStoreName = coachStoreName; }

    public Long getFinishLessons() { return finishLessons; }
    public void setFinishLessons(Long finishLessons) { this.finishLessons = finishLessons; }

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
