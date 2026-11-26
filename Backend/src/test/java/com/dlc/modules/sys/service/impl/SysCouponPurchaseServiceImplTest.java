package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.SysCouponPurchaseDao;
import com.dlc.modules.sys.entity.CouponPurchaseStoreForm;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class SysCouponPurchaseServiceImplTest {
    private final List<String> calls = new ArrayList<>();
    private Map<String, Object> audit;
    private boolean orderAllowed = true;
    private boolean targetAllowed = true;
    private int incomeRows = 1;

    private SysCouponPurchaseServiceImpl service() throws Exception {
        SysCouponPurchaseDao dao = (SysCouponPurchaseDao) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SysCouponPurchaseDao.class}, (proxy, method, args) -> {
                    calls.add(method.getName());
                    if ("lockOrder".equals(method.getName())) {
                        if (!orderAllowed) return null;
                        Map<String, Object> row = new HashMap<>(); row.put("purchaseStoreAddrId", 10L); row.put("purchaseStoreName", "原门店"); row.put("orderNo", "CPtestd"); row.put("memberId", 100L); return row;
                    }
                    if ("store".equals(method.getName())) {
                        if (!targetAllowed) return null;
                        Map<String, Object> row = new HashMap<>(); row.put("storeId", 200L); row.put("storeName", "新门店"); return row;
                    }
                    if ("changeStore".equals(method.getName())) return 1;
                    if ("changeIncomeStore".equals(method.getName())) { assertEquals(200L, args[2]); return incomeRows; }
                    if ("saveChange".equals(method.getName())) { audit = new HashMap<>((Map<String, Object>) args[0]); return 1; }
                    throw new AssertionError(method.getName());
                });
        SysCouponPurchaseServiceImpl service = new SysCouponPurchaseServiceImpl();
        Field field = SysCouponPurchaseServiceImpl.class.getDeclaredField("dao"); field.setAccessible(true); field.set(service, dao);
        return service;
    }
    private CouponPurchaseStoreForm form() {
        CouponPurchaseStoreForm form = new CouponPurchaseStoreForm(); form.setId(9L); form.setExpectedStoreAddrId(10L); form.setStoreAddrId(20L); form.setReason("调整订单归属"); return form;
    }

    @Test public void changeUpdatesAccountingAndKeepsBeforeAndAfterForAudit() throws Exception {
        service().changeStore(form(), 2L, "10,20");
        assertEquals(java.util.Arrays.asList("lockOrder", "store", "changeStore", "changeIncomeStore", "saveChange"), calls);
        assertEquals(10L, audit.get("beforeStoreAddrId")); assertEquals(20L, audit.get("afterStoreAddrId")); assertEquals(2L, audit.get("operatorId"));
    }
    @Test public void staleOrdersAreRejectedBeforeAnyMutation() throws Exception {
        SysCouponPurchaseServiceImpl service = service(); CouponPurchaseStoreForm form = form(); form.setExpectedStoreAddrId(5L);
        rejected(() -> service.changeStore(form, 2L, "10,20"), "已变化"); assertFalse(calls.contains("changeStore"));
    }
    @Test public void outsideOrdersAndOutsideTargetStoresAreRejected() throws Exception {
        SysCouponPurchaseServiceImpl service = service(); orderAllowed = false;
        rejected(() -> service.changeStore(form(), 2L, "10"), "权限"); assertFalse(calls.contains("changeStore"));
        orderAllowed = true; targetAllowed = false;
        rejected(() -> service.changeStore(form(), 2L, "10"), "目标门店"); assertFalse(calls.contains("changeStore"));
    }
    @Test public void missingScopeDoesNotBecomeUnrestrictedAccess() throws Exception {
        SysCouponPurchaseServiceImpl service = service();
        rejected(() -> service.changeStore(form(), 2L, ""), "门店权限"); assertTrue(calls.isEmpty());
    }
    @Test public void accountingFailureRaisesRollbackExceptionAndDoesNotWriteAudit() throws Exception {
        SysCouponPurchaseServiceImpl service = service(); incomeRows = 0;
        rejected(() -> service.changeStore(form(), 2L, "10,20"), "变更失败"); assertFalse(calls.contains("saveChange"));
    }
    private void rejected(Runnable operation, String text) {
        try { operation.run(); fail("Expected business rejection"); }
        catch (RRException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains(text)); }
    }
}
