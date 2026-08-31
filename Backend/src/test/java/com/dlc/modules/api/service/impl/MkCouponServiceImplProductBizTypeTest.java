package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.MkCouponApiDao;
import com.dlc.modules.api.dao.MkMemberCouponApiDao;
import com.dlc.modules.api.entity.MkCouponEntity;
import com.dlc.modules.api.entity.MkMemberCouponEntity;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;

/**
 * 优惠券指定商品跨业务类型回归测试。
 * 私教商品与会员卡可能出现相同主键，必须同时命中 biz_type 与 product_id 才能使用。
 */
public class MkCouponServiceImplProductBizTypeTest {

    @Test
    public void shouldAllowSameProductIdOnlyForConfiguredCardBizType() throws Exception {
        MkCouponEntity coupon = fullReductionCoupon();
        MkMemberCouponEntity memberCoupon = unusedMemberCoupon();
        MkCouponServiceImpl service = service(coupon, memberCoupon, 2);

        BigDecimal cardDiscount = service.calcCouponDiscount(
                21L, 31L, 41L, 2, 51L, new BigDecimal("100.00"), true);
        BigDecimal privateDiscount = service.calcCouponDiscount(
                21L, 31L, 41L, 1, 51L, new BigDecimal("100.00"), true);

        assertEquals(new BigDecimal("10.00"), cardDiscount);
        assertEquals(BigDecimal.ZERO, privateDiscount);
    }

    @Test
    public void shouldKeepNullBizTypeCompatibleWithPrivateProduct() throws Exception {
        MkCouponServiceImpl service = service(fullReductionCoupon(), unusedMemberCoupon(), 1);

        BigDecimal discount = service.calcCouponDiscount(
                21L, 31L, 41L, null, 51L, new BigDecimal("100.00"), true);

        assertEquals(new BigDecimal("10.00"), discount);
    }

    @Test(expected = RRException.class)
    public void shouldRejectUnsupportedProductBizType() throws Exception {
        MkCouponServiceImpl service = service(fullReductionCoupon(), unusedMemberCoupon(), 1);
        service.calcCouponDiscount(
                21L, 31L, 41L, 3, 51L, new BigDecimal("100.00"), true);
    }

    private MkCouponServiceImpl service(final MkCouponEntity coupon,
                                        final MkMemberCouponEntity memberCoupon,
                                        final int allowedBizType) throws Exception {
        MkCouponApiDao couponDao = (MkCouponApiDao) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{MkCouponApiDao.class},
                (proxy, method, args) -> {
                    if ("selectById".equals(method.getName())) return coupon;
                    if ("countStoreApplicable".equals(method.getName())) return 1;
                    if ("countProductApplicable".equals(method.getName())) {
                        return Integer.valueOf(String.valueOf(args[1])) == allowedBizType ? 1 : 0;
                    }
                    return primitiveDefault(method.getReturnType());
                });
        MkMemberCouponApiDao memberDao = (MkMemberCouponApiDao) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{MkMemberCouponApiDao.class},
                (proxy, method, args) -> {
                    if ("selectByIdWithCoupon".equals(method.getName())) return memberCoupon;
                    return primitiveDefault(method.getReturnType());
                });
        MkCouponServiceImpl service = new MkCouponServiceImpl();
        setField(service, "mkCouponApiDao", couponDao);
        setField(service, "mkMemberCouponApiDao", memberDao);
        return service;
    }

    private MkCouponEntity fullReductionCoupon() {
        MkCouponEntity coupon = new MkCouponEntity();
        coupon.setId(11L);
        coupon.setCouponType(1);
        coupon.setDiscountAmount(new BigDecimal("10.00"));
        coupon.setScopeType(2);
        coupon.setIsNewUserCoupon(0);
        return coupon;
    }

    private MkMemberCouponEntity unusedMemberCoupon() {
        MkMemberCouponEntity memberCoupon = new MkMemberCouponEntity();
        memberCoupon.setCouponId(11L);
        memberCoupon.setUseStatus(0);
        return memberCoupon;
    }

    private void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private Object primitiveDefault(Class<?> type) {
        if (type == Integer.TYPE) return 0;
        if (type == Long.TYPE) return 0L;
        if (type == Boolean.TYPE) return false;
        return null;
    }
}
