package com.dlc.modules.sys.controller;

import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.service.SysMemberBenefitService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 会员私教权益(pt_member_private_benefit,第15步)。路径 /sys/memberBenefit。
 * 已用/冻结课时只由预约、核销和退款链路驱动;后台只能成对调整总课时和剩余课时。
 * 其他后台动作仅限批量调整到期日、请假状态、未来归属门店和所属服务人。
 * 门店隔离:storeAddrIds 为空(超管)不过滤;越权详情返 404。
 *
 * @author claude
 */
@RestController
@RequestMapping("/sys/memberBenefit")
public class SysMemberBenefitController extends AbstractController {

    @Autowired
    private SysMemberBenefitService sysMemberBenefitService;

    /** 列表 + 顶部统计卡(stat 随 list 一并返回,统计不吃 status 筛选、按状态 CASE 分桶) */
    @RequestMapping("/list")
    @RequiresPermissions("sys:memberBenefit:list")
    public R list(@RequestParam Map<String, Object> params) {
        // pt_member_private_benefit.store_id 保存的是 store_address.storeAddrId。
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        Query query = new Query(params);
        List<Map<String, Object>> list = sysMemberBenefitService.queryList(query);
        int total = sysMemberBenefitService.queryTotal(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil).put("stat", sysMemberBenefitService.queryStat(query));
    }

    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:memberBenefit:info")
    public R info(@PathVariable("id") Long id) {
        Map<String, Object> entity = sysMemberBenefitService.queryDetail(id,
                ShiroUtils.getUserEntity().getStoreAddrIds());
        if (entity == null) {
            // 不存在或不在管辖门店范围:统一 404
            return R.error(404, "权益不存在");
        }
        return R.ok().put("entity", entity);
    }

    @RequestMapping("/changeLogList")
    @RequiresPermissions("sys:memberBenefit:info")
    public R changeLogList(@RequestParam Map<String, Object> params) {
        int page;
        int limit;
        try {
            page = Integer.parseInt(String.valueOf(params.getOrDefault("page", "1")));
            limit = Integer.parseInt(String.valueOf(params.getOrDefault("limit", "10")));
        } catch (NumberFormatException e) {
            return R.error("分页参数不合法");
        }
        if (page < 1 || limit < 1 || limit > 100 || (long) (page - 1) * limit > Integer.MAX_VALUE) {
            return R.error("分页参数不合法");
        }
        params.put("page", page);
        params.put("limit", limit);
        // 门店范围只取登录管理员，覆盖客户端参数；与合同详情的可见范围一致。
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        Query query = new Query(params);
        int total = sysMemberBenefitService.queryChangeLogTotal(query);
        List<Map<String, Object>> list = total == 0 ? java.util.Collections.emptyList()
                : sysMemberBenefitService.queryChangeLogPage(query);
        return R.ok().put("page", new PageUtils(list, total, limit, page));
    }

    @RequestMapping("/changeLogs/{id}")
    @RequiresPermissions("sys:memberBenefit:info")
    public R changeLogs(@PathVariable("id") Long id) {
        return R.ok().put("list", sysMemberBenefitService.queryChangeLogs(id,
                ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /** 会员权益批量变更服务人候选;不新增权限,数据范围仍按当前管理员门店收口。 */
    @RequestMapping("/coachOptions")
    public R coachOptions(@RequestParam(value = "keyword", required = false) String keyword) {
        String value = keyword == null ? "" : keyword.trim();
        if (value.isEmpty()) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        return R.ok().put("list", sysMemberBenefitService.queryCoachOptions(value,
                ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    @RequestMapping("/batchAdjustExpireDate")
    public R batchAdjustExpireDate(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        String operation = parseRequiredString(params.get("operation"));
        Integer days = parsePositiveInteger(params.get("days"));
        if (benefitIds == null || operation == null || days == null) {
            return R.error("参数不合法:benefitIds/operation/days");
        }
        sysMemberBenefitService.batchAdjustExpireDate(benefitIds, operation, days,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    /** 后台批量增加/减少总课时；只同步变更剩余课时，不动已用和冻结课时。 */
    @RequestMapping("/batchAdjustTotalLessons")
    public R batchAdjustTotalLessons(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        String operation = parseRequiredString(params.get("operation"));
        Integer lessons = parsePositiveInteger(params.get("lessons"));
        if (benefitIds == null || operation == null || lessons == null) {
            return R.error("参数不合法:benefitIds/operation/lessons");
        }
        sysMemberBenefitService.batchAdjustTotalLessons(benefitIds, operation, lessons,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    @RequestMapping("/batchChangeStore")
    public R batchChangeStore(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        Long targetStoreAddrId = parseLong(params.get("storeAddrId"));
        if (benefitIds == null || targetStoreAddrId == null) {
            return R.error("参数不合法:benefitIds/storeAddrId");
        }
        sysMemberBenefitService.batchChangeStore(benefitIds, targetStoreAddrId,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    @RequestMapping("/batchChangeCoach")
    public R batchChangeCoach(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        if (benefitIds == null || !params.containsKey("coachId")) {
            return R.error("参数不合法:benefitIds/coachId");
        }
        Object coachValue = params.get("coachId");
        Long targetCoachId = null;
        if (coachValue != null && !coachValue.toString().trim().isEmpty()) {
            targetCoachId = parseLong(coachValue);
            if (targetCoachId == null) {
                return R.error("参数不合法:coachId");
            }
        }
        sysMemberBenefitService.batchChangeCoach(benefitIds, targetCoachId,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    /** 在合同默认服务人之外增减服务人员，教练端只按本人分配的权益读取会员。 */
    @RequestMapping("/batchUpdateServiceCoaches")
    @RequiresPermissions("sys:memberBenefit:info")
    public R batchUpdateServiceCoaches(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        Long coachId = parseLong(params.get("coachId"));
        String operation = parseRequiredString(params.get("operation"));
        if (benefitIds == null || coachId == null || operation == null) {
            return R.error("参数不合法:benefitIds/coachId/operation");
        }
        sysMemberBenefitService.batchUpdateServiceCoaches(benefitIds, coachId, operation,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    @RequestMapping("/batchChangeSalesCoach")
    @RequiresPermissions("sys:memberBenefit:info")
    public R batchChangeSalesCoach(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        if (benefitIds == null || !params.containsKey("coachId")) {
            return R.error("参数不合法:benefitIds/coachId");
        }
        Object coachValue = params.get("coachId");
        Long coachId = coachValue == null || coachValue.toString().trim().isEmpty()
                ? null : parseLong(coachValue);
        if (coachValue != null && !coachValue.toString().trim().isEmpty() && coachId == null) {
            return R.error("参数不合法:coachId");
        }
        sysMemberBenefitService.batchChangeSalesCoach(benefitIds, coachId,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    /**
     * 后台批量发起私教权益请假。
     * 移动端不提供对应入口；保存请假时间段，到开始时间由任务切到 5，预约入口实时校验时间段。
     */
    @RequestMapping("/batchStartPause")
    public R batchStartPause(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        if (benefitIds == null) {
            return R.error("参数不合法:benefitIds");
        }
        sysMemberBenefitService.batchStartPause(benefitIds,
                params.get("pauseStartsAt") instanceof String ? (String) params.get("pauseStartsAt") : null,
                params.get("pauseEndsAt") instanceof String ? (String) params.get("pauseEndsAt") : null,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    /** 后台批量结束请假，到期时间由后端按实际暂停时长自动顺延。 */
    @RequestMapping("/batchEndPause")
    public R batchEndPause(@RequestBody Map<String, Object> params) {
        List<Long> benefitIds = parseLongList(params.get("benefitIds"));
        if (benefitIds == null) {
            return R.error("参数不合法:benefitIds");
        }
        sysMemberBenefitService.batchEndPause(benefitIds,
                ShiroUtils.getUserEntity().getStoreAddrIds(), getUserId());
        return R.ok();
    }

    private List<Long> parseLongList(Object value) {
        if (!(value instanceof List) || ((List) value).isEmpty()) {
            return null;
        }
        List<Long> result = new ArrayList<Long>();
        for (Object item : (List) value) {
            Long parsed = parseLong(item);
            if (parsed == null) {
                return null;
            }
            result.add(parsed);
        }
        return result;
    }

    private Long parseLong(Object value) {
        if (value == null || value.toString().trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parsePositiveInteger(Object value) {
        Long parsed = parseLong(value);
        if (parsed == null || parsed <= 0 || parsed > Integer.MAX_VALUE) {
            return null;
        }
        return parsed.intValue();
    }

    private String parseRequiredString(Object value) {
        if (value == null || value.toString().trim().isEmpty()) {
            return null;
        }
        return value.toString().trim();
    }
}
