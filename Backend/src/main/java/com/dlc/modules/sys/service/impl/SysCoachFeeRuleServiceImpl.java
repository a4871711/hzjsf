package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.PtProductTypeDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.PtProductTypeEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 教练课时费/分成规则 Service 实现。事务由 sys.service.impl 切面统一管理。
 *
 * @author claude
 */
@Service("sysCoachFeeRuleService")
public class SysCoachFeeRuleServiceImpl implements SysCoachFeeRuleService {
    private static final long EXPERIENCE_PRODUCT_TYPE_ID = 1L;
    private static final long PACKAGE_PRODUCT_TYPE_ID = 2L;
    private static final long MONTHLY_PRODUCT_TYPE_ID = 3L;
    private static final long SPECIAL_PACKAGE_PRODUCT_TYPE_ID = 7L;
    private static final int LESSON_RULE_TYPE = 1;
    private static final int MONTHLY_RULE_TYPE = 3;
    private static final int SPECIAL_PACKAGE_RULE_TYPE = 4;

    @Autowired
    private PtCoachFeeRuleDao ptCoachFeeRuleDao;
    @Autowired
    private PtProductTypeDao ptProductTypeDao;

    @Override
    public PtCoachFeeRuleEntity queryObject(Long id) {
        return ptCoachFeeRuleDao.queryObject(id);
    }

    @Override
    public List<PtCoachFeeRuleEntity> queryList(Map<String, Object> map) {
        return ptCoachFeeRuleDao.queryList(map);
    }

    @Override
    public int queryTotal(Map<String, Object> map) {
        return ptCoachFeeRuleDao.queryTotal(map);
    }

    @Override
    public List<PtCoachFeeRuleEntity> queryGroupedList(Map<String, Object> map) {
        return ptCoachFeeRuleDao.queryGroupedList(map);
    }

    @Override
    public int queryGroupedTotal(Map<String, Object> map) {
        return ptCoachFeeRuleDao.queryGroupedTotal(map);
    }

    @Override
    public boolean hasLegacyMonthlyLessonOrders() {
        return ptCoachFeeRuleDao.countLegacyMonthlyLessonOrders() > 0;
    }

    @Override
    public void save(PtCoachFeeRuleEntity entity) {
        if (entity.getProductTypeIds() == null && entity.getProductTypeId() == null) {
            throw new RRException("请按商品类型配置分成规则，刷新页面后重试");
        }
        validateType(entity);
        List<Long> coachIds = normalizeCoachIds(entity.getCoachIds(), entity.getCoachId());
        List<Long> storeIds = normalizeScopeIds(entity.getStoreIds(), entity.getStoreId());
        List<Long> productTypeIds = normalizeProductTypeIds(entity.getProductTypeIds(), entity.getProductTypeId());

        // 多教练必须按固定顺序加锁，否则两个请求反向选择教练时容易形成交叉死锁。
        lockCoachIds(coachIds);
        // 阿里规约：使用Instant取时；Date仅用于适配现有实体和MyBatis映射。
        Date now = Date.from(Instant.now());
        createRows(entity, coachIds, storeIds, productTypeIds, now, entity.getCreatedBy(), entity.getCreatedBy());
    }

    @Override
    public void update(PtCoachFeeRuleEntity entity) {
        if (entity.getIds() != null && !entity.getIds().isEmpty()) {
            replaceGroup(entity);
            return;
        }
        if (entity.getId() == null) {
            throw new RRException("缺少参数：id");
        }
        PtCoachFeeRuleEntity snapshot = ptCoachFeeRuleDao.queryObject(entity.getId());
        if (snapshot == null) {
            throw new RRException("规则不存在");
        }
        Long requestedCoachId = entity.getCoachId() != null ? entity.getCoachId() : snapshot.getCoachId();
        lockCoachScope(snapshot.getCoachId(), requestedCoachId);

        PtCoachFeeRuleEntity old = ptCoachFeeRuleDao.queryObjectForUpdate(entity.getId());
        if (old == null) {
            throw new RRException("规则不存在");
        }
        // 单行兼容接口：以提交值与锁定后的旧值合并，再执行原有唯一性校验。
        Integer ruleType = entity.getRuleType() != null ? entity.getRuleType() : old.getRuleType();
        Long coachId = entity.getCoachId() != null ? entity.getCoachId() : old.getCoachId();
        Long storeId = entity.getStoreId() != null ? entity.getStoreId() : old.getStoreId();
        Long productTypeId = entity.getProductTypeId() != null ? entity.getProductTypeId() : old.getProductTypeId();
        Integer status = entity.getStatus() != null ? entity.getStatus() : old.getStatus();
        entity.setRuleType(ruleType);
        entity.setCoachId(coachId);
        entity.setStoreId(storeId);
        entity.setProductTypeId(productTypeId);
        entity.setStatus(status);
        if (entity.getRuleName() == null) {
            entity.setRuleName(old.getRuleName());
        }
        validateType(entity);
        validateProductTypeScope(ruleType, productTypeId);
        if (ptCoachFeeRuleDao.countByUk(coachId, productTypeId, storeId, ruleType, entity.getId()) > 0) {
            throw new RRException("规则已存在（教练+门店+商品类型+提成类型重复）");
        }
        entity.setUpdatedAt(Date.from(Instant.now()));
        ptCoachFeeRuleDao.update(entity);
    }

    @Override
    public void deleteBatch(Long[] ids) {
        ptCoachFeeRuleDao.deleteBatch(ids);
    }

    @Override
    public void changeStatus(Long id, Integer status) {
        if (id == null) {
            throw new RRException("规则状态非法");
        }
        List<Long> ids = new ArrayList<>(1);
        ids.add(id);
        changeStatus(ids, status);
    }

    @Override
    public void changeStatus(List<Long> ids, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new RRException("规则状态非法");
        }
        List<Long> normalizedIds = normalizeRuleIds(ids);
        List<PtCoachFeeRuleEntity> snapshot = requireRows(normalizedIds, false);
        lockCoachIds(coachIdsOf(snapshot));
        List<PtCoachFeeRuleEntity> lockedRows = requireRows(normalizedIds, true);

        Date now = Date.from(Instant.now());
        for (PtCoachFeeRuleEntity old : lockedRows) {
            if (Integer.valueOf(1).equals(status)) {
                validateProductTypeScope(old.getRuleType(), old.getProductTypeId());
            }
            PtCoachFeeRuleEntity update = new PtCoachFeeRuleEntity();
            update.setId(old.getId());
            update.setStatus(status);
            update.setUpdatedAt(now);
            ptCoachFeeRuleDao.update(update);
        }
    }

    /**
     * 整组编辑采用“锁定旧组合 -> 删除旧明细 -> 重新展开”的方式。
     * 方法运行在 Spring 事务内，任何一个新组合校验失败都会回滚，旧规则不会丢失。
     */
    private void replaceGroup(PtCoachFeeRuleEntity entity) {
        List<Long> ids = normalizeRuleIds(entity.getIds());
        List<PtCoachFeeRuleEntity> snapshot = requireRows(ids, false);
        ensureSameGroup(snapshot);

        List<Long> coachIds = entity.getCoachIds() == null
                ? coachIdsOf(snapshot) : normalizeCoachIds(entity.getCoachIds(), entity.getCoachId());
        Set<Long> allCoachIds = new LinkedHashSet<>(coachIdsOf(snapshot));
        allCoachIds.addAll(coachIds);
        lockCoachIds(new ArrayList<>(allCoachIds));

        List<PtCoachFeeRuleEntity> lockedRows = requireRows(ids, true);
        ensureSameGroup(lockedRows);
        PtCoachFeeRuleEntity old = lockedRows.get(0);
        mergeMissingGroupFields(entity, old);
        validateType(entity);

        List<Long> storeIds = entity.getStoreIds() == null
                ? storeIdsOf(lockedRows) : normalizeScopeIds(entity.getStoreIds(), entity.getStoreId());
        List<Long> productTypeIds = entity.getProductTypeIds() == null
                ? productTypeIdsOf(lockedRows) : normalizeProductTypeIds(entity.getProductTypeIds(), entity.getProductTypeId());

        ptCoachFeeRuleDao.deleteBatch(ids.toArray(new Long[ids.size()]));
        Date createdAt = old.getCreatedAt() == null ? Date.from(Instant.now()) : old.getCreatedAt();
        boolean unchangedScope = new LinkedHashSet<>(coachIds).equals(new LinkedHashSet<>(coachIdsOf(lockedRows)))
                && new LinkedHashSet<>(storeIds).equals(new LinkedHashSet<>(storeIdsOf(lockedRows)))
                && new LinkedHashSet<>(productTypeIds).equals(new LinkedHashSet<>(productTypeIdsOf(lockedRows)));
        if (unchangedScope) {
            // 迁移后的历史组合可能不构成笛卡尔积；仅改参数时保持每条规则的原始范围。
            for (PtCoachFeeRuleEntity row : lockedRows) {
                createRows(entity, Collections.singletonList(row.getCoachId()),
                        Collections.singletonList(row.getStoreId()), Collections.singletonList(row.getProductTypeId()),
                        createdAt, old.getCreatedBy(), entity.getUpdatedBy());
            }
        } else {
            createRows(entity, coachIds, storeIds, productTypeIds, createdAt,
                    old.getCreatedBy(), entity.getUpdatedBy());
        }
    }

    /** 先完整校验所有组合，再写入数据库，避免错误发生到一半才暴露。 */
    private void createRows(PtCoachFeeRuleEntity entity, List<Long> coachIds,
                            List<Long> storeIds, List<Long> productTypeIds,
                            Date createdAt, Long createdBy, Long updatedBy) {
        long combinationCount = (long) coachIds.size() * storeIds.size() * productTypeIds.size();
        if (combinationCount > 5000L) {
            throw new RRException("一次最多生成5000条教练分成明细，请减少教练、门店或商品类型数量");
        }
        Integer status = entity.getStatus() == null ? 1 : entity.getStatus();
        for (Long productTypeId : productTypeIds) {
            validateProductTypeScope(entity.getRuleType(), productTypeId);
        }
        for (Long coachId : coachIds) {
            for (Long storeId : storeIds) {
                for (Long productTypeId : productTypeIds) {
                    if (ptCoachFeeRuleDao.countByUk(coachId, productTypeId, storeId,
                            entity.getRuleType(), null) > 0) {
                        throw new RRException("规则已存在（教练+门店+商品类型+提成类型重复）");
                    }
                }
            }
        }

        Date updatedAt = Date.from(Instant.now());
        Long actualUpdatedBy = updatedBy == null ? createdBy : updatedBy;
        for (Long coachId : coachIds) {
            for (Long storeId : storeIds) {
                for (Long productTypeId : productTypeIds) {
                    PtCoachFeeRuleEntity row = new PtCoachFeeRuleEntity();
                    row.setCoachId(coachId);
                    row.setProductTypeId(productTypeId);
                    row.setStoreId(storeId);
                    row.setRuleName(entity.getRuleName());
                    row.setRuleType(entity.getRuleType());
                    row.setLessonFee(entity.getLessonFee());
                    row.setCommissionRate(entity.getCommissionRate());
                    row.setStandardLessonCount(entity.getStandardLessonCount());
                    row.setBelowStandardLessonFee(entity.getBelowStandardLessonFee());
                    row.setSpecialCycleConfig(entity.getSpecialCycleConfig());
                    row.setEffectiveTime(entity.getEffectiveTime());
                    row.setStatus(status);
                    row.setCreatedBy(createdBy);
                    row.setUpdatedBy(actualUpdatedBy);
                    row.setCreatedAt(createdAt);
                    row.setUpdatedAt(updatedAt);
                    ptCoachFeeRuleDao.save(row);
                }
            }
        }
    }

    private void mergeMissingGroupFields(PtCoachFeeRuleEntity entity, PtCoachFeeRuleEntity old) {
        if (entity.getRuleName() == null) { entity.setRuleName(old.getRuleName()); }
        if (entity.getRuleType() == null) { entity.setRuleType(old.getRuleType()); }
        if (entity.getLessonFee() == null) { entity.setLessonFee(old.getLessonFee()); }
        if (entity.getCommissionRate() == null) { entity.setCommissionRate(old.getCommissionRate()); }
        if (entity.getStandardLessonCount() == null) {
            entity.setStandardLessonCount(old.getStandardLessonCount());
        }
        if (entity.getBelowStandardLessonFee() == null) {
            entity.setBelowStandardLessonFee(old.getBelowStandardLessonFee());
        }
        if (entity.getSpecialCycleConfig() == null) {
            entity.setSpecialCycleConfig(old.getSpecialCycleConfig());
        }
        // 整组编辑页面始终提交 effectiveTime；null 明确表示用户改成“立即生效”，不能补回旧时间。
        if (entity.getStatus() == null) { entity.setStatus(old.getStatus()); }
    }

    private List<PtCoachFeeRuleEntity> requireRows(List<Long> ids, boolean forUpdate) {
        List<PtCoachFeeRuleEntity> rows = forUpdate
                ? ptCoachFeeRuleDao.queryByIdsForUpdate(ids) : ptCoachFeeRuleDao.queryByIds(ids);
        if (rows == null || rows.size() != ids.size()) {
            throw new RRException("部分分成规则不存在，请刷新页面后重试");
        }
        return rows;
    }

    /** 防止调用方把几组互不相关的规则ID拼在一起执行整组编辑。 */
    private void ensureSameGroup(List<PtCoachFeeRuleEntity> rows) {
        PtCoachFeeRuleEntity first = rows.get(0);
        for (PtCoachFeeRuleEntity row : rows) {
            if (!Objects.equals(first.getRuleName(), row.getRuleName())
                    || (Long.valueOf(0L).equals(first.getProductTypeId())
                        != Long.valueOf(0L).equals(row.getProductTypeId()))
                    || !Objects.equals(first.getRuleType(), row.getRuleType())
                    || !Objects.equals(first.getLessonFee(), row.getLessonFee())
                    || !Objects.equals(first.getCommissionRate(), row.getCommissionRate())
                    || !Objects.equals(first.getStandardLessonCount(), row.getStandardLessonCount())
                    || !Objects.equals(first.getBelowStandardLessonFee(), row.getBelowStandardLessonFee())
                    || !Objects.equals(first.getSpecialCycleConfig(), row.getSpecialCycleConfig())
                    || !Objects.equals(first.getEffectiveTime(), row.getEffectiveTime())
                    || !Objects.equals(first.getStatus(), row.getStatus())
                    || !Objects.equals(first.getCreatedBy(), row.getCreatedBy())
                    || !Objects.equals(first.getCreatedAt(), row.getCreatedAt())) {
                throw new RRException("所选分成规则不属于同一组，请刷新页面后重试");
            }
        }
    }

    private List<Long> normalizeCoachIds(List<Long> coachIds, Long fallbackCoachId) {
        Set<Long> normalized = new LinkedHashSet<>();
        if (coachIds != null) {
            for (Long coachId : coachIds) {
                if (coachId != null && coachId > 0) { normalized.add(coachId); }
            }
        }
        if (normalized.isEmpty() && fallbackCoachId != null && fallbackCoachId > 0) {
            normalized.add(fallbackCoachId);
        }
        if (normalized.isEmpty()) {
            throw new RRException("请选择教练");
        }
        List<Long> result = new ArrayList<>(normalized);
        Collections.sort(result);
        return result;
    }

    /** 空数组表示“不限”，统一落库为0；正数ID自动去重并排序。 */
    private List<Long> normalizeScopeIds(List<Long> ids, Long fallbackId) {
        Set<Long> normalized = new LinkedHashSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null && id > 0) { normalized.add(id); }
            }
        } else if (fallbackId != null && fallbackId > 0) {
            normalized.add(fallbackId);
        }
        if (normalized.isEmpty()) {
            normalized.add(0L);
        }
        List<Long> result = new ArrayList<>(normalized);
        Collections.sort(result);
        return result;
    }

    private List<Long> normalizeProductTypeIds(List<Long> ids, Long fallbackId) {
        if (ids != null) {
            for (Long id : ids) {
                if (id == null || id <= 0) {
                    throw new RRException("商品类型参数无效；全部类型请留空");
                }
            }
        } else if (fallbackId != null && fallbackId < 0) {
            throw new RRException("商品类型参数无效");
        }
        return normalizeScopeIds(ids, fallbackId);
    }

    private List<Long> normalizeRuleIds(List<Long> ids) {
        Set<Long> normalized = new LinkedHashSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null && id > 0) { normalized.add(id); }
            }
        }
        if (normalized.isEmpty()) {
            throw new RRException("请选择分成规则");
        }
        List<Long> result = new ArrayList<>(normalized);
        Collections.sort(result);
        return result;
    }

    private List<Long> coachIdsOf(List<PtCoachFeeRuleEntity> rows) {
        Set<Long> ids = new LinkedHashSet<>();
        for (PtCoachFeeRuleEntity row : rows) {
            if (row.getCoachId() != null && row.getCoachId() > 0) { ids.add(row.getCoachId()); }
        }
        List<Long> result = new ArrayList<>(ids);
        Collections.sort(result);
        return result;
    }

    private List<Long> storeIdsOf(List<PtCoachFeeRuleEntity> rows) {
        Set<Long> ids = new LinkedHashSet<>();
        for (PtCoachFeeRuleEntity row : rows) {
            ids.add(row.getStoreId() == null ? 0L : row.getStoreId());
        }
        List<Long> result = new ArrayList<>(ids);
        Collections.sort(result);
        return result;
    }

    private List<Long> productTypeIdsOf(List<PtCoachFeeRuleEntity> rows) {
        Set<Long> ids = new LinkedHashSet<>();
        for (PtCoachFeeRuleEntity row : rows) {
            ids.add(row.getProductTypeId() == null ? 0L : row.getProductTypeId());
        }
        List<Long> result = new ArrayList<>(ids);
        Collections.sort(result);
        return result;
    }

    private void lockCoachIds(List<Long> coachIds) {
        List<Long> sortedIds = new ArrayList<>(new LinkedHashSet<>(coachIds));
        Collections.sort(sortedIds);
        for (Long coachId : sortedIds) {
            if (coachId == null || coachId <= 0 || ptCoachFeeRuleDao.lockCoachForUpdate(coachId) == null) {
                throw new RRException("教练不存在或已删除，请刷新页面后重试");
            }
        }
    }

    @Override
    public PtCoachFeeRuleEntity matchFeeRuleByProductType(Long coachId, Long productTypeId, Long storeId, Integer ruleType) {
        // 类型取订单购买时快照；缺失时不猜测当前商品类型，也不套用全类型规则。
        if (coachId == null || productTypeId == null || productTypeId <= 0) { return null; }
        long pid = productTypeId;
        long sid = storeId == null ? 0L : storeId;
        List<PtCoachFeeRuleEntity> rules = ptCoachFeeRuleDao.queryEnabledByCoach(coachId, ruleType);
        Date now = Date.from(Instant.now());
        PtCoachFeeRuleEntity best = null;
        int bestRank = -1;
        for (PtCoachFeeRuleEntity r : rules) {
            long rp = r.getProductTypeId() == null ? 0L : r.getProductTypeId();
            long rs = r.getStoreId() == null ? 0L : r.getStoreId();
            // 商品类型/门店要么不限(0)，要么与订单快照及实际授课门店一致。
            if (rp != 0L && rp != pid) { continue; }
            if (rs != 0L && rs != sid) { continue; }
            // 生效时间校验
            if (r.getEffectiveTime() != null && r.getEffectiveTime().after(now)) { continue; }
            // 类型精确(2)优先于门店精确(1)；同级按ID稳定选择，与报表SQL一致。
            int rank = (rp != 0L ? 2 : 0) + (rs != 0L ? 1 : 0);
            if (rank > bestRank || (rank == bestRank && r.getId() != null
                    && (best.getId() == null || r.getId() < best.getId()))) {
                bestRank = rank;
                best = r;
            }
        }
        return best;
    }

    private void validateType(PtCoachFeeRuleEntity e) {
        if (StringUtils.isBlank(e.getRuleName())) {
            throw new RRException("规则名称不能为空");
        }
        if (e.getRuleType() == null) {
            throw new RRException("请选择规则类型");
        }
        if (!Integer.valueOf(1).equals(e.getRuleType())
                && !Integer.valueOf(2).equals(e.getRuleType())
                && !Integer.valueOf(3).equals(e.getRuleType())
                && !Integer.valueOf(SPECIAL_PACKAGE_RULE_TYPE).equals(e.getRuleType())) {
            throw new RRException("规则类型非法");
        }
        e.setLessonFee(BigDecimal.ZERO);
        e.setRuleName(e.getRuleName().trim());
        if (Integer.valueOf(SPECIAL_PACKAGE_RULE_TYPE).equals(e.getRuleType())) {
            e.setSpecialCycleConfig(
                    com.dlc.modules.api.service.impl.SpecialPackageCommissionCalculator.normalizeJson(e.getSpecialCycleConfig()));
            e.setCommissionRate(BigDecimal.ZERO.setScale(2, BigDecimal.ROUND_HALF_UP));
            e.setStandardLessonCount(null);
            e.setBelowStandardLessonFee(null);
            return;
        }
        e.setSpecialCycleConfig(null);
        if (e.getCommissionRate() == null
                || e.getCommissionRate().compareTo(BigDecimal.ZERO) <= 0
                || e.getCommissionRate().compareTo(new BigDecimal("100")) > 0) {
            throw new RRException("提成比例必须在 (0,100] 之间");
        }
        // 新规则统一按比例结算，固定课时费字段仅保留用于读取历史数据。
        e.setCommissionRate(e.getCommissionRate().setScale(2, BigDecimal.ROUND_HALF_UP));
        if (Integer.valueOf(3).equals(e.getRuleType())) {
            if (e.getStandardLessonCount() == null || e.getStandardLessonCount() <= 0) {
                throw new RRException("包月课达标课时必须是大于0的整数");
            }
            if (e.getBelowStandardLessonFee() == null
                    || e.getBelowStandardLessonFee().compareTo(BigDecimal.ZERO) < 0) {
                throw new RRException("包月课未达标单节提成不能小于0");
            }
            e.setBelowStandardLessonFee(
                    e.getBelowStandardLessonFee().setScale(2, BigDecimal.ROUND_HALF_UP));
        } else {
            e.setStandardLessonCount(null);
            e.setBelowStandardLessonFee(null);
        }
    }

    /** 类型可在尚未新增商品时配置；停用类型仍可为历史订单维护规则。 */
    private void validateProductTypeScope(Integer ruleType, Long productTypeId) {
        if (productTypeId == null || productTypeId < 0) {
            throw new RRException("商品类型参数无效");
        }
        if (productTypeId > 0) {
            PtProductTypeEntity type = ptProductTypeDao.queryObjectForShare(productTypeId);
            if (type == null || Integer.valueOf(1).equals(type.getDeleted())) {
                throw new RRException("商品类型不存在或已删除，请刷新页面后重试");
            }
        }
        if (Integer.valueOf(LESSON_RULE_TYPE).equals(ruleType)
                && productTypeId != PACKAGE_PRODUCT_TYPE_ID) {
            throw new RRException("课时提成只能选择节次套餐商品类型");
        }
        if (Integer.valueOf(MONTHLY_RULE_TYPE).equals(ruleType)
                && productTypeId != MONTHLY_PRODUCT_TYPE_ID) {
            throw new RRException("包月课时提成请选择包月服务商品类型");
        }
        if (Integer.valueOf(SPECIAL_PACKAGE_RULE_TYPE).equals(ruleType)
                && productTypeId != EXPERIENCE_PRODUCT_TYPE_ID
                && productTypeId != SPECIAL_PACKAGE_PRODUCT_TYPE_ID) {
            throw new RRException("特殊节次套餐课时提成只能选择体验服务或特殊节次套餐商品类型");
        }
    }

    /** 按ID顺序锁定涉及的教练行，避免规则迁移教练时出现交叉死锁。 */
    private void lockCoachScope(Long oldCoachId, Long newCoachId) {
        List<Long> coachIds = new ArrayList<>(2);
        if (oldCoachId != null) { coachIds.add(oldCoachId); }
        if (newCoachId != null) { coachIds.add(newCoachId); }
        lockCoachIds(coachIds);
    }
}
