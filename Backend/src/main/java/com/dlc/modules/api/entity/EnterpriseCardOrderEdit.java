package com.dlc.modules.api.entity;

/** 编辑只接受可修改字段；原值用于拒绝覆盖其他管理员已经保存的修改。 */
public class EnterpriseCardOrderEdit {
    private Long id;
    private Long ownerId;
    private Integer days;
    private String storeAddrIds;
    private String remark;
    private EnterpriseCardOrder expected;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public Integer getDays() { return days; }
    public void setDays(Integer days) { this.days = days; }
    public String getStoreAddrIds() { return storeAddrIds; }
    public void setStoreAddrIds(String storeAddrIds) { this.storeAddrIds = storeAddrIds; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public EnterpriseCardOrder getExpected() { return expected; }
    public void setExpected(EnterpriseCardOrder expected) { this.expected = expected; }
}
