package com.dlc.modules.sys.controller;

import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.api.service.PrivateAppointmentRescheduleService;
import com.dlc.modules.sys.service.SysPrivateAppointmentService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 私教预约记录(pt_private_appointment,第15步)。路径 /sys/privateAppointment。
 * finish/cancel/coachBook 三个动作直接委托 api 侧 PrivateAppointmentService(第14步三态机),
 * remark 由 sys 侧直接维护;controller 统一负责参数解析与门店越权校验;cancel 不受免费取消时间窗限制。
 * 门店隔离:storeIds 为空(超管)不过滤;越权详情/操作一律按 404 处理。
 *
 * @author claude
 */
@RestController
@RequestMapping("/sys/privateAppointment")
public class SysPrivateAppointmentController extends AbstractController {

    @Autowired
    private SysPrivateAppointmentService sysPrivateAppointmentService;

    @Autowired
    private PrivateAppointmentRescheduleService privateAppointmentRescheduleService;

    @Autowired
    private com.dlc.modules.api.service.PrivateSignCodeService privateSignCodeService;
    @Autowired
    private com.dlc.modules.sys.service.SysStoreAddressService storeAddressService;

    /** 动态签课码仅限有签课权限且管辖该门店的管理员生成。 */
    @RequestMapping("/signCode")
    @RequiresPermissions("sys:privateAppointment:finish")
    public R signCode(Long storeId) {
        String scope = ShiroUtils.getUserEntity().getStoreAddrIds();
        boolean allowed = scope == null || scope.trim().isEmpty();
        if (!allowed && storeId != null) {
            for (String id : scope.split(",")) {
                if (String.valueOf(storeId).equals(id.trim())) allowed = true;
            }
        }
        if (!allowed || storeId == null || storeAddressService.queryObject(storeId) == null) {
            return R.error("门店不存在或无权操作");
        }
        return R.ok().put("data", privateSignCodeService.issue(storeId));
    }

    /** 列表 + 顶部统计卡(待上课/已完成/已取消/爽约,统计不吃 appointmentStatus 筛选) */
    @RequestMapping("/list")
    @RequiresPermissions("sys:privateAppointment:list")
    public R list(@RequestParam Map<String, Object> params) {
        // 门店数据隔离:非超管按所属门店过滤(超管 storeIds 为空则不过滤)
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        Query query = new Query(params);
        List<Map<String, Object>> list = sysPrivateAppointmentService.queryList(query);
        int total = sysPrivateAppointmentService.queryTotal(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil).put("stat", sysPrivateAppointmentService.queryStat(query));
    }

    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:privateAppointment:info")
    public R info(@PathVariable("id") Long id) {
        Map<String, Object> entity = sysPrivateAppointmentService.queryDetail(id,
                ShiroUtils.getUserEntity().getStoreAddrIds());
        if (entity == null) {
            // 不存在或不在管辖门店范围:统一 404
            return R.error(404, "预约记录不存在");
        }
        return R.ok().put("entity", entity);
    }

    /** 代预约教练候选:输入姓名/手机号/ID后远程搜索 */
    @RequestMapping("/coachOptions")
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R coachOptions(@RequestParam(value = "keyword", required = false) String keyword) {
        String value = trim(keyword);
        if (value == null) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        return R.ok().put("list", sysPrivateAppointmentService.queryCoachOptions(
                value, ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /**
     * 代预约会员候选:输入姓名/手机号/ID后远程搜索。
     * coachId 非空时先校验教练门店权限，再按会员可用权益及可约门店查询。
     */
    @RequestMapping("/memberOptions")
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R memberOptions(@RequestParam(value = "keyword", required = false) String keyword,
                           @RequestParam(value = "coachId", required = false) Long coachId) {
        String value = trim(keyword);
        if (value == null) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        String storeIds = ShiroUtils.getUserEntity().getStoreAddrIds();
        if (coachId != null && !sysPrivateAppointmentService.coachInScope(coachId, storeIds)) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        return R.ok().put("list", sysPrivateAppointmentService.queryMemberOptions(
                value, storeIds, coachId));
    }

    /**
     * 代预约商品候选:选择教练后加载;选择会员后进一步限定为会员当前可用权益商品。
     */
    @RequestMapping("/productOptions")
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R productOptions(@RequestParam("coachId") Long coachId,
                            @RequestParam(value = "memberId", required = false) Long memberId) {
        String storeIds = ShiroUtils.getUserEntity().getStoreAddrIds();
        if (coachId == null || !sysPrivateAppointmentService.coachInScope(coachId, storeIds)) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        return R.ok().put("list", sysPrivateAppointmentService.queryProductOptions(
                coachId, memberId, storeIds));
    }

    /** 后台代约的实际上课门店，不使用会员当前门店隐式代入。 */
    @RequestMapping("/bookingStores")
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R bookingStores(@RequestParam("coachId") Long coachId,
                           @RequestParam("productId") Long productId) {
        return R.ok().put("list", sysPrivateAppointmentService.queryBookingStores(
                coachId, productId, ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /** 完成核销:{appointmentId};仅已预约(1)可完成,已完成幂等返回成功不重复扣课 */
    @RequestMapping("/finish")
    @RequiresPermissions("sys:privateAppointment:finish")
    public R finish(@RequestBody Map<String, Object> params) {
        Long appointmentId = parseLong(params.get("appointmentId"));
        if (appointmentId == null) {
            return R.error("缺少参数:appointmentId");
        }
        if (!sysPrivateAppointmentService.existsInScope(appointmentId,
                ShiroUtils.getUserEntity().getStoreAddrIds())) {
            return R.error(404, "预约记录不存在");
        }
        sysPrivateAppointmentService.finish(appointmentId, getUserId());
        return R.ok();
    }

    /** 后台取消:{appointmentId, cancelReason?};不受免费取消时间窗限制(cancelByAdmin) */
    @RequestMapping("/cancel")
    @RequiresPermissions("sys:privateAppointment:cancel")
    public R cancel(@RequestBody Map<String, Object> params) {
        Long appointmentId = parseLong(params.get("appointmentId"));
        if (appointmentId == null) {
            return R.error("缺少参数:appointmentId");
        }
        if (!sysPrivateAppointmentService.existsInScope(appointmentId,
                ShiroUtils.getUserEntity().getStoreAddrIds())) {
            return R.error(404, "预约记录不存在");
        }
        String cancelReason = params.get("cancelReason") == null ? null : params.get("cancelReason").toString();
        sysPrivateAppointmentService.cancel(appointmentId, cancelReason, getUserId());
        return R.ok();
    }

    /** 保存后台预约备注:{appointmentId, remark?};空字符串表示清空备注。 */
    @RequestMapping("/remark")
    @RequiresPermissions("sys:privateAppointment:remark")
    public R updateRemark(@RequestBody Map<String, Object> params) {
        Long appointmentId = parseLong(params.get("appointmentId"));
        if (appointmentId == null) {
            return R.error("缺少参数:appointmentId");
        }
        String remark = params.get("remark") == null ? null : params.get("remark").toString().trim();
        if (remark != null && remark.length() > 500) {
            return R.error("备注不能超过500个字符");
        }
        if (remark != null && remark.isEmpty()) {
            remark = null;
        }
        String storeIds = ShiroUtils.getUserEntity().getStoreAddrIds();
        if (!sysPrivateAppointmentService.existsInScope(appointmentId, storeIds)) {
            return R.error(404, "预约记录不存在");
        }
        sysPrivateAppointmentService.updateRemark(appointmentId, remark, getUserId(), storeIds);
        return R.ok();
    }

    /**
     * 教练代约课:{coachId, memberId, productId, storeId, appointmentDate, startTime, endTime}。
     * 按实际上课门店校验管理员权限，权益自动匹配和容量护栏由公共预约流程校验。
     */
    @RequestMapping("/coachBook")
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R coachBook(@RequestBody Map<String, Object> params) {
        Long coachId = parseLong(params.get("coachId"));
        Long memberId = parseLong(params.get("memberId"));
        Long productId = parseLong(params.get("productId"));
        Long storeId = parseLong(params.get("storeId"));
        String appointmentDate = params.get("appointmentDate") == null ? null : params.get("appointmentDate").toString();
        String startTime = params.get("startTime") == null ? null : params.get("startTime").toString();
        String endTime = params.get("endTime") == null ? null : params.get("endTime").toString();
        if (coachId == null || memberId == null || productId == null || storeId == null
                || appointmentDate == null || startTime == null || endTime == null) {
            return R.error("缺少参数:coachId/memberId/productId/storeId/appointmentDate/startTime/endTime");
        }
        // 越权校验:教练必须在管辖门店范围内,否则按不存在处理
        if (!sysPrivateAppointmentService.coachInScope(coachId, ShiroUtils.getUserEntity().getStoreAddrIds())) {
            return R.error(404, "教练不存在");
        }
        Map<String, Object> result = sysPrivateAppointmentService.coachBook(
                coachId, memberId, productId, storeId, appointmentDate, startTime, endTime, getUserId(),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok().put("data", result);
    }

    /** 改签仅移动原预约时段，商品、授课教练、课时与教练确认状态保持原记录。 */
    @RequestMapping(value = "/reschedule", method = RequestMethod.POST)
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R reschedule(@RequestBody Map<String, Object> params) {
        Long appointmentId = parseLong(params.get("appointmentId"));
        String date = params.get("date") == null ? null : params.get("date").toString();
        String startTime = params.get("startTime") == null ? null : params.get("startTime").toString();
        if (appointmentId == null || trim(date) == null || trim(startTime) == null) {
            return R.error("缺少参数:appointmentId/date/startTime");
        }
        String storeIds = ShiroUtils.getUserEntity().getStoreAddrIds();
        if (!sysPrivateAppointmentService.existsInScope(appointmentId, storeIds)) {
            return R.error(404, "预约记录不存在");
        }
        privateAppointmentRescheduleService.rescheduleByAdmin(appointmentId, date, startTime, getUserId(), storeIds);
        return R.ok();
    }

    private Long parseLong(Object val) {
        if (val == null || val.toString().trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(val.toString().trim());
    }

    private String trim(String val) {
        if (val == null || val.trim().isEmpty()) {
            return null;
        }
        return val.trim();
    }
}
