package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.PtProductTypeDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.PtProductTypeEntity;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;

import static org.junit.Assert.*;

/** 类型默认规则：不依赖商品列表，覆盖新增商品，隔离包月并保留历史按节兼容。 */
public class SysCoachFeeRuleServiceImplTest {
    private SysCoachFeeRuleServiceImpl service;
    private final List<PtCoachFeeRuleEntity> saved = new ArrayList<>();
    private final List<Long> locked = new ArrayList<>();
    private List<PtCoachFeeRuleEntity> matching = new ArrayList<>();
    private PtCoachFeeRuleEntity old;
    private boolean typeDeleted;
    private int legacyOrders;
    private int duplicates;

    @Before public void setup() throws Exception {
        service = new SysCoachFeeRuleServiceImpl();
        inject("ptCoachFeeRuleDao", proxy(PtCoachFeeRuleDao.class, (method, args) -> {
            switch (method) {
                case "lockCoachForUpdate": locked.add((Long) args[0]); return args[0];
                case "countByUk": return duplicates;
                case "countLegacyMonthlyLessonOrders": return legacyOrders;
                case "save": saved.add((PtCoachFeeRuleEntity) args[0]); return 1;
                case "update": saved.add((PtCoachFeeRuleEntity) args[0]); return 1;
                case "deleteBatch": return 1;
                case "queryEnabledByCoach": return matching;
                case "queryObject": case "queryObjectForUpdate": return old;
                case "queryByIds": case "queryByIdsForUpdate": return Collections.singletonList(old);
                default: throw new AssertionError(method);
            }
        }));
        inject("ptProductTypeDao", proxy(PtProductTypeDao.class, (method, args) -> {
            assertEquals("queryObjectForShare", method);
            if (Long.valueOf(999L).equals(args[0])) return null;
            PtProductTypeEntity type = new PtProductTypeEntity();
            type.setId((Long) args[0]); type.setDeleted(typeDeleted ? 1 : 0);
            return type;
        }));
    }

    @Test public void typeCanBeConfiguredBeforeAnyProductExists() {
        service.save(form(2L, 1));
        assertEquals(Long.valueOf(2L), saved.get(0).getProductTypeId());
    }

    @Test public void monthlyTypeNeedsNoIndividualProducts() {
        service.save(form(3L, 3));
        assertEquals(Long.valueOf(3L), saved.get(0).getProductTypeId());
        assertEquals(Integer.valueOf(10), saved.get(0).getStandardLessonCount());
    }

    @Test public void monthlyRuleRejectsOtherOrAllTypes() {
        reject(() -> service.save(form(2L, 3)), "包月服务");
        PtCoachFeeRuleEntity all = form(3L, 3); all.setProductTypeIds(Collections.emptyList());
        reject(() -> service.save(all), "包月服务"); assertTrue(saved.isEmpty());
    }

    @Test public void lessonRuleOnlyAllowsPackageProductType() {
        reject(() -> service.save(form(3L, 1)), "节次套餐");
        legacyOrders = 1;
        reject(() -> service.save(form(3L, 1)), "节次套餐");
        reject(() -> service.save(form(1L, 1)), "节次套餐");
        reject(() -> service.save(form(4L, 1)), "节次套餐");
        PtCoachFeeRuleEntity all = form(2L, 1); all.setProductTypeIds(Collections.emptyList());
        reject(() -> service.save(all), "节次套餐");
        assertTrue(saved.isEmpty());
        service.save(form(2L, 1));
        assertEquals(Long.valueOf(2L), saved.get(0).getProductTypeId());
    }

    @Test public void salesCanUseMonthlyTypeOrAllTypes() {
        service.save(form(3L, 2));
        PtCoachFeeRuleEntity all = form(2L, 2); all.setProductTypeIds(Collections.emptyList());
        service.save(all); assertEquals(Long.valueOf(0L), saved.get(1).getProductTypeId());
    }

    @Test public void rejectsMissingDeletedAndMalformedTypeInsteadOfBroadeningScope() {
        reject(() -> service.save(form(999L, 1)), "不存在");
        typeDeleted = true; reject(() -> service.save(form(2L, 1)), "已删除");
        reject(() -> service.save(form(-1L, 1)), "参数无效");
        PtCoachFeeRuleEntity absent = form(2L, 1); absent.setProductTypeIds(null);
        reject(() -> service.save(absent), "刷新页面"); assertTrue(saved.isEmpty());
    }

    @Test public void expandsAndDeduplicatesCoachStoreTypeCombinationsWithSortedLocks() {
        PtCoachFeeRuleEntity form = form(2L, 2);
        form.setCoachIds(Arrays.asList(2L, 1L, 2L));
        form.setStoreIds(Arrays.asList(20L, 10L));
        form.setProductTypeIds(Arrays.asList(2L, 4L, 2L));
        service.save(form);
        assertEquals(Arrays.asList(1L, 2L), locked);
        Set<String> combinations = new HashSet<>();
        for (PtCoachFeeRuleEntity row : saved) combinations.add(row.getCoachId()+"-"+row.getStoreId()+"-"+row.getProductTypeId());
        assertEquals(8, saved.size()); assertEquals(8, combinations.size());
    }

    @Test public void duplicateTypeRuleFailsBeforeAnyInsert() {
        duplicates = 1; reject(() -> service.save(form(2L, 1)), "规则已存在");
        assertTrue(saved.isEmpty());
    }

    @Test public void groupEditPreservesTypeAndCanClearEffectiveTime() {
        old = form(2L, 1); old.setId(11L); old.setProductTypeId(2L); old.setStoreId(10L);
        old.setLessonFee(BigDecimal.ZERO); old.setEffectiveTime(new Date(1700000000000L));
        old.setCreatedAt(new Date(1600000000000L)); old.setCreatedBy(8L);
        PtCoachFeeRuleEntity update = form(2L, 1);
        update.setId(11L); update.setIds(Collections.singletonList(11L));
        update.setStoreIds(Collections.singletonList(10L)); update.setEffectiveTime(null);
        service.update(update);
        assertEquals(1, saved.size()); assertNull(saved.get(0).getEffectiveTime());
        assertEquals(Long.valueOf(2L), saved.get(0).getProductTypeId());
    }

    @Test public void enableRejectsDeletedType() {
        old = form(2L, 1); old.setId(11L); old.setProductTypeId(2L); typeDeleted = true;
        reject(() -> service.changeStatus(11L, 1), "已删除"); assertTrue(saved.isEmpty());
    }

    @Test public void matchRanksExactTypeBeforeExactStoreAndHonoursEffectiveTime() {
        PtCoachFeeRuleEntity global = rule(1L, 0L, 0L);
        PtCoachFeeRuleEntity store = rule(2L, 0L, 10L);
        PtCoachFeeRuleEntity type = rule(3L, 2L, 0L);
        PtCoachFeeRuleEntity exact = rule(4L, 2L, 10L);
        matching = Arrays.asList(global, store, type, exact);
        assertSame(exact, service.matchFeeRuleByProductType(1L, 2L, 10L, 1));
        exact.setEffectiveTime(new Date(Long.MAX_VALUE));
        assertSame(type, service.matchFeeRuleByProductType(1L, 2L, 10L, 1));
        assertSame(store, service.matchFeeRuleByProductType(1L, 4L, 10L, 1));
        assertSame(global, service.matchFeeRuleByProductType(1L, 4L, 20L, 1));
    }

    @Test public void differentTypeCannotUseMonthlyRuleAndMissingSnapshotIsNotGuessed() {
        matching = Collections.singletonList(rule(1L, 3L, 0L));
        assertNull(service.matchFeeRuleByProductType(1L, 2L, 10L, 3));
        matching = Collections.singletonList(rule(2L, 0L, 0L));
        assertNull(service.matchFeeRuleByProductType(1L, null, 10L, 1));
        assertNull(service.matchFeeRuleByProductType(1L, 0L, 10L, 1));
    }

    private PtCoachFeeRuleEntity form(Long typeId, int ruleType) {
        PtCoachFeeRuleEntity form = new PtCoachFeeRuleEntity(); form.setRuleName("类型默认规则");
        form.setCoachId(1L); form.setProductTypeIds(Collections.singletonList(typeId));
        form.setRuleType(ruleType); form.setCommissionRate(new BigDecimal("40")); form.setStatus(1);
        if (ruleType == 3) { form.setStandardLessonCount(10); form.setBelowStandardLessonFee(new BigDecimal("50")); }
        return form;
    }
    private PtCoachFeeRuleEntity rule(Long id, Long typeId, Long storeId) {
        PtCoachFeeRuleEntity row = new PtCoachFeeRuleEntity(); row.setId(id);
        row.setProductTypeId(typeId); row.setStoreId(storeId); return row;
    }
    private void reject(Runnable action, String message) {
        try { action.run(); fail("应拒绝不合法规则"); } catch (RRException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains(message)); }
    }
    private void inject(String name, Object value) throws Exception {
        Field f = service.getClass().getDeclaredField(name); f.setAccessible(true); f.set(service, value);
    }
    private interface Call { Object run(String name, Object[] args); }
    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type, Call call) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> call.run(m.getName(), a));
    }
}
