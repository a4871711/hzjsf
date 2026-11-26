package com.dlc.modules.api.entity;


public class CouponPackItem extends MkCouponEntity {
    /** mk保留旧营销券；sys为优惠券管理中的原有券，不能按相同ID混用。 */
    private String couponSource;
    public String getCouponSource() { return couponSource; }
    public void setCouponSource(String value) { this.couponSource = value; }
    private String legacySnapshot;
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getLegacySnapshot() { return legacySnapshot; }
    public void setLegacySnapshot(String value) { this.legacySnapshot = value; }
    private Long packId;
    private Long orderId;
    private Long couponId;
    private Integer quantity;
    public Long getPackId() { return packId; }
    public void setPackId(Long packId) { this.packId = packId; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public Long getCouponId() { return couponId; }
    public void setCouponId(Long couponId) { this.couponId = couponId; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
}
