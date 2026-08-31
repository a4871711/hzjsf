package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.SysMemberBenefitDao;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 会员私教权益后台批量调整的业务校验测试。 */
public class SysMemberBenefitServiceImplTest {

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
            service.batchAdjustTotalLessons(Arrays.asList(10L, 11L), "decrease", 3, "100,101");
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

        service.batchAdjustTotalLessons(ids, "increase", 5, "100,101");
        service.batchAdjustTotalLessons(ids, "decrease", 2, "100,101");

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
                    Arrays.asList(10L, 11L), "increase", Integer.valueOf(30), "100,101");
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
                    Arrays.asList(10L, 11L), 202L, "100,101");
            fail("目标门店不在权限范围内时必须拒绝");
        } catch (InvocationTargetException expected) {
            assertTrue(expected.getCause() instanceof RRException);
            assertTrue(expected.getCause().getMessage().contains("目标门店不存在或不在门店权限范围"));
        }
    }

    @Test
    public void shouldRejectCoachBatchWhenCoachDoesNotServeAllSelectedBenefitStores() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithDao(2, 2, 0, 1);

        try {
            invoke(service, "batchChangeCoach",
                    Arrays.asList(10L, 11L), 303L, "100,101");
            fail("服务人未覆盖全部权益门店时必须整批拒绝");
        } catch (InvocationTargetException expected) {
            assertTrue(expected.getCause() instanceof RRException);
            assertTrue(expected.getCause().getMessage().contains("服务人"));
        }
    }

    @Test
    public void shouldRejectWholePauseBatchWhenOneBenefitCannotPause() throws Exception {
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(
                Arrays.asList(10L), Arrays.asList(10L, 11L), 2, 2, null);

        try {
            service.batchStartPause(Arrays.asList(10L, 11L), "100,101");
            fail("存在非生效、过期或已预约权益时必须整批拒绝请假");
        } catch (RRException expected) {
            assertTrue(expected.getMessage().contains("已有未完成预约"));
        }
    }

    @Test
    public void shouldStartAndEndPauseAfterLockingWholeBatch() throws Exception {
        List<String> calls = new ArrayList<String>();
        List<Long> ids = Arrays.asList(10L, 11L);
        SysMemberBenefitServiceImpl service = serviceWithPauseDao(ids, ids, 2, 2, calls);

        service.batchStartPause(ids, "100,101");
        service.batchEndPause(ids, "100,101");

        assertEquals(Arrays.asList(
                "lockPausableBenefitIds", "startPauseBatch",
                "lockPausedBenefitIds", "endPauseBatch"), calls);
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
        return service;
    }

    private SysMemberBenefitServiceImpl serviceWithPauseDao(final List<Long> pausableIds,
                                                             final List<Long> pausedIds,
                                                             final int startRows,
                                                             final int endRows,
                                                             final List<String> calls) throws Exception {
        SysMemberBenefitServiceImpl service = new SysMemberBenefitServiceImpl();
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if (calls != null) {
                    calls.add(method.getName());
                }
                if ("lockPausableBenefitIds".equals(method.getName())) {
                    return pausableIds;
                }
                if ("startPauseBatch".equals(method.getName())) {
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
                if (calls != null) {
                    calls.add(method.getName());
                }
                if ("lockLessonAdjustableBenefitIds".equals(method.getName())) {
                    return adjustableIds;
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
        return service;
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
            method = findMethod(name, List.class, String.class, Integer.class, String.class);
        } else {
            method = findMethod(name, List.class, Long.class, String.class);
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
                if ("countChangeableBenefits".equals(method.getName())) {
                    return storeScopeCount;
                }
                if ("countStoreAddressInScope".equals(method.getName())) {
                    return targetStoreScopeCount;
                }
                if ("countCoachChangeableBenefits".equals(method.getName())) {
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
