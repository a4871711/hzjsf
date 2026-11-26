package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.api.dao.PrivateOrderAccountDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.dao.UserInfoMapper;
import com.dlc.modules.api.entity.PtCoachOption;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.entity.UserInfo;
import com.dlc.modules.api.service.MemberPrivateBenefitService;
import com.dlc.modules.api.service.PrivateAppointmentService;
import com.dlc.modules.api.vo.PtScheduleWindowVo;
import com.dlc.modules.sys.service.impl.SysPrivateAppointmentServiceImpl;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class PrivateBookingServiceTest {
    private PrivateAppointmentServiceImpl service;
    private PtMemberPrivateBenefitEntity benefit;
    private PtProduct productRule;
    private PtPrivateOrderEntity order;
    private PtPrivateAppointmentEntity saved;
    private int frozen;
    private int occupied;
    private boolean assigned = true;
    private final String date = LocalDate.now().plusDays(2).toString();

    @Before public void setup() throws Exception {
        service = new PrivateAppointmentServiceImpl();
        benefit = new PtMemberPrivateBenefitEntity();
        benefit.setId(7L); benefit.setMemberId(100L); benefit.setProductId(1L);
        benefit.setOrderId(70L); benefit.setCoachId(1L); benefit.setStoreId(10L);
        benefit.setStatus(1); benefit.setRemainingLessons(10); benefit.setLessonLimitType(1);
        benefit.setCreatedAt(Date.from(java.time.Instant.now()));
        productRule = new PtProduct(); productRule.setId(1L);
        productRule.setServiceType(1); productRule.setDurationMinutes(60);
        order = new PtPrivateOrderEntity(); order.setId(70L);
        order.setPaidAmount(new java.math.BigDecimal("2980.00"));
        inject(service, "ptPrivateOrderDao", stub(PtPrivateOrderDao.class, (p, m, a) -> {
            assertEquals("queryObject", m.getName()); assertEquals(70L, a[0]); return order;
        }));
        inject(service, "privateOrderAccountDao", stub(PrivateOrderAccountDao.class, (p, m, a) -> {
            assertEquals("canUse", m.getName()); return 0;
        }));
        inject(service, "ptMemberPrivateBenefitDao", stub(PtMemberPrivateBenefitDao.class, (p, m, a) -> {
            if ("queryObject".equals(m.getName())) return benefit;
            if ("lockPauseConflict".equals(m.getName())) return null;
            throw new AssertionError(m.getName());
        }));
        inject(service, "coachApiDao", stub(CoachApiDao.class, (p, m, a) -> {
            if ("queryBookableCoaches".equals(m.getName())) {
                assertEquals(benefit.getProductId(), a[0]);
                assertNull("已购权益不按购买门店限制授课人", a[1]);
                PtCoachOption one = new PtCoachOption(); one.setId(2L);
                PtCoachOption two = new PtCoachOption(); two.setId(3L);
                return Arrays.asList(one, two);
            }
            if ("countBookableCoach".equals(m.getName())) {
                assertNull("不能按购课门店限制授课人", a[1]);
                return Long.valueOf(2).equals(a[2]) || Long.valueOf(3).equals(a[2]) ? 1 : 0;
            }
            if ("queryBoundCoachByUserId".equals(m.getName())) {
                Map<String, Object> coach = new HashMap<>();
                coach.put("id", 3L); coach.put("coachType", 1); coach.put("coachName", "跨店服务人");
                return coach;
            }
            if ("countCoachBenefitAccess".equals(m.getName())) return assigned ? 1 : 0;
            if ("queryBookingStores".equals(m.getName())) return Collections.singletonList(store(20L));
            throw new AssertionError(m.getName());
        }));
        inject(service, "userInfoMapper", stub(UserInfoMapper.class, (p, m, a) -> {
            if ("selectByPrimaryKey".equals(m.getName())) return new UserInfo();
            if ("lockUser".equals(m.getName())) return 100L;
            throw new AssertionError(m.getName());
        }));
        inject(service, "ptPrivateAppointmentDao", stub(PtPrivateAppointmentDao.class, (p, m, a) -> {
            switch (m.getName()) {
                case "selectUsableBenefit": return benefit;
                case "selectProductRule":
                    return productRule;
                case "querySchedules":
                    PtScheduleWindowVo window = new PtScheduleWindowVo();
                    window.setStoreId(20L); window.setStartTime("09:00"); window.setEndTime("21:00");
                    return Collections.singletonList(window);
                case "listBenefitPeriodLessonsForUpdate": return Collections.emptyList();
                case "lockCoachDay": return Collections.emptyList();
                case "countOccupied": return occupied;
                case "countMemberOverlap": return 0;
                case "save": saved = (PtPrivateAppointmentEntity) a[0]; saved.setId(900L); return 1;
                default: throw new AssertionError(m.getName());
            }
        }));
        inject(service, "memberPrivateBenefitService", stub(MemberPrivateBenefitService.class, (p, m, a) -> {
            assertEquals("freeze", m.getName()); assertEquals(7L, a[0]);
            frozen += (Integer) a[1]; return null;
        }));
    }

    @Test public void memberCanBookNonServiceCoachAtAnotherStore() {
        productRule.setCoachConfirmRequired(1);
        assertEquals(2, service.coaches(100L, 7L).size());
        assertEquals(1, service.stores(100L, 7L, 2L).size());
        Map<String, Object> result = service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00");
        assertEquals(Long.valueOf(2), saved.getCoachId());
        assertEquals(Long.valueOf(20), saved.getStoreId());
        assertEquals(Long.valueOf(1), benefit.getCoachId());
        assertEquals(Integer.valueOf(5), saved.getAppointmentStatus());
        assertEquals(saved.getAppointmentStatus(), result.get("appointmentStatus"));
        assertEquals(1, frozen);
    }

    @Test public void memberBookingSkipsConfirmationWhenDisabled() {
        productRule.setCoachConfirmRequired(0);
        Map<String, Object> result = service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00");
        assertEquals(Integer.valueOf(1), saved.getAppointmentStatus());
        assertEquals(saved.getAppointmentStatus(), result.get("appointmentStatus"));
        assertEquals(1, frozen);
    }

    @Test public void memberBookingDefaultsToNoConfirmationWhenUnset() {
        service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00");
        assertEquals(Integer.valueOf(1), saved.getAppointmentStatus());
    }

    @Test public void adminCanBookWithoutMemberCurrentStoreOrMatchingServiceCoach() {
        productRule.setCoachConfirmRequired(1);
        service.coachBook(2L, 100L, 1L, 20L, date, "10:00", "11:00", 99L);
        assertEquals(Integer.valueOf(1), saved.getAppointmentStatus());
        assertEquals(Integer.valueOf(4), saved.getSourceType());
        assertEquals(Long.valueOf(20), saved.getStoreId()); assertEquals(1, frozen);
    }

    @Test public void additionalServiceCoachCanDelegateAcrossStores() {
        productRule.setCoachConfirmRequired(1);
        assertEquals(Long.valueOf(3), service.coachBookingCoaches(300L, 7L).get(0).getId());
        service.bookForMember(300L, 7L, 2L, 20L, date, "10:00", "11:00");
        assertEquals(Long.valueOf(2), saved.getCoachId());
        assertEquals(Integer.valueOf(1), saved.getAppointmentStatus());
        assertEquals(Integer.valueOf(2), saved.getSourceType()); assertEquals(1, frozen);
    }

    @Test public void unrelatedCoachCannotDelegateBySupplyingBenefitId() {
        assigned = false;
        try { service.bookForMember(300L, 7L, 2L, 20L, date, "10:00", "11:00"); fail(); }
        catch (RRException expected) { assertTrue(expected.getMessage().contains("本人服务")); }
        assertNull(saved); assertEquals(0, frozen);
    }

    @Test public void unrelatedMemberCannotLoadPurchasedCourseCoaches() {
        try { service.coaches(101L, 7L); fail("不得读取他人已购权益"); }
        catch (RRException expected) { assertNull(saved); assertEquals(0, frozen); }
    }

    @Test public void expiredBenefitCannotLoadCoachesAfterProductIsUnlisted() {
        benefit.setExpireAt(com.dlc.common.utils.PrivateContractDates.atStart(LocalDate.now().minusDays(1)));
        try { service.coaches(100L, 7L); fail("过期权益不可预约"); }
        catch (RRException expected) { assertNull(saved); assertEquals(0, frozen); }
    }

    @Test public void expirationDateAllowsTheWholeDayForBooking() {
        benefit.setExpireAt(com.dlc.common.utils.PrivateContractDates.atStart(LocalDate.parse(date)));
        service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00");
        assertNotNull(saved); assertEquals(1, frozen);
    }

    @Test public void dayAfterExpirationHasNoSlotsAndCannotBeBooked() {
        benefit.setExpireAt(com.dlc.common.utils.PrivateContractDates.atStart(LocalDate.parse(date).minusDays(1)));
        assertTrue(service.slots(100L, 7L, 2L, 20L, date).isEmpty());
        try { service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00"); fail("不能预约到期日之后的课程"); }
        catch (RRException expected) { assertNull(saved); assertEquals(0, frozen); }
    }

    @Test public void purchasedBenefitCanBookWithoutSaleLookupAndAfterPriceChange() {
        // 预约只注入不限制上架状态的规则查询，无需购课浏览 Service 或在售商品查询。
        productRule.setSalePrice(new java.math.BigDecimal("99999.99"));
        productRule.setLessonCount(1);
        productRule.setValidityDays(1);
        benefit.setTotalLessons(20);
        Date expireAt = Date.from(java.time.Instant.now().plusSeconds(30L * 86400));
        benefit.setExpireAt(expireAt);
        assertEquals(2, service.coaches(100L, 7L).size());
        assertFalse(service.slots(100L, 7L, 2L, 20L, date).isEmpty());
        service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00");
        assertEquals(benefit.getOrderId(), saved.getOrderId());
        assertEquals(Integer.valueOf(20), benefit.getTotalLessons());
        assertEquals(Integer.valueOf(10), benefit.getRemainingLessons());
        assertEquals(expireAt, benefit.getExpireAt());
        assertEquals(new java.math.BigDecimal("2980.00"), order.getPaidAmount());
        assertEquals(1, frozen);
    }

    @Test public void disabledOrUnscheduledTeachingCoachIsRejected() {
        try { service.book(100L, 7L, 4L, 20L, date, "10:00", "11:00"); fail(); }
        catch (RRException expected) { assertTrue(expected.getMessage().contains("可约范围")); }
        assertNull(saved);
    }

    @Test public void fullSlotStillRejectsCrossStoreBooking() {
        occupied = 1;
        try { service.book(100L, 7L, 2L, 20L, date, "10:00", "11:00"); fail(); }
        catch (RRException expected) { assertNull(saved); assertEquals(0, frozen); }
    }

    @Test public void adminSubmissionChecksActualStoreEvenForMultiStoreCoach() throws Exception {
        SysPrivateAppointmentServiceImpl admin = new SysPrivateAppointmentServiceImpl();
        inject(admin, "coachApiDao", stub(CoachApiDao.class, (p, m, a) -> Arrays.asList(store(10L), store(20L))));
        inject(admin, "privateAppointmentService", stub(PrivateAppointmentService.class, (p, m, a) -> {
            assertEquals(10L, a[3]); return Collections.singletonMap("appointmentId", 9L);
        }));
        assertEquals(1, admin.queryBookingStores(2L, 1L, "10").size());
        try { admin.coachBook(2L, 100L, 1L, 20L, date, "10:00", "11:00", 99L, "10"); fail(); }
        catch (RRException expected) { assertTrue(expected.getMessage().contains("权限")); }
        assertEquals(9L, admin.coachBook(2L, 100L, 1L, 10L, date, "10:00", "11:00", 99L, "10").get("appointmentId"));
    }

    private static Map<String, Object> store(Long id) {
        Map<String, Object> store = new HashMap<>(); store.put("storeId", id); return store;
    }
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
    private static void inject(Object target, String field, Object value) throws Exception {
        Field declared = target.getClass().getDeclaredField(field); declared.setAccessible(true); declared.set(target, value);
    }
}
