package com.dlc.modules.api.service.impl;
import com.alibaba.fastjson.JSON;
import com.dlc.modules.api.entity.Coupon;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.FriendInviteDao;
import com.dlc.modules.api.dao.CardOrderMapper;
import com.dlc.modules.api.entity.CardOrder;
import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.api.entity.InviteMember;
import com.dlc.modules.api.entity.InviteTier;
import com.dlc.modules.api.service.FriendInviteService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 奖励处理通过独立Service代理进入项目REQUIRED事务，不在定时任务中同类调用事务方法。 */
@Service("friendInviteService")
public class FriendInviteServiceImpl implements FriendInviteService {
    @Autowired
    private FriendInviteDao friendInviteDao;
    @Autowired
    private CardOrderMapper cardOrderMapper;

    @Override
    public InviteActivity current(String code) {
        InviteActivity activity = friendInviteDao.current(code);
        if (activity != null) { activity.setTiers(FriendInviteCouponSnapshot.describe(friendInviteDao.tiers(activity.getId()))); }
        return activity;
    }

    @Override
    public InviteMember share(Long memberId) {
        InviteActivity activity = friendInviteDao.current(null);
        if (activity == null) { throw new RRException("暂无上架的邀请活动"); }
        // 与后台改规则共用活动行锁，首位会员参与后即固定奖励承诺。
        activity = friendInviteDao.lockActivity(activity.getId());
        if (!Integer.valueOf(1).equals(activity.getStatus())) { throw new RRException("活动已下架"); }
        if (friendInviteDao.validDevice(memberId) == null) {
            throw new RRException("持有有效期内且未停卡的会员卡才能邀请");
        }
        // current() 已建立事务快照；等待活动锁后必须读最新参与记录，避免并发分享重复插入。
        InviteMember member = friendInviteDao.memberForUpdate(activity.getId(), memberId);
        if (member != null) { return member; }
        member = new InviteMember();
        member.setActivityId(activity.getId()); member.setMemberId(memberId);
        member.setInviteCode(UUID.randomUUID().toString().replace("-", ""));
        friendInviteDao.saveMember(member);
        member.setProcessedCount(0); member.setSuccessCount(0);
        return member;
    }

    @Override
    public boolean bindNew(Long userId, String code) {
        // 仅由proLogin首次创建微信用户的分支调用；不提供老用户补绑接口。
        if (StringUtils.isBlank(code) || !code.matches("[a-f0-9]{32}")) { return false; }
        InviteMember inviter = friendInviteDao.codeMember(code);
        if (inviter == null || userId.equals(inviter.getMemberId())) { return false; }
        InviteActivity activity = friendInviteDao.lockActivity(inviter.getActivityId());
        if (activity == null || !Integer.valueOf(1).equals(activity.getStatus())
                || friendInviteDao.validDevice(inviter.getMemberId()) == null) { return false; }
        return friendInviteDao.bind(inviter.getId(), userId) > 0;
    }

    @Override
    public void onVerifiedPaid(String orderNo, BigDecimal amount, String transactionId) {
        CardOrder order = cardOrderMapper.selectByOrderNo(orderNo);
        if (order == null || !Integer.valueOf(4).equals(order.getStatus()) || amount == null
                || order.getRealPayment() == null || order.getRealPayment().compareTo(amount) != 0
                || StringUtils.isBlank(transactionId) || !transactionId.equals(order.getTransactionNo())) {
            throw new RRException("邀请购卡支付核对失败");
        }
        // 只核对受邀新人首次付费周期卡；次卡、零元单不计入，后续续费不能反复计奖。
        if (order == null || order.getCardOrderId() == null || !Integer.valueOf(4).equals(order.getStatus())
                || order.getType() == null || order.getType() < 0 || order.getType() > 3
                || order.getRealPayment() == null || order.getRealPayment().compareTo(BigDecimal.ZERO) <= 0) { return; }
        Map<String,Object> relation = friendInviteDao.lockRelation(order.getUserId());
        if (relation == null || relation.get("assessedOrderId") != null) { return; }
        // 未处理的首次购卡仍可由其已验签回调重试；后续续费不能替代首次购卡。
        if (!order.getCardOrderId().equals(friendInviteDao.firstPaidPeriodOrder(order.getUserId()))) { return; }
        Map<String,Object> eligible = friendInviteDao.eligibleEvent(order.getUserId());
        if (eligible == null) {
            friendInviteDao.assess(order.getUserId(), order.getCardOrderId(), "未达标：活动未上架或注册手机号不符合条件");
            return;
        }
        Long inviterId = ((Number) eligible.get("inviterId")).longValue();
        if (friendInviteDao.validDevice(inviterId) == null) {
            friendInviteDao.assess(order.getUserId(), order.getCardOrderId(), "未达标：邀请人会员卡已失效或停卡");
            return;
        }
        // 仅由验签后的微信回调调用；即使购卡已提交，重试回调仍会补记事件。
        friendInviteDao.saveEvent(((Number) eligible.get("inviteMemberId")).longValue(), order.getUserId(),
                order.getCardOrderId(), String.valueOf(eligible.get("phoneKey")));
        friendInviteDao.assess(order.getUserId(), order.getCardOrderId(), friendInviteDao.eventForUser(order.getUserId()) > 0
                ? "已成功购卡" : "未达标：手机号已有参与记录");
    }

    @Override
    public List<Long> due() { return friendInviteDao.dueMembers(); }

    @Override
    public void process(Long id) {
        InviteMember member = friendInviteDao.lockMember(id);
        if (member == null) { return; }
        int count = friendInviteDao.successCount(id);
        if (count <= member.getProcessedCount()) { return; }
        for (InviteTier tier : friendInviteDao.tiers(member.getActivityId())) {
            if (tier.getThresholdCount() <= count && friendInviteDao.rewardExists(id, tier.getId()) == 0) {
                grant(member, tier);
            }
        }
        // 下架前已成功购卡的事件仍兑现；下架后的购卡不会新增事件。
        friendInviteDao.finish(id, count);
    }

    private void grant(InviteMember member, InviteTier tier) {
        Map<String,Object> reward = new HashMap<String,Object>();
        reward.put("inviteMemberId", member.getId()); reward.put("memberId", member.getMemberId());
        reward.put("tierId", tier.getId()); reward.put("thresholdCount", tier.getThresholdCount());
        reward.put("rewardDays", tier.getRewardDays()); reward.put("couponId", tier.getCouponId());
        reward.put("couponName", tier.getCouponName()); reward.put("couponQuantity", tier.getCouponQuantity());
        reward.put("couponSource", "sys".equals(tier.getCouponSource()) ? "sys" : "mk");
        if (tier.getRewardDays() > 0) {
            // 与购卡回调保持先订单后设备的锁顺序；同步待支付单的日期，避免随后续费覆盖奖励。
            friendInviteDao.lockRewardOrders(member.getMemberId());
            Long deviceId = friendInviteDao.validDevice(member.getMemberId());
            Map<String,Object> device = deviceId == null ? null : friendInviteDao.lockDevice(deviceId, member.getMemberId());
            if (device == null) { throw new RRException("健身天数待发放：请先恢复有效会员卡"); }
            reward.put("deviceId", deviceId); reward.put("beforeExpiry", device.get("expiry"));
            if (friendInviteDao.extendDevice(deviceId, tier.getRewardDays()) != 1) { throw new RRException("会员卡延期失败"); }
            // 仅同步与奖励前有效期一致的当前卡订单；已被续费替代的历史订单不延长。
            friendInviteDao.extendActiveOrders(member.getMemberId(), deviceId,
                    String.valueOf(device.get("expiry")), tier.getRewardDays());
            friendInviteDao.extendPendingOrders(member.getMemberId(), deviceId, tier.getRewardDays());
            reward.put("afterExpiry", friendInviteDao.lockDevice(deviceId, member.getMemberId()).get("expiry"));
            reward.put("storeId", device.get("storeId"));
            if (friendInviteDao.saveValidityRecord(reward) != 1) {
                throw new RRException("邀请奖励有效期记录保存失败");
            }
        }
        friendInviteDao.saveReward(reward);
        Long rewardId = ((Number) reward.get("id")).longValue();
        Coupon snapshot = "sys".equals(tier.getCouponSource())
                ? JSON.parseObject(tier.getLegacySnapshot(), Coupon.class) : null;
        if ("sys".equals(tier.getCouponSource()) && tier.getCouponQuantity() > 0 && snapshot == null) {
            throw new RRException("邀请奖励券快照缺失，请联系工作人员");
        }
        for (int seq = 1; seq <= tier.getCouponQuantity(); seq++) {
            int rows = "sys".equals(tier.getCouponSource())
                    ? friendInviteDao.grantSysCoupon(rewardId, member.getMemberId(), tier, snapshot, seq)
                    : friendInviteDao.grantCoupon(rewardId, member.getMemberId(), tier, seq);
            if (rows != 1) {
                throw new RRException("邀请奖励发券失败");
            }
        }
        // 奖励唯一键、会员行锁及此事务共同保证多实例任务也不会重复发放。
    }

    @Override
    public void failed(Long id, String message) { friendInviteDao.failed(id, message); }

    @Override
    public Map<String,Object> mine(Long memberId) {
        Map<String,Object> result = new HashMap<String,Object>();
        InviteActivity activity = current(null);
        result.put("activity", activity);
        result.put("member", activity == null ? null : friendInviteDao.member(activity.getId(), memberId));
        result.put("eligible", friendInviteDao.validDevice(memberId) != null);
        result.put("relations", friendInviteDao.relations(memberId));
        result.put("rewards", friendInviteDao.rewards(memberId));
        return result;
    }
}
