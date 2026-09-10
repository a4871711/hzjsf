package com.dlc.modules.sys.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 会员私教权益后台 Dao(pt_member_private_benefit,第15步)。
 * 后台调整课时时只允许 total_lessons/remaining_lessons 成对变更，禁止改已用和冻结课时。
 * 本 Dao 同时处理到期日、请假、权益门店和所属服务人的批量管理动作。
 * 对应 mapper/sys/SysMemberBenefitDao.xml(sys 目录热刷新)。
 *
 * @author claude
 */
@Mapper
@Repository
public interface SysMemberBenefitDao {

    /** 分页列表:联会员/商品/门店/来源订单;门店隔离 storeAddrIds 空=超管不过滤 */
    List<Map<String, Object>> queryList(Map<String, Object> params);

    int queryTotal(Map<String, Object> params);

    /**
     * 顶部统计卡(SQL 聚合一把出):生效中/已用完/已过期/已退款各数量 + 剩余/冻结课时合计。
     * 口径:沿用列表除 status 外的全部筛选(状态维度由 CASE 分桶,不吃 status 过滤)。
     */
    Map<String, Object> queryStat(Map<String, Object> params);

    /** 服务人候选:只返回启用且属于当前管理员门店范围的私教。 */
    List<Map<String, Object>> queryCoachOptions(@Param("keyword") String keyword,
                                                @Param("storeIds") String storeIds);

    /** 详情(权益+来源订单号+课时四态);storeAddrIds 过滤在 SQL 内收口,越权/不存在返回 null → 404 */
    Map<String, Object> queryDetail(@Param("id") Long id, @Param("storeIds") String storeIds);

    /** 可调整到期日的权益数:必须存在、在门店权限内、非退款且有明确到期日。 */
    int countAdjustableBenefits(@Param("benefitIds") List<Long> benefitIds,
                                @Param("storeAddrIds") String storeAddrIds);

    /** 批量按每条记录原 expire_at 增减天数。 */
    int updateExpireDateBatch(@Param("benefitIds") List<Long> benefitIds,
                              @Param("offsetDays") Integer offsetDays,
                              @Param("storeAddrIds") String storeAddrIds);

    /** 锁定可调整课时的权益；减少时要求每条剩余课时都足够扣减。 */
    List<Long> lockLessonAdjustableBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                               @Param("offsetLessons") Integer offsetLessons,
                                               @Param("storeAddrIds") String storeAddrIds);

    /** 总课时和剩余课时使用同一偏移量成对更新，保持账本恒等式。 */
    int updateTotalLessonsBatch(@Param("benefitIds") List<Long> benefitIds,
                                @Param("offsetLessons") Integer offsetLessons,
                                @Param("storeAddrIds") String storeAddrIds);

    /** 可变更门店的权益数:存在、在门店权限内且不是已退款记录。 */
    int countChangeableBenefits(@Param("benefitIds") List<Long> benefitIds,
                                @Param("storeAddrIds") String storeAddrIds);

    /** 校验目标门店地址是否存在、启用且属于当前管理员权限。 */
    int countStoreAddressInScope(@Param("storeAddrId") Long storeAddrId,
                                 @Param("storeAddrIds") String storeAddrIds);

    /** 同时锁定合同权益和来源订单；两者原门店均须处于管理员权限范围。 */
    List<Long> lockStoreChangeableBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                             @Param("storeAddrIds") String storeAddrIds);

    /** 检查所选合同及来源订单是否全部同步到目标门店。 */
    int countStoreSyncedBenefits(@Param("benefitIds") List<Long> benefitIds,
                                @Param("targetStoreAddrId") Long targetStoreAddrId);

    /** 同步更新权益和对应购买记录的门店，历史预约门店不跟随变更。 */
    int updateStoreBatch(@Param("benefitIds") List<Long> benefitIds,
                         @Param("targetStoreAddrId") Long targetStoreAddrId,
                         @Param("storeAddrIds") String storeAddrIds);

    /** 校验目标服务人是否有效且覆盖所选权益当前所属门店。 */
    int countCoachChangeableBenefits(@Param("benefitIds") List<Long> benefitIds,
                                     @Param("coachId") Long coachId,
                                     @Param("storeAddrIds") String storeAddrIds);

    /** 批量变更权益的所属服务人;targetCoachId 为空时清空服务人。 */
    int updateCoachBatch(@Param("benefitIds") List<Long> benefitIds,
                         @Param("targetCoachId") Long targetCoachId,
                         @Param("storeAddrIds") String storeAddrIds);

    /**
     * 锁定本次可以开始请假的权益。
     * 必须生效中、未过期、有剩余课时且没有已预约未完成课时，避免请假后留下仍可核销的预约。
     */
    List<Long> lockPausableBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                      @Param("storeAddrIds") String storeAddrIds);

    /** 将已锁定权益切换为请假中，并记录本轮请假起点。 */
    int startPauseBatch(@Param("benefitIds") List<Long> benefitIds,
                        @Param("storeAddrIds") String storeAddrIds);

    /** 锁定本次可以结束请假的权益，防止重复结束导致到期时间被多次顺延。 */
    List<Long> lockPausedBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                    @Param("storeAddrIds") String storeAddrIds);

    /** 结束请假，按实际暂停时长顺延到期时间并恢复为生效中。 */
    int endPauseBatch(@Param("benefitIds") List<Long> benefitIds,
                      @Param("storeAddrIds") String storeAddrIds);
}
