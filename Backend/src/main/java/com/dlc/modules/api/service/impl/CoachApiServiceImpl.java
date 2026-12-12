package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.PageUtils;
import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.dao.PtProductApiDao;
import com.dlc.modules.api.entity.PtCoachOption;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.service.CoachApiService;
import com.dlc.modules.api.vo.PtAvailableSlotVo;
import com.dlc.modules.api.vo.PtScheduleWindowVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 私教教练会员端只读浏览 Service 实现。
 *
 * @author claude
 */
@Service("coachApiService")
public class CoachApiServiceImpl implements CoachApiService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private CoachApiDao coachApiDao;
    @Autowired
    private PtProductApiDao ptProductApiDao;
    @Autowired
    private PtPrivateAppointmentDao ptPrivateAppointmentDao;

    @Override
    public PageUtils listByStore(Long storeId, Integer page, Integer limit) {
        if (storeId == null || storeId <= 0) {
            throw new RRException("门店ID不能为空且必须大于0");
        }
        int currentPage = page == null ? 1 : page;
        int pageSize = limit == null ? DEFAULT_PAGE_SIZE : limit;
        if (currentPage < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new RRException("分页参数不合法，每页最多100条");
        }
        // 使用 long 计算偏移量，防止极大页码乘法溢出后读到错误页。
        long offset = ((long) currentPage - 1) * pageSize;
        int total = coachApiDao.countStoreCoaches(storeId);
        List<PtCoachOption> rows = Collections.emptyList();
        // 阿里规约：无记录或超出末页时直接返回，避免无效分页查询。
        if (offset < total) {
            rows = coachApiDao.queryStoreCoaches(storeId, (int) offset, pageSize);
        }
        return new PageUtils(rows, total, pageSize, currentPage);
    }

    @Override
    public Map<String, Object> detail(Long coachId, Long storeId) {
        if (coachId == null || coachId <= 0 || storeId == null || storeId <= 0) {
            throw new RRException("参数不合法");
        }
        Map<String, Object> detail = coachApiDao.queryStoreCoachDetail(coachId, storeId);
        if (detail == null) {
            throw new RRException("教练不存在或不属于当前门店");
        }
        detail.put("stores", coachApiDao.queryCoachStores(coachId));
        detail.put("courses", coachApiDao.queryCoachProfileCourses(storeId));
        detail.put("availableTimes", coachApiDao.queryCoachProfileSchedules(coachId, storeId));
        detail.put("comments", coachApiDao.queryCoachProfileComments(coachId, 0, DEFAULT_PAGE_SIZE));
        return detail;
    }

    @Override
    public PageUtils comments(Long coachId, Long storeId, Integer page, Integer limit) {
        if (coachId == null || storeId == null || coachId <= 0 || storeId <= 0
                || coachApiDao.queryStoreCoachDetail(coachId, storeId) == null) {
            throw new RRException("教练不存在或不属于当前门店");
        }
        int currentPage = page == null ? 1 : page;
        int pageSize = limit == null ? DEFAULT_PAGE_SIZE : limit;
        if (currentPage < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new RRException("分页参数不合法，每页最多100条");
        }
        long offset = ((long) currentPage - 1) * pageSize;
        int total = coachApiDao.countCoachProfileComments(coachId);
        List<Map<String, Object>> rows = Collections.emptyList();
        if (offset < total) {
            rows = coachApiDao.queryCoachProfileComments(coachId, (int) offset, pageSize);
        }
        return new PageUtils(rows, total, pageSize, currentPage);
    }

    @Override
    public List<PtCoachOption> salesByProduct(Long productId) {
        if (productId == null || productId <= 0 || ptProductApiDao.queryObject(productId) == null) {
            throw new RRException("商品不存在");
        }
        return coachApiDao.queryProductSalespeople(productId);
    }

    @Override
    public List<PtCoachOption> listByProduct(Long productId, Long storeId) {
        PtProduct product = ptProductApiDao.queryObject(productId);
        if (product == null) {
            throw new RRException("商品不存在或已下架");
        }
        if (storeId != null && !coachApiDao.queryProductStoreIds(productId).contains(storeId)) {
            throw new RRException("该门店不在商品适用门店范围内");
        }
        return coachApiDao.queryBookableCoaches(productId, storeId);
    }

    @Override
    public List<PtAvailableSlotVo> availableSlots(Long productId, Long coachId, Long storeId, String date) {
        PtProduct product = ptProductApiDao.queryObject(productId);
        if (product == null) {
            throw new RRException("商品不存在或已下架");
        }
        List<Long> productStoreIds = coachApiDao.queryProductStoreIds(productId);
        if (!productStoreIds.contains(storeId)) {
            throw new RRException("该门店不在商品适用门店范围内");
        }
        List<Long> coachStoreIds = coachApiDao.queryCoachStoreIds(coachId);
        if (!coachStoreIds.contains(storeId)) {
            throw new RRException("该教练不属于所选门店");
        }
        boolean coachBookable = false;
        for (PtCoachOption c : coachApiDao.queryBookableCoaches(productId, storeId)) {
            if (c.getId().equals(coachId)) {
                coachBookable = true;
                break;
            }
        }
        if (!coachBookable) {
            throw new RRException("该教练当前不可预约此商品");
        }

        LocalDate targetDate;
        try {
            targetDate = LocalDate.parse(date, DATE_FMT);
        } catch (Exception e) {
            throw new RRException("日期格式不合法，应为 yyyy-MM-dd");
        }
        // 星期：1周一...7周日，与 DayOfWeek.getValue() 定义一致
        int weekday = targetDate.getDayOfWeek().getValue();
        List<PtScheduleWindowVo> windows = coachApiDao.queryEnabledSchedule(coachId, storeId, weekday);

        int duration = product.getDurationMinutes() == null ? 60 : product.getDurationMinutes();
        int gap = product.getBookingGapMinutes() == null ? 0 : product.getBookingGapMinutes();
        if (duration <= 0) {
            throw new RRException("私教商品单节时长必须大于0分钟");
        }
        if (gap < 0) {
            throw new RRException("私教预约间隔不能小于0分钟");
        }
        // 容量口径(第14步统一):一对一恒1,一对多取 booking_capacity
        int capacity = Integer.valueOf(1).equals(product.getServiceType()) ? 1
                : (product.getBookingCapacity() == null ? 1 : product.getBookingCapacity());
        int latestBookingHours = product.getLatestBookingHours() == null ? 2 : product.getLatestBookingHours();
        LocalDateTime cutoff = LocalDateTime.now().plusHours(latestBookingHours);

        List<PtAvailableSlotVo> slots = new ArrayList<>();
        for (PtScheduleWindowVo w : windows) {
            LocalDateTime cursor = LocalDateTime.of(targetDate, LocalTime.parse(w.getStartTime(), TIME_FMT));
            LocalDateTime windowEnd = LocalDateTime.of(targetDate, LocalTime.parse(w.getEndTime(), TIME_FMT));
            if (!cursor.isBefore(windowEnd)) {
                throw new RRException("教练排班结束时间必须晚于开始时间");
            }
            // 带日期推进，避免午夜后回绕到当天并无限生成时段、耗尽堆内存。
            while (!cursor.plusMinutes(duration).isAfter(windowEnd)) {
                LocalDateTime slotStart = cursor;
                LocalDateTime slotEnd = cursor.plusMinutes(duration);
                if (!slotStart.isBefore(cutoff)) {
                    // 【统一余量口径,第14步接入】与预约下单护栏共用 countOccupied 同一条 COUNT SQL,
                    // 已占用=状态 IN (1已预约,3已完成,4爽约,5待确认),排除已取消;且教练在其它门店该时段已有预约时本门店不展示
                    int startMin = slotStart.getHour() * 60 + slotStart.getMinute();
                    int endMin = slotEnd.getHour() * 60 + slotEnd.getMinute();
                    String conflictStart = LocalTime.of(Math.max(0, startMin - gap) / 60, Math.max(0, startMin - gap) % 60).format(TIME_FMT);
                    String conflictEnd = LocalTime.of(Math.min(23 * 60 + 59, endMin + gap) / 60, Math.min(23 * 60 + 59, endMin + gap) % 60).format(TIME_FMT);
                    if (ptPrivateAppointmentDao.countOccupiedOtherStore(coachId, date, conflictStart, conflictEnd, storeId) > 0) {
                        cursor = slotEnd.plusMinutes(gap);
                        continue;
                    }
                    int used = ptPrivateAppointmentDao.countOccupied(coachId, date, conflictStart, conflictEnd);
                    int remaining = capacity - used;
                    if (remaining > 0) {
                        PtAvailableSlotVo vo = new PtAvailableSlotVo();
                        vo.setStoreId(storeId);
                        vo.setDate(date);
                        vo.setStartTime(slotStart.format(TIME_FMT));
                        vo.setEndTime(slotEnd.format(TIME_FMT));
                        vo.setCapacity(capacity);
                        vo.setRemaining(remaining);
                        slots.add(vo);
                    }
                }
                cursor = slotEnd.plusMinutes(gap);
            }
        }
        return slots;
    }
}
