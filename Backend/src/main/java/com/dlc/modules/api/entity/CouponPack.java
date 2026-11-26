package com.dlc.modules.api.entity;

import java.math.BigDecimal;
import java.util.List;

public class CouponPack {
    /** mk保留旧营销券；sys为优惠券管理中的原有券，不能按相同ID混用。 */
    private String couponSource;
    public String getCouponSource() { return couponSource; }
    public void setCouponSource(String value) { this.couponSource = value; }
    private Long id;
    private String couponName;
    private BigDecimal salePrice;
    private BigDecimal originalPrice;
    private Integer status;
    private Integer packQuantity;
    private List<CouponPackItem> items;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCouponName() { return couponName; }
    public void setCouponName(String couponName) { this.couponName = couponName; }
    public BigDecimal getSalePrice() { return salePrice; }
    public void setSalePrice(BigDecimal salePrice) { this.salePrice = salePrice; }
    public BigDecimal getOriginalPrice() { return originalPrice; }
    public void setOriginalPrice(BigDecimal originalPrice) { this.originalPrice = originalPrice; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Integer getPackQuantity() { return packQuantity; }
    public void setPackQuantity(Integer packQuantity) { this.packQuantity = packQuantity; }
    public List<CouponPackItem> getItems() { return items; }
    public void setItems(List<CouponPackItem> items) { this.items = items; }
}
