package com.dlc.modules.sys.entity;

/** 客户端仅提交目标与服务端预览指纹，不能指定到账金额。 */
public class PtSettlementRepairForm {
    private Integer targetType;
    private Long id;
    private String planHash;
    public Integer getTargetType(){return targetType;}
    public void setTargetType(Integer value){targetType=value;}
    public Long getId(){return id;}
    public void setId(Long value){id=value;}
    public String getPlanHash(){return planHash;}
    public void setPlanHash(String value){planHash=value;}
}
