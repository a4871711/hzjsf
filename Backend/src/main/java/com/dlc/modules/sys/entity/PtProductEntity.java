package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 私教商品主表 pt_product。
 * 表单一次性提交主表 + 适用门店/指定教练 + 分期规则 + 附赠团课权益，故非持久字段直接
 * 挂在本实体（与 PtCoachEntity.storeIds 同一约定），不另建 VO。
 *
 * @author claude
 */
public class PtProductEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    /** 商品编号 SJ+yyyyMMddHHmmss+随机 */
    private String productNo;
    private String productName;
    private String productSubtitle;
    private Long productTypeId;
    /** 服务类型：1一对一 2一对多 */
    private Integer serviceType;
    /** 商品分类ID，关联 pt_product_category；可空表示未分类 */
    private Long categoryId;
    private String categoryName;
    private String coverUrl;
    private String productIntro;
    private String productDetail;
    private String targetDesc;
    private BigDecimal originalPrice;
    private BigDecimal salePrice;
    private BigDecimal memberPrice;
    private BigDecimal newUserPrice;
    private Integer lessonCount;
    /** 手机端是否显示课时数量：0否 1是 */
    private Integer lessonCountVisible;
    private Integer durationMinutes;
    /** 有效期天数；长期=-1 */
    private Integer validityDays;
    /** 退款方式：1支持 2不支持 3人工审核 */
    private Integer refundType;
    private String refundRule;
    /** 可见人群 JSON 字符串，例如 ["member","new_user","student"] */
    private String visibleGroups;
    /** 表单显式开关；null表示旧调用未提交，保留原配置。 */
    private Integer purchaseLimitEnabled;
    public Integer getPurchaseLimitEnabled() { return purchaseLimitEnabled; }
    public void setPurchaseLimitEnabled(Integer value) { purchaseLimitEnabled = value; }
    private Integer monthlyPurchaseLimit;
    public Integer getMonthlyPurchaseLimit() { return monthlyPurchaseLimit; }
    public void setMonthlyPurchaseLimit(Integer value) { monthlyPurchaseLimit = value; }
    private Integer purchaseLimit;
    /** 可售库存，NULL=不限量 */
    private Integer saleStock;
    private Integer soldCount;
    private Integer bookingGapMinutes;
    private Integer bookingCapacity;
    /** 每个固定预约周期的天数；历史商品默认为 1 天 */
    private Integer lessonLimitPeriodDays;
    /** 每个固定预约周期最多可预约课时数；字段名保留 daily 以兼容旧接口 */
    private Integer dailyLessonLimit;
    /** 每自然日最多预约课时数，独立于固定周期总上限。 */
    private Integer maxLessonsPerDay;
    private Integer latestBookingHours;
    private Integer latestFreeCancelHours;
    /** 爽约是否扣课：0否 1是 */
    private Integer noShowDeduct;
    /** 预约是否需教练确认：0否 1是 */
    private Integer coachConfirmRequired;
    /** 上架状态：0未上架 1已上架 */
    private Integer listingStatus;
    private Date listingAt;
    private Date unlistingAt;
    private Integer sortNo;
    private Long createdBy;
    private Date createdAt;
    private Long updatedBy;
    private Date updatedAt;
    private Integer deleted;

    /* ============ 非持久字段：一次性提交/展示用 ============ */
    /** 适用门店ID集合 */
    private List<Long> storeIds;
    /** 指定教练ID集合，空表示不限教练 */
    private List<Long> coachIds;
    /** 展示用：商品类型名称 */
    private String typeName;
    /** 展示/导出用：适用门店名称，多个门店以逗号分隔 */
    private String storeNames;
    /** 展示/导出用：指定教练名称，空表示不限教练 */
    private String coachNames;

    /** 分期规则（pt_installment_rule，1:1，随商品表单提交） */
    private Integer installmentEnabled;
    private BigDecimal installmentDownPaymentAmount;
    private Integer installmentCount;
    private Integer installmentIntervalMonths;
    private Integer installmentOverduePauseBooking;
    /** 新分期配置：每项包含 periodNo、durationDays、amount。 */
    private List<Map<String, Object>> installmentPeriods;

    /** 附赠团课权益规则（pt_product_group_benefit，1:1，随商品表单提交） */
    private Integer groupBenefitEnabled;
    private Integer groupBenefitGiftCount;
    private Integer groupBenefitValidityDays;
    /** 适用范围：1全部团课 2指定团课商品 */
    private Integer groupBenefitScopeType;
    /** 指定团课商品ID集合（scope_type=2 时必填） */
    private List<Long> groupProductIds;
    /** 不同 VIP 权益卡对应的私教商品权益价，随商品表单一次性提交。 */
    private List<PtProductBenefitPriceEntity> benefitPrices;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getProductNo() { return productNo; }
    public void setProductNo(String productNo) { this.productNo = productNo; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getProductSubtitle() { return productSubtitle; }
    public void setProductSubtitle(String productSubtitle) { this.productSubtitle = productSubtitle; }

    public Long getProductTypeId() { return productTypeId; }
    public void setProductTypeId(Long productTypeId) { this.productTypeId = productTypeId; }

    public Integer getServiceType() { return serviceType; }
    public void setServiceType(Integer serviceType) { this.serviceType = serviceType; }

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }

    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }

    public String getProductIntro() { return productIntro; }
    public void setProductIntro(String productIntro) { this.productIntro = productIntro; }

    public String getProductDetail() { return productDetail; }
    public void setProductDetail(String productDetail) { this.productDetail = productDetail; }

    public String getTargetDesc() { return targetDesc; }
    public void setTargetDesc(String targetDesc) { this.targetDesc = targetDesc; }

    public BigDecimal getOriginalPrice() { return originalPrice; }
    public void setOriginalPrice(BigDecimal originalPrice) { this.originalPrice = originalPrice; }

    public BigDecimal getSalePrice() { return salePrice; }
    public void setSalePrice(BigDecimal salePrice) { this.salePrice = salePrice; }

    public BigDecimal getMemberPrice() { return memberPrice; }
    public void setMemberPrice(BigDecimal memberPrice) { this.memberPrice = memberPrice; }

    public BigDecimal getNewUserPrice() { return newUserPrice; }
    public void setNewUserPrice(BigDecimal newUserPrice) { this.newUserPrice = newUserPrice; }

    public Integer getLessonCount() { return lessonCount; }
    public void setLessonCount(Integer lessonCount) { this.lessonCount = lessonCount; }

    public Integer getLessonCountVisible() { return lessonCountVisible; }
    public void setLessonCountVisible(Integer lessonCountVisible) { this.lessonCountVisible = lessonCountVisible; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public Integer getValidityDays() { return validityDays; }
    public void setValidityDays(Integer validityDays) { this.validityDays = validityDays; }

    public Integer getRefundType() { return refundType; }
    public void setRefundType(Integer refundType) { this.refundType = refundType; }

    public String getRefundRule() { return refundRule; }
    public void setRefundRule(String refundRule) { this.refundRule = refundRule; }

    public String getVisibleGroups() { return visibleGroups; }
    public void setVisibleGroups(String visibleGroups) { this.visibleGroups = visibleGroups; }

    public Integer getPurchaseLimit() { return purchaseLimit; }
    public void setPurchaseLimit(Integer purchaseLimit) { this.purchaseLimit = purchaseLimit; }

    public Integer getSaleStock() { return saleStock; }
    public void setSaleStock(Integer saleStock) { this.saleStock = saleStock; }

    public Integer getSoldCount() { return soldCount; }
    public void setSoldCount(Integer soldCount) { this.soldCount = soldCount; }

    public Integer getBookingGapMinutes() { return bookingGapMinutes; }
    public void setBookingGapMinutes(Integer bookingGapMinutes) { this.bookingGapMinutes = bookingGapMinutes; }

    public Integer getBookingCapacity() { return bookingCapacity; }
    public void setBookingCapacity(Integer bookingCapacity) { this.bookingCapacity = bookingCapacity; }

    public Integer getLessonLimitPeriodDays() { return lessonLimitPeriodDays; }
    public void setLessonLimitPeriodDays(Integer lessonLimitPeriodDays) { this.lessonLimitPeriodDays = lessonLimitPeriodDays; }

    public Integer getDailyLessonLimit() { return dailyLessonLimit; }
    public void setDailyLessonLimit(Integer dailyLessonLimit) { this.dailyLessonLimit = dailyLessonLimit; }

    public Integer getMaxLessonsPerDay() { return maxLessonsPerDay; }
    public void setMaxLessonsPerDay(Integer maxLessonsPerDay) { this.maxLessonsPerDay = maxLessonsPerDay; }

    public Integer getLatestBookingHours() { return latestBookingHours; }
    public void setLatestBookingHours(Integer latestBookingHours) { this.latestBookingHours = latestBookingHours; }

    public Integer getLatestFreeCancelHours() { return latestFreeCancelHours; }
    public void setLatestFreeCancelHours(Integer latestFreeCancelHours) { this.latestFreeCancelHours = latestFreeCancelHours; }

    public Integer getNoShowDeduct() { return noShowDeduct; }
    public void setNoShowDeduct(Integer noShowDeduct) { this.noShowDeduct = noShowDeduct; }

    public Integer getCoachConfirmRequired() { return coachConfirmRequired; }
    public void setCoachConfirmRequired(Integer coachConfirmRequired) { this.coachConfirmRequired = coachConfirmRequired; }

    public Integer getListingStatus() { return listingStatus; }
    public void setListingStatus(Integer listingStatus) { this.listingStatus = listingStatus; }

    public Date getListingAt() { return listingAt; }
    public void setListingAt(Date listingAt) { this.listingAt = listingAt; }

    public Date getUnlistingAt() { return unlistingAt; }
    public void setUnlistingAt(Date unlistingAt) { this.unlistingAt = unlistingAt; }

    public Integer getSortNo() { return sortNo; }
    public void setSortNo(Integer sortNo) { this.sortNo = sortNo; }

    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }

    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }

    public Long getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }

    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }

    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }

    public List<Long> getStoreIds() { return storeIds; }
    public void setStoreIds(List<Long> storeIds) { this.storeIds = storeIds; }

    public List<Long> getCoachIds() { return coachIds; }
    public void setCoachIds(List<Long> coachIds) { this.coachIds = coachIds; }

    public String getTypeName() { return typeName; }
    public void setTypeName(String typeName) { this.typeName = typeName; }

    public String getStoreNames() { return storeNames; }
    public void setStoreNames(String storeNames) { this.storeNames = storeNames; }

    public String getCoachNames() { return coachNames; }
    public void setCoachNames(String coachNames) { this.coachNames = coachNames; }

    public Integer getInstallmentEnabled() { return installmentEnabled; }
    public void setInstallmentEnabled(Integer installmentEnabled) { this.installmentEnabled = installmentEnabled; }

    public BigDecimal getInstallmentDownPaymentAmount() { return installmentDownPaymentAmount; }
    public void setInstallmentDownPaymentAmount(BigDecimal installmentDownPaymentAmount) { this.installmentDownPaymentAmount = installmentDownPaymentAmount; }

    public Integer getInstallmentCount() { return installmentCount; }
    public void setInstallmentCount(Integer installmentCount) { this.installmentCount = installmentCount; }

    public Integer getInstallmentIntervalMonths() { return installmentIntervalMonths; }
    public void setInstallmentIntervalMonths(Integer installmentIntervalMonths) { this.installmentIntervalMonths = installmentIntervalMonths; }

    public Integer getInstallmentOverduePauseBooking() { return installmentOverduePauseBooking; }
    public void setInstallmentOverduePauseBooking(Integer installmentOverduePauseBooking) { this.installmentOverduePauseBooking = installmentOverduePauseBooking; }

    public List<Map<String, Object>> getInstallmentPeriods() { return installmentPeriods; }
    public void setInstallmentPeriods(List<Map<String, Object>> installmentPeriods) { this.installmentPeriods = installmentPeriods; }

    public Integer getGroupBenefitEnabled() { return groupBenefitEnabled; }
    public void setGroupBenefitEnabled(Integer groupBenefitEnabled) { this.groupBenefitEnabled = groupBenefitEnabled; }

    public Integer getGroupBenefitGiftCount() { return groupBenefitGiftCount; }
    public void setGroupBenefitGiftCount(Integer groupBenefitGiftCount) { this.groupBenefitGiftCount = groupBenefitGiftCount; }

    public Integer getGroupBenefitValidityDays() { return groupBenefitValidityDays; }
    public void setGroupBenefitValidityDays(Integer groupBenefitValidityDays) { this.groupBenefitValidityDays = groupBenefitValidityDays; }

    public Integer getGroupBenefitScopeType() { return groupBenefitScopeType; }
    public void setGroupBenefitScopeType(Integer groupBenefitScopeType) { this.groupBenefitScopeType = groupBenefitScopeType; }

    public List<Long> getGroupProductIds() { return groupProductIds; }
    public void setGroupProductIds(List<Long> groupProductIds) { this.groupProductIds = groupProductIds; }

    public List<PtProductBenefitPriceEntity> getBenefitPrices() { return benefitPrices; }
    public void setBenefitPrices(List<PtProductBenefitPriceEntity> benefitPrices) { this.benefitPrices = benefitPrices; }
    /** 1按节，2按有效期或多周期 */
    private Integer settlementMode;
    public Integer getSettlementMode() { return settlementMode; }
    public void setSettlementMode(Integer value) { settlementMode=value; }
    /** 购买后快照；空表示单周期包月 */
    private String settlementCycleConfig;
    public String getSettlementCycleConfig() { return settlementCycleConfig; }
    public void setSettlementCycleConfig(String value) { settlementCycleConfig=value; }
    /** 1限次数，2不限次数 */
    private Integer lessonLimitType;
    public Integer getLessonLimitType() { return lessonLimitType; }
    public void setLessonLimitType(Integer value) { lessonLimitType=value; }

}
