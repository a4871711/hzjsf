package com.dlc.modules.sys.dao;

import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;

import java.util.List;
import java.util.Map;

/**
 * 微信小程序登录日志 DAO
 */
public interface WxMiniLoginLogDao {

    int save(WxMiniLoginLogEntity log);

    List<WxMiniLoginLogEntity> queryList(Map<String, Object> map);

    int queryTotal(Map<String, Object> map);
}
