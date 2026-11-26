package com.dlc.modules.api.controller;

import com.dlc.modules.api.dao.DeviceMapper;
import com.dlc.modules.api.dao.OpenDoorRecordMapper;
import com.dlc.modules.api.dao.StoreAddressMapper;
import com.dlc.modules.api.entity.OpenDoorRecord;
import com.dlc.modules.api.service.AboutUsService;
import com.dlc.modules.api.service.DoorAccessService;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** 验证设备回调协议会保留预约窗口，并且不会扣除普通次卡次数。 */
public class WefitAppointmentQrTest {
    private WefitController controller;
    private final List<OpenDoorRecord> records = new ArrayList<OpenDoorRecord>();
    private String appointmentError;
    private int appointmentChecks;

    @Before
    public void setup() throws Exception {
        controller = new WefitController();
        field("aboutUsService", proxy(AboutUsService.class, (method, args) -> {
            assertEquals("queryOpenDoor", method);
            Map<String, Object> config = new HashMap<String, Object>();
            config.put("open_door", 100);
            config.put("qrcode_valid", 5);
            return config;
        }));
        field("storeAddressMapper", proxy(StoreAddressMapper.class, (method, args) -> {
            assertEquals(Long.valueOf(100), args[0]);
            if ("getDistanceByUser".equals(method)) return 10;
            assertEquals("queryStoreAddressByStoreId", method);
            Map<String, Object> store = new HashMap<String, Object>();
            store.put("storeAddrId", 20L);
            return store;
        }));
        field("doorAccessService", proxy(DoorAccessService.class, (method, args) -> {
            assertEquals("validateAppointmentQr", method);
            assertArrayEquals(new Object[] {100L, 9L, 20L, "abc"}, args);
            appointmentChecks++;
            return appointmentError;
        }));
        field("deviceMapper", proxy(DeviceMapper.class, (method, args) -> {
            throw new AssertionError("预约入场不应查询或扣次普通会员卡: " + method);
        }));
        field("openDoorRecordMapper", proxy(OpenDoorRecordMapper.class, (method, args) -> {
            assertEquals("insert", method);
            records.add((OpenDoorRecord) args[0]);
            return 1;
        }));
    }

    @Test
    public void oneHourOldAppointmentQrPassesTheScannerDespiteFiveSecondMembershipTtl() {
        assertEquals("code=0000", scan(3600000L));
        assertEquals(1, appointmentChecks);
        assertEquals(1, records.get(0).getResult());
        assertEquals(Long.valueOf(100), records.get(0).getStoreId());
        assertEquals("私教预约二维码开门", records.get(0).getRemark());
    }

    @Test
    public void qrOlderThanTwoHoursIsRejectedAndRecorded() {
        assertEquals("code=1000", scan(7201000L));
        assertEquals(0, appointmentChecks);
        assertEquals(0, records.get(0).getResult());
        assertEquals("二维码已过有效期", records.get(0).getRemark());
    }

    @Test
    public void cancellationOrAnExpiredClassWindowIsStillRejectedByTheScanner() {
        appointmentError = "不在预约开门时间内";
        assertEquals("code=1000", scan(1000L));
        assertEquals(1, appointmentChecks);
        assertEquals(0, records.get(0).getResult());
        assertEquals(appointmentError, records.get(0).getRemark());
    }

    private String scan(long ageMillis) {
        String qr = "hzjsf_100-" + (System.currentTimeMillis() - ageMillis) + "-23.1-113.3-abc-A9";
        return controller.checkQrcode(null, "vgdecoderesult=" + qr + "&&devicenumber=100");
    }

    private void field(String name, Object value) throws Exception {
        Field field = WefitController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, Result result) {
        return (T) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {type},
                (instance, method, args) -> result.get(method.getName(), args));
    }

    private interface Result { Object get(String method, Object[] args); }
}
