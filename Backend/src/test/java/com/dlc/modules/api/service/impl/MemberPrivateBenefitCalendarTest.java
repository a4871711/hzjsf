package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.PrivateContractDates;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.Assert.*;

public class MemberPrivateBenefitCalendarTest {
    private MemberPrivateBenefitServiceImpl service;
    private PtMemberPrivateBenefitEntity benefit;
    private int activated;
    private int frozen;

    @Before public void setup() throws Exception {
        service = new MemberPrivateBenefitServiceImpl();
        benefit = new PtMemberPrivateBenefitEntity();
        benefit.setStatus(1); benefit.setRemainingLessons(8); benefit.setLessonLimitType(1);
        inject("ptMemberPrivateBenefitDao", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{PtMemberPrivateBenefitDao.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "selectForUpdate": return benefit;
                        case "selectByOrderId": return null;
                        case "save": benefit = (PtMemberPrivateBenefitEntity)args[0]; return 1;
                        case "activateOnFirstCompletion": activated++; return 1;
                        case "freezeLessons": frozen++; return 1;
                        default: throw new AssertionError(method.getName());
                    }
                }));
        inject("privateOrderDao", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{PtPrivateOrderDao.class}, (proxy, method, args) -> {
                    PtPrivateOrderEntity order = new PtPrivateOrderEntity();
                    order.setLessonLimitType(1); return order;
                }));
    }

    @Test public void newContractDatesDoNotInheritThePaymentClockTime() {
        LocalDate today = LocalDate.now();
        service.activate(1L, 1L, 1L, 1L, null, 8, 21);
        assertEquals(PrivateContractDates.atStart(today.plusDays(7)), benefit.getEffectiveAt());
        assertEquals(PrivateContractDates.atStart(today.plusDays(28)), benefit.getExpireAt());
    }

    @Test public void expiryAtMidnightStillAllowsFreezingLessonsOnThatDate() {
        benefit.setExpireAt(PrivateContractDates.atStart(LocalDate.now()));
        service.freeze(1L, 1);
        assertEquals(1, frozen);
    }

    @Test public void yesterdayIsExpiredAndCannotFreezeLessons() {
        benefit.setExpireAt(PrivateContractDates.atStart(LocalDate.now().minusDays(1)));
        try { service.freeze(1L, 1); fail("到期次日必须拒绝预约"); }
        catch (RRException expected) { assertEquals(0, frozen); }
    }

    @Test public void effectiveDateDoesNotWaitUntilItsOldClockTime() {
        benefit.setEffectiveAt(Date.from(LocalDate.now().atTime(23,59,59).atZone(ZoneId.systemDefault()).toInstant()));
        service.activateOnFirstCompletion(1L);
        assertEquals(0, activated);
        benefit.setEffectiveAt(PrivateContractDates.atStart(LocalDate.now().plusDays(1)));
        service.activateOnFirstCompletion(1L);
        assertEquals(1, activated);
    }

    @Test public void longTermContractsHaveNoExpiration() {
        service.activate(1L, 1L, 1L, 1L, null, 8, -1);
        assertNull(benefit.getExpireAt());
        service.freeze(1L, 1); assertEquals(1, frozen);
    }

    private void inject(String name, Object value) throws Exception {
        Field field = MemberPrivateBenefitServiceImpl.class.getDeclaredField(name);
        field.setAccessible(true); field.set(service, value);
    }
}
