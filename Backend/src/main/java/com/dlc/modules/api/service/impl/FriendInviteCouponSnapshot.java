package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.entity.InviteTier;
import java.util.List;

/** 在Java中读取券快照，兼容业务库不支持MySQL JSON函数的情况。 */
public final class FriendInviteCouponSnapshot {
    private FriendInviteCouponSnapshot() { }

    public static List<InviteTier> describe(List<InviteTier> tiers) {
        for (InviteTier tier : tiers) {
            if (!"sys".equals(tier.getCouponSource()) || tier.getCouponId() == null) continue;
            Coupon coupon;
            try { coupon = JSON.parseObject(tier.getLegacySnapshot(), Coupon.class); }
            catch (JSONException e) { throw new RRException("邀请奖励券快照格式异常，请联系工作人员核对活动"); }
            if (coupon == null || coupon.getCouponPrice() == null || coupon.getCouponPrice().signum() <= 0) {
                throw new RRException("邀请奖励券快照缺失或金额异常，请联系工作人员核对活动");
            }
            tier.setDiscountAmount(coupon.getCouponPrice());
            tier.setUseThresholdAmount(coupon.getLimitPrice());
        }
        return tiers;
    }
}
