package com.dlc.modules.sys.service.impl;

import com.dlc.common.utils.IPUtils;
import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.sys.dao.WxMiniLoginLogDao;
import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;
import com.dlc.modules.sys.service.WxMiniLoginLogService;
import com.vdurmont.emoji.EmojiParser;
import org.apache.commons.lang.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpServletRequest;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 微信小程序登录日志服务实现
 */
@Service("wxMiniLoginLogService")
public class WxMiniLoginLogServiceImpl implements WxMiniLoginLogService {
    private static final Logger logger = LoggerFactory.getLogger(WxMiniLoginLogServiceImpl.class);

    @Autowired
    private WxMiniLoginLogDao wxMiniLoginLogDao;

    @Override
    public void recordMiniLogin(UserInfoVo userVo, String phone, String resolvedNickname, boolean isFirstLogin, HttpServletRequest req) {
        if (userVo == null || userVo.getUserId() == null) {
            return;
        }
        try {
            WxMiniLoginLogEntity log = new WxMiniLoginLogEntity();
            log.setUserId(userVo.getUserId());
            log.setNickname(truncate(decodeNickname(resolvedNickname), 128));
            log.setPhone(truncate(StringUtils.trimToEmpty(phone), 32));
            log.setOpenId(truncate(StringUtils.trimToEmpty(userVo.getOpenId()), 128));
            log.setLoginType(isFirstLogin ? WxMiniLoginLogEntity.LOGIN_TYPE_FIRST : WxMiniLoginLogEntity.LOGIN_TYPE_RELOGIN);
            log.setIp(normalizeClientIp(req != null ? IPUtils.getIpAddr(req) : ""));
            log.setLoginTime(new Date());
            wxMiniLoginLogDao.save(log);
        } catch (Exception e) {
            logger.error("记录微信小程序登录日志失败, userId={}", userVo.getUserId(), e);
        }
    }

    @Override
    public void save(WxMiniLoginLogEntity log) {
        wxMiniLoginLogDao.save(log);
    }

    @Override
    public List<WxMiniLoginLogEntity> queryList(Map<String, Object> map) {
        List<WxMiniLoginLogEntity> list = wxMiniLoginLogDao.queryList(map);
        if (list != null) {
            for (WxMiniLoginLogEntity item : list) {
                if (item != null && StringUtils.isNotBlank(item.getNickname())) {
                    item.setNickname(decodeNickname(item.getNickname()));
                }
            }
        }
        return list;
    }

    @Override
    public int queryTotal(Map<String, Object> map) {
        return wxMiniLoginLogDao.queryTotal(map);
    }

    static String normalizeClientIp(String rawIp) {
        if (StringUtils.isBlank(rawIp)) {
            return "";
        }
        String[] parts = rawIp.split(",");
        for (String part : parts) {
            String candidate = StringUtils.trimToEmpty(part);
            if (StringUtils.isNotBlank(candidate) && !"unknown".equalsIgnoreCase(candidate)) {
                return truncate(candidate, 64);
            }
        }
        return "";
    }

    static String decodeNickname(String nickname) {
        if (StringUtils.isBlank(nickname)) {
            return "";
        }
        try {
            return EmojiParser.parseToUnicode(nickname.trim());
        } catch (Exception e) {
            return nickname.trim();
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
