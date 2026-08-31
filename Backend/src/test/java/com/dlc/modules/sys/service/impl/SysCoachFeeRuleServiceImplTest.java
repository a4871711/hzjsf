package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.PtCoachMonthlyCommissionRuleDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

/** 普通提成规则与包月课程隔离的回归测试。 */
public class SysCoachFeeRuleServiceImplTest {

    @Test
    public void shouldRejectMonthlyProductForOrdinaryCommissionRule() throws Exception {
        SysCoachFeeRuleServiceImpl service = serviceWithMonthlyProductCount(1);
        PtCoachFeeRuleEntity entity = ordinaryRule(100L);

        try {
            service.save(entity);
            fail("包月商品不能保存到普通提成规则");
        } catch (RRException expected) {
            // 预期由后端业务校验明确拒绝。
        }
    }

    @Test
    public void shouldKeepOrdinaryProductAvailableForOrdinaryCommissionRule() throws Exception {
        SysCoachFeeRuleServiceImpl service = serviceWithMonthlyProductCount(0);

        service.save(ordinaryRule(200L));
    }

    @Test
    public void shouldAllowSalesCommissionForMonthlyProduct() throws Exception {
        SysCoachFeeRuleServiceImpl service = serviceWithMonthlyProductCount(1);
        PtCoachFeeRuleEntity entity = ordinaryRule(100L);
        entity.setRuleType(2);

        service.save(entity);
    }

    @Test
    public void shouldAllowMonthlyLessonRuleForMonthlyProduct() throws Exception {
        SysCoachFeeRuleServiceImpl service = serviceWithMonthlyProductCount(1);
        PtCoachFeeRuleEntity entity = ordinaryRule(100L);
        entity.setRuleType(3);
        entity.setStandardLessonCount(10);
        entity.setBelowStandardLessonFee(new BigDecimal("50"));

        service.save(entity);
    }

    @Test
    public void shouldRejectMonthlyLessonRuleForOrdinaryProduct() throws Exception {
        SysCoachFeeRuleServiceImpl service = serviceWithMonthlyProductCount(0);
        PtCoachFeeRuleEntity entity = ordinaryRule(100L);
        entity.setRuleType(3);
        entity.setStandardLessonCount(10);
        entity.setBelowStandardLessonFee(new BigDecimal("50"));

        try {
            service.save(entity);
            fail("包月课时提成不能绑定普通课程");
        } catch (RRException expected) {
            // 预期由课程类型校验拒绝。
        }
    }

    @Test
    public void shouldExpandCoachStoreAndProductCombinations() throws Exception {
        final List<Long> lockedCoachIds = new ArrayList<>();
        final List<PtCoachFeeRuleEntity> savedRows = new ArrayList<>();
        InvocationHandler feeRuleHandler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if ("lockCoachForUpdate".equals(method.getName())) {
                    Long coachId = (Long) args[0];
                    lockedCoachIds.add(coachId);
                    return coachId;
                }
                if ("save".equals(method.getName())) {
                    savedRows.add((PtCoachFeeRuleEntity) args[0]);
                    return 1;
                }
                if (method.getReturnType() == int.class) { return 0; }
                if (method.getReturnType() == long.class) { return 0L; }
                if (method.getReturnType() == boolean.class) { return false; }
                return null;
            }
        };

        SysCoachFeeRuleServiceImpl service = new SysCoachFeeRuleServiceImpl();
        setField(service, "ptCoachFeeRuleDao", proxy(PtCoachFeeRuleDao.class, feeRuleHandler));
        setField(service, "ptCoachMonthlyCommissionRuleDao", proxy(PtCoachMonthlyCommissionRuleDao.class, 0));

        PtCoachFeeRuleEntity entity = ordinaryRule(100L);
        entity.setCoachId(null);
        entity.setCoachIds(Arrays.asList(2L, 1L));
        entity.setStoreIds(Arrays.asList(20L, 10L));
        entity.setProductIds(Arrays.asList(200L, 100L));
        service.save(entity);

        assertEquals(Arrays.asList(1L, 2L), lockedCoachIds);
        assertEquals(8, savedRows.size());
        Set<String> combinations = new HashSet<>();
        for (PtCoachFeeRuleEntity row : savedRows) {
            combinations.add(row.getCoachId() + "-" + row.getStoreId() + "-" + row.getProductId());
        }
        assertEquals(8, combinations.size());
    }

    @Test
    public void shouldClearEffectiveTimeWhenGroupChangesToImmediate() throws Exception {
        final PtCoachFeeRuleEntity old = persistedRule(11L, new Date(1700000000000L));
        final List<PtCoachFeeRuleEntity> savedRows = new ArrayList<>();
        InvocationHandler feeRuleHandler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if ("queryByIds".equals(method.getName()) || "queryByIdsForUpdate".equals(method.getName())) {
                    return Collections.singletonList(old);
                }
                if ("lockCoachForUpdate".equals(method.getName())) {
                    return args[0];
                }
                if ("save".equals(method.getName())) {
                    savedRows.add((PtCoachFeeRuleEntity) args[0]);
                    return 1;
                }
                if (method.getReturnType() == int.class) { return 0; }
                if (method.getReturnType() == long.class) { return 0L; }
                if (method.getReturnType() == boolean.class) { return false; }
                return null;
            }
        };

        SysCoachFeeRuleServiceImpl service = new SysCoachFeeRuleServiceImpl();
        setField(service, "ptCoachFeeRuleDao", proxy(PtCoachFeeRuleDao.class, feeRuleHandler));
        setField(service, "ptCoachMonthlyCommissionRuleDao", proxy(PtCoachMonthlyCommissionRuleDao.class, 0));

        PtCoachFeeRuleEntity update = ordinaryRule(100L);
        update.setId(11L);
        update.setIds(Collections.singletonList(11L));
        update.setCoachIds(Collections.singletonList(1L));
        update.setStoreIds(Collections.singletonList(10L));
        update.setProductIds(Collections.singletonList(100L));
        update.setEffectiveTime(null);
        update.setUpdatedBy(9L);
        service.update(update);

        assertEquals(1, savedRows.size());
        assertNull(savedRows.get(0).getEffectiveTime());
    }

    private SysCoachFeeRuleServiceImpl serviceWithMonthlyProductCount(final int count) throws Exception {
        SysCoachFeeRuleServiceImpl service = new SysCoachFeeRuleServiceImpl();
        setField(service, "ptCoachFeeRuleDao", proxy(PtCoachFeeRuleDao.class, 0));
        setField(service, "ptCoachMonthlyCommissionRuleDao", proxy(PtCoachMonthlyCommissionRuleDao.class, count));
        return service;
    }

    private PtCoachFeeRuleEntity ordinaryRule(Long productId) {
        PtCoachFeeRuleEntity entity = new PtCoachFeeRuleEntity();
        entity.setRuleName("普通规则");
        entity.setCoachId(1L);
        entity.setProductIds(Collections.singletonList(productId));
        entity.setRuleType(1);
        entity.setCommissionRate(new BigDecimal("20"));
        entity.setStatus(1);
        return entity;
    }

    private PtCoachFeeRuleEntity persistedRule(Long id, Date effectiveTime) {
        PtCoachFeeRuleEntity entity = new PtCoachFeeRuleEntity();
        entity.setId(id);
        entity.setRuleName("普通规则");
        entity.setCoachId(1L);
        entity.setStoreId(10L);
        entity.setProductId(100L);
        entity.setRuleType(1);
        entity.setLessonFee(BigDecimal.ZERO);
        entity.setCommissionRate(new BigDecimal("20"));
        entity.setEffectiveTime(effectiveTime);
        entity.setStatus(1);
        entity.setCreatedBy(8L);
        entity.setCreatedAt(new Date(1600000000000L));
        return entity;
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, final int monthlyProductCount) {
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if ("countMonthlyProduct".equals(method.getName())) {
                    return monthlyProductCount;
                }
                if ("lockCoachForUpdate".equals(method.getName())) {
                    return 1L;
                }
                if (method.getReturnType() == int.class) {
                    return 0;
                }
                if (method.getReturnType() == long.class) {
                    return 0L;
                }
                if (method.getReturnType() == boolean.class) {
                    return false;
                }
                return null;
            }
        };
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    private void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
