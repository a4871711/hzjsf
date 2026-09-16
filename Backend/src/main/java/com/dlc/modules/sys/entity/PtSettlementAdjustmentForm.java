package com.dlc.modules.sys.entity;

import java.math.BigDecimal;

/** 保留理论金额，仅调整实际应付；原金额用于拒绝旧页面覆盖新修改。 */
public class PtSettlementAdjustmentForm {
    private Long id;
    private BigDecimal actualAmount;
    private BigDecimal expectedActualAmount;
    private String remark;

    public Long getId() { return id; }
    public void setId(Long value) { id = value; }
    public BigDecimal getActualAmount() { return actualAmount; }
    public void setActualAmount(BigDecimal value) { actualAmount = value; }
    public BigDecimal getExpectedActualAmount() { return expectedActualAmount; }
    public void setExpectedActualAmount(BigDecimal value) { expectedActualAmount = value; }
    public String getRemark() { return remark; }
    public void setRemark(String value) { remark = value; }
}
