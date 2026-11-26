package com.dlc.modules.api.service.impl;

import com.dlc.common.utils.RedisUtils;
import com.dlc.modules.api.dao.CardPauseRecordMapper;
import com.dlc.modules.api.dao.DeviceMapper;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.Device;
import com.dlc.modules.api.service.AboutUsService;
import com.dlc.modules.api.vo.UserInfoVo;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class DoorAccessServiceImplTest {
    private DoorAccessServiceImpl service;
    private PtPrivateAppointmentEntity appointment;
    private LocalDateTime now;
    private MemoryRedis redis;
    private int enabled = 1;
    private int pauseCount;
    private Device validDevice;
    private final ZoneId zone = ZoneId.of("Asia/Shanghai");

    private void setup(String time) throws Exception {
        appointment = new PtPrivateAppointmentEntity();
        appointment.setId(9L); appointment.setMemberId(100L); appointment.setStoreId(20L);
        appointment.setAppointmentDate("2026-10-12"); appointment.setStartTime("15:00"); appointment.setEndTime("16:00");
        appointment.setAppointmentStatus(1);
        service = new DoorAccessServiceImpl(); redis = new MemoryRedis();
        field("deviceMapper", proxy(DeviceMapper.class, (name, args) -> validDevice));
        field("cardPauseRecordMapper", proxy(CardPauseRecordMapper.class, (name, args) -> pauseCount));
        field("aboutUsService", proxy(AboutUsService.class, (name, args) -> {
            Map<String, Object> config = new HashMap<>(); config.put("appointment_qr_enabled", enabled); config.put("qrcode_valid", 5); return config;
        }));
        field("ptPrivateAppointmentDao", proxy(PtPrivateAppointmentDao.class, (name, args) -> {
            if ("queryDoorAppointmentById".equals(name)) return Long.valueOf(100).equals(args[1]) ? appointment : null;
            if (appointment.getAppointmentStatus() != 1 && appointment.getAppointmentStatus() != 3) return null;
            LocalDateTime start = LocalDateTime.parse("2026-10-12T15:00:00");
            if ("queryCurrentDoorAppointment".equals(name)) return DoorAccessTimePolicy.isAvailable(now, start) ? appointment : null;
            if ("queryNextDoorAppointment".equals(name)) return now.isBefore(DoorAccessTimePolicy.accessStart(start)) ? appointment : null;
            if ("queryExpiredTodayDoorAppointment".equals(name)) return !now.isBefore(DoorAccessTimePolicy.accessEnd(start)) ? appointment : null;
            throw new AssertionError(name);
        }));
        field("redisUtils", redis); at(time);
    }
    private void at(String time) throws Exception {
        now = LocalDateTime.parse("2026-10-12T" + time);
        field("clock", Clock.fixed(now.atZone(zone).toInstant(), zone));
    }
    private Map<String, Object> issue() {
        UserInfoVo user = new UserInfoVo(); user.setUserId(100L);
        Map<String, Object> location = new HashMap<>(); location.put("userLat", "23.1"); location.put("userLng", "113.3");
        return service.qrcode(user, location);
    }

    @Test public void noMembershipCardIsRequiredFromThirtyMinutesBeforeClassUntilWindowEnd() throws Exception {
        setup("14:29:59"); assertEquals("APPOINTMENT_TOO_EARLY", issue().get("reason"));
        at("14:30:00"); Map<String, Object> result = issue();
        assertEquals(true, result.get("granted")); assertEquals("APPOINTMENT", result.get("accessMode"));
        assertEquals(7200L, redis.initialTtl);
        at("16:29:59"); assertEquals(true, issue().get("granted"));
        at("16:30:00"); assertEquals("APPOINTMENT_WINDOW_EXPIRED", issue().get("reason"));
    }

    @Test public void refreshingKeepsOldQrUsableWithoutExtendingItsWindow() throws Exception {
        setup("14:32:00"); String first = String.valueOf(issue().get("qrCode"));
        String nonce = first.split("-")[4]; assertEquals(7080L, redis.initialTtl);
        at("14:40:00"); String second = String.valueOf(issue().get("qrCode"));
        assertEquals(nonce, second.split("-")[4]); assertNull(service.validateAppointmentQr(100L, 9L, 20L, nonce));
        at("16:30:00"); assertEquals("不在预约开门时间内", service.validateAppointmentQr(100L, 9L, 20L, nonce));
    }

    @Test public void cancelledAppointmentsWrongStoresAndOtherMembersCannotEnter() throws Exception {
        setup("14:32:00"); String nonce = String.valueOf(issue().get("qrCode")).split("-")[4];
        assertEquals("预约门店与扫码门店不一致", service.validateAppointmentQr(100L, 9L, 30L, nonce));
        assertEquals("预约不存在", service.validateAppointmentQr(200L, 9L, 20L, nonce));
        appointment.setAppointmentStatus(2);
        assertEquals("预约状态不可开门", service.validateAppointmentQr(100L, 9L, 20L, nonce));
        assertEquals(false, issue().get("granted"));
    }

    @Test public void explicitAdministrativeDisableStillStopsAppointmentEntry() throws Exception {
        setup("14:32:00"); enabled = 0;
        assertEquals("MEMBERSHIP_REQUIRED", issue().get("reason"));
    }

    @Test public void fractionalSecondsDoNotExpireTheNonceBeforeTheAccessWindowEnds() throws Exception {
        setup("14:30:00.001"); issue(); assertEquals(7200L, redis.initialTtl);
    }

    @Test public void pausedOrdinaryMembershipDoesNotCancelConfirmedPrivateClassEntry() throws Exception {
        setup("14:32:00"); pauseCount = 1;
        Map<String,Object> result = issue(); assertEquals(true, result.get("granted"));
        String nonce = String.valueOf(result.get("qrCode")).split("-")[4];
        assertNull(service.validateAppointmentQr(100L,9L,20L,nonce));
        appointment.setAppointmentStatus(2); assertEquals("CARD_PAUSED",issue().get("reason"));
    }

    @Test public void buyingOrdinaryMembershipDoesNotInvalidateAnAlreadyIssuedAppointmentQr() throws Exception {
        setup("14:32:00"); String nonce = String.valueOf(issue().get("qrCode")).split("-")[4];
        validDevice = new Device(); assertNull(service.validateAppointmentQr(100L,9L,20L,nonce));
    }

    private void field(String name, Object value) throws Exception {
        Field field = DoorAccessServiceImpl.class.getDeclaredField(name); field.setAccessible(true); field.set(service, value);
    }
    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type, DaoResult result) {
        return (T) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> result.get(method.getName(), args));
    }
    private interface DaoResult { Object get(String name, Object[] args); }
    private static class MemoryRedis extends RedisUtils {
        private final Map<String, String> values = new HashMap<>();
        private long initialTtl;
        @Override public String getOrSetExpiring(String key, String value, long ttl) {
            if (!values.containsKey(key)) { values.put(key, value); initialTtl = ttl; } return values.get(key);
        }
        @Override public String get(String key) { return values.get(key); }
    }
}
