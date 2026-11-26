package com.dlc.modules.sys.entity;

/** 后台认证状态操作，不接受客户端修改认证期限。 */
public class StudentCertificationStatusForm {
    private Long id;
    private String action;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
}
