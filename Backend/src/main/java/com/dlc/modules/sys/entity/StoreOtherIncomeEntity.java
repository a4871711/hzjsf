package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 门店自定义其他收入 / 自定义退费实体（对应表 store_other_income）。
 */
public class StoreOtherIncomeEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 记录类型：1 = 其他收入(+) */
    public static final int TYPE_INCOME = 1;
    /** 记录类型：2 = 自定义退费(-) */
    public static final int TYPE_REFUND = 2;

    private Long id;
    private Integer recordType;
    private Long storeAddrId;
    private String storeName;
    private BigDecimal amount;
    private String payMethod;
    private String itemName;
    private String incomeTime;
    private String remark;
    private String voucherUrls;
    private Integer editCount;
    private Long operatorId;
    private String operatorName;
    private Long updatedBy;
    private String updatedByName;
    private Integer deleted;
    private String createdAt;
    private String updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Integer getRecordType() { return recordType; }
    public void setRecordType(Integer recordType) { this.recordType = recordType; }

    public Long getStoreAddrId() { return storeAddrId; }
    public void setStoreAddrId(Long storeAddrId) { this.storeAddrId = storeAddrId; }

    public String getStoreName() { return storeName; }
    public void setStoreName(String storeName) { this.storeName = storeName; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getPayMethod() { return payMethod; }
    public void setPayMethod(String payMethod) { this.payMethod = payMethod; }

    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }

    public String getIncomeTime() { return incomeTime; }
    public void setIncomeTime(String incomeTime) { this.incomeTime = incomeTime; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public String getVoucherUrls() { return voucherUrls; }
    public void setVoucherUrls(String voucherUrls) { this.voucherUrls = voucherUrls; }

    public Integer getEditCount() { return editCount; }
    public void setEditCount(Integer editCount) { this.editCount = editCount; }

    public Long getOperatorId() { return operatorId; }
    public void setOperatorId(Long operatorId) { this.operatorId = operatorId; }

    public String getOperatorName() { return operatorName; }
    public void setOperatorName(String operatorName) { this.operatorName = operatorName; }

    public Long getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }

    public String getUpdatedByName() { return updatedByName; }
    public void setUpdatedByName(String updatedByName) { this.updatedByName = updatedByName; }

    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
