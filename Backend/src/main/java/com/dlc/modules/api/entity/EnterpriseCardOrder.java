package com.dlc.modules.api.entity;

/** 企业团购订单：创建尚不发放生效会员资格，首次转赠后锁定天数和门店。 */
public class EnterpriseCardOrder {
    private Long id;
    private String orderNo;
    private String requestNo;
    private Long ownerId;
    private Long fitCardId;
    private String cardName;
    private Integer cardType;
    public Integer getCardType() { return cardType; }
    public void setCardType(Integer cardType) { this.cardType = cardType; }
    private Integer days;
    private Integer quantity;
    private String storeAddrIds;
    private String remark;
    private Long createdBy;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }
    public String getRequestNo() { return requestNo; }
    public void setRequestNo(String requestNo) { this.requestNo = requestNo; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public Long getFitCardId() { return fitCardId; }
    public void setFitCardId(Long fitCardId) { this.fitCardId = fitCardId; }
    public String getCardName() { return cardName; }
    public void setCardName(String cardName) { this.cardName = cardName; }
    public Integer getDays() { return days; }
    public void setDays(Integer days) { this.days = days; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
    public String getStoreAddrIds() { return storeAddrIds; }
    public void setStoreAddrIds(String storeAddrIds) { this.storeAddrIds = storeAddrIds; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
}
