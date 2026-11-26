package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 微信小程序登录日志实体
 */
public class WxMiniLoginLogEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 首次登录 */
    public static final int LOGIN_TYPE_FIRST = 1;
    /** 重新登录 */
    public static final int LOGIN_TYPE_RELOGIN = 2;

    private Long id;
    private Long userId;
    private String nickname;
    private String phone;
    private String openId;
    private Integer loginType;
    private String ip;
    private Date loginTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getOpenId() {
        return openId;
    }

    public void setOpenId(String openId) {
        this.openId = openId;
    }

    public Integer getLoginType() {
        return loginType;
    }

    public void setLoginType(Integer loginType) {
        this.loginType = loginType;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public Date getLoginTime() {
        return loginTime;
    }

    public void setLoginTime(Date loginTime) {
        this.loginTime = loginTime;
    }
}
