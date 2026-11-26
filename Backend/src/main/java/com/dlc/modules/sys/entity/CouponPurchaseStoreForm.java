package com.dlc.modules.sys.entity;

public class CouponPurchaseStoreForm {
    private Long id;
    private Long storeAddrId;
    private Long expectedStoreAddrId;
    private String reason;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getStoreAddrId() { return storeAddrId; }
    public void setStoreAddrId(Long storeAddrId) { this.storeAddrId = storeAddrId; }
    public Long getExpectedStoreAddrId() { return expectedStoreAddrId; }
    public void setExpectedStoreAddrId(Long expectedStoreAddrId) { this.expectedStoreAddrId = expectedStoreAddrId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
