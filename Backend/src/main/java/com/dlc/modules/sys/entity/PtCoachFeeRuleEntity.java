package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * 教练课时费/分成规则表 pt_coach_fee_rule（扩展版，全系统唯一建表口径）
 *
 * @author claude
 */
public class PtCoachFeeRuleEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long coachId;
    /** 商品类型ID，0=不限 */
    private Long productTypeId;
    /** 适用门店ID，0=全部门店 */
    private Long storeId;
    private String ruleName;
    /** 提成方式：1课时提成 2销售提成 3包月课时提成 4特殊节次套餐课时提成 */
    private Integer ruleType;
    /** 历史固定课时费兼容字段；新规则统一写0 */
    private BigDecimal lessonFee;
    /** 提成比例%，ruleType=1/2/3必填，ruleType=4写0 */
    private BigDecimal commissionRate;
    /** 包月课达到比例提成所需的订单累计有效课时 */
    private Integer standardLessonCount;
    /** 包月课未达到标准时，每节有效课的固定提成 */
    private BigDecimal belowStandardLessonFee;
    /** 特殊节次套餐阶梯周期配置JSON（ruleType=4使用） */
    private String specialCycleConfig;
    /** 生效时间，NULL=立即生效 */
    private Date effectiveTime;
    /** 状态：1启用 0停用 */
    private Integer status;
    private Long createdBy;
    private Date createdAt;
    private Long updatedBy;
    private Date updatedAt;

    /** 非持久字段：整组编辑、启停、删除时对应的数据库明细ID */
    private List<Long> ids;
    /** 非持久字段：保存时按教练×门店×商品类型笛卡尔展开 */
    private List<Long> coachIds;
    /** 非持久字段：保存时按教练×门店×商品类型笛卡尔展开 */
    private List<Long> storeIds;
    /** 非持久字段：保存时按教练×门店×商品类型笛卡尔展开 */
    private List<Long> productTypeIds;
    /** 非持久字段：合并列表中的数据库明细ID，逗号分隔 */
    private String idCsv;
    /** 非持久字段：合并列表中的教练ID，逗号分隔 */
    private String coachIdCsv;
    /** 非持久字段：合并列表中的门店ID，逗号分隔 */
    private String storeIdCsv;
    /** 非持久字段：合并列表中的商品类型ID，逗号分隔 */
    private String productTypeIdCsv;
    /** 非持久字段：合并列表展示用教练名 */
    private String coachNameCsv;
    /** 非持久字段：合并列表展示用门店名 */
    private String storeNameCsv;
    /** 非持久字段：合并列表展示用商品类型名 */
    private String productTypeNameCsv;
    /** 非持久字段：列表展示用教练名 */
    private String coachName;
    /** 非持久字段：列表展示用门店名 */
    private String storeName;
    /** 非持久字段：列表展示用商品类型名 */
    private String productTypeName;
    /** 非持久字段：同一作用域内已启用的另一种提成方式数量 */
    private Integer conflictCount;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCoachId() { return coachId; }
    public void setCoachId(Long coachId) { this.coachId = coachId; }

    public Long getProductTypeId() { return productTypeId; }
    public void setProductTypeId(Long productTypeId) { this.productTypeId = productTypeId; }

    public Long getStoreId() { return storeId; }
    public void setStoreId(Long storeId) { this.storeId = storeId; }

    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }

    public Integer getRuleType() { return ruleType; }
    public void setRuleType(Integer ruleType) { this.ruleType = ruleType; }

    public BigDecimal getLessonFee() { return lessonFee; }
    public void setLessonFee(BigDecimal lessonFee) { this.lessonFee = lessonFee; }

    public BigDecimal getCommissionRate() { return commissionRate; }
    public void setCommissionRate(BigDecimal commissionRate) { this.commissionRate = commissionRate; }

    public Integer getStandardLessonCount() { return standardLessonCount; }
    public void setStandardLessonCount(Integer standardLessonCount) { this.standardLessonCount = standardLessonCount; }

    public BigDecimal getBelowStandardLessonFee() { return belowStandardLessonFee; }
    public void setBelowStandardLessonFee(BigDecimal belowStandardLessonFee) { this.belowStandardLessonFee = belowStandardLessonFee; }

    public String getSpecialCycleConfig() { return specialCycleConfig; }
    public void setSpecialCycleConfig(String specialCycleConfig) { this.specialCycleConfig = specialCycleConfig; }

    public Date getEffectiveTime() { return effectiveTime; }
    public void setEffectiveTime(Date effectiveTime) { this.effectiveTime = effectiveTime; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }

    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }

    public Long getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }

    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }

    public List<Long> getIds() { return ids; }
    public void setIds(List<Long> ids) { this.ids = ids; }

    public List<Long> getCoachIds() { return coachIds; }
    public void setCoachIds(List<Long> coachIds) { this.coachIds = coachIds; }

    public List<Long> getStoreIds() { return storeIds; }
    public void setStoreIds(List<Long> storeIds) { this.storeIds = storeIds; }

    public List<Long> getProductTypeIds() { return productTypeIds; }
    public void setProductTypeIds(List<Long> productTypeIds) { this.productTypeIds = productTypeIds; }

    public String getIdCsv() { return idCsv; }
    public void setIdCsv(String idCsv) { this.idCsv = idCsv; }

    public String getCoachIdCsv() { return coachIdCsv; }
    public void setCoachIdCsv(String coachIdCsv) { this.coachIdCsv = coachIdCsv; }

    public String getStoreIdCsv() { return storeIdCsv; }
    public void setStoreIdCsv(String storeIdCsv) { this.storeIdCsv = storeIdCsv; }

    public String getProductTypeIdCsv() { return productTypeIdCsv; }
    public void setProductTypeIdCsv(String productTypeIdCsv) { this.productTypeIdCsv = productTypeIdCsv; }

    public String getCoachNameCsv() { return coachNameCsv; }
    public void setCoachNameCsv(String coachNameCsv) { this.coachNameCsv = coachNameCsv; }

    public String getStoreNameCsv() { return storeNameCsv; }
    public void setStoreNameCsv(String storeNameCsv) { this.storeNameCsv = storeNameCsv; }

    public String getProductTypeNameCsv() { return productTypeNameCsv; }
    public void setProductTypeNameCsv(String productTypeNameCsv) { this.productTypeNameCsv = productTypeNameCsv; }

    public String getCoachName() { return coachName; }
    public void setCoachName(String coachName) { this.coachName = coachName; }

    public String getStoreName() { return storeName; }
    public void setStoreName(String storeName) { this.storeName = storeName; }

    public String getProductTypeName() { return productTypeName; }
    public void setProductTypeName(String productTypeName) { this.productTypeName = productTypeName; }

    public Integer getConflictCount() { return conflictCount; }
    public void setConflictCount(Integer conflictCount) { this.conflictCount = conflictCount; }
}
