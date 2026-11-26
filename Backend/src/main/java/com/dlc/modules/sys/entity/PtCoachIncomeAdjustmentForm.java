package com.dlc.modules.sys.entity;

import java.math.BigDecimal;

/** 教练其它收入登记。退费、违规、请假填正数扣款，其它金额可正可负。 */
public class PtCoachIncomeAdjustmentForm {
    private Long id;
    private Integer expectedVersion;
    public Long getId() { return id; }
    public void setId(Long value) { id = value; }
    public Integer getExpectedVersion() { return expectedVersion; }
    public void setExpectedVersion(Integer value) { expectedVersion = value; }
    private Long storeId;
    public Long getStoreId() { return storeId; }
    public void setStoreId(Long value) { storeId = value; }
    private Long coachId;
    private BigDecimal saleRefund;
    private BigDecimal subsidy;
    private BigDecimal violation;
    private BigDecimal leaveDeduction;
    private BigDecimal otherAmount;
    private String remark;
    private String requestNo;

    public Long getCoachId() { return coachId; }
    public void setCoachId(Long value) { coachId = value; }
    public BigDecimal getSaleRefund() { return saleRefund; }
    public void setSaleRefund(BigDecimal value) { saleRefund = value; }
    public BigDecimal getSubsidy() { return subsidy; }
    public void setSubsidy(BigDecimal value) { subsidy = value; }
    public BigDecimal getViolation() { return violation; }
    public void setViolation(BigDecimal value) { violation = value; }
    public BigDecimal getLeaveDeduction() { return leaveDeduction; }
    public void setLeaveDeduction(BigDecimal value) { leaveDeduction = value; }
    public BigDecimal getOtherAmount() { return otherAmount; }
    public void setOtherAmount(BigDecimal value) { otherAmount = value; }
    public String getRemark() { return remark; }
    public void setRemark(String value) { remark = value; }
    public String getRequestNo() { return requestNo; }
    public void setRequestNo(String value) { requestNo = value; }
}
