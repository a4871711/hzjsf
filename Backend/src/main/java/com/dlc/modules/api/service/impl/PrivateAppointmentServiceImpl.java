package com.dlc.modules.api.service.impl;

import com.dlc.common.utils.PrivateContractDates;
import com.dlc.common.exception.RRException;
import com.dlc.common.utils.CodeAndMsg;
import com.dlc.common.utils.OrderNoGenerator;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.dao.UserInfoMapper;
import com.dlc.modules.api.entity.PtCoachOption;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.UserInfo;
import com.dlc.modules.api.service.MemberPrivateBenefitService;
import com.dlc.modules.api.service.MonthlyCommissionSettlementService;
import com.dlc.modules.api.service.PrivateAppointmentService;
import com.dlc.modules.api.vo.PtAvailableSlotVo;
import com.dlc.modules.api.vo.PtScheduleWindowVo;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;

/**
 * 私教预约全链路实现。落在 api.service.impl,命中事务切面(REQUIRED),一个业务方法一个事务。
 * 并发口径(与详细文档 5.1/5.2 一致):
 * - 列表余量与下单护栏共用 ptPrivateAppointmentDao.countOccupied 一条 SQL,杜绝"看得见约不上";
 * - 路线A(主):book 事务内 lockCoachDay(FOR UPDATE 间隙锁)串行化同教练同日并发后再 COUNT 判满;
 *   idx_..._coach_time 是普通索引拦不了双约,故行锁不可省;
 * - 路线B(加固,仅一对一):INSERT 带 slot_key,撞 uk_pt_appt_slot 捕获 DuplicateKeyException 转 ERROR_SLOT_TAKEN。
 * 锁序约定:先锁会员行 → 再锁预约表(教练日行) → 再锁权益行(freeze/cancel/finish 内部),
 * 保证同会员跨教练并发预约时，每日上限校验仍然串行可信。
 */
@Service("privateAppointmentService")
public class PrivateAppointmentServiceImpl implements PrivateAppointmentService {

    @Autowired
    private com.dlc.modules.api.service.PrivateSettlementService privateSettlementService;

    @Autowired
    private com.dlc.modules.api.service.PrivateSignCodeService privateSignCodeService;

    @Autowired
    private com.dlc.modules.api.dao.PrivateOrderAccountDao privateOrderAccountDao;

    private static final int STATUS_BOOKED = 1;
    private static final int STATUS_PENDING_CONFIRM = 5;
    private static final int COACH_CONFIRM_REQUIRED = 1;
    private static final int AUTO_PROCESS_ENABLED = 1;
    private static final int SOURCE_MEMBER = 1;
    private static final int SOURCE_COACH = 2;
    private static final int SOURCE_ADMIN = 4;
    private static final int CANCEL_MEMBER = 1;
    private static final int CANCEL_COACH = 2;
    private static final int CANCEL_SYSTEM = 3;
    private static final int CANCEL_ADMIN = 4;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private PtPrivateAppointmentDao ptPrivateAppointmentDao;
    @Autowired
    private PtMemberPrivateBenefitDao ptMemberPrivateBenefitDao;
    @Autowired
    private MemberPrivateBenefitService memberPrivateBenefitService;
    @Autowired
    private MonthlyCommissionSettlementService monthlyCommissionSettlementService;
    @Autowired
    private CoachApiDao coachApiDao;
    @Autowired
    private UserInfoMapper userInfoMapper;
    @Autowired
    private PtPrivateOrderDao ptPrivateOrderDao;
    @Autowired
    private SysCoachFeeRuleService sysCoachFeeRuleService;
    @Autowired
    private SysCoachTradeDetailService sysCoachTradeDetailService;

    @Override
    public List<PtCoachOption> coaches(Long memberId, Long benefitId) {
        PtMemberPrivateBenefitEntity benefit = checkOwnBenefit(memberId, benefitId);
        // 按商品适用门店、教练正常状态和排班筛选授课人；商品销售人名单不参与预约。
        List<PtCoachOption> coaches = listBenefitCoaches(benefit);
        if (benefit.getCoachId() == null) {
            return coaches;
        }
        // 所属服务人只有满足商品、门店及启用排班条件时才优先展示。
        List<PtCoachOption> options = new ArrayList<PtCoachOption>();
        for (PtCoachOption coach : coaches) {
            if (benefit.getCoachId().equals(coach.getId())) {
                options.add(0, coach);
            } else {
                options.add(coach);
            }
        }
        return options;
    }

    @Override
    public List<Map<String, Object>> stores(Long memberId, Long benefitId, Long coachId) {
        PtMemberPrivateBenefitEntity benefit = checkOwnBenefit(memberId, benefitId);
        validateMemberTeachingCoach(benefit, coachId);
        // 门店候选不绑定具体日期，避免把“当天无排班”误判成“教练不支持该门店”。
        return coachApiDao.queryBookingStores(benefit.getProductId(), coachId);
    }

    @Override
    public List<PtAvailableSlotVo> slots(Long memberId, Long benefitId, Long coachId, Long storeId, String date) {
        PtMemberPrivateBenefitEntity benefit = checkOwnBenefit(memberId, benefitId);
        validateMemberTeachingCoach(benefit, coachId);
        return availableBenefitSlots(benefit, coachId, storeId, date);
    }

    private List<PtAvailableSlotVo> availableBenefitSlots(PtMemberPrivateBenefitEntity benefit,
                                                         Long coachId, Long storeId, String date) {
        PtProduct product = loadProductRule(benefit.getProductId());
        LocalDate targetDate = parseDate(date);
        if (PrivateContractDates.expired(benefit.getExpireAt(), targetDate)) {
            return java.util.Collections.emptyList();
        }
        return buildAvailableSlots(product, coachId, storeId, targetDate, date);
    }

    private List<PtAvailableSlotVo> buildAvailableSlots(PtProduct product, Long coachId, Long storeId,
                                                        LocalDate targetDate, String date) {
        List<PtScheduleWindowVo> windows = ptPrivateAppointmentDao.querySchedules(
                product.getId(), coachId, targetDate.getDayOfWeek().getValue(), storeId);
        List<PtAvailableSlotVo> result = new ArrayList<>();
        int cap = capacityOf(product);
        LocalDateTime cutoff = LocalDateTime.now().plusHours(latestBookingHoursOf(product));
        for (SlotPoint sp : sliceWindows(windows, product, targetDate, cutoff)) {
            String conflictStart = conflictStartTime(sp.startTime, product);
            String conflictEnd = conflictEndTime(sp.endTime, product);
            // 多门店锁店：若教练在其它门店该时段已有有效预约，则当前门店不再展示该时段
            if (ptPrivateAppointmentDao.countOccupiedOtherStore(coachId, date, conflictStart, conflictEnd, sp.storeId) > 0) {
                continue;
            }
            // 快捷时段和自定义时间共用“课程时长 + 预约间隔”冲突口径，避免列表显示可约但提交失败。
            int used = ptPrivateAppointmentDao.countOccupied(coachId, date, conflictStart, conflictEnd);
            int remain = cap - used;
            if (remain > 0) {
                PtAvailableSlotVo vo = new PtAvailableSlotVo();
                vo.setStoreId(sp.storeId);
                vo.setDate(date);
                vo.setStartTime(sp.startTime.format(TIME_FMT));
                vo.setEndTime(sp.endTime.format(TIME_FMT));
                vo.setScheduleStartTime(sp.scheduleStartTime.format(TIME_FMT));
                vo.setScheduleEndTime(sp.scheduleEndTime.format(TIME_FMT));
                vo.setCapacity(cap);
                vo.setRemaining(remain);
                result.add(vo);
            }
        }
        return result;
    }

    @Override
    public Map<String, Object> book(Long memberId, Long benefitId, Long coachId, Long storeId,
                                    String date, String startTime, String endTime) {
        PtMemberPrivateBenefitEntity benefit = checkOwnBenefit(memberId, benefitId);
        validateMemberTeachingCoach(benefit, coachId);
        return doBook(benefit, coachId, storeId, date, startTime, endTime, memberId, false, SOURCE_MEMBER);
    }

    @Override
    public List<PtCoachOption> coachBookingCoaches(Long userId, Long benefitId) {
        PtMemberPrivateBenefitEntity benefit = checkCoachBookingBenefit(userId, benefitId);
        // 本人排在首位作为默认值，其他授课教练按商品可约范围提供。
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        if (coach == null || !(coach.get("id") instanceof Number)) {
            throw new RRException("教练身份已变更，请刷新后重试");
        }
        Long actingCoachId = ((Number) coach.get("id")).longValue();
        List<PtCoachOption> options = new ArrayList<PtCoachOption>();
        for (PtCoachOption candidate : listBenefitCoaches(benefit)) {
            if (actingCoachId.equals(candidate.getId())) {
                options.add(0, candidate);
            } else {
                options.add(candidate);
            }
        }
        return options;
    }

    @Override
    public List<Map<String, Object>> coachBookingStores(Long userId, Long benefitId, Long coachId) {
        PtMemberPrivateBenefitEntity benefit = checkCoachBookingBenefit(userId, benefitId);
        validateDelegateTeachingCoach(benefit, coachId);
        return coachApiDao.queryBookingStores(benefit.getProductId(), coachId);
    }

    @Override
    public List<PtAvailableSlotVo> coachBookingSlots(Long userId, Long benefitId, Long coachId, Long storeId, String date) {
        PtMemberPrivateBenefitEntity benefit = checkCoachBookingBenefit(userId, benefitId);
        validateDelegateTeachingCoach(benefit, coachId);
        List<PtAvailableSlotVo> slots = availableBenefitSlots(benefit, coachId, storeId, date);
        // 教练代约支持补录已过去的时间：今天及以前追加一个可自由调整开始时间的补录时段（排班校验在 doBook 中对过去时间豁免）。
        LocalDate targetDate = parseDate(date);
        if (!targetDate.isAfter(LocalDate.now())
                && !PrivateContractDates.expired(benefit.getExpireAt(), targetDate)
                && coachApiDao.queryProductStoreIds(benefit.getProductId()).contains(storeId)
                && coachApiDao.queryCoachStoreIds(coachId).contains(storeId)) {
            int duration = durationMinutesOf(loadProductRule(benefit.getProductId()));
            LocalTime start = LocalTime.of(9, 0);
            PtAvailableSlotVo vo = new PtAvailableSlotVo();
            vo.setStoreId(storeId);
            vo.setDate(date);
            vo.setStartTime(start.format(TIME_FMT));
            vo.setEndTime(start.plusMinutes(duration).format(TIME_FMT));
            vo.setScheduleStartTime("00:00");
            vo.setScheduleEndTime("23:59");
            vo.setCapacity(1);
            vo.setRemaining(1);
            slots = new ArrayList<>(slots);
            slots.add(vo);
        }
        return slots;
    }

    @Override
    public Map<String, Object> bookForMember(Long userId, Long benefitId, Long coachId, Long storeId,
                                             String date, String startTime, String endTime) {
        PtMemberPrivateBenefitEntity benefit = checkCoachBookingBenefit(userId, benefitId);
        // 公共服务入口受现有 REQUIRED 事务保护，直接生成已预约记录并冻结课时，无会员确认步骤。
        validateDelegateTeachingCoach(benefit, coachId);
        return doBook(benefit, coachId, storeId, date, startTime, endTime, userId, true, SOURCE_COACH);
    }

    /** 操作人已按权益服务人员校验，切换的授课人必须属于商品可约范围。 */
    private void validateDelegateTeachingCoach(PtMemberPrivateBenefitEntity benefit, Long coachId) {
        validateMemberTeachingCoach(benefit, coachId);
    }

    private PtMemberPrivateBenefitEntity checkCoachBookingBenefit(Long userId, Long benefitId) {
        if (userId == null || benefitId == null || benefitId <= 0) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        if (coach == null || !(coach.get("id") instanceof Number)
                || !(coach.get("coachType") instanceof Number)
                || ((Number) coach.get("coachType")).intValue() < 1
                || ((Number) coach.get("coachType")).intValue() > 3) {
            throw new RRException("当前账号未绑定正常状态的教练");
        }
        Long coachId = ((Number) coach.get("id")).longValue();
        PtMemberPrivateBenefitEntity benefit = ptMemberPrivateBenefitDao.queryObject(benefitId);
        // 不接受客户端指定会员或操作教练；额外服务人员只获得明确分配的权益权限。
        if (benefit == null || coachApiDao.countCoachBenefitAccess(coachId, benefitId) != 1) {
            throw new RRException("只能为本人服务的会员权益约课");
        }
        return checkOwnBenefit(benefit.getMemberId(), benefitId);
    }

    @Override
    public void cancelByMember(Long memberId, String appointmentNo, String cancelReason) {
        if (memberId == null || appointmentNo == null || appointmentNo.trim().isEmpty()) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.selectByNo(appointmentNo.trim());
        // 越权(非本人)按不存在返回,不暴露他人预约
        if (apt == null || !memberId.equals(apt.getMemberId())) {
            throw new RRException("预约不存在");
        }
        if (Integer.valueOf(2).equals(apt.getAppointmentStatus())) {
            return; // 已取消,幂等成功
        }
        if (!Integer.valueOf(1).equals(apt.getAppointmentStatus())
                && !Integer.valueOf(STATUS_PENDING_CONFIRM).equals(apt.getAppointmentStatus())) {
            throw new RRException("该预约已完成或已处理，不可取消");
        }
        // 无责取消窗口:距开课 >= latest_free_cancel_hours;一期口径超窗直接拒绝(详细文档 4.3)
        PtProduct product = loadProductRule(apt.getProductId());
        int freeCancelHours = product.getLatestFreeCancelHours() == null ? 2 : product.getLatestFreeCancelHours();
        LocalDateTime classStart = LocalDateTime.of(parseDate(apt.getAppointmentDate()),
                parseTime(apt.getStartTime()));
        if (LocalDateTime.now().plusHours(freeCancelHours).isAfter(classStart)) {
            throw new RRException(CodeAndMsg.ERROR_CANCEL_WINDOW);
        }
        doCancel(apt, cancelReason, CANCEL_MEMBER, memberId);
    }

    @Override
    public PageUtils myList(Map<String, Object> params) {
        Query query = new Query(params);
        List<PtPrivateAppointmentEntity> list = ptPrivateAppointmentDao.queryMyList(query);
        int total = ptPrivateAppointmentDao.countMyList(query);
        return new PageUtils(list, total, query.getLimit(), query.getPage());
    }

    @Override
    public Map<String, Object> coachWorkbench(Long userId, String date) {
        return coachWorkbench(userId, date, null, null, null);
    }

    @Override
    public Map<String, Object> coachWorkbench(Long userId, String date, String startDate, String endDate, String memberPhone) {
        String todayStr = LocalDate.now().format(DATE_FMT);
        String fallbackDate = (date == null || date.trim().isEmpty()) ? todayStr : date.trim();
        String normStart = (startDate == null || startDate.trim().isEmpty()) ? null : startDate.trim();
        String normEnd = (endDate == null || endDate.trim().isEmpty()) ? null : endDate.trim();
        if (normStart == null && normEnd == null) {
            normStart = fallbackDate;
            normEnd = fallbackDate;
        } else if (normStart == null) {
            normStart = normEnd;
        } else if (normEnd == null) {
            normEnd = normStart;
        }
        LocalDate parsedStart;
        LocalDate parsedEnd;
        try {
            parsedStart = LocalDate.parse(normStart, DATE_FMT);
            parsedEnd = LocalDate.parse(normEnd, DATE_FMT);
        } catch (java.time.format.DateTimeParseException e) {
            throw new RRException("上课日期格式不正确");
        }
        if (parsedStart.isAfter(parsedEnd)) {
            throw new RRException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(parsedStart, parsedEnd) > 366) {
            throw new RRException("查询日期范围不能超过一年");
        }
        String normPhone = memberPhone == null ? null : memberPhone.trim();
        if (normPhone != null && normPhone.isEmpty()) {
            normPhone = null;
        }
        if (normPhone != null && normPhone.length() > 30) {
            throw new RRException("会员手机号长度不能超过30位");
        }

        Map<String, Object> result = new HashMap<>();
        result.put("startDate", normStart);
        result.put("endDate", normEnd);
        result.put("memberPhone", normPhone == null ? "" : normPhone);
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        if (coach == null) {
            result.put("isCoach", false);
            result.put("coach", null);
            result.put("stats", java.util.Collections.emptyMap());
            result.put("todayAppointments", java.util.Collections.emptyList());
            result.put("appointments", java.util.Collections.emptyList());
            result.put("totalCount", 0);
            return result;
        }
        // coachId 必须由 token 对应的 userId 反查得到，不信任客户端入参。
        Long coachId = ((Number) coach.get("id")).longValue();
        result.put("isCoach", true);
        result.put("coach", coach);
        result.put("stats", coachApiDao.queryCoachHomeStats(coachId));
        result.put("pendingAppointments", ptPrivateAppointmentDao.queryPendingByCoach(coachId));
        List<PtPrivateAppointmentEntity> matchedAppointments =
                ptPrivateAppointmentDao.queryByCoachRange(coachId, normStart, normEnd, normPhone);
        result.put("todayAppointments", matchedAppointments);
        // 保留旧字段，避免已接入 coachWorkbench 的调用方因响应字段消失而报错。
        result.put("appointments", matchedAppointments);
        result.put("totalCount", matchedAppointments == null ? 0 : matchedAppointments.size());
        return result;
    }

    @Override
    public void finishAppointment(Long appointmentId, Long operatorId) {
        if (appointmentId == null) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.selectForUpdate(appointmentId);
        if (apt == null) {
            throw new RRException("预约不存在");
        }
        if (Integer.valueOf(3).equals(apt.getAppointmentStatus())) {
            return; // 已完成,幂等成功不重复扣
        }
        if (LocalDateTime.now().isBefore(LocalDateTime.of(parseDate(apt.getAppointmentDate()), parseTime(apt.getStartTime())).minusMinutes(30))) {
            throw new RRException("尚未进入签课时间，开课前30分钟可签课");
        }
        // 条件 UPDATE 1→3 幂等闸:0行=已被并发处理或状态不允许
        if (ptPrivateAppointmentDao.finishAppointment(appointmentId, operatorId) == 0) {
            PtPrivateAppointmentEntity again = ptPrivateAppointmentDao.queryObject(appointmentId);
            if (again != null && Integer.valueOf(3).equals(again.getAppointmentStatus())) {
                return; // 并发下已被别人核销,幂等成功
            }
            throw new RRException("仅已预约状态可完成核销");
        }
        // 仅正常核销触发生效，不能放入公共扣课方法，否则爽约扣课也会提前生效。
        boolean newSettlement = privateSettlementService.completeLesson(apt);
        PtPrivateOrderEntity order = newSettlement ? ptPrivateOrderDao.queryObject(apt.getOrderId()) : null;
        // 新版按节课及特殊节次套餐也有七天等待期，首次签课须提前生效；周期课由结算周期激活，赠课保留继承的有效期。
        if (!newSettlement || (order != null
                && (Integer.valueOf(1).equals(order.getSettlementMode()) || Integer.valueOf(3).equals(order.getSettlementMode()))
                && !Integer.valueOf(1).equals(order.getOrderSource()))) {
            memberPrivateBenefitService.activateOnFirstCompletion(apt.getBenefitId());
        }
        // 冻结转已用(第11步,同事务)
        memberPrivateBenefitService.finish(apt.getBenefitId(), lessonOf(apt));
        if (!newSettlement) settlePerLessonCommission(apt);
    }

    /**
     * 课程实际完成后结算实际授课教练：包月课程只走教练包月配置，其他课程继续走普通分成规则。
     */
    private void settlePerLessonCommission(PtPrivateAppointmentEntity apt) {
        PtPrivateOrderEntity order = ptPrivateOrderDao.queryObject(apt.getOrderId());
        if (order == null || apt.getCoachId() == null) {
            return;
        }
        // 赠送订单金额为零且明确不进入任何提成链路，固定课时费规则也必须跳过。
        if (Integer.valueOf(1).equals(order.getOrderSource())) {
            return;
        }
        if (Long.valueOf(3L).equals(order.getProductTypeId())) {
            // 包月课不再逐节发放；权益用完时在订单维度汇总全部实际上课教练后统一结算。
            monthlyCommissionSettlementService.settleIfClosed(apt.getBenefitId());
            return;
        }
        if (order.getLessonCount() == null || order.getLessonCount() <= 0) {
            return;
        }
        PtCoachFeeRuleEntity rule = sysCoachFeeRuleService.matchFeeRuleByProductType(
                apt.getCoachId(), order.getProductTypeId(), order.getStoreId(), 1);
        if (rule == null) {
            return;
        }
        int lessonCount = lessonOf(apt);
        BigDecimal paidAmount = order.getPaidAmount() == null ? BigDecimal.ZERO : order.getPaidAmount();
        BigDecimal refundAmount = order.getRefundAmount() == null ? BigDecimal.ZERO : order.getRefundAmount();
        BigDecimal lessonIncome = paidAmount.subtract(refundAmount)
                .divide(new BigDecimal(order.getLessonCount()), 8, RoundingMode.HALF_UP)
                .multiply(new BigDecimal(lessonCount));
        BigDecimal commission;
        Double percent = null;
        if (rule.getCommissionRate() != null && rule.getCommissionRate().compareTo(BigDecimal.ZERO) > 0) {
            commission = lessonIncome.multiply(rule.getCommissionRate())
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            percent = rule.getCommissionRate().doubleValue();
        } else if (rule.getLessonFee() != null && rule.getLessonFee().compareTo(BigDecimal.ZERO) > 0) {
            // 历史固定课时费规则继续可结算，编辑后会转为新的百分比规则。
            commission = rule.getLessonFee().multiply(new BigDecimal(lessonCount))
                    .setScale(2, RoundingMode.HALF_UP);
        } else {
            return;
        }
        SysCoachTradeDetailEntity detail = new SysCoachTradeDetailEntity();
        detail.setCoachId(apt.getCoachId());
        detail.setTradeType(1);
        detail.setMoney(commission);
        detail.setOrigMoney(lessonIncome.setScale(2, RoundingMode.HALF_UP));
        detail.setPercent(percent);
        detail.setTransactionNumber("PT_LESSON_" + apt.getId());
        detail.setOrderNo(order.getOrderNo());
        detail.setStatus(1);
        detail.setTransactionTime(new Date());
        detail.setCreateTime(new Date());
        sysCoachTradeDetailService.save(detail);
    }

    @Override
    public void cancelByAdmin(Long appointmentId, String cancelReason, Long operatorId) {
        if (appointmentId == null) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.selectForUpdate(appointmentId);
        if (apt == null) {
            throw new RRException("预约不存在");
        }
        if (Integer.valueOf(2).equals(apt.getAppointmentStatus())) {
            return; // 已取消,幂等成功
        }
        if (!Integer.valueOf(1).equals(apt.getAppointmentStatus())
                && !Integer.valueOf(STATUS_PENDING_CONFIRM).equals(apt.getAppointmentStatus())) {
            throw new RRException("该预约已完成或已处理，不可取消");
        }
        // 后台取消不受无责窗口限制(窗口只约束会员自助取消)
        doCancel(apt, cancelReason, CANCEL_ADMIN, operatorId);
    }

    @Override
    public List<PtAvailableSlotVo> coachBookAvailableSlots(Long productId, Long coachId, Long storeId, String date) {
        if (productId == null || coachId == null || storeId == null || date == null || date.trim().isEmpty()) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        // 后台代约面向会员已购课程，读取商品预约规则时不过滤上下架状态。
        PtProduct product = loadProductRule(productId);
        if (!coachApiDao.queryProductStoreIds(productId).contains(storeId)) {
            throw new RRException("该门店不在商品适用门店范围内");
        }
        if (!coachApiDao.queryCoachStoreIds(coachId).contains(storeId)) {
            throw new RRException("该教练不属于所选门店");
        }
        if (coachApiDao.countBookableCoach(productId, null, coachId) == 0) {
            throw new RRException("该教练当前不可预约此商品");
        }
        String normalizedDate = date.trim();
        LocalDate targetDate = parseDate(normalizedDate);
        return buildAvailableSlots(product, coachId, storeId, targetDate, normalizedDate);
    }

    @Override
    public Map<String, Object> coachBook(Long coachId, Long memberId, Long productId, Long storeId,
                                         String date, String startTime, String endTime, Long operatorId) {
        if (coachId == null || memberId == null || productId == null || storeId == null || operatorId == null) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        UserInfo member = userInfoMapper.selectByPrimaryKey(memberId);
        if (member == null) {
            throw new RRException("会员不存在");
        }
        // 管理员已选择并校验上课门店，会员当前门店及销售/服务人不限制授课人。
        PtMemberPrivateBenefitEntity benefit = ptPrivateAppointmentDao.selectUsableBenefit(memberId, productId);
        if (benefit == null) {
            throw new RRException(CodeAndMsg.ERROR_LESSON_NOT_ENOUGH);
        }
        validateMemberTeachingCoach(benefit, coachId);
        return doBook(benefit, coachId, storeId, date, startTime, endTime, operatorId, true, SOURCE_ADMIN);
    }

    @Override
    public void markNoShow(Long appointmentId) {
        if (appointmentId == null) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.queryObject(appointmentId);
        // 不存在或已非"已预约"(被人工核销/取消/上轮已置爽约):幂等静默返回,不动账本
        if (apt == null || Integer.valueOf(AUTO_PROCESS_ENABLED).equals(apt.getAutoProcess())
                || !Integer.valueOf(1).equals(apt.getAppointmentStatus())) {
            return;
        }
        // no_show_deduct 快照取商品规则行(与预约/取消规则同源);null 按 DDL 默认 1 扣课
        PtProduct product = loadProductRule(apt.getProductId());
        boolean deduct = product.getNoShowDeduct() == null
                || Integer.valueOf(1).equals(product.getNoShowDeduct());
        // 条件 UPDATE 1→4 幂等闸:与人工完成(1→3)/取消(1→2)互斥,0行=已被并发处理,幂等返回
        if (ptPrivateAppointmentDao.markNoShow(appointmentId) == 0) {
            return;
        }
        // 账本联动(第11步,同事务):扣课=等价 finish(frozen→used),不扣=等价 cancel(frozen→remaining)
        if (deduct) {
            memberPrivateBenefitService.finish(apt.getBenefitId(), lessonOf(apt));
        } else {
            memberPrivateBenefitService.cancel(apt.getBenefitId(), lessonOf(apt));
        }
    }

    @Override
    public void confirmByCoach(Long userId, Long appointmentId) {
        if (appointmentId == null) throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.queryObject(appointmentId);
        Long coachId = coach == null ? null : ((Number) coach.get("id")).longValue();
        if (apt == null || coachId == null || !coachId.equals(apt.getCoachId())) {
            throw new RRException("只能确认本人授课的预约");
        }
        if (!Integer.valueOf(AUTO_PROCESS_ENABLED).equals(apt.getAutoProcess())) throw new RRException("旧预约无需确认");
        if (Integer.valueOf(1).equals(apt.getAppointmentStatus())) return;
        // 时间条件也在 SQL 内检查，防止确认与到时取消竞争时出现过期确认。
        if (ptPrivateAppointmentDao.confirmByCoach(appointmentId, coachId, userId) == 0) {
            PtPrivateAppointmentEntity latest = ptPrivateAppointmentDao.queryObject(appointmentId);
            if (latest != null && Integer.valueOf(1).equals(latest.getAppointmentStatus())) return;
            throw new RRException("预约已处理或已到开课时间，不能确认");
        }
    }

    @Override
    public void cancelByCoach(Long userId, Long appointmentId, String cancelReason) {
        if (userId == null || appointmentId == null) throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.selectForUpdate(appointmentId);
        Long coachId = coach == null ? null : ((Number) coach.get("id")).longValue();
        if (apt == null || coachId == null || !coachId.equals(apt.getCoachId())) {
            throw new RRException("只能取消本人授课的预约");
        }
        if (Integer.valueOf(2).equals(apt.getAppointmentStatus())) return;
        if (!Integer.valueOf(1).equals(apt.getAppointmentStatus())
                && !Integer.valueOf(STATUS_PENDING_CONFIRM).equals(apt.getAppointmentStatus())) {
            throw new RRException("该预约已完成或已处理，不可取消");
        }
        doCancel(apt, cancelReason, CANCEL_COACH, userId);
    }

    @Override
    public void processAutomaticAppointment(Long appointmentId) {
        // 由定时任务经 Spring 代理进入 REQUIRED 事务；同条预约的状态与账本一起提交。
        PtPrivateAppointmentEntity apt = ptPrivateAppointmentDao.selectForUpdate(appointmentId);
        if (apt == null || !Integer.valueOf(AUTO_PROCESS_ENABLED).equals(apt.getAutoProcess())) return;
        LocalDateTime now = LocalDateTime.now();
        LocalDate date = parseDate(apt.getAppointmentDate());
        if (Integer.valueOf(STATUS_PENDING_CONFIRM).equals(apt.getAppointmentStatus()) &&
                !now.isBefore(LocalDateTime.of(date, parseTime(apt.getStartTime())))) {
            doCancel(apt, "开课前教练未确认，系统自动取消", CANCEL_SYSTEM, null);
        }
    }

    @Override
    public void signByMember(Long memberId, Long appointmentId, String code) {
        if (memberId == null) throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        Long storeId = privateSignCodeService.validate(code);
        PtPrivateAppointmentEntity apt = appointmentId == null
                ? ptPrivateAppointmentDao.selectSignCandidateForUpdate(memberId, storeId)
                : ptPrivateAppointmentDao.selectForUpdate(appointmentId);
        if (apt == null || !memberId.equals(apt.getMemberId())) {
            throw new RRException("当前门店没有可签课的预约");
        }
        if (!storeId.equals(apt.getStoreId())) throw new RRException("请扫描本次上课门店的签课码");
        if (Integer.valueOf(3).equals(apt.getAppointmentStatus())) return;
        if (!Integer.valueOf(1).equals(apt.getAppointmentStatus())) throw new RRException("仅教练已确认的预约可以签课");
        LocalDateTime now = LocalDateTime.now();
        LocalDate date = parseDate(apt.getAppointmentDate());
        if (now.isBefore(LocalDateTime.of(date, parseTime(apt.getStartTime())).minusMinutes(30)) ||
                now.isAfter(LocalDateTime.of(date, parseTime(apt.getEndTime())).plusMinutes(30))) {
            throw new RRException("请在开课前30分钟至下课后30分钟内扫码签课");
        }
        // 与扫码入口处于同一个 REQUIRED 事务，行锁和状态更新保证扫码/人工签课不重复扣课。
        // 扫码入口通常不传 appointmentId，而是由门店动态码反查当前可签预约；
        // 核销必须使用反查出的真实预约ID，不能继续传原始空参数。
        finishAppointment(apt.getId(), memberId);
    }

    /* ==================== 私有主流程 ==================== */

    /**
     * 预约主流程(单事务):时段合法性 → 会员行锁判固定周期上限 → 路线A预约行锁
     * → 同一口径 COUNT 判余量 → INSERT 占位(路线B) → freeze。
     */
    private Map<String, Object> doBook(PtMemberPrivateBenefitEntity benefit, Long coachId, Long storeId,
                                       String date, String startTime, String endTime, Long createdBy,
                                       boolean coachBooking, int sourceType) {
        if (coachId == null || storeId == null) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        // 权益操作权限由各入口校验；此处使用实际授课教练校验排班，服务人不随代约切换。
        // 剩余课时前置校验(freeze 锁内还会复核,这里给出更早更准的错误码)
        if (!Integer.valueOf(2).equals(benefit.getLessonLimitType())
                && (benefit.getRemainingLessons() == null || benefit.getRemainingLessons() < 1)) {
            throw new RRException(CodeAndMsg.ERROR_LESSON_NOT_ENOUGH);
        }
        PtProduct product = loadProductRule(benefit.getProductId());
        LocalDate targetDate = parseDate(date);
        LocalTime reqStart = parseTime(startTime);
        LocalTime reqEnd = parseTime(endTime);
        if (!reqStart.isBefore(reqEnd)) {
            throw new RRException("结束时间必须晚于开始时间");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime classStart = LocalDateTime.of(targetDate, reqStart);
        // 管理端代预约（后台 / 管理端小程序，SOURCE_ADMIN）不能预约已过去的时间段；仅教练端代约保留补录。
        boolean adminBackfill = sourceType == SOURCE_COACH && classStart.isBefore(now);

        if (adminBackfill) {
            // 教练端代约支持补录已过去的任意时间段（管理端代预约与会员自助禁止）
            if (!coachApiDao.queryProductStoreIds(product.getId()).contains(storeId)) {
                throw new RRException("该门店不在商品适用门店范围内");
            }
            if (!coachApiDao.queryCoachStoreIds(coachId).contains(storeId)) {
                throw new RRException("该教练不属于所选门店");
            }
        } else {
            // 允许用户在教练启用排班窗口内精确到分钟调整开始时间，但课程时长不允许改变。
            List<PtScheduleWindowVo> windows = ptPrivateAppointmentDao.querySchedules(
                    product.getId(), coachId, targetDate.getDayOfWeek().getValue(), storeId);
            int durationMinutes = durationMinutesOf(product);
            if (!isCustomTimeWithinSchedule(windows, storeId, reqStart, reqEnd, durationMinutes)) {
                throw new RRException("所选时间必须完整处于教练上课时间内，且课程时长不能修改");
            }
        }
        if (PrivateContractDates.expired(benefit.getExpireAt(), targetDate)) {
            throw new RRException("该上课日期超出课程有效期，请先续期");
        }
        if (!adminBackfill) {
            // 会员自助与管理端代预约严禁预约已过去的时间段，并遵守商品最晚提前预约限制
            if (!classStart.isAfter(now)) {
                throw new RRException("不可预约已过去的时间段");
            }
            if (now.plusHours(latestBookingHoursOf(product)).isAfter(classStart)) {
                throw new RRException(CodeAndMsg.ERROR_SLOT_ILLEGAL);
            }
        }

        String normStart = reqStart.format(TIME_FMT);
        String normEnd = reqEnd.format(TIME_FMT);
        int lessonCount = 1;

        // 先锁会员行，串行化同会员跨教练/门店/权益的并发预约，防止同时突破周期上限。
        Long attendingMemberId = coachBooking ? benefit.getMemberId() : createdBy;
        // 共享人是实际上课者，原购买人和课时账本不变；按ID顺序锁双方，避免交叉共享时死锁。
        userInfoMapper.lockUser(Math.min(benefit.getMemberId(), attendingMemberId));
        if (!benefit.getMemberId().equals(attendingMemberId)) {
            userInfoMapper.lockUser(Math.max(benefit.getMemberId(), attendingMemberId));
            if (privateOrderAccountDao.canUse(benefit.getOrderId(), attendingMemberId) == 0) {
                throw new RRException("账号无法使用该课程，请联系管理员");
            }
        }
        int periodDays = lessonLimitPeriodDaysOf(product);
        // 等待期也可预约；尚未生效时以购买后权益创建日计算预约周期。
        Date periodAnchor = benefit.getEffectiveAt();
        if (periodAnchor == null || PrivateContractDates.date(periodAnchor).isAfter(LocalDate.now())) {
            periodAnchor = benefit.getCreatedAt();
        }
        LocalDate periodStart = lessonLimitPeriodStart(periodAnchor, targetDate, periodDays, adminBackfill);
        LocalDate periodEndExclusive = periodStart.plusDays(periodDays);
        int periodUsedLessons = 0;
        List<Integer> occupiedLessons = ptPrivateAppointmentDao.listBenefitPeriodLessonsForUpdate(
                benefit.getId(), periodStart.format(DATE_FMT), periodEndExclusive.format(DATE_FMT));
        for (Integer occupiedLesson : occupiedLessons) {
            periodUsedLessons += occupiedLesson == null ? 1 : occupiedLesson;
        }
        int periodLessonLimit = dailyLessonLimitOf(product);
        if (periodUsedLessons + lessonCount > periodLessonLimit) {
            throw new RRException("该权益每" + periodDays + "天最多预约" + periodLessonLimit
                    + "节，本周期已预约" + periodUsedLessons + "节");
        }
        // 周期额度和每日额度独立校验；同会员行锁保证并发预约不能同时越过任一上限。
        List<Integer> todayLessons = ptPrivateAppointmentDao.listBenefitPeriodLessonsForUpdate(
                benefit.getId(), targetDate.format(DATE_FMT), targetDate.plusDays(1).format(DATE_FMT));
        int todayUsedLessons = 0;
        for (Integer occupiedLesson : todayLessons) {
            todayUsedLessons += occupiedLesson == null ? 1 : occupiedLesson;
        }
        int maxLessonsPerDay = product.getMaxLessonsPerDay() == null || product.getMaxLessonsPerDay() < 1
                ? 1 : product.getMaxLessonsPerDay();
        if (todayUsedLessons + lessonCount > maxLessonsPerDay) {
            throw new RRException("该权益每日最多预约" + maxLessonsPerDay + "节，今日已预约" + todayUsedLessons + "节");
        }

        // 路线A(主):锁同教练同日行,串行化后 COUNT 才可信;间隙锁保证"当日无记录"时也能拦并发插入
        ptPrivateAppointmentDao.lockCoachDay(coachId, date);
        int cap = capacityOf(product);
        String conflictStart = conflictStartTime(reqStart, product);
        String conflictEnd = conflictEndTime(reqEnd, product);
        // 多门店排班锁店：若该时段教练已在其它门店有预约，仅可在已预约门店继续约课
        if (ptPrivateAppointmentDao.countOccupiedOtherStore(coachId, date, conflictStart, conflictEnd, storeId) > 0) {
            throw new RRException("该教练在所选时段已在其他门店有预约，仅可在已预约门店约课");
        }
        // 自定义时间不能绕过商品的预约间隔：冲突检查向前、向后各扩展 gap 分钟。
        int used = ptPrivateAppointmentDao.countOccupied(coachId, date, conflictStart, conflictEnd);
        if (used >= cap) {
            throw new RRException(CodeAndMsg.ERROR_SLOT_TAKEN);
        }
        // 同会员同时段(跨教练)拦重复约
        if (ptPrivateAppointmentDao.countMemberOverlap(attendingMemberId, date, normStart, normEnd) > 0) {
            throw new RRException("该时段已有您的预约，请勿重复预约");
        }

        PtPrivateAppointmentEntity apt = new PtPrivateAppointmentEntity();
        apt.setAppointmentNo(genAppointmentNo());
        apt.setOrderId(benefit.getOrderId());
        apt.setBenefitId(benefit.getId());
        apt.setMemberId(attendingMemberId);
        apt.setProductId(benefit.getProductId());
        apt.setCoachId(coachId);
        apt.setStoreId(storeId);
        apt.setAppointmentDate(date);
        apt.setStartTime(normStart);
        apt.setEndTime(normEnd);
        apt.setLessonCount(lessonCount);
        boolean requiresCoachConfirmation = !coachBooking
                && Integer.valueOf(COACH_CONFIRM_REQUIRED).equals(product.getCoachConfirmRequired());
        apt.setAppointmentStatus(requiresCoachConfirmation ? STATUS_PENDING_CONFIRM : STATUS_BOOKED);
        apt.setAutoProcess(AUTO_PROCESS_ENABLED);
        apt.setSourceType(sourceType);
        apt.setCreatedBy(createdBy);
        apt.setUpdatedBy(createdBy);
        // 路线B(加固,仅一对一):slot_key=coachId:date:startTime,uk_pt_appt_slot 兜底;一对多置 NULL
        if (Integer.valueOf(1).equals(product.getServiceType())) {
            apt.setSlotKey(coachId + ":" + date + ":" + normStart);
        }
        try {
            ptPrivateAppointmentDao.save(apt);
        } catch (DuplicateKeyException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("uk_pt_appt_slot")) {
                // 路线B兜底命中:并发第二单撞唯一键=时段已被占
                throw new RRException(CodeAndMsg.ERROR_SLOT_TAKEN);
            }
            // 撞的是 appointment_no 唯一键:换号重试一次(全局单号约定)
            apt.setAppointmentNo(genAppointmentNo());
            ptPrivateAppointmentDao.save(apt);
        }
        // 冻结课时(第11步,同事务;权益行锁在会员行和预约表锁之后取得)
        memberPrivateBenefitService.freeze(benefit.getId(), lessonCount);
        // freeze 已持权益行锁；所有会员预约和教练代约都在此处以当前读复核计划请假。
        if (ptMemberPrivateBenefitDao.lockPauseConflict(benefit.getId(),
                date + " " + normStart + ":00", date + " " + normEnd + ":00") != null) {
            throw new RRException("当前正在请假或所选上课时间与请假时间重叠，请重新选择");
        }

        Map<String, Object> result = new HashMap<>();
        result.put("appointmentId", apt.getId());
        result.put("appointmentNo", apt.getAppointmentNo());
        result.put("appointmentStatus", apt.getAppointmentStatus());
        return result;
    }

    /** 取消落库 + 解冻(会员/后台共用;窗口校验由调用方前置) */
    private void doCancel(PtPrivateAppointmentEntity apt, String cancelReason,
                          int cancelActorType, Long cancelActorId) {
        // 条件 UPDATE 已预约/待确认→已取消，清 slot_key 释放占位；更新成功才解冻课时。
        if (ptPrivateAppointmentDao.cancelAppointment(apt.getId(), cancelReason, cancelActorType, cancelActorId) == 0) {
            PtPrivateAppointmentEntity again = ptPrivateAppointmentDao.queryObject(apt.getId());
            if (again != null && Integer.valueOf(2).equals(again.getAppointmentStatus())) {
                return; // 并发下已被取消,幂等成功
            }
            throw new RRException("该预约已完成或已处理，不可取消");
        }
        // 冻结回剩余(第11步,同事务)
        memberPrivateBenefitService.cancel(apt.getBenefitId(), lessonOf(apt));
    }

    /** 权益归属与状态校验:属本人、status=1 生效中、未过期 */
    private PtMemberPrivateBenefitEntity checkOwnBenefit(Long memberId, Long benefitId) {
        if (memberId == null || benefitId == null) {
            throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        }
        PtMemberPrivateBenefitEntity benefit = ptMemberPrivateBenefitDao.queryObject(benefitId);
        if (benefit == null || (!memberId.equals(benefit.getMemberId()) &&
                privateOrderAccountDao.canUse(benefit.getOrderId(), memberId) == 0)) {
            // 越权按不存在返回
            throw new RRException(CodeAndMsg.ERROR_BENEFIT_NOT_EXIST);
        }
        if (!Integer.valueOf(1).equals(benefit.getStatus())) {
            throw new RRException(CodeAndMsg.ERROR_BENEFIT_STATUS_ABNORMAL);
        }
        if (PrivateContractDates.expired(benefit.getExpireAt())) {
            throw new RRException(CodeAndMsg.ERROR_BENEFIT_EXPIRED);
        }
        return benefit;
    }

    /** 权益已由调用入口校验，教练候选不复用购课浏览的上架校验，下架不影响已购课程。 */
    private List<PtCoachOption> listBenefitCoaches(PtMemberPrivateBenefitEntity benefit) {
        loadProductRule(benefit.getProductId());
        return coachApiDao.queryBookableCoaches(benefit.getProductId(), null);
    }

    /** 会员可切换授课人，但不能越过本人权益、门店和商品的预约范围。 */
    private void validateMemberTeachingCoach(PtMemberPrivateBenefitEntity benefit, Long coachId) {
        if (coachId == null) throw new RRException(CodeAndMsg.ERROR_LACK_PARAM);
        // 购课门店和服务人不限制授课人；与候选列表一样按商品适用门店及排班校验。
        if (coachApiDao.countBookableCoach(benefit.getProductId(), null, coachId) == 0) {
            throw new RRException("所选教练不在该商品的可约范围内");
        }
    }

    /** 商品预约规则行(不过滤上架状态:下架不影响已购权益) */
    private PtProduct loadProductRule(Long productId) {
        PtProduct product = ptPrivateAppointmentDao.selectProductRule(productId);
        if (product == null) {
            throw new RRException(CodeAndMsg.ERROR_PRODUCT_NOT_EXIST);
        }
        return product;
    }

    /** 容量口径:一对一恒1,一对多取 booking_capacity(空按1) */
    private int capacityOf(PtProduct product) {
        if (Integer.valueOf(1).equals(product.getServiceType())) {
            return 1;
        }
        return product.getBookingCapacity() == null ? 1 : product.getBookingCapacity();
    }

    /** 历史商品或未迁移数据的空/异常周期按 1 天处理，保持原“每日上限”语义。 */
    private int lessonLimitPeriodDaysOf(PtProduct product) {
        return product.getLessonLimitPeriodDays() == null || product.getLessonLimitPeriodDays() < 1
                ? 1 : product.getLessonLimitPeriodDays();
    }

    /** 历史商品或未迁移数据的空/异常上限按 1 节处理，避免限制失效。 */
    private int dailyLessonLimitOf(PtProduct product) {
        return product.getDailyLessonLimit() == null || product.getDailyLessonLimit() < 1
                ? 1 : product.getDailyLessonLimit();
    }

    /**
     * 按权益生效日切分固定自然日周期。周期左闭右开，例如 8 月 10 日起每 30 天，
     * 第一期为 [8 月 10 日, 9 月 9 日)，9 月 9 日进入下一期。
     */
    static LocalDate lessonLimitPeriodStart(Date effectiveAt, LocalDate targetDate, int periodDays) {
        return lessonLimitPeriodStart(effectiveAt, targetDate, periodDays, false);
    }

    static LocalDate lessonLimitPeriodStart(Date effectiveAt, LocalDate targetDate, int periodDays, boolean allowBeforeEffective) {
        if (effectiveAt == null) {
            throw new RRException("权益生效时间缺失，无法计算预约周期");
        }
        if (targetDate == null || periodDays < 1) {
            throw new RRException("预约周期配置不合法");
        }
        LocalDate effectiveDate = new java.sql.Date(effectiveAt.getTime()).toLocalDate();
        long offsetDays = ChronoUnit.DAYS.between(effectiveDate, targetDate);
        if (offsetDays < 0) {
            if (!allowBeforeEffective) {
                throw new RRException("预约日期不能早于权益生效日期");
            }
            return effectiveDate.plusDays(Math.floorDiv(offsetDays, periodDays) * periodDays);
        }
        return effectiveDate.plusDays((offsetDays / periodDays) * periodDays);
    }

    private int latestBookingHoursOf(PtProduct product) {
        return product.getLatestBookingHours() == null ? 2 : product.getLatestBookingHours();
    }

    private int durationMinutesOf(PtProduct product) {
        int duration = product.getDurationMinutes() == null ? 60 : product.getDurationMinutes();
        if (duration <= 0) {
            throw new RRException("私教商品单节时长必须大于0分钟");
        }
        return duration;
    }

    private int bookingGapMinutesOf(PtProduct product) {
        int gap = product.getBookingGapMinutes() == null ? 0 : product.getBookingGapMinutes();
        if (gap < 0) {
            throw new RRException("私教预约间隔不能小于0分钟");
        }
        return gap;
    }

    /**
     * 自定义时间只能改开始分钟：门店必须一致，课程时长必须与商品一致，
     * 并且 [开始,结束] 必须完整落在同一段启用排班窗口内，不允许跨越中间的休息时段。
     */
    static boolean isCustomTimeWithinSchedule(List<PtScheduleWindowVo> windows, Long storeId,
                                              LocalTime reqStart, LocalTime reqEnd, int durationMinutes) {
        if (windows == null || storeId == null || reqStart == null || reqEnd == null
                || durationMinutes <= 0 || !reqStart.isBefore(reqEnd)
                || ChronoUnit.MINUTES.between(reqStart, reqEnd) != durationMinutes) {
            return false;
        }
        for (PtScheduleWindowVo window : windows) {
            if (window == null || !storeId.equals(window.getStoreId())) {
                continue;
            }
            LocalTime windowStart = LocalTime.parse(window.getStartTime(), TIME_FMT);
            LocalTime windowEnd = LocalTime.parse(window.getEndTime(), TIME_FMT);
            if (!reqStart.isBefore(windowStart) && !reqEnd.isAfter(windowEnd)) {
                return true;
            }
        }
        return false;
    }

    /** 预约间隔扩展后不能跨出当天，否则 MySQL TIME 回绕会让冲突判断失真。 */
    private String conflictStartTime(LocalTime startTime, PtProduct product) {
        int minuteOfDay = startTime.getHour() * 60 + startTime.getMinute();
        int adjusted = Math.max(0, minuteOfDay - bookingGapMinutesOf(product));
        return LocalTime.of(adjusted / 60, adjusted % 60).format(TIME_FMT);
    }

    private String conflictEndTime(LocalTime endTime, PtProduct product) {
        int minuteOfDay = endTime.getHour() * 60 + endTime.getMinute();
        int adjusted = Math.min(23 * 60 + 59, minuteOfDay + bookingGapMinutesOf(product));
        return LocalTime.of(adjusted / 60, adjusted % 60).format(TIME_FMT);
    }

    private int lessonOf(PtPrivateAppointmentEntity apt) {
        return apt.getLessonCount() == null ? 1 : apt.getLessonCount();
    }

    /**
     * 排班窗口切片(5.4):cursor 从窗口起点,每片 duration 分钟,片间隔 gap 分钟;
     * cutoff 非空时过滤开课时间早于 cutoff 的时段(slots 列表用),book 合法性校验传 null 不过滤,
     * 时间前置校验单独做,保证"切片合法"与"预约过近"两种错误可区分。
     */
    private List<SlotPoint> sliceWindows(List<PtScheduleWindowVo> windows, PtProduct product,
                                         LocalDate targetDate, LocalDateTime cutoff) {
        int duration = durationMinutesOf(product);
        int gap = bookingGapMinutesOf(product);
        List<SlotPoint> points = new ArrayList<>();
        for (PtScheduleWindowVo w : windows) {
            LocalDateTime windowStart = LocalDateTime.of(targetDate, parseTime(w.getStartTime()));
            LocalDateTime cursor = windowStart;
            LocalDateTime windowEnd = LocalDateTime.of(targetDate, parseTime(w.getEndTime()));
            if (!cursor.isBefore(windowEnd)) {
                throw new RRException("教练排班结束时间必须晚于开始时间");
            }
            // 使用带日期的时间推进，避免 LocalTime 超过午夜后回绕并形成无限循环。
            while (!cursor.plusMinutes(duration).isAfter(windowEnd)) {
                LocalDateTime slotStart = cursor;
                LocalDateTime slotEnd = cursor.plusMinutes(duration);
                if (cutoff == null || !slotStart.isBefore(cutoff)) {
                    points.add(new SlotPoint(w.getStoreId(), slotStart.toLocalTime(), slotEnd.toLocalTime(),
                            windowStart.toLocalTime(), windowEnd.toLocalTime()));
                }
                cursor = slotEnd.plusMinutes(gap);
            }
        }
        return points;
    }

    private LocalDate parseDate(String date) {
        try {
            return LocalDate.parse(date, DATE_FMT);
        } catch (Exception e) {
            throw new RRException("日期格式不合法，应为 yyyy-MM-dd");
        }
    }

    private LocalTime parseTime(String time) {
        try {
            return LocalTime.parse(time, TIME_FMT);
        } catch (Exception e) {
            throw new RRException("时间格式不合法，应为 HH:mm");
        }
    }

    /** 预约编号:PA + yyyyMMddHHmmss + 随机(全局单号约定 §0.6.2) */
    private String genAppointmentNo() {
        return "PA" + OrderNoGenerator.getOrderIdByTime();
    }

    /** 切片点(门店+起止时间),仅内部计算用 */
    private static class SlotPoint {
        final Long storeId;
        final LocalTime startTime;
        final LocalTime endTime;
        final LocalTime scheduleStartTime;
        final LocalTime scheduleEndTime;

        SlotPoint(Long storeId, LocalTime startTime, LocalTime endTime,
                  LocalTime scheduleStartTime, LocalTime scheduleEndTime) {
            this.storeId = storeId;
            this.startTime = startTime;
            this.endTime = endTime;
            this.scheduleStartTime = scheduleStartTime;
            this.scheduleEndTime = scheduleEndTime;
        }
    }
}
