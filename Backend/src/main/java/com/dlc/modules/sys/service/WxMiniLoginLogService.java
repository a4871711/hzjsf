package com.dlc.modules.sys.service;

import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;

import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/**
 * 微信小程序登录日志服务
 */
public interface WxMiniLoginLogService {

    /**
     * 记录微信小程序登录日志（异常内部捕获，不影响用户正常登录）
     */
    void recordMiniLogin(UserInfoVo userVo, String phone, String resolvedNickname, boolean isFirstLogin, HttpServletRequest req);

    void save(WxMiniLoginLogEntity log);

    List<WxMiniLoginLogEntity> queryList(Map<String, Object> map);

    int queryTotal(Map<String, Object> map);
}
