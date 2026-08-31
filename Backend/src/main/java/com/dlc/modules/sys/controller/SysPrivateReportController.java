package com.dlc.modules.sys.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.sys.service.SysPrivateReportService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 私教收入报表。路径 /sys/privateReport。纯统计查询，无写操作。
 * 销售收款按订单购买时间/购买门店统计；消课成本和提成仍按预约完成时间统计。
 * 权限统一 sys:privateReport:list；beginDate/endDate 必填；门店隔离使用 store_address 主键集合。
 *
 * @author claude
 */
@RestController
@RequestMapping("/sys/privateReport")
public class SysPrivateReportController extends AbstractController {

    @Autowired
    private SysPrivateReportService sysPrivateReportService;

    /** 报表教练候选：按绑定手机号、教练姓名或 ID 远程搜索。 */
    @RequestMapping("/coachOptions")
    @RequiresPermissions("sys:privateReport:list")
    public R coachOptions(@RequestParam(value = "keyword", required = false) String keyword) {
        String value = StringUtils.trimToNull(keyword);
        if (value == null) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        return R.ok().put("list", sysPrivateReportService.queryCoachOptions(
                value, ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /** 销售收款 + 消课成本汇总。 */
    @RequestMapping("/summary")
    @RequiresPermissions("sys:privateReport:list")
    public R summary(@RequestParam Map<String, Object> params) {
        R check = prepare(params);
        if (check != null) { return check; }
        return R.ok().put("summary", sysPrivateReportService.summary(params));
    }

    /** 按订单购买门店汇总销售收款。 */
    @RequestMapping("/storeReport")
    @RequiresPermissions("sys:privateReport:list")
    public R storeReport(@RequestParam Map<String, Object> params) {
        R check = prepare(params);
        if (check != null) { return check; }
        return R.ok().put("page", sysPrivateReportService.storeReport(params));
    }

    /** 教练分组报表。 */
    @RequestMapping("/coachReport")
    @RequiresPermissions("sys:privateReport:list")
    public R coachReport(@RequestParam Map<String, Object> params) {
        R check = prepare(params);
        if (check != null) { return check; }
        return R.ok().put("page", sysPrivateReportService.coachReport(params));
    }

    /** 课程分组报表。 */
    @RequestMapping("/courseReport")
    @RequiresPermissions("sys:privateReport:list")
    public R courseReport(@RequestParam Map<String, Object> params) {
        R check = prepare(params);
        if (check != null) { return check; }
        return R.ok().put("page", sysPrivateReportService.courseReport(params));
    }

    /** 销售收款明细（一行=一笔有效购买订单）。 */
    @RequestMapping("/detailReport")
    @RequiresPermissions("sys:privateReport:list")
    public R detailReport(@RequestParam Map<String, Object> params) {
        R check = prepare(params);
        if (check != null) { return check; }
        return R.ok().put("page", sysPrivateReportService.detailReport(params));
    }

    /** 异常数据列表（成本缺配/缺门店/缺教练/课时非法），不进正式汇总。 */
    @RequestMapping("/abnormalList")
    @RequiresPermissions("sys:privateReport:list")
    public R abnormalList(@RequestParam Map<String, Object> params) {
        R check = prepare(params);
        if (check != null) { return check; }
        return R.ok().put("page", sysPrivateReportService.abnormalList(params));
    }

    /**
     * 统一前置：校验 beginDate/endDate 必填 + 注入门店隔离 storeIds（超管为空则不过滤）。
     * 返回非 null 表示校验失败，直接回该 R。
     */
    private R prepare(Map<String, Object> params) {
        Object begin = params.get("beginDate");
        Object end = params.get("endDate");
        if (begin == null || StringUtils.isBlank(begin.toString())
                || end == null || StringUtils.isBlank(end.toString())) {
            return R.error("请选择统计日期");
        }
        // 私教订单和预约的 store_id 对应 store_address.storeAddrId，不能使用旧 store 表的 storeIds。
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        return null;
    }
}
