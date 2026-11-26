package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.FriendInviteDao;
import com.dlc.modules.api.dao.CouponPackDao;
import com.dlc.modules.api.entity.CouponPackItem;
import com.dlc.modules.api.service.impl.CouponPackTemplateService;
import com.dlc.modules.api.service.impl.FriendInviteCouponSnapshot;
import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.api.entity.InviteTier;
import com.dlc.modules.sys.service.SysFriendInviteService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service("sysFriendInviteService")
public class SysFriendInviteServiceImpl implements SysFriendInviteService {
    @Autowired
    private FriendInviteDao friendInviteDao;
    @Autowired
    private CouponPackDao couponPackDao;
    @Override
    public List<CouponPackItem> options(String keyword) { return couponPackDao.sysOptions(keyword == null ? null : keyword.trim()); }
    @Autowired
    private CouponPackTemplateService couponPackTemplateService;
    @Override
    public List<InviteActivity> list() { return friendInviteDao.activities(); }
    @Override
    public InviteActivity info(Long id) {
        InviteActivity activity = friendInviteDao.activity(id);
        if (activity == null) { throw new RRException("邀请活动不存在"); }
        activity.setTiers(FriendInviteCouponSnapshot.describe(friendInviteDao.tiers(id))); return activity;
    }
    @Override
    public List<Map<String,Object>> records(Long id) { return friendInviteDao.adminRecords(id); }

    @Override
    public void save(InviteActivity activity) {
        validate(activity);
        InviteActivity old = activity.getId() == null ? null : friendInviteDao.lockActivity(activity.getId());
        if (activity.getId() != null && old == null) { throw new RRException("邀请活动不存在"); }
        InviteActivity active = friendInviteDao.current(null);
        if (activity.getStatus() == 1 && active != null && !active.getId().equals(activity.getId())) {
            throw new RRException("请先下架当前活动，同一时间只能上架一个邀请活动");
        }
        if (old != null && old.getParticipantCount() > 0) {
            if (!sameTiers(friendInviteDao.tiers(old.getId()), activity.getTiers())) {
                throw new RRException("已有会员参与，奖励规则已锁定；变更规则请下架后新建活动");
            }
            friendInviteDao.updateActivity(activity); return;
        }
        // 多张模板按ID顺序加锁，与优惠券编辑和券包配置保持一致。
        List<InviteTier> withCoupon = new ArrayList<InviteTier>();
        for (InviteTier tier : activity.getTiers()) { if (tier.getCouponId() != null) { withCoupon.add(tier); } }
        Collections.sort(withCoupon, Comparator.comparing(InviteTier::getCouponSource).thenComparing(InviteTier::getCouponId));
        for (InviteTier tier : withCoupon) {
            CouponPackItem coupon = new CouponPackItem();
            coupon.setCouponId(tier.getCouponId());
            couponPackTemplateService.snapshot(coupon, tier.getCouponSource());
            tier.setCouponName(coupon.getCouponName()); tier.setCouponType(coupon.getCouponType()); tier.setValidDays(coupon.getValidDays());
            tier.setLegacySnapshot(coupon.getLegacySnapshot());
        }
        if (old == null) { friendInviteDao.saveActivity(activity); }
        else { friendInviteDao.updateActivity(activity); friendInviteDao.clearTiers(activity.getId()); }
        for (InviteTier tier : activity.getTiers()) { tier.setActivityId(activity.getId()); friendInviteDao.saveTier(tier); }
    }

    private void validate(InviteActivity activity) {
        if (activity == null || StringUtils.isBlank(activity.getTitle()) || activity.getTitle().trim().length() > 100) {
            throw new RRException("请输入100字以内的活动名称");
        }
        activity.setTitle(activity.getTitle().trim());
        if (!Integer.valueOf(0).equals(activity.getStatus()) && !Integer.valueOf(1).equals(activity.getStatus())) {
            throw new RRException("活动状态不合法");
        }
        if (activity.getTiers() == null || activity.getTiers().isEmpty() || activity.getTiers().size() > 20) {
            throw new RRException("请配置1到20个奖励档位");
        }
        Set<Integer> thresholds = new HashSet<Integer>();
        for (InviteTier tier : activity.getTiers()) {
            if (tier == null || tier.getThresholdCount() == null || tier.getThresholdCount() < 1
                    || tier.getThresholdCount() > 10000 || !thresholds.add(tier.getThresholdCount())) {
                throw new RRException("邀请人数须为1到10000的整数，档位不能重复");
            }
            if (tier.getRewardDays() == null) { tier.setRewardDays(0); }
            if (tier.getCouponQuantity() == null) { tier.setCouponQuantity(0); }
            if (tier.getRewardDays() < 0 || tier.getRewardDays() > 365 || tier.getCouponQuantity() < 0 || tier.getCouponQuantity() > 100
                    || (tier.getCouponId() == null && tier.getCouponQuantity() != 0)
                    || (tier.getCouponId() != null && tier.getCouponQuantity() < 1)
                    || (tier.getRewardDays() == 0 && tier.getCouponQuantity() == 0)) {
                throw new RRException("每档至少选择一种奖励：健身天数1到365天，优惠券1到100张");
            }
            if (tier.getCouponId() == null) { tier.setCouponName(null); tier.setCouponType(null); tier.setValidDays(null); }
            if (StringUtils.isBlank(tier.getCouponSource())) tier.setCouponSource("sys");
            if (!"sys".equals(tier.getCouponSource()) && !"mk".equals(tier.getCouponSource())) {
                throw new RRException("优惠券来源不合法");
            }
            tier.setLegacySnapshot(null);
        }
        Collections.sort(activity.getTiers(), Comparator.comparing(InviteTier::getThresholdCount));
    }

    private boolean sameTiers(List<InviteTier> old, List<InviteTier> next) {
        if (old.size() != next.size()) { return false; }
        for (int i = 0; i < old.size(); i++) {
            InviteTier a = old.get(i), b = next.get(i);
            if (!Objects.equals(a.getThresholdCount(), b.getThresholdCount()) || !Objects.equals(a.getRewardDays(), b.getRewardDays())
                    || !Objects.equals(a.getCouponId(), b.getCouponId()) || !Objects.equals(a.getCouponSource(), b.getCouponSource())
                    || !Objects.equals(a.getCouponQuantity(), b.getCouponQuantity())) { return false; }
        }
        return true;
    }
}
