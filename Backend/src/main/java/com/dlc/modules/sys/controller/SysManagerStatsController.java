package com.dlc.modules.sys.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.SysUserEntity;
import com.dlc.modules.sys.service.SysManagerStatsService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 管理端小程序全渠道营收总览与交易明细接口。
 * 路径 /sys/managerStats，受 Shiro authc 过滤器保护（兼容 Session 与 X-Token），
 * 沿用 SysStoreController.cardStats 做法不叠加未配置的新菜单 perms，内部严格执行门店权限隔离。
 */
@RestController
@RequestMapping("/sys/managerStats")
public class SysManagerStatsController extends AbstractController {

    @Autowired
    private SysManagerStatsService sysManagerStatsService;

    /**
     * 全渠道营收总览（9 大类目 + 总营业额/毛收入/退款/总笔数）。
     */
    @RequestMapping(value = "/overview", method = RequestMethod.GET)
    public R overview(@RequestParam(value = "storeAddrId", required = false) String storeAddrId,
                      @RequestParam(value = "sdate", required = false) String sdate,
                      @RequestParam(value = "edate", required = false) String edate) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Long parsedStoreAddrId = parseOptionalPositiveLong(storeAddrId);
        Map<String, Object> data = sysManagerStatsService.overview(user, parsedStoreAddrId, sdate, edate);
        return R.ok().put("data", data);
    }

    /**
     * 全渠道交易明细分页（bizType = ALL/空 或 9 大类 key 之一）。
     */
    @RequestMapping(value = "/transactions", method = RequestMethod.GET)
    public R transactions(@RequestParam(value = "storeAddrId", required = false) String storeAddrId,
                          @RequestParam(value = "sdate", required = false) String sdate,
                          @RequestParam(value = "edate", required = false) String edate,
                          @RequestParam(value = "bizType", required = false) String bizType,
                          @RequestParam(value = "page", required = false) Integer page,
                          @RequestParam(value = "limit", required = false) Integer limit) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Long parsedStoreAddrId = parseOptionalPositiveLong(storeAddrId);
        Map<String, Object> data = sysManagerStatsService.transactions(
                user, parsedStoreAddrId, sdate, edate, bizType, page, limit);
        return R.ok().put("data", data);
    }

    /**
     * 管理端「门店会员」Tab 聚合角标与操作权限（今日扫码数 / 待审学生认证 / 待审权益转让 / 未回复教练评价）。
     */
    @RequestMapping(value = "/memberSummary", method = RequestMethod.GET)
    public R memberSummary(@RequestParam(value = "storeAddrId", required = false) String storeAddrId) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Long parsedStoreAddrId = parseOptionalPositiveLong(storeAddrId);
        Map<String, Object> data = sysManagerStatsService.memberSummary(user, parsedStoreAddrId);
        return R.ok().put("data", data);
    }

    private Long parseOptionalPositiveLong(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String text = value.trim();
        if ("null".equalsIgnoreCase(text) || "undefined".equalsIgnoreCase(text)) {
            return null;
        }
        try {
            long parsed = Long.parseLong(text);
            if (parsed <= 0L) {
                throw new RRException("门店参数不合法", 400);
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new RRException("门店参数不合法", 400);
        }
    }
}
