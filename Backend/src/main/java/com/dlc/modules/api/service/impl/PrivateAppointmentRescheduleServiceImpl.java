package com.dlc.modules.api.service.impl;

import com.dlc.common.utils.PrivateContractDates;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.api.dao.PrivateAppointmentRescheduleDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.dao.UserInfoMapper;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.service.PrivateAppointmentRescheduleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 改签保留原预约和冻结课时，仅在事务内重新验证时段后移动原占位。 */
@Service("privateAppointmentRescheduleService")
public class PrivateAppointmentRescheduleServiceImpl implements PrivateAppointmentRescheduleService {
    private static final int BOOKED = 1;
    private static final int PENDING_CONFIRMATION = 5;
    private static final int MINUTES_PER_DAY = 24 * 60;
    // 阿里规约：严格校验日期、复用线程安全格式器，拒绝 2 月 30 日等被宽松解析的日期。
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);

    @Autowired private PtPrivateAppointmentDao appointmentDao;
    @Autowired private PtMemberPrivateBenefitDao benefitDao;
    @Autowired private UserInfoMapper userInfoMapper;
    @Autowired private CoachApiDao coachApiDao;
    @Autowired private PrivateAppointmentRescheduleDao rescheduleDao;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rescheduleByAdmin(Long appointmentId, String date, String startTime, Long operatorId, String storeIds) {
        PtPrivateAppointmentEntity snapshot = loadAppointment(appointmentId);
        checkStoreScope(snapshot, storeIds);
        reschedule(snapshot, date, startTime, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rescheduleByCoach(Long appointmentId, String date, String startTime, Long userId) {
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        PtPrivateAppointmentEntity snapshot = loadAppointment(appointmentId);
        if (coach == null || !(coach.get("id") instanceof Number)
                || !snapshot.getCoachId().equals(((Number) coach.get("id")).longValue())) {
            throw new RRException("只能改签本人授课的预约");
        }
        reschedule(snapshot, date, startTime, userId);
    }

    private void reschedule(PtPrivateAppointmentEntity snapshot, String date, String startTime, Long operatorId) {
        if (operatorId == null) throw new RRException("操作人不能为空");
        LocalDate targetDate = parseDate(date);
        LocalTime targetStart = parseTime(startTime);
        PtMemberPrivateBenefitEntity snapshotBenefit = benefitDao.queryObject(snapshot.getBenefitId());
        if (snapshotBenefit == null) throw new RRException("预约权益不存在");
        lockMembers(snapshotBenefit.getMemberId(), snapshot.getMemberId());
        PtProduct product = appointmentDao.selectProductRule(snapshot.getProductId());
        if (product == null) throw new RRException("预约商品不存在");
        int periodDays = positiveOrDefault(product.getLessonLimitPeriodDays(), 1);
        Date anchor = periodAnchor(snapshotBenefit);
        LocalDate periodStart = PrivateAppointmentServiceImpl.lessonLimitPeriodStart(anchor, targetDate, periodDays);
        LocalDate periodEnd = periodStart.plusDays(periodDays);
        // 与新建预约保持“会员行→权益周期预约行→教练日预约行→权益行”的锁顺序。
        List<Integer> occupiedLessons = appointmentDao.listBenefitPeriodLessonsForUpdate(
                snapshot.getBenefitId(), periodStart.format(DATE), periodEnd.format(DATE));
        lockCoachDates(snapshot.getCoachId(), snapshot.getAppointmentDate(), targetDate.format(DATE));
        PtPrivateAppointmentEntity current = appointmentDao.selectForUpdate(snapshot.getId());
        verifyUnchanged(snapshot, current);
        PtMemberPrivateBenefitEntity benefit = benefitDao.selectForUpdate(current.getBenefitId());
        checkBenefit(snapshotBenefit, benefit, current);
        LocalTime targetEnd = targetEnd(current, targetStart);
        if (benefitDao.lockPauseConflict(benefit.getId(),
                targetDate.format(DATE) + " " + targetStart.format(TIME) + ":00",
                targetDate.format(DATE) + " " + targetEnd.format(TIME) + ":00") != null) {
            throw new RRException("当前正在请假或目标上课时间与请假时间重叠，不可改签");
        }
        checkSchedule(product, current, targetDate, targetStart, targetEnd, benefit);
        checkPeriod(current, periodStart, periodEnd, occupiedLessons, positiveOrDefault(product.getDailyLessonLimit(), 1));
        checkConflicts(product, current, targetDate, targetStart, targetEnd);
        current.setAppointmentDate(targetDate.format(DATE));
        current.setStartTime(targetStart.format(TIME));
        current.setEndTime(targetEnd.format(TIME));
        current.setSlotKey(Integer.valueOf(1).equals(product.getServiceType())
                ? current.getCoachId() + ":" + current.getAppointmentDate() + ":" + current.getStartTime() : null);
        current.setUpdatedBy(operatorId);
        try {
            if (rescheduleDao.updateTime(current) != 1) throw new RRException("预约状态已变化，请刷新后重试");
        } catch (DuplicateKeyException e) {
            throw new RRException("目标时段已被占用，请重新选择");
        }
    }

    private PtPrivateAppointmentEntity loadAppointment(Long id) {
        if (id == null) throw new RRException("请选择预约记录");
        PtPrivateAppointmentEntity appointment = appointmentDao.queryObject(id);
        checkPending(appointment);
        return appointment;
    }

    private void checkPending(PtPrivateAppointmentEntity appointment) {
        if (appointment == null) throw new RRException("预约不存在");
        if (!Integer.valueOf(BOOKED).equals(appointment.getAppointmentStatus())
                && !Integer.valueOf(PENDING_CONFIRMATION).equals(appointment.getAppointmentStatus())) {
            throw new RRException("仅未上课的已预约或待确认记录可以改签");
        }
        // 是否可改签由未签课状态决定；已过原时段的预约仍可调整，目标时段另行校验。
    }

    private void verifyUnchanged(PtPrivateAppointmentEntity snapshot, PtPrivateAppointmentEntity current) {
        checkPending(current);
        if (!Objects.equals(snapshot.getAppointmentDate(), current.getAppointmentDate())
                || !Objects.equals(snapshot.getStartTime(), current.getStartTime())
                || !Objects.equals(snapshot.getEndTime(), current.getEndTime())
                || !Objects.equals(snapshot.getBenefitId(), current.getBenefitId())
                || !Objects.equals(snapshot.getOrderId(), current.getOrderId())
                || !Objects.equals(snapshot.getProductId(), current.getProductId())
                || !Objects.equals(snapshot.getLessonCount(), current.getLessonCount())
                || !Objects.equals(snapshot.getMemberId(), current.getMemberId())
                || !Objects.equals(snapshot.getCoachId(), current.getCoachId())
                || !Objects.equals(snapshot.getStoreId(), current.getStoreId())) {
            throw new RRException("预约已被调整，请刷新后重试");
        }
    }

    private void checkBenefit(PtMemberPrivateBenefitEntity snapshot, PtMemberPrivateBenefitEntity benefit,
                              PtPrivateAppointmentEntity appointment) {
        if (benefit == null || !Integer.valueOf(1).equals(benefit.getStatus())
                || !Objects.equals(benefit.getOrderId(), appointment.getOrderId())
                || !Objects.equals(benefit.getProductId(), appointment.getProductId())) {
            throw new RRException("预约权益不可用，不能改签");
        }
        if (!Objects.equals(snapshot.getMemberId(), benefit.getMemberId())
                || !Objects.equals(snapshot.getEffectiveAt(), benefit.getEffectiveAt())
                || !Objects.equals(snapshot.getCreatedAt(), benefit.getCreatedAt())) {
            throw new RRException("权益已调整，请刷新后重试");
        }
        if (benefit.getFrozenLessons() == null || benefit.getFrozenLessons() < lessonCount(appointment)) {
            throw new RRException("预约冻结课时异常，不能改签");
        }
    }

    private void checkSchedule(PtProduct product, PtPrivateAppointmentEntity appointment, LocalDate date,
                               LocalTime start, LocalTime end, PtMemberPrivateBenefitEntity benefit) {
        LocalDateTime startsAt = LocalDateTime.of(date, start);
        int advanceHours = product.getLatestBookingHours() == null ? 2 : product.getLatestBookingHours();
        if (advanceHours < 0 || startsAt.isBefore(LocalDateTime.now().plusHours(advanceHours))) {
            throw new RRException("目标时间不满足课程提前预约规则");
        }
        if (PrivateContractDates.expired(benefit.getExpireAt(), date)) {
            throw new RRException("目标上课时间须处于课程有效期内");
        }
        int duration = (int) ChronoUnit.MINUTES.between(start, end);
        if (!PrivateAppointmentServiceImpl.isCustomTimeWithinSchedule(appointmentDao.querySchedules(
                product.getId(), appointment.getCoachId(), date.getDayOfWeek().getValue(), appointment.getStoreId()),
                appointment.getStoreId(), start, end, duration)) {
            throw new RRException("目标时间不在该教练本门店的可用排班内");
        }
    }

    private void checkPeriod(PtPrivateAppointmentEntity appointment, LocalDate start, LocalDate end,
                             List<Integer> occupiedLessons, int limit) {
        int occupied = 0;
        for (Integer lessons : occupiedLessons) occupied += lessons == null ? 1 : lessons;
        LocalDate oldDate = parseDate(appointment.getAppointmentDate());
        if (!oldDate.isBefore(start) && oldDate.isBefore(end)) occupied -= lessonCount(appointment);
        if (occupied + lessonCount(appointment) > limit) throw new RRException("目标日期已达到该课程周期预约上限");
    }

    private void checkConflicts(PtProduct product, PtPrivateAppointmentEntity appointment, LocalDate date,
                                LocalTime start, LocalTime end) {
        int gap = product.getBookingGapMinutes() == null ? 0 : product.getBookingGapMinutes();
        if (gap < 0) throw new RRException("课程预约间隔配置异常");
        String conflictStart = minuteTime(Math.max(0, start.getHour() * 60 + start.getMinute() - gap));
        String conflictEnd = minuteTime(Math.min(MINUTES_PER_DAY - 1, end.getHour() * 60 + end.getMinute() + gap));
        int capacity = Integer.valueOf(1).equals(product.getServiceType()) ? 1 : positiveOrDefault(product.getBookingCapacity(), 1);
        if (rescheduleDao.countOccupiedOtherStoreExcluding(appointment.getId(), appointment.getCoachId(),
                date.format(DATE), conflictStart, conflictEnd, appointment.getStoreId()) > 0) {
            throw new RRException("该教练在目标时段已在其他门店有预约，不可改签至此门店该时段");
        }
        if (rescheduleDao.countOccupiedExcluding(appointment.getId(), appointment.getCoachId(), date.format(DATE), conflictStart, conflictEnd) >= capacity) {
            throw new RRException("目标时段已被占用，请重新选择");
        }
        if (rescheduleDao.countMemberOverlapExcluding(appointment.getId(), appointment.getMemberId(),
                date.format(DATE), start.format(TIME), end.format(TIME)) > 0) {
            throw new RRException("会员在目标时段已有其它预约");
        }
    }

    private void lockMembers(Long ownerId, Long attendeeId) {
        if (ownerId == null || attendeeId == null) throw new RRException("预约会员信息异常");
        userInfoMapper.lockUser(Math.min(ownerId, attendeeId));
        if (!ownerId.equals(attendeeId)) userInfoMapper.lockUser(Math.max(ownerId, attendeeId));
    }

    private void lockCoachDates(Long coachId, String oldDate, String newDate) {
        String first = oldDate.compareTo(newDate) <= 0 ? oldDate : newDate;
        String second = oldDate.compareTo(newDate) <= 0 ? newDate : oldDate;
        appointmentDao.lockCoachDay(coachId, first);
        if (!first.equals(second)) appointmentDao.lockCoachDay(coachId, second);
    }

    private void checkStoreScope(PtPrivateAppointmentEntity appointment, String storeIds) {
        if (storeIds == null || storeIds.trim().isEmpty()) return;
        for (String id : storeIds.split(",")) if (String.valueOf(appointment.getStoreId()).equals(id.trim())) return;
        throw new RRException("预约不存在或无权操作");
    }

    private Date periodAnchor(PtMemberPrivateBenefitEntity benefit) {
        Date effective = benefit.getEffectiveAt();
        // 首次开课前尚未填写生效时间，与新建预约一样回退权益创建日。
        return effective == null || PrivateContractDates.date(effective).isAfter(LocalDate.now())
                ? benefit.getCreatedAt() : effective;
    }

    private LocalTime targetEnd(PtPrivateAppointmentEntity appointment, LocalTime targetStart) {
        long duration = ChronoUnit.MINUTES.between(parseTime(appointment.getStartTime()), parseTime(appointment.getEndTime()));
        if (duration <= 0 || targetStart.getHour() * 60 + targetStart.getMinute() + duration >= MINUTES_PER_DAY) {
            throw new RRException("课程时长异常或目标课程跨越当天");
        }
        return targetStart.plusMinutes(duration);
    }

    private int lessonCount(PtPrivateAppointmentEntity appointment) {
        int lessons = appointment.getLessonCount() == null ? 1 : appointment.getLessonCount();
        if (lessons < 1) throw new RRException("预约课时异常，不能改签");
        return lessons;
    }
    private int positiveOrDefault(Integer value, int fallback) { return value == null || value < 1 ? fallback : value; }
    private String minuteTime(int minute) { return LocalTime.of(minute / 60, minute % 60).format(TIME); }
    private LocalDate parseDate(String value) {
        try { return LocalDate.parse(value == null ? "" : value.trim(), DATE); }
        catch (DateTimeParseException e) { throw new RRException("日期格式不合法，应为yyyy-MM-dd"); }
    }
    private LocalTime parseTime(String value) {
        try { return LocalTime.parse(value == null ? "" : value.trim(), TIME); }
        catch (DateTimeParseException e) { throw new RRException("时间格式不合法，应为HH:mm"); }
    }
}
