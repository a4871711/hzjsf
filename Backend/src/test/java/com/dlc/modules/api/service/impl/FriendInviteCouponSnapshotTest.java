package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.FriendInviteDao;
import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.api.entity.InviteTier;
import com.dlc.modules.sys.service.impl.SysFriendInviteServiceImpl;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class FriendInviteCouponSnapshotTest {
    @Test public void bothAdminAndMemberDetailsReadAmountsFromTheFrozenSnapshot() throws Exception {
        InviteTier tier = sysTier();
        tier.setLegacySnapshot("{\"couponPrice\":60.00,\"limitPrice\":100.00,\"storeAddrIds\":\"10\"}");
        FriendInviteDao dao = (FriendInviteDao) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {FriendInviteDao.class}, (proxy, method, args) -> {
                    if ("tiers".equals(method.getName())) return Collections.singletonList(tier);
                    if ("activity".equals(method.getName()) || "current".equals(method.getName())) {
                        InviteActivity activity = new InviteActivity(); activity.setId(1L); return activity;
                    }
                    throw new AssertionError(method.getName());
                });
        SysFriendInviteServiceImpl admin = new SysFriendInviteServiceImpl(); inject(admin, dao);
        InviteTier adminTier = admin.info(1L).getTiers().get(0);
        assertEquals(new BigDecimal("60.00"), adminTier.getDiscountAmount());
        assertEquals(new BigDecimal("100.00"), adminTier.getUseThresholdAmount());
        FriendInviteServiceImpl member = new FriendInviteServiceImpl(); inject(member, dao);
        InviteTier memberTier = member.current(null).getTiers().get(0);
        assertEquals(adminTier.getDiscountAmount(), memberTier.getDiscountAmount());
        String output = JSON.toJSONString(memberTier);
        assertFalse(output.contains("legacySnapshot")); assertFalse(output.contains("storeAddrIds"));
    }

    @Test public void legacyMarketingCouponWithTheSameIdKeepsItsOwnDiscountAndThreshold() {
        InviteTier old = new InviteTier(); old.setCouponSource("mk"); old.setCouponId(7L);
        old.setDiscountRate(new BigDecimal("8.5")); old.setUseThresholdAmount(new BigDecimal("200"));
        InviteTier current = sysTier(); current.setLegacySnapshot("{\"couponPrice\":60}");
        FriendInviteCouponSnapshot.describe(Arrays.asList(old,current));
        assertEquals(new BigDecimal("8.5"),old.getDiscountRate());
        assertEquals(new BigDecimal("200"),old.getUseThresholdAmount());
        assertEquals(new BigDecimal("60"),current.getDiscountAmount());
    }

    @Test public void fitnessDaysWithoutACouponDoNotRequireASnapshot() {
        InviteTier tier = new InviteTier(); tier.setCouponSource("sys"); tier.setRewardDays(2);
        FriendInviteCouponSnapshot.describe(Collections.singletonList(tier));
        assertNull(tier.getDiscountAmount());
    }

    @Test public void missingSnapshotReturnsAnActionableBusinessError() {
        assertInvalid(null);
    }

    @Test public void brokenSnapshotReturnsAnActionableBusinessError() {
        assertInvalid("{broken");
    }

    private InviteTier sysTier() {
        InviteTier tier = new InviteTier(); tier.setCouponSource("sys"); tier.setCouponId(7L); return tier;
    }
    private void assertInvalid(String snapshot) {
        InviteTier tier = sysTier(); tier.setLegacySnapshot(snapshot);
        try { FriendInviteCouponSnapshot.describe(Collections.singletonList(tier)); fail("异常快照应拒绝"); }
        catch (RRException expected) { assertTrue(expected.getMessage().contains("快照")); }
    }
    private void inject(Object service, FriendInviteDao dao) throws Exception {
        Field field = service.getClass().getDeclaredField("friendInviteDao"); field.setAccessible(true); field.set(service,dao);
    }
}
