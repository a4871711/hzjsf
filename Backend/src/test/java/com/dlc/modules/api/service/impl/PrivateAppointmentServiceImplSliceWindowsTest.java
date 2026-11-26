package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.vo.PtScheduleWindowVo;
import org.junit.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 私教排班切片边界回归测试。 */
public class PrivateAppointmentServiceImplSliceWindowsTest {

    @Test(timeout = 1000L)
    public void shouldNotLoopWhenLastSlotWouldCrossMidnight() throws Exception {
        List<?> points = invokeSliceWindows(product(60, 0), window("00:26", "23:26"));

        assertEquals(23, points.size());
    }

    @Test
    public void shouldSliceNormalWindow() throws Exception {
        List<?> points = invokeSliceWindows(product(60, 0), window("09:00", "12:00"));

        assertEquals(3, points.size());
    }

    @Test
    public void shouldRejectNonPositiveDuration() throws Exception {
        try {
            invokeSliceWindows(product(0, 0), window("09:00", "12:00"));
            fail("单节时长为0时应明确报错");
        } catch (InvocationTargetException e) {
            assertTrue(e.getCause() instanceof RRException);
            assertEquals("私教商品单节时长必须大于0分钟", e.getCause().getMessage());
        }
    }

    private List<?> invokeSliceWindows(PtProduct product, PtScheduleWindowVo window) throws Exception {
        Method method = PrivateAppointmentServiceImpl.class.getDeclaredMethod(
                "sliceWindows", List.class, PtProduct.class, LocalDate.class, LocalDateTime.class);
        method.setAccessible(true);
        return (List<?>) method.invoke(new PrivateAppointmentServiceImpl(),
                Collections.singletonList(window), product, LocalDate.of(2026, 8, 24), null);
    }

    private PtProduct product(int duration, int gap) {
        PtProduct product = new PtProduct();
        product.setDurationMinutes(duration);
        product.setBookingGapMinutes(gap);
        return product;
    }

    private PtScheduleWindowVo window(String startTime, String endTime) {
        PtScheduleWindowVo window = new PtScheduleWindowVo();
        window.setStoreId(82L);
        window.setStartTime(startTime);
        window.setEndTime(endTime);
        return window;
    }
}
