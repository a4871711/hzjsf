package com.dlc.modules.api.entity;


import java.math.BigDecimal;
import com.alibaba.fastjson.annotation.JSONField;

public class InviteTier {
    private BigDecimal discountAmount;
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }
    private BigDecimal discountRate;
    public BigDecimal getDiscountRate() { return discountRate; }
    public void setDiscountRate(BigDecimal discountRate) { this.discountRate = discountRate; }
    private BigDecimal useThresholdAmount;
    public BigDecimal getUseThresholdAmount() { return useThresholdAmount; }
    public void setUseThresholdAmount(BigDecimal useThresholdAmount) { this.useThresholdAmount = useThresholdAmount; }

    private Long id;
    private Long activityId;
    private Integer thresholdCount;
    private Integer rewardDays;
    private Long couponId;
    private String couponSource;
    @JSONField(serialize = false, deserialize = false)
    private String legacySnapshot;
    private Integer couponQuantity;
    private String couponName;
    private Integer couponType;
    private Integer validDays;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getActivityId() { return activityId; }
    public void setActivityId(Long activityId) { this.activityId = activityId; }
    public Integer getThresholdCount() { return thresholdCount; }
    public void setThresholdCount(Integer thresholdCount) { this.thresholdCount = thresholdCount; }
    public Integer getRewardDays() { return rewardDays; }
    public void setRewardDays(Integer rewardDays) { this.rewardDays = rewardDays; }
    public Long getCouponId() { return couponId; }
    public void setCouponId(Long couponId) { this.couponId = couponId; }
    public String getCouponSource() { return couponSource; }
    public void setCouponSource(String couponSource) { this.couponSource = couponSource; }
    public String getLegacySnapshot() { return legacySnapshot; }
    public void setLegacySnapshot(String legacySnapshot) { this.legacySnapshot = legacySnapshot; }
    public Integer getCouponQuantity() { return couponQuantity; }
    public void setCouponQuantity(Integer couponQuantity) { this.couponQuantity = couponQuantity; }
    public String getCouponName() { return couponName; }
    public void setCouponName(String couponName) { this.couponName = couponName; }
    public Integer getCouponType() { return couponType; }
    public void setCouponType(Integer couponType) { this.couponType = couponType; }
    public Integer getValidDays() { return validDays; }
    public void setValidDays(Integer validDays) { this.validDays = validDays; }
}
