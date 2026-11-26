package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.api.entity.InviteTier;
import com.dlc.modules.api.entity.InviteMember;
import com.dlc.modules.api.entity.Coupon;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Map;

@Mapper
@Repository
public interface FriendInviteDao {
    List<InviteActivity> activities();
    InviteActivity activity(@Param("id") Long id);
    InviteActivity lockActivity(@Param("id") Long id);
    InviteActivity current(@Param("code") String code);
    List<InviteTier> tiers(@Param("id") Long id);
    int saveActivity(InviteActivity activity);
    int updateActivity(InviteActivity activity);
    int clearTiers(@Param("id") Long id);
    int saveTier(InviteTier tier);
    InviteMember member(@Param("activityId") Long activityId, @Param("memberId") Long memberId);
    InviteMember memberForUpdate(@Param("activityId") Long activityId, @Param("memberId") Long memberId);
    InviteMember codeMember(@Param("code") String code);
    InviteMember lockMember(@Param("id") Long id);
    int saveMember(InviteMember member);
    int bind(@Param("id") Long inviteMemberId, @Param("userId") Long userId);
    Map<String,Object> lockRelation(@Param("userId") Long userId);
    int assess(@Param("userId") Long userId, @Param("orderId") Long orderId, @Param("note") String note);
    int eventForUser(@Param("userId") Long userId);
    Long firstPaidPeriodOrder(@Param("userId") Long userId);
    Map<String,Object> eligibleEvent(@Param("userId") Long userId);
    int saveEvent(@Param("memberId") Long memberId, @Param("userId") Long userId, @Param("orderId") Long orderId, @Param("phoneKey") String phoneKey);
    List<Long> dueMembers();
    int successCount(@Param("id") Long id);
    int finish(@Param("id") Long id, @Param("count") int count);
    int failed(@Param("id") Long id, @Param("message") String message);
    Long validDevice(@Param("memberId") Long memberId);
    Map<String,Object> lockDevice(@Param("deviceId") Long deviceId, @Param("memberId") Long memberId);
    List<Long> lockRewardOrders(@Param("memberId") Long memberId);
    int extendDevice(@Param("deviceId") Long deviceId, @Param("days") int days);
    int extendActiveOrders(@Param("memberId") Long memberId, @Param("deviceId") Long deviceId,
                           @Param("beforeExpiry") String beforeExpiry, @Param("days") int days);
    int extendPendingOrders(@Param("memberId") Long memberId, @Param("deviceId") Long deviceId, @Param("days") int days);
    int saveReward(Map<String,Object> reward);
    int saveValidityRecord(Map<String,Object> reward);
    int rewardExists(@Param("id") Long memberId, @Param("tierId") Long tierId);
    int grantCoupon(@Param("rewardId") Long rewardId, @Param("memberId") Long memberId, @Param("tier") InviteTier tier, @Param("seq") int seq);
    int grantSysCoupon(@Param("rewardId") Long rewardId, @Param("memberId") Long memberId,
                       @Param("tier") InviteTier tier, @Param("coupon") Coupon coupon, @Param("seq") int seq);
    List<Map<String,Object>> rewards(@Param("memberId") Long memberId);
    List<Map<String,Object>> relations(@Param("memberId") Long memberId);
    List<Map<String,Object>> adminRecords(@Param("activityId") Long activityId);
    List<Long> lockMemberActivities(@Param("memberId") Long memberId);
    int hasDayRewards(@Param("memberId") Long memberId);
}
