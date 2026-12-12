package com.dlc.modules.sys.vo;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 私教收入报表 · 订单收款明细 VO。
 * 新字段用于销售收款明细；原消课字段保留，避免旧调用方反序列化失败。
 *
 * @author claude
 */
public class PrivateReportDetailVo implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 购买时间 */
    private String purchaseDate;
    /** 订单创建时间 */
    private String createdAt;
    /** 会员类型：普通会员/权益会员 */
    private String memberType;
    /** 订单状态 */
    private Integer orderStatus;
    /** 支付方式 */
    private Integer payMethod;
    /** 商品原价 */
    private BigDecimal originalAmount;
    /** 优惠合计 */
    private BigDecimal discountAmount;
    /** 实收金额 */
    private BigDecimal paidAmount;
    /** 结算金额 */
    private BigDecimal settlementAmount;
    /** 退款登记 */
    private BigDecimal refundAmount;
    /** 净收入 */
    private BigDecimal netAmount;

    /** 完成日期 DATE(finish_at) */
    private String finishDate;
    /** 门店名 */
    private String storeName;
    /** 教练姓名 */
    private String coachName;
    /** 课程名（订单商品名快照） */
    private String productName;
    /** 用户信息（会员姓名，空则手机号） */
    private String memberInfo;
    /** 订单号 */
    private String orderNo;
    /** 订单总课时 */
    private Integer totalLessons;
    /** 本次完成课时 */
    private Integer finishLessons;
    /** 单次收入 */
    private BigDecimal unitIncome;
    /** 单次成本 */
    private BigDecimal unitCost;
    /** 单次毛利 */
    private BigDecimal unitGross;

    public String getPurchaseDate() { return purchaseDate; }
    public void setPurchaseDate(String purchaseDate) { this.purchaseDate = purchaseDate; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getMemberType() { return memberType; }
    public void setMemberType(String memberType) { this.memberType = memberType; }

    public Integer getOrderStatus() { return orderStatus; }
    public void setOrderStatus(Integer orderStatus) { this.orderStatus = orderStatus; }

    public Integer getPayMethod() { return payMethod; }
    public void setPayMethod(Integer payMethod) { this.payMethod = payMethod; }

    public BigDecimal getOriginalAmount() { return originalAmount; }
    public void setOriginalAmount(BigDecimal originalAmount) { this.originalAmount = originalAmount; }

    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }

    public BigDecimal getPaidAmount() { return paidAmount; }
    public void setPaidAmount(BigDecimal paidAmount) { this.paidAmount = paidAmount; }

    public BigDecimal getSettlementAmount() { return settlementAmount; }
    public void setSettlementAmount(BigDecimal settlementAmount) { this.settlementAmount = settlementAmount; }

    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }

    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal netAmount) { this.netAmount = netAmount; }

    public String getFinishDate() { return finishDate; }
    public void setFinishDate(String finishDate) { this.finishDate = finishDate; }

    public String getStoreName() { return storeName; }
    public void setStoreName(String storeName) { this.storeName = storeName; }

    public String getCoachName() { return coachName; }
    public void setCoachName(String coachName) { this.coachName = coachName; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getMemberInfo() { return memberInfo; }
    public void setMemberInfo(String memberInfo) { this.memberInfo = memberInfo; }

    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }

    public Integer getTotalLessons() { return totalLessons; }
    public void setTotalLessons(Integer totalLessons) { this.totalLessons = totalLessons; }

    public Integer getFinishLessons() { return finishLessons; }
    public void setFinishLessons(Integer finishLessons) { this.finishLessons = finishLessons; }

    public BigDecimal getUnitIncome() { return unitIncome; }
    public void setUnitIncome(BigDecimal unitIncome) { this.unitIncome = unitIncome; }

    public BigDecimal getUnitCost() { return unitCost; }
    public void setUnitCost(BigDecimal unitCost) { this.unitCost = unitCost; }

    public BigDecimal getUnitGross() { return unitGross; }
    public void setUnitGross(BigDecimal unitGross) { this.unitGross = unitGross; }
}
