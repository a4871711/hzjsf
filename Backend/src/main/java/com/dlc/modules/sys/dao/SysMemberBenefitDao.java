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

    /** 服务人候选可跨门店，合同操作权限在分配时校验。 */
    List<Map<String, Object>> queryCoachOptions(@Param("keyword") String keyword,
                                                @Param("storeIds") String storeIds);

    /** 详情(权益+来源订单号+课时四态);storeAddrIds 过滤在 SQL 内收口,越权/不存在返回 null → 404 */
    Map<String, Object> queryDetail(@Param("id") Long id, @Param("storeIds") String storeIds);

    /** 默认服务人和额外服务人合并展示，按默认服务人优先排序。 */
    List<Map<String, Object>> queryServiceCoaches(@Param("benefitId") Long benefitId);

    /** 可调整到期日的权益数；首课前周期权益允许先调整订单快照。 */
    int countAdjustableBenefits(@Param("benefitIds") List<Long> benefitIds,
                                @Param("storeAddrIds") String storeAddrIds);

    int countDatedBenefits(@Param("benefitIds") List<Long> benefitIds,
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

    /** 校验目标服务人有效且管理员有权操作所选合同，服务人不受合同门店限制。 */
    int countCoachChangeableBenefits(@Param("benefitIds") List<Long> benefitIds,
                                     @Param("coachId") Long coachId,
                                     @Param("storeAddrIds") String storeAddrIds);

    /** 批量变更权益的所属服务人;targetCoachId 为空时清空服务人。 */
    int updateCoachBatch(@Param("benefitIds") List<Long> benefitIds,
                         @Param("targetCoachId") Long targetCoachId,
                         @Param("storeAddrIds") String storeAddrIds);

    List<Long> lockServiceCoachBenefits(@Param("benefitIds") List<Long> benefitIds,
                                        @Param("storeAddrIds") String storeAddrIds);

    int countAssignedServiceCoaches(@Param("benefitIds") List<Long> benefitIds,
                                    @Param("coachId") Long coachId);

    int insertExtraServiceCoaches(@Param("benefitIds") List<Long> benefitIds,
                                  @Param("coachId") Long coachId,
                                  @Param("operatorId") Long operatorId);

    int clearDefaultServiceCoach(@Param("benefitIds") List<Long> benefitIds,
                                 @Param("coachId") Long coachId);

    int deleteExtraServiceCoaches(@Param("benefitIds") List<Long> benefitIds,
                                  @Param("coachId") Long coachId);

    /** 目标门店不覆盖现有任一服务人时拒绝迁店，避免服务人员越权看课。 */
    int countServiceCoachesOutsideStore(@Param("benefitIds") List<Long> benefitIds,
                                        @Param("storeId") Long storeId);

    /** 锁住非退款购买订单及对应合同，销售归属变更与分期到账结算互斥。 */
    List<Long> lockSalesChangeableBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                             @Param("storeAddrIds") String storeAddrIds);

    int countSalesCoachAssignableBenefits(@Param("benefitIds") List<Long> benefitIds,
                                          @Param("coachId") Long coachId);

    int updateDefaultServiceCoachForSalesBatch(@Param("benefitIds") List<Long> benefitIds,
                                               @Param("targetCoachId") Long targetCoachId);

    int updateSalesCoachBatch(@Param("benefitIds") List<Long> benefitIds,
                              @Param("targetCoachId") Long targetCoachId,
                              @Param("operatorId") Long operatorId);

    int countSalesCoachSyncedBenefits(@Param("benefitIds") List<Long> benefitIds,
                                      @Param("targetCoachId") Long targetCoachId);

    /**
     * 锁定本次可以开始请假的权益。
     * 必须生效中、未过期、有剩余课时且没有已预约未完成课时，避免请假后留下仍可核销的预约。
     */
    List<Long> lockPausableBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                      @Param("storeAddrIds") String storeAddrIds);

    /** 按预约真实状态检查待确认和已预约课程，避免仅靠冻结课时判断。 */
    int countUnfinishedAppointments(@Param("benefitIds") List<Long> benefitIds);

    /** 为已锁定权益保存起止时间；开始时间已到则同时切为请假中。 */
    int startPauseBatch(@Param("benefitIds") List<Long> benefitIds,
                        @Param("storeAddrIds") String storeAddrIds,
                        @Param("pauseStartsAt") String pauseStartsAt,
                        @Param("pauseEndsAt") String pauseEndsAt);

    /** 锁定本次可以结束请假的权益，防止重复结束导致到期时间被多次顺延。 */
    List<Long> lockPausedBenefitIds(@Param("benefitIds") List<Long> benefitIds,
                                    @Param("storeAddrIds") String storeAddrIds);

    /** 结束请假，按实际暂停时长顺延到期时间并恢复为生效中。 */
    int endPauseBatch(@Param("benefitIds") List<Long> benefitIds,
                      @Param("storeAddrIds") String storeAddrIds, @Param("endedAt") String endedAt);

    /** 以数据库时间作为校验与顺延的统一基准。 */
    String currentDateTime();
    List<Long> queryDuePauseIds();
    Map<String, Object> lockDuePause(@Param("id") Long id);
    int activateScheduledPause(@Param("id") Long id);
    int clearScheduledPause(@Param("id") Long id);
}
