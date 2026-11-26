package com.dlc.modules.sys.controller;

import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;
import com.dlc.modules.sys.service.WxMiniLoginLogService;
import org.apache.commons.lang.StringUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 微信小程序登录日志管理
 */
@Controller
@RequestMapping("/sys/miniLoginLog")
public class SysMiniLoginLogController {

    @Autowired
    private WxMiniLoginLogService wxMiniLoginLogService;

    @ResponseBody
    @RequestMapping("/list")
    @RequiresPermissions("sys:miniLoginLog:list")
    public R list(@RequestParam Map<String, Object> params) {
        Map<String, Object> normalized = normalizeParams(params);
        Query query = new Query(normalized);
        List<WxMiniLoginLogEntity> list = wxMiniLoginLogService.queryList(query);
        int total = wxMiniLoginLogService.queryTotal(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil);
    }

    static Map<String, Object> normalizeParams(Map<String, Object> params) {
        Map<String, Object> normalized = new HashMap<String, Object>();
        if (params != null) {
            normalized.putAll(params);
        }
        if (isBlankObject(normalized.get("page"))) {
            normalized.put("page", "1");
        }
        if (isBlankObject(normalized.get("limit"))) {
            normalized.put("limit", "10");
        }
        trimParam(normalized, "phone");
        trimParam(normalized, "nickname");
        trimParam(normalized, "startTime");
        trimParam(normalized, "endTime");

        Object loginTypeObj = normalized.get("loginType");
        if (isBlankObject(loginTypeObj)) {
            normalized.remove("loginType");
        } else {
            try {
                normalized.put("loginType", Integer.parseInt(loginTypeObj.toString().trim()));
            } catch (NumberFormatException e) {
                normalized.remove("loginType");
            }
        }
        return normalized;
    }

    private static boolean isBlankObject(Object val) {
        return val == null || StringUtils.isBlank(val.toString());
    }

    private static void trimParam(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) {
            return;
        }
        String trimmed = val.toString().trim();
        if (StringUtils.isEmpty(trimmed)) {
            map.remove(key);
        } else {
            map.put(key, trimmed);
        }
    }
}
