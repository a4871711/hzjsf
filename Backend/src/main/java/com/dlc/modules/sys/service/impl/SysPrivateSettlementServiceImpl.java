package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.alibaba.fastjson.JSON;
import com.dlc.common.utils.PageUtils;
import com.dlc.modules.api.dao.CoachWithdrawalDao;
import com.dlc.modules.sys.dao.SysPrivateSettlementDao;
import com.dlc.modules.sys.entity.PtCoachIncomeAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementRepairForm;
import com.dlc.modules.sys.service.PrivateSettlementRepairService;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import com.dlc.modules.sys.service.SysPrivateSettlementService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * 结算查询和调整。事务由 sys.service.impl 切面管理；资金写入先锁教练，
 * 与提现串行执行。理论金额及原到账流水不覆盖，调整只追加差额和审计。
 */
@Service("sysPrivateSettlementService")
public class SysPrivateSettlementServiceImpl implements SysPrivateSettlementService {
    private static final BigDecimal MAX_MONEY = new BigDecimal("9999999.99");
    @Autowired
    private SysPrivateSettlementDao sysPrivateSettlementDao;
    @Autowired
    private CoachWithdrawalDao coachWithdrawalDao;
    @Autowired
    private SysCoachTradeDetailService sysCoachTradeDetailService;
    @Autowired
    private PrivateSettlementRepairService privateSettlementRepairService;
    @Value("${private.monthly.gradeBasis:}")
    private String monthlyGradeBasis = "";

    @Override
    public Map<String, Object> summary(Map<String, Object> params, String storeIds) {
        Map<String, Object> query = prepare(params, storeIds);
        Map<String, Object> result = sysPrivateSettlementDao.summary(query);
        Map<String, Object> settled = sysPrivateSettlementDao.settledSummary(query);
        if (settled != null) {
            result.put("totalLessons", settled.get("totalLessons"));
            result.put("settledAmount", settled.get("settledAmount"));
        }
        result.put("storeIncomeRows", sysPrivateSettlementDao.storeIncomeSummary(query));
        result.put("monthlyGradePolicyConfigured", "ACTUAL_SHARE".equals(monthlyGradeBasis)
                || "STANDARD_LESSONS".equals(monthlyGradeBasis));
        return result;
    }

    @Override
    public PageUtils page(String type, Map<String, Object> params, String storeIds) {
        Map<String, Object> query = prepare(params, storeIds);
        int total;
        List<Map<String, Object>> rows;
        switch (type) {
            case "lessonOrders":
            case "monthlyOrders":
            case "specialLessonOrders":
                query.put("mode", "lessonOrders".equals(type) ? 1 : ("monthlyOrders".equals(type) ? 2 : 3));
                total = sysPrivateSettlementDao.countOrders(query);
                rows = total == 0 ? Collections.emptyList() : sysPrivateSettlementDao.queryOrders(query);
                break;
            case "lessonDetails":
                total = sysPrivateSettlementDao.countLessonDetails(query);
                rows = total == 0 ? Collections.emptyList() : sysPrivateSettlementDao.lessonDetails(query);
                break;
            case "specialLessonDetails":
                total = sysPrivateSettlementDao.countSpecialLessonDetails(query);
                rows = total == 0 ? Collections.emptyList() : sysPrivateSettlementDao.specialLessonDetails(query);
                break;
            case "monthlyDetails":
                total = sysPrivateSettlementDao.countMonthlyDetails(query);
                rows = total == 0 ? Collections.emptyList() : sysPrivateSettlementDao.monthlyDetails(query);
                break;
            case "incomeAdjustments":
                total = sysPrivateSettlementDao.countIncomeAdjustments(query);
                rows = total == 0 ? Collections.emptyList() : sysPrivateSettlementDao.incomeAdjustments(query);
                break;
            case "salesDetails":
                total = sysPrivateSettlementDao.countSalesDetails(query);
                rows = total == 0 ? Collections.emptyList() : sysPrivateSettlementDao.salesDetails(query);
                break;
            default:
                throw new RRException("结算报表类型不正确");
        }
        return new PageUtils(rows, total, (Integer) query.get("limit"), (Integer) query.get("page"));
    }

    @Override
    public List<Map<String, Object>> coachOptions(String keyword, String storeIds) {
        String value = StringUtils.trimToNull(keyword);
        if (value == null) { return Collections.emptyList(); }
        if (value.length() > 80) { throw new RRException("搜索内容不能超过80个字"); }
        Map<String, Object> query = scope(storeIds);
        query.put("keyword", value);
        return sysPrivateSettlementDao.coachOptions(query);
    }

    @Override
    public void adjustActual(PtSettlementAdjustmentForm form, Long operatorId, String storeIds) {
        if (form == null || form.getId() == null || form.getId() <= 0) {
            throw new RRException("请选择结算记录");
        }
        BigDecimal amount = amount(form.getActualAmount(), "实际应结算金额", false, false);
        BigDecimal expected = amount(form.getExpectedActualAmount(), "原实际应结算金额", false, false);
        String remark = remark(form.getRemark(), true);
        Map<String, Object> query = scope(storeIds);
        query.put("id", form.getId());
        Map<String, Object> scoped = sysPrivateSettlementDao.scopedDetail(query);
        if (scoped == null) { throw new RRException("结算记录不存在或无权操作"); }
        Long coachId = ((Number) scoped.get("coachId")).longValue();
        if (coachWithdrawalDao.lockCoach(coachId) == null) { throw new RRException("教练不存在"); }
        Map<String, Object> detail = sysPrivateSettlementDao.lockDetail(form.getId());
        if (detail == null || ((Number) detail.get("settlementType")).intValue() != 2) {
            throw new RRException("只能调整包月或多周期结算记录");
        }
        BigDecimal theoretical = decimal(detail.get("calculatedAmount"));
        BigDecimal before = decimal(detail.get("actualAmount"));
        if (amount.compareTo(theoretical) > 0) {
            throw new RRException("实际应结算金额不能大于计算结算金额");
        }
        if (before.compareTo(amount) == 0) { return; }
        if (before.compareTo(expected) != 0) {
            throw new RRException("结算金额已被其他操作修改，请刷新后重试");
        }
        query.put("beforeAmount", before);
        query.put("actualAmount", amount);
        query.put("operatorId", operatorId);
        query.put("remark", remark);
        if (sysPrivateSettlementDao.updateActual(query) != 1) {
            throw new RRException("结算记录已变更，请刷新后重试");
        }
        sysPrivateSettlementDao.saveSettlementAdjustment(query);
        // 阿里规约：金额始终用 BigDecimal，差额为负时记退款流水，不改原始到账金额。
        saveTrade(coachId, amount.subtract(before), "PT_MONTHLY_ADJUST_" + query.get("auditId"),
                String.valueOf(scoped.get("orderNo")), "实际应结算调整：" + remark);
    }

    @Override
    public void saveIncomeAdjustment(PtCoachIncomeAdjustmentForm form, Long operatorId, String storeIds) {
        if (form == null || form.getCoachId() == null || form.getCoachId() <= 0) {
            throw new RRException("请选择教练");
        }
        String requestNo = StringUtils.trimToEmpty(form.getRequestNo());
        if (!requestNo.matches("[A-Za-z0-9_-]{16,64}")) { throw new RRException("登记请求编号无效，请重新打开表单"); }
        Map<String, Object> values = scope(storeIds);
        if (form.getStoreId() == null || form.getStoreId() <= 0) {
            throw new RRException("请选择结算门店");
        }
        values.put("storeId", form.getStoreId());
        if (sysPrivateSettlementDao.scopedStore(values) == null) {
            throw new RRException("结算门店不存在或无权操作");
        }
        values.put("coachId", form.getCoachId());
        if (sysPrivateSettlementDao.scopedCoach(values) == null) {
            throw new RRException("教练不存在或不在可管理门店内");
        }
        values.put("requestNo", requestNo);
        values.put("saleRefund", amount(form.getSaleRefund(), "销售提成退费", false, true));
        values.put("subsidy", amount(form.getSubsidy(), "补贴", false, true));
        values.put("violation", amount(form.getViolation(), "违规扣款", false, true));
        values.put("leaveDeduction", amount(form.getLeaveDeduction(), "请假扣款", false, true));
        values.put("otherAmount", amount(form.getOtherAmount(), "其它金额", true, true));
        values.put("remark", remark(form.getRemark(), true));
        values.put("operatorId", operatorId);
        BigDecimal activity = decimal(values.get("saleRefund")).add(decimal(values.get("subsidy")))
                .add(decimal(values.get("violation"))).add(decimal(values.get("leaveDeduction")))
                .add(decimal(values.get("otherAmount")).abs());
        if (form.getId() == null && activity.signum() == 0) { throw new RRException("至少填写一项非零金额"); }
        values.put("netAmount", decimal(values.get("subsidy")).add(decimal(values.get("otherAmount")))
                .subtract(decimal(values.get("saleRefund"))).subtract(decimal(values.get("violation")))
                .subtract(decimal(values.get("leaveDeduction"))));
        if (form.getId() != null) {
            updateIncomeAdjustment(form, values, storeIds);
            return;
        }
        if (coachWithdrawalDao.lockCoach(form.getCoachId()) == null) { throw new RRException("教练不存在"); }
        Map<String, Object> existing = sysPrivateSettlementDao.findIncomeRequest(requestNo);
        if (existing != null) {
            verifySameRequest(values, existing);
            return;
        }
        sysPrivateSettlementDao.saveIncomeAdjustment(values);
        String suffix = String.valueOf(values.get("id"));
        String note = String.valueOf(values.get("remark"));
        saveTrade(form.getCoachId(), decimal(values.get("saleRefund")).negate(), "PT_SALE_REFUND_" + suffix, null, "销售提成退费：" + note);
        saveTrade(form.getCoachId(), decimal(values.get("subsidy")), "PT_OTHER_SUBSIDY_" + suffix, null, "补贴：" + note);
        saveTrade(form.getCoachId(), decimal(values.get("violation")).negate(), "PT_OTHER_VIOLATION_" + suffix, null, "违规扣款：" + note);
        saveTrade(form.getCoachId(), decimal(values.get("leaveDeduction")).negate(), "PT_OTHER_LEAVE_" + suffix, null, "请假扣款：" + note);
        saveTrade(form.getCoachId(), decimal(values.get("otherAmount")), "PT_OTHER_ADJUST_" + suffix, null, "其它收入：" + note);
    }

    private void updateIncomeAdjustment(PtCoachIncomeAdjustmentForm form, Map<String, Object> values, String storeIds) {
        if (form.getId() <= 0 || form.getExpectedVersion() == null || form.getExpectedVersion() < 0) {
            throw new RRException("请选择有效记录并刷新后修改");
        }
        Map<String, Object> query = scope(storeIds);
        query.put("id", form.getId());
        Map<String, Object> scoped = sysPrivateSettlementDao.scopedIncome(query);
        if (scoped == null) { throw new RRException("收入记录不存在或无权修改"); }
        Long oldCoach = ((Number) scoped.get("coachId")).longValue();
        // 阿里规约：跨教练更正固定锁顺序，与提现串行，避免交叉转移死锁。
        for (Long coachId : new TreeSet<>(Arrays.asList(oldCoach, form.getCoachId()))) {
            if (coachWithdrawalDao.lockCoach(coachId) == null) { throw new RRException("教练不存在"); }
        }
        Map<String, Object> before = sysPrivateSettlementDao.lockIncome(form.getId());
        if (before == null || !oldCoach.equals(((Number) before.get("coachId")).longValue())) {
            throw new RRException("收入记录已被其他操作修改，请刷新后重试");
        }
        Map<String, Object> retry = sysPrivateSettlementDao.findIncomeEdit(form.getRequestNo().trim());
        if (retry != null) {
            if (!form.getId().equals(((Number) retry.get("incomeId")).longValue())) {
                throw new RRException("修改请求编号已使用，请重新打开表单");
            }
            verifySameRequest(values, JSON.parseObject(String.valueOf(retry.get("afterSnapshot"))));
            return;
        }
        if (((Number) before.get("version")).intValue() != form.getExpectedVersion()) {
            throw new RRException("收入记录已被其他操作修改，请刷新后重试");
        }
        values.put("id", form.getId());
        values.put("expectedVersion", form.getExpectedVersion());
        String afterSnapshot = JSON.toJSONString(values);
        values.put("beforeSnapshot", JSON.toJSONString(before));
        values.put("afterSnapshot", afterSnapshot);
        if (sysPrivateSettlementDao.updateIncome(values) != 1) {
            throw new RRException("收入记录已变更，请刷新后重试");
        }
        sysPrivateSettlementDao.saveIncomeEdit(values);
        String suffix = "EDIT_" + values.get("auditId");
        String[] keys = {"saleRefund", "subsidy", "violation", "leaveDeduction", "otherAmount"};
        String[] prefixes = {"PT_SALE_REFUND_", "PT_OTHER_SUBSIDY_", "PT_OTHER_VIOLATION_", "PT_OTHER_LEAVE_", "PT_OTHER_ADJUST_"};
        for (int i = 0; i < keys.length; i++) {
            BigDecimal oldAmount = decimal(before.get(keys[i]));
            BigDecimal newAmount = decimal(values.get(keys[i]));
            if (i == 0 || i == 2 || i == 3) { oldAmount = oldAmount.negate(); newAmount = newAmount.negate(); }
            String note = "其它收入修改#" + form.getId() + "：" + values.get("remark");
            // 阿里规约：按分类追加 BigDecimal 差额，保留销售退费与其它收入的原统计口径。
            if (oldCoach.equals(form.getCoachId())) {
                saveTrade(oldCoach, newAmount.subtract(oldAmount), prefixes[i] + suffix, null, note);
            } else {
                saveTrade(oldCoach, oldAmount.negate(), prefixes[i] + suffix + "_OLD", null, note);
                saveTrade(form.getCoachId(), newAmount, prefixes[i] + suffix + "_NEW", null, note);
            }
        }
    }

    @Override
    public List<Map<String, Object>> adjustmentHistory(Long id, String storeIds) {
        Map<String, Object> query = scope(storeIds);
        query.put("id", id);
        if (id == null || sysPrivateSettlementDao.scopedDetail(query) == null) {
            throw new RRException("结算记录不存在或无权查看");
        }
        return sysPrivateSettlementDao.adjustmentHistory(query);
    }

    @Override public List<Map<String,Object>> repairPreview(Map<String,Object> params,String storeIds) {
        Map<String,Object> query=prepare(params,storeIds); query.put("offset",0); query.put("limit",200);
        return privateSettlementRepairService.preview(query);
    }

    @Override public Map<String,Object> repair(PtSettlementRepairForm form,Long operatorId,String storeIds) {
        if(form==null || form.getTargetType()==null)throw new RRException("请选择有效的补差记录");
        return privateSettlementRepairService.repair(form.getTargetType(),form.getId(),form.getPlanHash(),operatorId,scope(storeIds));
    }

    private void saveTrade(Long coachId, BigDecimal delta, String tradeNo, String orderNo, String reason) {
        if (delta.signum() == 0) { return; }
        SysCoachTradeDetailEntity entry = new SysCoachTradeDetailEntity();
        entry.setCoachId(coachId);
        entry.setTradeType(delta.signum() > 0 ? 1 : 2);
        entry.setMoney(delta.abs());
        entry.setOrigMoney(delta.abs());
        entry.setTransactionNumber(tradeNo);
        entry.setOrderNo(orderNo);
        entry.setReason(reason);
        entry.setStatus(1);
        Date now = Date.from(Instant.now());
        entry.setCreateTime(now);
        entry.setTransactionTime(now);
        sysCoachTradeDetailService.save(entry);
    }

    private void verifySameRequest(Map<String, Object> values, Map<String, Object> existing) {
        for (String key : Arrays.asList("coachId", "storeId", "operatorId", "saleRefund", "subsidy", "violation", "leaveDeduction", "otherAmount")) {
            if (decimal(values.get(key)).compareTo(decimal(existing.get(key))) != 0) {
                throw new RRException("登记请求编号已使用，请重新打开表单");
            }
        }
        if (!Objects.equals(values.get("remark"), existing.get("remark"))) {
            throw new RRException("登记请求编号已使用，请重新打开表单");
        }
    }

    private Map<String, Object> prepare(Map<String, Object> params, String storeIds) {
        Map<String, Object> result = scope(storeIds);
        try {
            LocalDate begin = LocalDate.parse(String.valueOf(params.get("beginDate")));
            LocalDate end = LocalDate.parse(String.valueOf(params.get("endDate")));
            if (end.isBefore(begin)) { throw new RRException("结束日期不能早于开始日期"); }
            result.put("beginDate", begin.toString());
            result.put("endDate", end.toString());
        } catch (DateTimeParseException e) {
            throw new RRException("请选择正确的统计日期");
        }
        int page = integer(params.get("page"), 1, 1, 100000);
        int limit = integer(params.get("limit"), 10, 1, 200);
        result.put("page", page);
        result.put("limit", limit);
        result.put("offset", (page - 1) * limit);
        for (String key : Arrays.asList("storeId", "coachId")) {
            Object value = params.get(key);
            if (value != null && !value.toString().trim().isEmpty()) {
                try {
                    long id = Long.parseLong(value.toString());
                    if (id <= 0) { throw new NumberFormatException(); }
                    result.put(key, id);
                } catch (NumberFormatException e) { throw new RRException("筛选参数不正确：" + key); }
            }
        }
        for (String key : Arrays.asList("productName", "orderNo", "memberPhone", "salesCoachName")) {
            String value = params.get(key) == null ? null : StringUtils.trimToNull(params.get(key).toString());
            if (value != null && value.length() > 100) { throw new RRException("筛选内容不能超过100个字"); }
            result.put(key, value);
        }
        String settlementStatus = params.get("settlementStatus") == null ? null : StringUtils.trimToNull(params.get("settlementStatus").toString());
        if (settlementStatus != null) {
            if (!"结算中".equals(settlementStatus) && !"结算结束".equals(settlementStatus)) {
                throw new RRException("结算状态筛选参数不正确");
            }
            result.put("settlementStatus", settlementStatus);
        }
        String classBeginRaw = params.get("classBeginDate") == null ? null : StringUtils.trimToNull(params.get("classBeginDate").toString());
        String classEndRaw = params.get("classEndDate") == null ? null : StringUtils.trimToNull(params.get("classEndDate").toString());
        if (classBeginRaw != null || classEndRaw != null) {
            try {
                LocalDate cb = classBeginRaw == null ? null : LocalDate.parse(classBeginRaw);
                LocalDate ce = classEndRaw == null ? null : LocalDate.parse(classEndRaw);
                if (cb != null && ce != null && ce.isBefore(cb)) {
                    throw new RRException("上课结束日期不能早于开始日期");
                }
                if (cb != null) { result.put("classBeginDate", cb.toString()); }
                if (ce != null) { result.put("classEndDate", ce.toString()); }
            } catch (DateTimeParseException e) {
                throw new RRException("请选择正确的上课日期");
            }
        }
        return result;
    }

    private Map<String, Object> scope(String storeIds) {
        Map<String, Object> result = new HashMap<>();
        if (StringUtils.isNotBlank(storeIds)) {
            List<Long> ids = new ArrayList<>();
            try {
                for (String id : storeIds.split(",")) {
                    long value = Long.parseLong(id.trim());
                    if (value <= 0) { throw new NumberFormatException(); }
                    ids.add(value);
                }
            } catch (NumberFormatException e) { throw new RRException("账号门店范围配置异常"); }
            if (ids.isEmpty()) { throw new RRException("账号没有可用门店"); }
            result.put("scopeStoreIds", ids);
        }
        return result;
    }

    private int integer(Object value, int fallback, int min, int max) {
        if (value == null || value.toString().trim().isEmpty()) { return fallback; }
        try {
            int number = Integer.parseInt(value.toString());
            if (number < min || number > max) { throw new NumberFormatException(); }
            return number;
        } catch (NumberFormatException e) { throw new RRException("分页参数不正确"); }
    }

    private String remark(String value, boolean required) {
        String text = StringUtils.trimToEmpty(value);
        if (required && text.isEmpty()) { throw new RRException("请填写操作说明"); }
        if (text.length() > 200) { throw new RRException("操作说明不能超过200个字"); }
        return text;
    }

    private BigDecimal amount(BigDecimal value, String label, boolean signed, boolean optional) {
        if (value == null) {
            if (optional) { return BigDecimal.ZERO.setScale(2); }
            throw new RRException(label + "不能为空");
        }
        if ((!signed && value.signum() < 0) || value.abs().compareTo(MAX_MONEY) > 0
                || value.stripTrailingZeros().scale() > 2) {
            throw new RRException(label + "金额范围或小数位不正确");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal decimal(Object value) {
        if (!(value instanceof Number)) { throw new RRException("结算金额数据异常"); }
        return new BigDecimal(value.toString());
    }
}
