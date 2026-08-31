package com.dlc.modules.api.service.impl;

import com.dlc.modules.api.vo.PtScheduleWindowVo;
import org.junit.Test;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 私教自定义上课时间的排班窗口边界测试。 */
public class PrivateAppointmentCustomTimeWindowTest {

    @Test
    public void shouldAllowMinuteLevelStartInsideSameScheduleWindow() {
        assertTrue(inside(Collections.singletonList(window(81L, "09:00", "12:00")),
                81L, "10:09", "11:09", 60));
    }

    @Test
    public void shouldAllowTouchingScheduleBoundaries() {
        List<PtScheduleWindowVo> windows = Collections.singletonList(window(81L, "09:00", "12:00"));

        assertTrue(inside(windows, 81L, "09:00", "10:00", 60));
        assertTrue(inside(windows, 81L, "11:00", "12:00", 60));
    }

    @Test
    public void shouldRejectCrossingScheduleBoundaryOrRestGap() {
        List<PtScheduleWindowVo> windows = Arrays.asList(
                window(81L, "09:00", "12:00"),
                window(81L, "14:00", "18:00"));

        assertFalse(inside(windows, 81L, "08:59", "09:59", 60));
        assertFalse(inside(windows, 81L, "11:30", "12:30", 60));
        assertFalse(inside(windows, 81L, "11:30", "14:30", 180));
    }

    @Test
    public void shouldRejectChangedDurationOrWrongStore() {
        List<PtScheduleWindowVo> windows = Collections.singletonList(window(81L, "09:00", "12:00"));

        assertFalse(inside(windows, 81L, "10:00", "10:30", 60));
        assertFalse(inside(windows, 82L, "10:00", "11:00", 60));
    }

    private boolean inside(List<PtScheduleWindowVo> windows, Long storeId,
                           String startTime, String endTime, int durationMinutes) {
        return PrivateAppointmentServiceImpl.isCustomTimeWithinSchedule(
                windows, storeId, LocalTime.parse(startTime), LocalTime.parse(endTime), durationMinutes);
    }

    private PtScheduleWindowVo window(Long storeId, String startTime, String endTime) {
        PtScheduleWindowVo window = new PtScheduleWindowVo();
        window.setStoreId(storeId);
        window.setStartTime(startTime);
        window.setEndTime(endTime);
        return window;
    }
}
