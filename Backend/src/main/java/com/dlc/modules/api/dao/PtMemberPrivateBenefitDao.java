package com.dlc.modules.api.dao;

import com.dlc.common.utils.Query;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 会员私教权益课时账本 Dao(pt_member_private_benefit)。
 * 所有课时变更走"selectForUpdate 锁行 → 带条件原子 UPDATE → 检查影响行数",影响0行=前置不满足。
 *
 * @author claude
 */
@Mapper
@Repository
public interface PtMemberPrivateBenefitDao {

    PtMemberPrivateBenefitEntity queryObject(Long id);

    /** 调用者已持权益锁，当前读复核请假窗口，防止预约/改签与后台设置请假并发穿透。 */
    Long lockPauseConflict(@Param("id") Long id, @Param("startsAt") String startsAt,
                           @Param("endsAt") String endsAt);

    /** 按主键行锁查权益行(串行化同一权益的并发课时变更) */
    PtMemberPrivateBenefitEntity selectForUpdate(@Param("id") Long id);

    /** 按来源订单查权益(一单一权益,activate 幂等查重用) */
    PtMemberPrivateBenefitEntity selectByOrderId(@Param("orderId") Long orderId);

    /** 会员端私教权益分页，联出商品、门店和预约规则供 App 展示 */
    List<Map<String, Object>> queryMyBenefits(Query query);

    int countMyBenefits(Query query);

    /** 新建权益(回填自增 id;benefit_no 撞唯一键由调用方重试) */
    int save(PtMemberPrivateBenefitEntity entity);

    /** 在权益行锁内提前生效，到期时间平移以保留已续费或后台调整的有效期。 */
    int activateOnFirstCompletion(@Param("id") Long id, @Param("completedAt") java.util.Date completedAt);

    /** 分期续期：延长到期日；已过期但仍有剩余课时的权益恢复为生效中。 */
    int extendValidityByOrderId(@Param("orderId") Long orderId, @Param("durationDays") Integer durationDays);

    /** 冻结:remaining-=n,frozen+=n;条件 status=1 且 remaining>=n */
    int freezeLessons(@Param("id") Long id, @Param("n") int n);

    /** 核销:frozen-=n,used+=n;条件 frozen>=n */
    int finishLessons(@Param("id") Long id, @Param("n") int n);

    /** 取消解冻:frozen-=n,remaining+=n;条件 frozen>=n */
    int cancelLessons(@Param("id") Long id, @Param("n") int n);

    /** 退款冲减:total-=n,remaining-=n(同步减 total 保恒等式,不动 frozen);条件 remaining>=n */
    int refundDeductLessons(@Param("id") Long id, @Param("n") int n);

    /** 赠课扣减来源权益：total/remaining 同减，保持课时恒等式。 */
    int giftDeductLessons(@Param("id") Long id, @Param("n") int n);

    /** 回收赠课时恢复来源权益，过期权益只恢复数量而不重新激活。 */
    int giftRestoreLessons(@Param("id") Long id, @Param("n") int n);

    /** 回收后关闭受赠权益；只允许未使用、未冻结且剩余等于总课时的完整权益。 */
    int closeReclaimedGift(@Param("id") Long id);

    /** 核销后收口:remaining=0 且 frozen=0 时 1生效中→2已用完 */
    int markUsedUp(@Param("id") Long id);

    /** 退款冲减后收口:remaining=0 且 frozen=0 时置 4已退款 */
    int markRefunded(@Param("id") Long id);

    /** 商品被权益引用计数(全状态,权益是会员资产须可回溯);>0 商品不可删除(第14步回填第9步护栏) */
    int countByProduct(@Param("productId") Long productId);

    /**
     * 批量过期(第16步定时任务):status=1 且 expire_at 已过 且 frozen_lessons=0 → 置 3已过期。
     * frozen=0 条件天然跳过有进行中预约的权益(待 finish/cancel 解冻后下轮收口);
     * 单条 UPDATE 自带幂等,返回影响行数供日志。
     */
    int expireBatch();

    /** 到期任务先取候选ID，再逐条进入事务结算，避免一条失败影响全部权益。 */
    List<Long> queryExpirableIds(@Param("limit") int limit);

    /** 行锁校验后将单条权益置为已过期，和包月提成结算处于同一事务。 */
    int markExpired(@Param("id") Long id);
}
