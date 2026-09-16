package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.SysMemberBenefitDao;
import com.dlc.modules.sys.service.SysMemberBenefitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 会员私教权益后台 Service 实现。
 * 后台课时调整只成对改 total/remaining，不改已用和冻结课时;其他批量动作保持原边界。
 */
@Service("sysMemberBenefitService")
public class SysMemberBenefitServiceImpl implements SysMemberBenefitService {

    @Autowired
    private com.dlc.modules.api.service.PrivateSettlementService privateSettlementService;

    @Autowired
    private SysMemberBenefitDao sysMemberBenefitDao;

    @Override
    public List<Map<String, Object>> queryList(Map<String, Object> params) {
        return sysMemberBenefitDao.queryList(params);
    }

    @Override
    public int queryTotal(Map<String, Object> params) {
        return sysMemberBenefitDao.queryTotal(params);
    }

    @Override
    public Map<String, Object> queryStat(Map<String, Object> params) {
        return sysMemberBenefitDao.queryStat(params);
    }

    @Override
    public List<Map<String, Object>> queryCoachOptions(String keyword, String storeIds) {
        return sysMemberBenefitDao.queryCoachOptions(keyword, storeIds);
    }

    @Override
    public Map<String, Object> queryDetail(Long id, String storeIds) {
        return sysMemberBenefitDao.queryDetail(id, storeIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchAdjustExpireDate(List<Long> benefitIds, String operation, Integer days, String storeAddrIds) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        privateSettlementService.assertAdjustable(normalizedIds);
        int offsetDays = toSignedOffset(operation, days);
        if (sysMemberBenefitDao.countAdjustableBenefits(normalizedIds, storeAddrIds) != normalizedIds.size()) {
            throw new RRException("所选权益中存在不存在、已退款或不在门店权限范围内的记录，批量操作已取消");
        }
        int updatedRows = sysMemberBenefitDao.updateExpireDateBatch(normalizedIds, offsetDays, storeAddrIds);
        if (updatedRows != normalizedIds.size()) {
            throw new RRException("批量调整到期时间失败，未修改任何不完整数据");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchAdjustTotalLessons(List<Long> benefitIds, String operation, Integer lessons,
                                        String storeAddrIds) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        privateSettlementService.assertAdjustable(normalizedIds);
        int offsetLessons = toSignedLessonOffset(operation, lessons);
        // 与预约冻结共用权益行锁，避免后台减课时和会员预约同时扣减 remaining_lessons。
        List<Long> lockedIds = sysMemberBenefitDao.lockLessonAdjustableBenefitIds(
                normalizedIds, offsetLessons, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益中存在已退款、剩余课时不足或不在门店权限范围内的记录，课时调整已取消");
        }
        if (sysMemberBenefitDao.updateTotalLessonsBatch(normalizedIds, offsetLessons, storeAddrIds)
                != normalizedIds.size()) {
            throw new RRException("批量调整总课时失败，未修改任何不完整数据");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchChangeStore(List<Long> benefitIds, Long targetStoreAddrId, String storeAddrIds) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        if (targetStoreAddrId == null || targetStoreAddrId <= 0
                || sysMemberBenefitDao.countStoreAddressInScope(targetStoreAddrId, storeAddrIds) != 1) {
            throw new RRException("目标门店不存在或不在门店权限范围内");
        }
        // 合同与购买记录共用门店归属；同时锁定两表并校验旧门店权限，防止并发改派或越权移动订单。
        List<Long> lockedIds = sysMemberBenefitDao.lockStoreChangeableBenefitIds(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选合同或来源订单不存在、已退款或不在门店权限范围内，批量操作已取消");
        }
        sysMemberBenefitDao.updateStoreBatch(normalizedIds, targetStoreAddrId, storeAddrIds);
        // 多表 UPDATE 返回两张表的影响行数，按最终关联状态校验，兼容重复选择同一门店。
        if (sysMemberBenefitDao.countStoreSyncedBenefits(normalizedIds, targetStoreAddrId) != normalizedIds.size()) {
            throw new RRException("合同和购买记录门店同步失败，已取消本次全部修改");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchChangeCoach(List<Long> benefitIds, Long targetCoachId, String storeAddrIds) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        if (targetCoachId != null && targetCoachId <= 0) {
            throw new RRException("目标服务人不合法");
        }
        if (sysMemberBenefitDao.countChangeableBenefits(normalizedIds, storeAddrIds)
                != normalizedIds.size()) {
            throw new RRException("所选权益中存在不存在、已退款或不在门店权限范围内的记录，批量操作已取消");
        }
        // 服务人必须同时属于每条权益当前门店;空值表示明确清空所属服务人。
        if (targetCoachId != null
                && sysMemberBenefitDao.countCoachChangeableBenefits(normalizedIds, targetCoachId, storeAddrIds)
                != normalizedIds.size()) {
            throw new RRException("目标服务人不存在、已停用或未覆盖所选权益的所属门店");
        }
        int updatedRows = sysMemberBenefitDao.updateCoachBatch(normalizedIds, targetCoachId, storeAddrIds);
        if (updatedRows != normalizedIds.size()) {
            throw new RRException("批量变更服务人失败，未修改任何不完整数据");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchStartPause(List<Long> benefitIds, String storeAddrIds) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        // 先锁定所选权益，和预约流程最后的权益行锁互斥，避免“刚请假又预约成功”的并发穿透。
        List<Long> lockedIds = sysMemberBenefitDao.lockPausableBenefitIds(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益中存在非生效中、已过期、无剩余课时、已有未完成预约或不在门店权限范围内的记录，请假已取消");
        }
        if (sysMemberBenefitDao.startPauseBatch(normalizedIds, storeAddrIds) != normalizedIds.size()) {
            throw new RRException("批量请假失败，未修改任何不完整数据");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchEndPause(List<Long> benefitIds, String storeAddrIds) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        // 行锁保证同一轮请假只能结束一次，避免重复点击让 expire_at 被重复顺延。
        List<Long> lockedIds = sysMemberBenefitDao.lockPausedBenefitIds(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益中存在未请假、已结束请假或不在门店权限范围内的记录，结束请假已取消");
        }
        privateSettlementService.extendPausedCycles(normalizedIds);
        if (sysMemberBenefitDao.endPauseBatch(normalizedIds, storeAddrIds) != normalizedIds.size()) {
            throw new RRException("批量结束请假失败，未修改任何不完整数据");
        }
    }

    /** 只接受明确操作,避免把未知值静默当成增加或减少。 */
    static int toSignedOffset(String operation, Integer days) {
        if (days == null || days <= 0) {
            throw new RRException("调整天数必须是大于 0 的整数");
        }
        if ("increase".equals(operation)) {
            return days;
        }
        if ("decrease".equals(operation)) {
            return -days;
        }
        throw new RRException("有效期调整类型不合法");
    }

    /** 课时调整只接受明确的增加/减少，返回供 SQL 成对更新 total/remaining 的偏移量。 */
    static int toSignedLessonOffset(String operation, Integer lessons) {
        if (lessons == null || lessons <= 0) {
            throw new RRException("调整课时必须是大于 0 的整数");
        }
        if ("increase".equals(operation)) {
            return lessons;
        }
        if ("decrease".equals(operation)) {
            return -lessons;
        }
        throw new RRException("课时调整类型不合法");
    }

    private List<Long> normalizeBenefitIds(List<Long> benefitIds) {
        if (benefitIds == null || benefitIds.isEmpty()) {
            throw new RRException("请至少选择一条权益");
        }
        Set<Long> distinctIds = new LinkedHashSet<Long>();
        for (Long benefitId : benefitIds) {
            if (benefitId == null || benefitId <= 0) {
                throw new RRException("权益编号不合法");
            }
            distinctIds.add(benefitId);
        }
        if (distinctIds.size() != benefitIds.size()) {
            throw new RRException("权益编号不能重复");
        }
        return new ArrayList<Long>(distinctIds);
    }
}
