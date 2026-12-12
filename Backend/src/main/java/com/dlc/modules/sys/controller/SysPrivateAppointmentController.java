package com.dlc.modules.sys.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.Constant;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.api.service.PrivateAppointmentRescheduleService;
import com.dlc.modules.sys.entity.SysUserEntity;
import com.dlc.modules.sys.service.SysPrivateAppointmentService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 私教预约记录(pt_private_appointment,第15步)。路径 /sys/privateAppointment。
 * finish/cancel/coachBook 三个动作直接委托 api 侧 PrivateAppointmentService(第14步三态机),
 * remark 由 sys 侧直接维护;controller 统一负责参数解析与门店越权校验;cancel 不受免费取消时间窗限制。
 * 门店隔离:仅超管(userId==1)不过滤;非超管必须配置有效 storeAddrIds,越权请求直接拦截。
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
        if (storeId == null || storeId <= 0) {
            return R.error("门店不存在或无权操作");
        }
        resolveScope(storeId);
        if (storeAddressService.queryObject(storeId) == null) {
            return R.error("门店不存在或无权操作");
        }
        return R.ok().put("data", privateSignCodeService.issue(storeId));
    }

    /** 列表 + 顶部统计卡(待上课/已完成/已取消/爽约,统计不吃 appointmentStatus 筛选) */
    @RequestMapping("/list")
    @RequiresPermissions("sys:privateAppointment:list")
    public R list(@RequestParam Map<String, Object> params) {
        Long storeId = parseLong(params.get("storeId"));
        Long coachId = parseLong(params.get("coachId"));
        if (coachId != null && coachId <= 0L) {
            return R.error(400, "教练参数不合法");
        }
        // 门店数据隔离:仅超管放行全库;非超管严控 storeAddrIds 且禁止越权查其他门店
        String scope = resolveScope(storeId);
        params.put("storeIds", scope);
        if (storeId == null) {
            params.remove("storeId");
        } else {
            params.put("storeId", storeId);
        }
        if (coachId == null) {
            params.remove("coachId");
        } else {
            params.put("coachId", coachId);
        }
        if (params.get("page") == null || params.get("page").toString().trim().isEmpty()) {
            params.put("page", 1);
        }
        if (params.get("limit") == null || params.get("limit").toString().trim().isEmpty()) {
            params.put("limit", 20);
        }
        Query query = new Query(params);
        List<Map<String, Object>> list = sysPrivateAppointmentService.queryList(query);
        int total = sysPrivateAppointmentService.queryTotal(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil).put("stat", sysPrivateAppointmentService.queryStat(query));
    }

    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:privateAppointment:info")
    public R info(@PathVariable("id") Long id) {
        Map<String, Object> entity = sysPrivateAppointmentService.queryDetail(id, resolveScope(null));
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
        return R.ok().put("list", sysPrivateAppointmentService.queryCoachOptions(value, resolveScope(null)));
    }

    /**
     * 管理员权限范围内（及所选门店下）的启用教练列表，供预约列表按教练筛选及代预约选择。
     */
    @RequestMapping("/coaches")
    @RequiresPermissions(value = {"sys:privateAppointment:list", "sys:privateAppointment:coachBook"}, logical = Logical.OR)
    public R coaches(@RequestParam(value = "storeId", required = false) String storeId) {
        Long parsedStoreId = parseLong(storeId);
        String scope = resolveScope(parsedStoreId);
        return R.ok().put("data", sysPrivateAppointmentService.queryCoaches(parsedStoreId, scope));
    }

    /**
     * 代预约会员候选:输入姓名/手机号/ID后远程搜索;keyword 为空时返回当前教练/门店范围内最近 20 名有可用权益的会员。
     * coachId 非空时先校验教练门店权限，再按会员可用权益及可约门店查询。
     */
    @RequestMapping("/memberOptions")
    @RequiresPermissions("sys:privateAppointment:coachBook")
    public R memberOptions(@RequestParam(value = "keyword", required = false) String keyword,
                           @RequestParam(value = "coachId", required = false) Long coachId) {
        String value = trim(keyword);
        String storeIds = resolveScope(null);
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
        String storeIds = resolveScope(null);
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
                coachId, productId, resolveScope(null)));
    }

    /**
     * 代预约可约时段查询:校验门店与教练权限后委托 PrivateAppointmentService.coachBookAvailableSlots
     * (按商品预约规则切片，不过滤商品上下架状态，确保已购下架课程可正常代预约)。
     */
    @RequestMapping("/availableSlots")
    @RequiresPermissions(value = {"sys:privateAppointment:coachBook", "sys:privateAppointment:list"}, logical = Logical.OR)
    public R availableSlots(@RequestParam(value = "coachId", required = false) Long coachId,
                            @RequestParam(value = "productId", required = false) Long productId,
                            @RequestParam(value = "storeId", required = false) Long storeId,
                            @RequestParam(value = "date", required = false) String date) {
        String targetDate = trim(date);
        if (coachId == null || productId == null || storeId == null || targetDate == null) {
            return R.error(400, "缺少参数:coachId/productId/storeId/date");
        }
        String scope = resolveScope(storeId);
        if (!sysPrivateAppointmentService.coachInScope(coachId, scope)) {
            return R.error(404, "教练不存在");
        }
        return R.ok().put("data", sysPrivateAppointmentService.availableSlots(productId, coachId, storeId, targetDate));
    }

    /** 完成核销:{appointmentId};仅已预约(1)可完成,已完成幂等返回成功不重复扣课 */
    @RequestMapping("/finish")
    @RequiresPermissions("sys:privateAppointment:finish")
    public R finish(@RequestBody Map<String, Object> params) {
        Long appointmentId = parseLong(params.get("appointmentId"));
        if (appointmentId == null) {
            return R.error("缺少参数:appointmentId");
        }
        if (!sysPrivateAppointmentService.existsInScope(appointmentId, resolveScope(null))) {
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
        if (!sysPrivateAppointmentService.existsInScope(appointmentId, resolveScope(null))) {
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
        String storeIds = resolveScope(null);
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
        String scope = resolveScope(storeId);
        // 越权校验:教练必须在管辖门店范围内,否则按不存在处理
        if (!sysPrivateAppointmentService.coachInScope(coachId, scope)) {
            return R.error(404, "教练不存在");
        }
        Map<String, Object> result = sysPrivateAppointmentService.coachBook(
                coachId, memberId, productId, storeId, appointmentDate, startTime, endTime, getUserId(),
                scope);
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
        String storeIds = resolveScope(null);
        if (!sysPrivateAppointmentService.existsInScope(appointmentId, storeIds)) {
            return R.error(404, "预约记录不存在");
        }
        privateAppointmentRescheduleService.rescheduleByAdmin(appointmentId, date, startTime, getUserId(), storeIds);
        return R.ok();
    }

    /**
     * 统一门店数据权限解析（与 StoreScopeHelper 口径一致）：
     * - 仅超管(userId==1) 返回 null 表示不限门店；
     * - 非超管必须配置有效正整数 storeAddrIds，否则直接拒绝；
     * - 指定 targetStoreId 时必须在授权门店集合内，否则抛 403。
     */
    private String resolveScope(Long targetStoreId) {
        SysUserEntity user = ShiroUtils.getUserEntity();
        if (user == null || user.getUserId() == null) {
            throw new RRException("未登录", 401);
        }
        if (targetStoreId != null && targetStoreId <= 0L) {
            throw new RRException("门店参数不合法");
        }
        if (Long.valueOf(Constant.SUPER_ADMIN).equals(user.getUserId())) {
            return null;
        }
        Set<Long> allowed = parseStoreAddrIds(user.getStoreAddrIds());
        if (allowed.isEmpty()) {
            throw new RRException("请先配置管理员门店权限");
        }
        if (targetStoreId != null && !allowed.contains(targetStoreId)) {
            throw new RRException("无权操作该门店数据", 403);
        }
        StringBuilder sb = new StringBuilder();
        for (Long id : allowed) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }

    private Set<Long> parseStoreAddrIds(String raw) {
        Set<Long> ids = new LinkedHashSet<Long>();
        if (raw == null || raw.trim().isEmpty()) {
            return ids;
        }
        for (String token : raw.split(",")) {
            String trimmed = token == null ? "" : token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                long id = Long.parseLong(trimmed);
                if (id > 0L) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignore) {
                // 忽略非法字符，仅保留合法正整数门店地址ID
            }
        }
        return ids;
    }

    private Long parseLong(Object val) {
        if (val == null) {
            return null;
        }
        String text = val.toString().trim();
        if (text.isEmpty() || "null".equalsIgnoreCase(text) || "undefined".equalsIgnoreCase(text)) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException e) {
            throw new RRException("参数不合法", 400);
        }
    }

    private String trim(String val) {
        if (val == null || val.trim().isEmpty()) {
            return null;
        }
        return val.trim();
    }
}
