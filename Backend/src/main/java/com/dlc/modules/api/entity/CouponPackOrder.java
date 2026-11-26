package com.dlc.modules.api.entity;

import java.math.BigDecimal;
import java.util.List;

/** 券包订单保存下单时的售价和发券内容，避免后台改价影响待支付订单。 */
public class CouponPackOrder {
    private Long id;
    private Long packId;
    private List<CouponPackItem> items;
    public Long getPackId() { return packId; }
    public void setPackId(Long packId) { this.packId = packId; }
    public List<CouponPackItem> getItems() { return items; }
    public void setItems(List<CouponPackItem> items) { this.items = items; }
    private String orderNo;
    private Long memberId;
    private Long purchaseStoreAddrId;
    private String purchaseStoreName;
    private Long couponId;
    private String couponName;
    private Integer couponType;
    private Integer validDays;
    private Integer packQuantity;
    private BigDecimal payableAmount;
    private Integer orderStatus;
    private String transactionId;
    private String paidTime;
    private String createTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }
    public Long getMemberId() { return memberId; }
    public void setMemberId(Long memberId) { this.memberId = memberId; }
    public Long getPurchaseStoreAddrId() { return purchaseStoreAddrId; }
    public void setPurchaseStoreAddrId(Long purchaseStoreAddrId) { this.purchaseStoreAddrId = purchaseStoreAddrId; }
    public String getPurchaseStoreName() { return purchaseStoreName; }
    public void setPurchaseStoreName(String purchaseStoreName) { this.purchaseStoreName = purchaseStoreName; }
    public Long getCouponId() { return couponId; }
    public void setCouponId(Long couponId) { this.couponId = couponId; }
    public String getCouponName() { return couponName; }
    public void setCouponName(String couponName) { this.couponName = couponName; }
    public Integer getCouponType() { return couponType; }
    public void setCouponType(Integer couponType) { this.couponType = couponType; }
    public Integer getValidDays() { return validDays; }
    public void setValidDays(Integer validDays) { this.validDays = validDays; }
    public Integer getPackQuantity() { return packQuantity; }
    public void setPackQuantity(Integer packQuantity) { this.packQuantity = packQuantity; }
    public BigDecimal getPayableAmount() { return payableAmount; }
    public void setPayableAmount(BigDecimal payableAmount) { this.payableAmount = payableAmount; }
    public Integer getOrderStatus() { return orderStatus; }
    public void setOrderStatus(Integer orderStatus) { this.orderStatus = orderStatus; }
    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
    public String getPaidTime() { return paidTime; }
    public void setPaidTime(String paidTime) { this.paidTime = paidTime; }
    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }
}
