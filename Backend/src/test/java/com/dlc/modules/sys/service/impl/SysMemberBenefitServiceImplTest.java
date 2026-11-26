package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.service.PrivateSettlementService;
import com.dlc.modules.sys.dao.PtAdminChangeLogDao;
import com.dlc.modules.sys.dao.SysMemberBenefitDao;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 会员私教权益后台批量调整的业务校验测试。 */
public class SysMemberBenefitServiceImplTest {
    private List<String> savedPauseRange;

    @Test
    public void shouldConvertIncreaseAndDecreaseToSignedOffset() throws Exception {
        Method method = findMethod("toSignedOffset", String.class, Integer.class);
        Method lessonMethod = findMethod("toSignedLessonOffset", String.class, Integer.class);
        SysMemberBenefitServiceImpl service = serviceWithDao(0, 0, 0);

        assertEquals(Integer.valueOf(30), method.invoke(service, "increase", 30));
        assertEquals(Integer.valueOf(-7), method.invoke(service, "decrease", 7));
        assertEquals(Integer.valueOf(5), lessonMethod.invoke(service, "increase", 5));
        assertEquals(Integer.valueOf(-3), lessonMethod.invoke(service, "decrease", 3));

        try {
            method.invoke(service, "increase", 0);
            fail("增加 0 天必须拒绝");
        } catch (InvocationTargetException expected) {
            assertTrue(expected.getCause() instanceof RRException);
        }
    }

    @Test
    public void shouldRejectWholeLessonDecreaseWhenOneBenefitHasInsufficientRemainingLessons() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithLessonDao(
                Arrays.asList(10L), 2, null, null);

        try {
            service.batchAdjustTotalLessons(Arrays.asList(10L, 11L), "decrease", 3, "100,101", 1L);
            fail("任一权益剩余课时不足时必须整批拒绝");
        } catch (RRException expected) {
            assertTrue(expected.getMessage().contains("剩余课时不足"));
        }
    }

    @Test
    public void shouldAdjustTotalAndRemainingLessonsWithSameSignedOffset() throws Exception {
        List<String> calls = new ArrayList<String>();
        List<Integer> updateOffsets = new ArrayList<Integer>();
        List<Long> ids = Arrays.asList(10L, 11L);
        SysMemberBenefitServiceImpl service = serviceWithLessonDao(ids, 2, calls, updateOffsets);

        service.batchAdjustTotalLessons(ids, "increase", 5, "100,101", 1L);
        service.batchAdjustTotalLessons(ids, "decrease", 2, "100,101", 1L);

        assertEquals(Arrays.asList(
                "lockLessonAdjustableBenefitIds", "updateTotalLessonsBatch",
                "lockLessonAdjustableBenefitIds", "updateTotalLessonsBatch"), calls);
        assertEquals(Arrays.asList(5, -2), updateOffsets);
    }

    @Test
    public void shouldRejectExpireBatchWhenSomeSelectedBenefitsAreOutOfScope() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithDao(1, 2, 1);

        try {
            invoke(service, "batchAdjustExpireDate",
                    Arrays.asList(10L, 11L), "increase", Integer.valueOf(30), "100,101", 1L);
            fail("选中权益不完整时必须整批拒绝");
        } catch (InvocationTargetException expected) {
            assertTrue(expected.getCause() instanceof RRException);
            assertTrue(expected.getCause().getMessage().contains("不存在、已退款或不在门店权限范围"));
        }
    }

    @Test
    public void shouldRejectStoreBatchWhenTargetStoreIsOutOfScope() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithDao(2, 2, 0);

        try {
            invoke(service, "batchChangeStore",
                    Arrays.asList(10L, 11L), 202L, "100,101", 1L);
            fail("目标门店不在权限范围内时必须拒绝");
        } catch (InvocationTargetException expected) {
            assertTrue(expected.getCause() instanceof RRException);
            assertTrue(expected.getCause().getMessage().contains("目标门店不存在或不在门店权限范围"));
        }
    }

    @Test
    public void shouldRejectCoachBatchWhenSomeBenefitsCannotBeAssigned() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithDao(2, 2, 0, 1);

        try {
            invoke(service, "batchChangeCoach",
                    Arrays.asList(10L, 11L), 303L, "100,101", 1L);
            fail("服务人停用或部分合同不可操作时必须整批拒绝");
        } catch (InvocationTargetException expected) {
            assertTrue(expected.getCause() instanceof RRException);
            assertTrue(expected.getCause().getMessage().contains("服务人"));
        }
    }

    @Test
    public void shouldRejectAddingServiceCoachWhenSomeBenefitsCannotBeAssigned() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithDao(2, 2, 0, 1);

        try {
            service.batchUpdateServiceCoaches(Arrays.asList(10L, 11L), 303L,
                    "add", "100,101", 1L);
            fail("服务人员停用或部分合同不可操作时不得增加服务权限");
        } catch (RRException expected) {
            assertTrue(expected.getMessage().contains("所选合同不可操作"));
        }
    }

    @Test
    public void shouldRejectSalesCoachWhoDoesNotCoverEveryBenefitStore() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithDao(2, 2, 0, 1);

        try {
            service.batchChangeSalesCoach(Arrays.asList(10L, 11L), 303L, "100,101", 1L);
            fail("销售人未覆盖全部合同门店时必须整批拒绝");
        } catch (RRException expected) {
            assertTrue(expected.getMessage().contains("未覆盖所选合同门店"));
        }
    }

    @Test
    public void shouldRejectWholePauseBatchWhenOneBenefitCannotPause() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(
                Arrays.asList(10L), Arrays.asList(10L, 11L), 2, 2, null);

        try {
            service.batchStartPause(Arrays.asList(10L, 11L), "2099-01-01 10:00:00", "2099-01-02 10:00:00", "100,101", 1L);
            fail("存在非生效、过期或已预约权益时必须整批拒绝请假");
        } catch (RRException expected) {
            assertTrue(expected.getMessage().contains("已有未完成预约"));
        }
    }

    @Test
    public void shouldRejectPauseWithExactMessageWhenAppointmentIsUnfinished() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(
                Arrays.asList(10L), Arrays.asList(10L), 1, 1, null, 1);

        try {
            service.batchStartPause(Arrays.asList(10L), "2099-01-01 10:00:00", "2099-01-02 10:00:00", "100,101", 1L);
            fail("存在未完成预约时必须拒绝请假");
        } catch (RRException expected) {
            assertEquals("存在未完成预约课程，请假失败", expected.getMessage());
        }
    }

    @Test
    public void shouldStartAndEndPauseAfterLockingWholeBatch() throws Exception {
        List<String> calls = new ArrayList<String>();
        List<Long> ids = Arrays.asList(10L, 11L);
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(ids, ids, 2, 2, calls);

        service.batchStartPause(ids, "2099-01-01 10:00:00", "2099-01-02 10:00:00", "100,101", 1L);
        service.batchEndPause(ids, "100,101", 1L);

        assertEquals(Arrays.asList(
                "lockPausableBenefitIds", "startPauseBatch",
                "lockPausedBenefitIds", "endPauseBatch"), calls);
    }

    @Test public void shouldAllowTodayAndIncludeBothDatesAcrossMonthEnd() throws Exception {
        List<Long> ids = Arrays.asList(10L);
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(ids, ids, 1, 1, null);
        service.batchStartPause(ids, "2098-12-31", "2099-01-02", null, 1L);
        assertEquals(Arrays.asList("2098-12-31 00:00:00", "2099-01-03 00:00:00"), savedPauseRange);
    }

    @Test public void shouldAllowSingleDayPause() throws Exception {
        List<Long> ids = Arrays.asList(10L);
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(ids, ids, 1, 1, null);
        service.batchStartPause(ids, "2098-12-31", "2098-12-31", null, 1L);
        assertEquals(Arrays.asList("2098-12-31 00:00:00", "2099-01-01 00:00:00"), savedPauseRange);
    }

    @Test public void shouldRejectPastReversedAndNonexistentPauseDates() throws Exception {
        List<Long> ids = Arrays.asList(10L);
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(ids, ids, 1, 1, null);
        for (String[] range : new String[][]{{"2098-12-30", "2099-01-02"},
                {"2099-01-02", "2099-01-01"}, {"2099-02-29", "2099-03-01"}}) {
            try { service.batchStartPause(ids, range[0], range[1], null, 1L); fail("应拒绝无效请假日期"); }
            catch (RRException expected) { assertTrue(expected.getMessage().contains("日期")); }
        }
    }

    private SysMemberBenefitServiceImpl serviceWithDao(final int expireScopeCount,
                                                        final int storeScopeCount,
                                                        final int targetStoreScopeCount) throws Exception {
        return serviceWithDao(expireScopeCount, storeScopeCount, targetStoreScopeCount, 0);
    }

    private SysMemberBenefitServiceImpl serviceWithDao(final int expireScopeCount,
                                                        final int storeScopeCount,
                                                        final int targetStoreScopeCount,
                                                        final int coachScopeCount) throws Exception {
        SysMemberBenefitServiceImpl service = new SysMemberBenefitServiceImpl();
        setField(service, "sysMemberBenefitDao", proxy(SysMemberBenefitDao.class,
                expireScopeCount, storeScopeCount, targetStoreScopeCount, coachScopeCount));
        wireDependencies(service);
        return service;
    }

    private SysMemberBenefitServiceImpl serviceWithPauseDao(final List<Long> pausableIds,
                                                             final List<Long> pausedIds,
                                                             final int startRows,
                                                             final int endRows,
                                                             final List<String> calls) throws Exception {
        return serviceWithPauseDao(pausableIds, pausedIds, startRows, endRows, calls, 0);
    }

    private SysMemberBenefitServiceImpl serviceWithPauseDao(final List<Long> pausableIds,
                                                             final List<Long> pausedIds,
                                                             final int startRows,
                                                             final int endRows,
                                                             final List<String> calls,
                                                             final int unfinishedCount) throws Exception {
        SysMemberBenefitServiceImpl service = new SysMemberBenefitServiceImpl();
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if (calls != null && ("lockPausableBenefitIds".equals(method.getName())
                        || "startPauseBatch".equals(method.getName())
                        || "lockPausedBenefitIds".equals(method.getName())
                        || "endPauseBatch".equals(method.getName()))) {
                    calls.add(method.getName());
                }
                if ("queryDetail".equals(method.getName())) {
                    return detail((Long) args[0]);
                }
                if ("currentDateTime".equals(method.getName())) return "2098-12-31 10:00:00";
                if ("countUnfinishedAppointments".equals(method.getName())) {
                    return unfinishedCount;
                }
                if ("lockPausableBenefitIds".equals(method.getName())) {
                    return pausableIds;
                }
                if ("startPauseBatch".equals(method.getName())) {
                    savedPauseRange = Arrays.asList((String) args[2], (String) args[3]);
                    return startRows;
                }
                if ("lockPausedBenefitIds".equals(method.getName())) {
                    return pausedIds;
                }
                if ("endPauseBatch".equals(method.getName())) {
                    return endRows;
                }
                if (method.getReturnType() == int.class) {
                    return 0;
                }
                return null;
            }
        };
        SysMemberBenefitDao dao = (SysMemberBenefitDao) Proxy.newProxyInstance(
                SysMemberBenefitDao.class.getClassLoader(),
                new Class<?>[]{SysMemberBenefitDao.class}, handler);
        setField(service, "sysMemberBenefitDao", dao);
        wireDependencies(service);
        return service;
    }

    private SysMemberBenefitServiceImpl serviceWithLessonDao(final List<Long> adjustableIds,
                                                              final int updateRows,
                                                              final List<String> calls,
                                                              final List<Integer> updateOffsets) throws Exception {
        SysMemberBenefitServiceImpl service = new SysMemberBenefitServiceImpl();
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if (calls != null && ("lockLessonAdjustableBenefitIds".equals(method.getName())
                        || "updateTotalLessonsBatch".equals(method.getName()))) {
                    calls.add(method.getName());
                }
                if ("lockLessonAdjustableBenefitIds".equals(method.getName())) {
                    return adjustableIds;
                }
                if ("queryDetail".equals(method.getName())) {
                    return detail((Long) args[0]);
                }
                if ("updateTotalLessonsBatch".equals(method.getName())) {
                    if (updateOffsets != null) {
                        updateOffsets.add((Integer) args[1]);
                    }
                    return updateRows;
                }
                if (method.getReturnType() == int.class) {
                    return 0;
                }
                return null;
            }
        };
        SysMemberBenefitDao dao = (SysMemberBenefitDao) Proxy.newProxyInstance(
                SysMemberBenefitDao.class.getClassLoader(),
                new Class<?>[]{SysMemberBenefitDao.class}, handler);
        setField(service, "sysMemberBenefitDao", dao);
        wireDependencies(service);
        return service;
    }

    private Map<String, Object> detail(Long id) {
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("id", id);
        result.put("status", 1);
        return result;
    }

    private void wireDependencies(SysMemberBenefitServiceImpl service) throws Exception {
        setField(service, "privateSettlementService", proxy(PrivateSettlementService.class, 0, 0, 0, 0));
        PtAdminChangeLogDao changeLogDao = (PtAdminChangeLogDao) Proxy.newProxyInstance(
                PtAdminChangeLogDao.class.getClassLoader(), new Class<?>[]{PtAdminChangeLogDao.class},
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        return "insert".equals(method.getName()) ? 1 : null;
                    }
                });
        setField(service, "ptAdminChangeLogDao", changeLogDao);
    }

    private Method findMethod(String name, Class<?>... parameterTypes) throws Exception {
        try {
            Method method = SysMemberBenefitServiceImpl.class.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException e) {
            fail("生产代码尚未提供方法: " + name);
            return null;
        }
    }

    private Object invoke(Object target, String name, Object... args) throws Exception {
        Method method;
        if ("batchAdjustExpireDate".equals(name)) {
            method = findMethod(name, List.class, String.class, Integer.class, String.class, Long.class);
        } else {
            method = findMethod(name, List.class, Long.class, String.class, Long.class);
        }
        return method.invoke(target, args);
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, final int expireScopeCount,
                        final int storeScopeCount, final int targetStoreScopeCount,
                        final int coachScopeCount) {
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if ("countAdjustableBenefits".equals(method.getName())) {
                    return expireScopeCount;
                }
                if ("queryDetail".equals(method.getName())) {
                    return detail((Long) args[0]);
                }
                if ("lockServiceCoachBenefits".equals(method.getName())) {
                    return Arrays.asList(10L, 11L);
                }
                if ("lockSalesChangeableBenefitIds".equals(method.getName())) {
                    return Arrays.asList(10L, 11L);
                }
                if ("countChangeableBenefits".equals(method.getName())) {
                    return storeScopeCount;
                }
                if ("countStoreAddressInScope".equals(method.getName())) {
                    return targetStoreScopeCount;
                }
                if ("countCoachChangeableBenefits".equals(method.getName())) {
                    return coachScopeCount;
                }
                if ("countSalesCoachAssignableBenefits".equals(method.getName())) {
                    return coachScopeCount;
                }
                if (method.getReturnType() == int.class) {
                    return 0;
                }
                return null;
            }
        };
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    private void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
