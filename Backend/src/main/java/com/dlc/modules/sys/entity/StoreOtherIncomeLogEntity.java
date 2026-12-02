package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 门店自定义收支修改与删除审计日志实体（对应表 store_other_income_log）。
 */
public class StoreOtherIncomeLogEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long incomeId;
    private Integer recordType;
    private Long storeAddrId;
    private String actionType;
    private BigDecimal beforeAmount;
    private BigDecimal afterAmount;
    private String beforePayMethod;
    private String afterPayMethod;
    private String beforeItemName;
    private String afterItemName;
    private String beforeIncomeTime;
    private String afterIncomeTime;
    private String beforeRemark;
    private String afterRemark;
    private String beforeVoucherUrls;
    private String afterVoucherUrls;
    private String changeSummary;
    private Long operatorId;
    private String operatorName;
    private String createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getIncomeId() { return incomeId; }
    public void setIncomeId(Long incomeId) { this.incomeId = incomeId; }

    public Integer getRecordType() { return recordType; }
    public void setRecordType(Integer recordType) { this.recordType = recordType; }

    public Long getStoreAddrId() { return storeAddrId; }
    public void setStoreAddrId(Long storeAddrId) { this.storeAddrId = storeAddrId; }

    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }

    public BigDecimal getBeforeAmount() { return beforeAmount; }
    public void setBeforeAmount(BigDecimal beforeAmount) { this.beforeAmount = beforeAmount; }

    public BigDecimal getAfterAmount() { return afterAmount; }
    public void setAfterAmount(BigDecimal afterAmount) { this.afterAmount = afterAmount; }

    public String getBeforePayMethod() { return beforePayMethod; }
    public void setBeforePayMethod(String beforePayMethod) { this.beforePayMethod = beforePayMethod; }

    public String getAfterPayMethod() { return afterPayMethod; }
    public void setAfterPayMethod(String afterPayMethod) { this.afterPayMethod = afterPayMethod; }

    public String getBeforeItemName() { return beforeItemName; }
    public void setBeforeItemName(String beforeItemName) { this.beforeItemName = beforeItemName; }

    public String getAfterItemName() { return afterItemName; }
    public void setAfterItemName(String afterItemName) { this.afterItemName = afterItemName; }

    public String getBeforeIncomeTime() { return beforeIncomeTime; }
    public void setBeforeIncomeTime(String beforeIncomeTime) { this.beforeIncomeTime = beforeIncomeTime; }

    public String getAfterIncomeTime() { return afterIncomeTime; }
    public void setAfterIncomeTime(String afterIncomeTime) { this.afterIncomeTime = afterIncomeTime; }

    public String getBeforeRemark() { return beforeRemark; }
    public void setBeforeRemark(String beforeRemark) { this.beforeRemark = beforeRemark; }

    public String getAfterRemark() { return afterRemark; }
    public void setAfterRemark(String afterRemark) { this.afterRemark = afterRemark; }

    public String getBeforeVoucherUrls() { return beforeVoucherUrls; }
    public void setBeforeVoucherUrls(String beforeVoucherUrls) { this.beforeVoucherUrls = beforeVoucherUrls; }

    public String getAfterVoucherUrls() { return afterVoucherUrls; }
    public void setAfterVoucherUrls(String afterVoucherUrls) { this.afterVoucherUrls = afterVoucherUrls; }

    public String getChangeSummary() { return changeSummary; }
    public void setChangeSummary(String changeSummary) { this.changeSummary = changeSummary; }

    public Long getOperatorId() { return operatorId; }
    public void setOperatorId(Long operatorId) { this.operatorId = operatorId; }

    public String getOperatorName() { return operatorName; }
    public void setOperatorName(String operatorName) { this.operatorName = operatorName; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
