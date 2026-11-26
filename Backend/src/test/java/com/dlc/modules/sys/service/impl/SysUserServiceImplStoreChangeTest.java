package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.*;
import com.dlc.modules.sys.entity.*;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** 会员换店须同步所选卡的订单和购卡收支，门店ID以服务端查询为准。 */
public class SysUserServiceImplStoreChangeTest {
    private SysUserServiceImpl service;
    private NewMember request;
    private SysDeviceEntity device;
    private SysStoreAddressEntity target;
    private final List<String> calls = new ArrayList<>();

    @Before public void setup() throws Exception {
        service = new SysUserServiceImpl();
        request = new NewMember();
        request.setDeviceId(7L); request.setUserId(100L);
        request.setNewStoreAddrId(20L); request.setStoreId(999L);
        device = new SysDeviceEntity();
        device.setDeviceId(7L); device.setProxyId(100L);
        device.setStoreId(1L); device.setStoreAddressId(10L); device.setStoreAddrIds("10,30");
        device.setPhone("13800000000"); device.setType(0); device.setAutoPay(1);
        target = new SysStoreAddressEntity(); target.setStoreId(2L);
        inject("sysDeviceDao", stub(SysDeviceDao.class, (p, m, a) -> {
            switch (m.getName()) {
                case "lockStoreChangeDevice": assertEquals(7L, a[0]); return device;
                case "updateDeviceSelective":
                    SysDeviceEntity update = (SysDeviceEntity) a[0];
                    assertEquals(Long.valueOf(7), update.getDeviceId());
                    assertEquals(Long.valueOf(2), update.getStoreId());
                    assertEquals(Long.valueOf(20), update.getStoreAddressId());
                    assertEquals("10,30,20", update.getStoreAddrIds());
                    calls.add("card"); return 1;
                case "syncCardOrderStore":
                    assertEquals(7L, a[0]); assertEquals(20L, a[1]); calls.add("orders"); return 2;
                case "syncCardIncomeStore":
                    assertEquals(7L, a[0]); assertEquals(2L, a[1]); calls.add("income"); return 2;
                default: throw new AssertionError(m.getName());
            }
        }));
        inject("sysStoreAddressDao", stub(SysStoreAddressDao.class, (p, m, a) -> {
            assertEquals("queryObject", m.getName()); assertEquals(20L, a[0]); return target;
        }));
        inject("sysUserDao", stub(SysUserDao.class, (p, m, a) -> {
            assertEquals("updateUserInfo", m.getName());
            Map<?, ?> values = (Map<?, ?>) a[0];
            assertEquals(100L, values.get("userId")); assertEquals(20L, values.get("nowStoreId"));
            calls.add("member"); return 1;
        }));
        inject("sysDeviceChangeDao", stub(SysDeviceChangeDao.class, (p, m, a) -> {
            assertEquals("insertDeviceSelective", m.getName());
            SysDeviceChangeEntity change = (SysDeviceChangeEntity) a[0];
            assertEquals(Long.valueOf(10), change.getStoreAddressId());
            assertEquals(Long.valueOf(20), change.getNewStoreAddressId());
            assertEquals(Long.valueOf(99), change.getSysUserId());
            assertEquals("13800000000", change.getPhone());
            assertEquals(Integer.valueOf(0), change.getType());
            assertEquals("10,30", change.getStoreAddrIds());
            assertEquals(Integer.valueOf(1), change.getAutoPay());
            calls.add("history"); return 1;
        }));
    }

    @Test public void changeSynchronizesCardOrdersIncomeAndMember() {
        service.updateMemberChange(request, 99L);
        assertEquals(java.util.Arrays.asList("card", "orders", "income", "member", "history"), calls);
    }

    @Test public void rejectsChangedCardOwnerBeforeAnyWrite() {
        device.setProxyId(101L);
        try { service.updateMemberChange(request, 99L); fail(); }
        catch (RRException expected) { assertTrue(calls.isEmpty()); }
    }

    @Test public void rejectsMissingTargetBeforeAnyWrite() {
        target = null;
        try { service.updateMemberChange(request, 99L); fail(); }
        catch (RRException expected) { assertTrue(calls.isEmpty()); }
    }

    @Test public void transactionCoversAllSynchronization() throws Exception {
        org.springframework.transaction.annotation.Transactional tx = SysUserServiceImpl.class
                .getMethod("updateMemberChange", NewMember.class, Long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertNotNull(tx);
        assertArrayEquals(new Class<?>[]{Exception.class}, tx.rollbackFor());
    }

    @Test public void storeChangeQueryLoadsSnapshotFieldsUnderLock() throws Exception {
        org.apache.ibatis.session.Configuration config = new org.apache.ibatis.session.Configuration();
        String resource = "mapper/sys/SysDeviceDao.xml";
        try (java.io.InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input);
            new org.apache.ibatis.builder.xml.XMLMapperBuilder(input, config, resource,
                    config.getSqlFragments()).parse();
        }
        String sql = config.getMappedStatement(SysDeviceDao.class.getName() + ".lockStoreChangeDevice")
                .getBoundSql(java.util.Collections.singletonMap("deviceId", 7L)).getSql();
        String projection = sql.substring(0, sql.indexOf("FROM device d"));
        for (String field : new String[]{"phone", "type", "storeAddrIds", "autoPay", "fitCardId",
                "selecteFree", "nextPrice", "useCount", "buyCount", "validity"}) {
            assertTrue("换店快照缺少字段: " + field,
                    java.util.regex.Pattern.compile("\\bd\\." + field + "\\b").matcher(projection).find());
        }
        assertTrue(sql.contains("FOR UPDATE"));
    }

    private void inject(String name, Object value) throws Exception {
        Field field = SysUserServiceImpl.class.getDeclaredField(name);
        field.setAccessible(true); field.set(service, value);
    }
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
