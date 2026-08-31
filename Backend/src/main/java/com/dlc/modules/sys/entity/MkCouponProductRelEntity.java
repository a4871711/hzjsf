package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 优惠券指定商品关联表 mk_coupon_product_rel。
 * biz_type=1 时 product_id → pt_product.id；biz_type=2 时 product_id → fit_card.fitCardId。
 *
 * @author claude
 */
public class MkCouponProductRelEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long couponId;
    /** 商品业务类型：1私教商品 2会员卡 */
    private Integer bizType;
    private Long productId;
    private Date createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCouponId() { return couponId; }
    public void setCouponId(Long couponId) { this.couponId = couponId; }

    public Integer getBizType() { return bizType; }
    public void setBizType(Integer bizType) { this.bizType = bizType; }

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }

    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
}
