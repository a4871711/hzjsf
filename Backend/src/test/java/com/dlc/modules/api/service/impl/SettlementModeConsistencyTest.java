package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.sys.entity.PtProductEntity;
import com.dlc.modules.sys.service.impl.SysPtProductServiceImpl;
import org.junit.Test;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;
import static org.junit.Assert.*;

/** 合成商品验证保存与下单入口一致性，不连接业务数据库。 */
public class SettlementModeConsistencyTest {
    @Test public void monthlyDefaultsToCycleSpecialToTieredAndOrdinaryToLesson() {
        assertEquals(2, PrivateSettlementRules.resolveProductMode(3L, null));
        assertEquals(3, PrivateSettlementRules.resolveProductMode(1L, null));
        assertEquals(3, PrivateSettlementRules.resolveProductMode(7L, null));
        assertEquals(1, PrivateSettlementRules.resolveProductMode(2L, null));
    }
    @Test public void validModesArePreserved() {
        assertEquals(2, PrivateSettlementRules.resolveProductMode(3L, 2));
        assertEquals(3, PrivateSettlementRules.resolveProductMode(1L, 3));
        assertEquals(3, PrivateSettlementRules.resolveProductMode(7L, 3));
        assertEquals(1, PrivateSettlementRules.resolveProductMode(2L, 1));
    }
    @Test(expected = RRException.class) public void monthlyLessonModeIsRejected() {
        PrivateSettlementRules.resolveProductMode(3L, 1);
    }
    @Test(expected = RRException.class) public void ordinaryCycleModeIsRejected() {
        PrivateSettlementRules.resolveProductMode(2L, 2);
    }
    @Test(expected = RRException.class) public void specialLessonModeMismatchIsRejected() {
        PrivateSettlementRules.resolveProductMode(1L, 1);
    }
    @Test(expected = RRException.class) public void unknownModeIsRejected() {
        PrivateSettlementRules.resolveProductMode(3L, 9);
    }
    @Test public void newMonthlyOrderUsesCycleSnapshot() {
        PtProduct product = product(null);
        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        new PrivateSettlementServiceImpl().snapshot(order, product);
        assertEquals(Integer.valueOf(2), order.getSettlementMode());
        assertEquals(Integer.valueOf(1), order.getSettlementVersion());
    }
    @Test(expected = RRException.class) public void snapshotRejectsConflictingProduct() {
        new PrivateSettlementServiceImpl().snapshot(new PtPrivateOrderEntity(), product(1));
    }
    @Test public void productSaveValidationRejectsConflict() throws Exception {
        PtProductEntity product = new PtProductEntity();
        product.setProductTypeId(3L); product.setSettlementMode(1);
        Method method = SysPtProductServiceImpl.class.getDeclaredMethod("normalizeSettlement", PtProductEntity.class);
        method.setAccessible(true);
        try {
            method.invoke(new SysPtProductServiceImpl(), product);
            fail("包月商品不能保存为按节结算");
        } catch (InvocationTargetException e) {
            assertTrue(e.getCause() instanceof RRException);
            assertTrue(e.getCause().getMessage().contains("商品类型与结算方式不一致"));
        }
    }
    private PtProduct product(Integer mode) {
        PtProduct product = new PtProduct(); product.setProductTypeId(3L);
        product.setSettlementMode(mode); product.setValidityDays(30); product.setLessonLimitType(1);
        return product;
    }
}
