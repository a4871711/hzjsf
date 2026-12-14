package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.alibaba.fastjson.JSON;
import com.dlc.modules.sys.dao.PtAdminChangeLogDao;
import com.dlc.modules.sys.dao.SysMemberBenefitDao;
import com.dlc.modules.sys.service.SysMemberBenefitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collections;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 会员私教权益后台 Service 实现。
 * 后台课时调整只成对改 total/remaining，不改已用和冻结课时;其他批量动作保持原边界。
 */
@Service("sysMemberBenefitService")
public class SysMemberBenefitServiceImpl implements SysMemberBenefitService {

    // 阿里规约：复用线程安全的严格日期解析器，拒绝不存在的日期。
    private static final DateTimeFormatter PAUSE_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter PAUSE_DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final int BENEFIT_ACTIVE = 1;
    private static final int BENEFIT_PAUSED = 5;
    private static final Long SYSTEM_OPERATOR_ID = 0L;

    @Autowired
    private com.dlc.modules.api.service.PrivateSettlementService privateSettlementService;

    @Autowired
    private SysMemberBenefitDao sysMemberBenefitDao;

    @Autowired
    private PtAdminChangeLogDao ptAdminChangeLogDao;

    @Override
    public List<Map<String, Object>> queryChangeLogPage(Map<String, Object> params) {
        List<Map<String, Object>> rows = ptAdminChangeLogDao.queryBenefitLogs(params);
        attachNames(rows);
        return rows;
    }

    /** 把变更内容里的服务人/销售人/门店 ID 解析成名称，放入每行的 idNames（key 形如 coach:2、store:5）。 */
    private void attachNames(List<Map<String, Object>> rows) {
        Set<Long> coachIds = new LinkedHashSet<>();
        Set<Long> storeIds = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            for (String k : new String[]{"oldValue", "newValue"}) {
                Object raw = row.get(k);
                if (!(raw instanceof String)) continue;
                Map<String, Object> m;
                try { m = JSON.parseObject((String) raw); } catch (Exception e) { continue; }
                if (m == null) continue;
                collectIds(m.get("coachId"), coachIds);
                collectIds(m.get("salesCoachId"), coachIds);
                collectIds(m.get("serviceCoachIds"), coachIds);
                collectIds(m.get("storeId"), storeIds);
            }
        }
        Map<String, String> names = new LinkedHashMap<>();
        if (!coachIds.isEmpty()) {
            for (Map<String, Object> r : ptAdminChangeLogDao.queryCoachNames(coachIds)) {
                names.put("coach:" + r.get("id"), r.get("name") == null ? null : String.valueOf(r.get("name")));
            }
        }
        if (!storeIds.isEmpty()) {
            for (Map<String, Object> r : ptAdminChangeLogDao.queryStoreNames(storeIds)) {
                names.put("store:" + r.get("id"), r.get("name") == null ? null : String.valueOf(r.get("name")));
            }
        }
        for (Map<String, Object> row : rows) {
            row.put("idNames", names);
        }
    }

    private void collectIds(Object value, Set<Long> out) {
        if (value == null) return;
        if (value instanceof Iterable) {
            for (Object o : (Iterable<?>) value) collectIds(o, out);
            return;
        }
        try { out.add(Long.valueOf(String.valueOf(value))); } catch (NumberFormatException ignore) { }
    }

    @Override
    public int queryChangeLogTotal(Map<String, Object> params) {
        return ptAdminChangeLogDao.countBenefitLogs(params);
    }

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
        Map<String, Object> detail = sysMemberBenefitDao.queryDetail(id, storeIds);
        if (detail != null) {
            List<Map<String, Object>> coaches = sysMemberBenefitDao.queryServiceCoaches(id);
            detail.put("serviceCoaches", coaches == null ? new ArrayList<Map<String, Object>>() : coaches);
        }
        return detail;
    }

    @Override
    public List<Map<String, Object>> queryChangeLogs(Long id, String storeIds) {
        if (queryDetail(id, storeIds) == null) {
            throw new RRException("权益不存在或无权查看");
        }
        return ptAdminChangeLogDao.list("benefit", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchAdjustExpireDate(List<Long> benefitIds, String operation, Integer days, String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
        int offsetDays = toSignedOffset(operation, days);
        if (sysMemberBenefitDao.countAdjustableBenefits(normalizedIds, storeAddrIds) != normalizedIds.size()) {
            throw new RRException("所选权益中存在不存在、已退款或不在门店权限范围内的记录，批量操作已取消");
        }
        int datedCount = sysMemberBenefitDao.countDatedBenefits(normalizedIds, storeAddrIds);
        // 按周期订单的增减只改变最后一期，首次上课前则先记入订单，建周期时再应用。
        privateSettlementService.adjustFinalCycle(normalizedIds, offsetDays);
        int updatedRows = sysMemberBenefitDao.updateExpireDateBatch(normalizedIds, offsetDays, storeAddrIds);
        if (updatedRows != datedCount) {
            throw new RRException("批量调整到期时间失败，未修改任何不完整数据");
        }
        record("调整有效期", before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchAdjustTotalLessons(List<Long> benefitIds, String operation, Integer lessons,
                                        String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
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
        record("调整总课时", before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchChangeStore(List<Long> benefitIds, Long targetStoreAddrId, String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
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
        record("变更门店", before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchChangeCoach(List<Long> benefitIds, Long targetCoachId, String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        List<Long> lockedIds = sysMemberBenefitDao.lockServiceCoachBenefits(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益不存在、已退款或不在门店权限范围内");
        }
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
        if (targetCoachId != null && targetCoachId <= 0) {
            throw new RRException("目标服务人不合法");
        }
        if (sysMemberBenefitDao.countChangeableBenefits(normalizedIds, storeAddrIds)
                != normalizedIds.size()) {
            throw new RRException("所选权益中存在不存在、已退款或不在门店权限范围内的记录，批量操作已取消");
        }
        // 服务人跨门店分配；仅校验启用状态和管理员对合同的权限，空值表示清空。
        if (targetCoachId != null
                && sysMemberBenefitDao.countCoachChangeableBenefits(normalizedIds, targetCoachId, storeAddrIds)
                != normalizedIds.size()) {
            throw new RRException("目标服务人不存在、已停用或所选合同不可操作");
        }
        int updatedRows = sysMemberBenefitDao.updateCoachBatch(normalizedIds, targetCoachId, storeAddrIds);
        if (updatedRows != normalizedIds.size()) {
            throw new RRException("批量变更服务人失败，未修改任何不完整数据");
        }
        record("变更服务人", before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchUpdateServiceCoaches(List<Long> benefitIds, Long coachId, String operation,
                                          String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        if (coachId == null || coachId <= 0 || (!"add".equals(operation) && !"remove".equals(operation))) {
            throw new RRException("服务人员操作参数不合法");
        }
        List<Long> lockedIds = sysMemberBenefitDao.lockServiceCoachBenefits(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益不存在、已退款或不在门店权限范围内");
        }
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
        if ("add".equals(operation)) {
            if (sysMemberBenefitDao.countCoachChangeableBenefits(normalizedIds, coachId, storeAddrIds)
                    != normalizedIds.size()) {
                throw new RRException("目标服务人员不存在、已停用或所选合同不可操作");
            }
            sysMemberBenefitDao.insertExtraServiceCoaches(normalizedIds, coachId, operatorId);
        } else {
            if (sysMemberBenefitDao.countAssignedServiceCoaches(normalizedIds, coachId)
                    != normalizedIds.size()) {
                throw new RRException("所选合同中存在未分配给该服务人员的记录");
            }
            sysMemberBenefitDao.clearDefaultServiceCoach(normalizedIds, coachId);
            sysMemberBenefitDao.deleteExtraServiceCoaches(normalizedIds, coachId);
        }
        record("add".equals(operation) ? "增加服务人员" : "移除服务人员",
                before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchChangeSalesCoach(List<Long> benefitIds, Long targetCoachId,
                                      String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        List<Long> lockedIds = sysMemberBenefitDao.lockSalesChangeableBenefitIds(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选合同或来源订单不存在、已退款或不在门店权限范围内");
        }
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
        if (targetCoachId != null && (targetCoachId <= 0
                || sysMemberBenefitDao.countSalesCoachAssignableBenefits(normalizedIds, targetCoachId)
                != normalizedIds.size())) {
            throw new RRException("目标销售人已停用、未覆盖所选合同门店或不在商品可选销售人范围");
        }
        // 只跟随尚未被人工调整的默认服务人；额外人员、历史预约和已发提成均保留。
        sysMemberBenefitDao.updateDefaultServiceCoachForSalesBatch(normalizedIds, targetCoachId);
        sysMemberBenefitDao.updateSalesCoachBatch(normalizedIds, targetCoachId, operatorId);
        if (sysMemberBenefitDao.countSalesCoachSyncedBenefits(normalizedIds, targetCoachId)
                != normalizedIds.size()) {
            throw new RRException("销售归属变更未完整生效，已回滚");
        }
        record("变更销售人", before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchStartPause(List<Long> benefitIds, String pauseStartsAt, String pauseEndsAt,
                                String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        String[] pauseRange = normalizePauseRange(pauseStartsAt, pauseEndsAt);
        if (sysMemberBenefitDao.countUnfinishedAppointments(normalizedIds) > 0) {
            throw new RRException("存在未完成预约课程，请假失败");
        }
        // 先锁定所选权益，和预约流程最后的权益行锁互斥，避免“刚请假又预约成功”的并发穿透。
        List<Long> lockedIds = sysMemberBenefitDao.lockPausableBenefitIds(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益中存在非生效中、已过期、无剩余课时、已有未完成预约、已设置请假或不在门店权限范围内的记录，请假已取消");
        }
        Map<Long, String> before = capture(normalizedIds, storeAddrIds);
        if (sysMemberBenefitDao.startPauseBatch(normalizedIds, storeAddrIds, pauseRange[0], pauseRange[1]) != normalizedIds.size()) {
            throw new RRException("请假设置失败：开始日期须在权益有效期内，请刷新后重试");
        }
        record("设置请假日期", before, normalizedIds, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchEndPause(List<Long> benefitIds, String storeAddrIds, Long operatorId) {
        List<Long> normalizedIds = normalizeBenefitIds(benefitIds);
        // 行锁保证同一轮请假只能结束一次，避免重复点击让 expire_at 被重复顺延。
        List<Long> lockedIds = sysMemberBenefitDao.lockPausedBenefitIds(normalizedIds, storeAddrIds);
        if (lockedIds == null || lockedIds.size() != normalizedIds.size()) {
            throw new RRException("所选权益中存在未请假、已结束请假或不在门店权限范围内的记录，结束请假已取消");
        }
        finishPause(normalizedIds, storeAddrIds, operatorId, "结束请假");
    }

    /** 输入含首尾两天；内部保留半开时间区间，让预约冲突和定时任务共用同一边界。 */
    private String[] normalizePauseRange(String startsAt, String endsAt) {
        if (startsAt == null || endsAt == null) {
            throw new RRException("请选择请假开始和结束日期");
        }
        try {
            LocalDate start = pauseDate(startsAt);
            LocalDate end = pauseDate(endsAt);
            LocalDate today = LocalDateTime.parse(sysMemberBenefitDao.currentDateTime(), PAUSE_TIME).toLocalDate();
            if (start.isBefore(today) || end.isBefore(start)) {
                throw new RRException("请假开始日期不能早于今天，结束日期不能早于开始日期");
            }
            if (start.getYear() < 1000 || end.getYear() > 9999 || end.equals(LocalDate.of(9999, 12, 31))) {
                throw new RRException("请假日期超出支持范围");
            }
            return new String[]{start.atStartOfDay().format(PAUSE_TIME), end.plusDays(1).atStartOfDay().format(PAUSE_TIME)};
        } catch (DateTimeParseException ex) {
            throw new RRException("请假日期格式不合法，请使用 yyyy-MM-dd");
        }
    }

    private LocalDate pauseDate(String value) {
        // 兼容旧页面提交的时间字符串；业务上只取日期，不再保留时分秒。
        return value.length() == 10 ? LocalDate.parse(value, PAUSE_DATE)
                : LocalDateTime.parse(value, PAUSE_TIME).toLocalDate();
    }

    @Override
    public List<Long> queryDuePauseIds() {
        return sysMemberBenefitDao.queryDuePauseIds();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processDuePause(Long benefitId) {
        Map<String, Object> due = sysMemberBenefitDao.lockDuePause(benefitId);
        if (due == null) return;
        List<Long> ids = Collections.singletonList(benefitId);
        int status = ((Number) due.get("status")).intValue();
        // 已退款、用完或在请假前失效的权益只清理计划，绝不恢复资产状态。
        if ((status != BENEFIT_ACTIVE && status != BENEFIT_PAUSED)
                || (status == BENEFIT_ACTIVE && ((Number) due.get("validAtStart")).intValue() == 0)) {
            Map<Long, String> before = capture(ids, null);
            if (sysMemberBenefitDao.clearScheduledPause(benefitId) != 1) {
                throw new RRException("取消失效请假计划失败");
            }
            record("取消失效请假计划", before, ids, SYSTEM_OPERATOR_ID);
            return;
        }
        if (((Number) due.get("ended")).intValue() == 1) {
            finishPause(ids, null, SYSTEM_OPERATOR_ID, "自动结束请假");
        } else if (status == BENEFIT_ACTIVE) {
            Map<Long, String> before = capture(ids, null);
            if (sysMemberBenefitDao.activateScheduledPause(benefitId) != 1) {
                throw new RRException("自动开始请假失败");
            }
            record("自动开始请假", before, ids, SYSTEM_OPERATOR_ID);
        }
    }

    /** 调用者已持有权益行锁；使用同一截止时刻更新权益、结算周期和审计记录。 */
    private void finishPause(List<Long> ids, String storeIds, Long operatorId, String action) {
        Map<Long, String> before = capture(ids, storeIds);
        String endedAt = sysMemberBenefitDao.currentDateTime();
        privateSettlementService.extendPausedCycles(ids, endedAt);
        if (sysMemberBenefitDao.endPauseBatch(ids, storeIds, endedAt) != ids.size()) {
            throw new RRException("批量结束请假失败，未修改任何不完整数据");
        }
        record(action, before, ids, operatorId);
    }

    private Map<Long, String> capture(List<Long> ids, String storeIds) {
        Map<Long, String> result = new LinkedHashMap<Long, String>();
        for (Long id : ids) {
            Map<String, Object> detail = queryDetail(id, storeIds);
            if (detail == null) {
                throw new RRException("权益不存在或不在门店权限范围内");
            }
            result.put(id, snapshot(detail));
        }
        return result;
    }

    private void record(String action, Map<Long, String> before, List<Long> ids, Long operatorId) {
        for (Long id : ids) {
            Map<String, Object> detail = queryDetail(id, null);
            if (detail == null || ptAdminChangeLogDao.insert("benefit", id, action,
                    before.get(id), snapshot(detail), operatorId) != 1) {
                throw new RRException("权益修改记录保存失败，操作已回滚");
            }
        }
    }

    private String snapshot(Map<String, Object> detail) {
        Map<String, Object> values = new LinkedHashMap<String, Object>();
        for (String key : new String[]{"status", "totalLessons", "remainingLessons", "storeId",
                "coachId", "salesCoachId", "expireAt", "pauseStartedAt", "pauseEndsAt", "settlementAdjustDays"}) {
            values.put(key, detail.get(key));
        }
        List<Long> serviceCoachIds = new ArrayList<Long>();
        Object coaches = detail.get("serviceCoaches");
        if (coaches instanceof List) {
            for (Object coach : (List<?>) coaches) {
                if (coach instanceof Map && ((Map<?, ?>) coach).get("id") instanceof Number) {
                    serviceCoachIds.add(((Number) ((Map<?, ?>) coach).get("id")).longValue());
                }
            }
        }
        values.put("serviceCoachIds", serviceCoachIds);
        return JSON.toJSONString(values);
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
