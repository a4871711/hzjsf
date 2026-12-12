package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.StoreOtherIncomeDao;
import com.dlc.modules.sys.entity.StoreOtherIncomeEntity;
import com.dlc.modules.sys.entity.StoreOtherIncomeLogEntity;
import com.dlc.modules.sys.entity.SysUserEntity;
import com.dlc.modules.sys.service.OtherIncomeVoucherStorage;
import com.dlc.modules.sys.service.StoreOtherIncomeService;
import com.dlc.modules.sys.shiro.StoreScopeHelper;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 门店自定义其他收入(+) / 自定义退费(-) Service 实现。
 *
 * <p>核心权限与审计规则：
 * <ul>
 *   <li>门店隔离：统一通过 {@link StoreScopeHelper} 校验门店归属，严禁跨店查改删。</li>
 *   <li>修改时效权限：超级管理员（userId == 1）或拥有「管理员/超级管理员/超管」角色的用户可补录、修改、删除历史日期数据；
 *       管家等普通门店角色仅可新增、修改、删除当天（入账日期 == 今日）的数据。</li>
 *   <li>修改/删除日志：每次修改和删除均在同一事务内落库 {@code store_other_income_log}，记录操作人、修改时间及字段改前改后快照。</li>
 * </ul>
 */
@Service("storeOtherIncomeService")
public class StoreOtherIncomeServiceImpl implements StoreOtherIncomeService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATETIME_MIN_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999.99");
    private static final int MAX_VOUCHERS = 3;
    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    @Autowired
    private StoreOtherIncomeDao storeOtherIncomeDao;

    @Autowired
    private OtherIncomeVoucherStorage voucherStorage;

    @Override
    public Map<String, Object> queryPage(SysUserEntity user, Integer recordType, Long storeAddrId,
                                         String sdate, String edate, String keyword, Integer page, Integer limit) {
        return queryPage(user, recordType, storeAddrId, sdate, edate, keyword, page, limit, false);
    }

    @Override
    public Map<String, Object> queryPage(SysUserEntity user, Integer recordType, Long storeAddrId,
                                         String sdate, String edate, String keyword, Integer page, Integer limit, boolean allTime) {
        int normalizedType = normalizeRecordType(recordType);
        StoreScopeHelper.StoreScope scope = StoreScopeHelper.resolveStoreAddrScope(user, storeAddrId);
        List<Long> storeIds = scope.isUnrestricted() ? null : new ArrayList<Long>(scope.getStoreAddrIds());
        String[] range = (allTime && StringUtils.isBlank(sdate) && StringUtils.isBlank(edate))
                ? new String[] { null, null }
                : normalizeDateRange(sdate, edate);

        int currentPage = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int pageSize = (limit == null || limit < 1) ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        long offsetLong = ((long) currentPage - 1) * pageSize;

        boolean canEditHistory = isHistoryAdmin(user);
        String todayStr = LocalDate.now().format(DATE_FMT);

        Map<String, Object> query = new HashMap<String, Object>();
        query.put("recordType", normalizedType);
        query.put("storeAddrIds", storeIds);
        query.put("sdate", range[0]);
        query.put("edate", range[1]);
        if (StringUtils.isNotBlank(keyword)) {
            query.put("keyword", keyword.trim());
        }

        Map<String, Object> summary = storeOtherIncomeDao.querySummary(query);
        BigDecimal totalAmount = toMoney(summary == null ? null : summary.get("totalAmount"));
        long totalCount = toLong(summary == null ? null : summary.get("totalCount"));

        List<StoreOtherIncomeEntity> rows;
        if (totalCount == 0L || offsetLong >= totalCount) {
            rows = Collections.emptyList();
        } else {
            query.put("offset", (int) offsetLong);
            query.put("limit", pageSize);
            rows = storeOtherIncomeDao.queryList(query);
            if (rows == null) {
                rows = Collections.emptyList();
            }
        }

        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            long seqNo = totalCount - offsetLong - i;
            list.add(formatRow(rows.get(i), canEditHistory, todayStr, Math.max(1L, seqNo)));
        }

        int totalPage = totalCount == 0L ? 0 : (int) ((totalCount + pageSize - 1L) / pageSize);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("recordType", normalizedType);
        result.put("totalAmount", formatMoney(totalAmount));
        result.put("totalCount", totalCount);
        result.put("canEditHistory", canEditHistory);
        result.put("todayDate", todayStr);
        result.put("list", list);
        result.put("page", currentPage);
        result.put("limit", pageSize);
        result.put("totalPage", totalPage);
        return result;
    }

    @Override
    public StoreOtherIncomeEntity create(SysUserEntity user, Map<String, Object> body) {
        if (user == null || user.getUserId() == null) {
            throw new RRException("未登录", StoreScopeHelper.HTTP_UNAUTHORIZED);
        }
        if (body == null) {
            throw new RRException("请填写完整的记账信息");
        }

        int recordType = normalizeRecordType(parseOptionalInt(body.get("recordType")));
        boolean canEditHistory = isHistoryAdmin(user);
        StoreOtherIncomeEntity entity = validateAndBuild(user, body, recordType, canEditHistory);

        String operatorName = resolveOperatorName(user);
        entity.setRecordType(recordType);
        entity.setOperatorId(user.getUserId());
        entity.setOperatorName(operatorName);
        entity.setUpdatedBy(user.getUserId());
        entity.setUpdatedByName(operatorName);

        storeOtherIncomeDao.insert(entity);
        return storeOtherIncomeDao.queryById(entity.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(SysUserEntity user, Map<String, Object> body) {
        if (user == null || user.getUserId() == null) {
            throw new RRException("未登录", StoreScopeHelper.HTTP_UNAUTHORIZED);
        }
        if (body == null || body.get("id") == null) {
            throw new RRException("缺少记录ID");
        }
        Long id = parsePositiveLong(body.get("id"), "记录ID不合法");
        StoreOtherIncomeEntity existing = storeOtherIncomeDao.queryById(id);
        if (existing == null) {
            throw new RRException("记录不存在或已删除", 404);
        }
        // 校验原记录所属门店权限
        StoreScopeHelper.assertStoreAddrAllowed(user, existing.getStoreAddrId());

        boolean canEditHistory = isHistoryAdmin(user);
        if (!canEditHistory && !isTodayDateTime(existing.getIncomeTime())) {
            throw new RRException("管家仅可修改当天的数据，历史数据请联系管理员", StoreScopeHelper.HTTP_FORBIDDEN);
        }

        int recordType = existing.getRecordType() == null ? StoreOtherIncomeEntity.TYPE_INCOME : existing.getRecordType();
        StoreOtherIncomeEntity entity = validateAndBuild(user, body, recordType, canEditHistory);
        String operatorName = resolveOperatorName(user);
        entity.setId(id);
        entity.setRecordType(recordType);
        entity.setUpdatedBy(user.getUserId());
        entity.setUpdatedByName(operatorName);

        String changeSummary = buildUpdateSummary(existing, entity, recordType);
        int affected = storeOtherIncomeDao.update(entity);
        if (affected <= 0) {
            throw new RRException("记录不存在或已删除", 404);
        }

        StoreOtherIncomeLogEntity log = new StoreOtherIncomeLogEntity();
        log.setIncomeId(id);
        log.setRecordType(recordType);
        log.setStoreAddrId(entity.getStoreAddrId());
        log.setActionType("UPDATE");
        log.setBeforeAmount(existing.getAmount());
        log.setAfterAmount(entity.getAmount());
        log.setBeforePayMethod(safeText(existing.getPayMethod()));
        log.setAfterPayMethod(safeText(entity.getPayMethod()));
        log.setBeforeItemName(safeText(existing.getItemName()));
        log.setAfterItemName(safeText(entity.getItemName()));
        log.setBeforeIncomeTime(existing.getIncomeTime());
        log.setAfterIncomeTime(entity.getIncomeTime());
        log.setBeforeRemark(safeText(existing.getRemark()));
        log.setAfterRemark(safeText(entity.getRemark()));
        log.setBeforeVoucherUrls(safeText(existing.getVoucherUrls()));
        log.setAfterVoucherUrls(safeText(entity.getVoucherUrls()));
        log.setChangeSummary(changeSummary);
        log.setOperatorId(user.getUserId());
        log.setOperatorName(operatorName);
        storeOtherIncomeDao.insertLog(log);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(SysUserEntity user, Long id) {
        if (user == null || user.getUserId() == null) {
            throw new RRException("未登录", StoreScopeHelper.HTTP_UNAUTHORIZED);
        }
        if (id == null || id <= 0L) {
            throw new RRException("缺少合法的记录ID");
        }
        StoreOtherIncomeEntity existing = storeOtherIncomeDao.queryById(id);
        if (existing == null) {
            throw new RRException("记录不存在或已删除", 404);
        }
        StoreScopeHelper.assertStoreAddrAllowed(user, existing.getStoreAddrId());

        boolean canEditHistory = isHistoryAdmin(user);
        if (!canEditHistory && !isTodayDateTime(existing.getIncomeTime())) {
            throw new RRException("管家仅可删除当天的数据，历史数据请联系管理员", StoreScopeHelper.HTTP_FORBIDDEN);
        }

        String operatorName = resolveOperatorName(user);
        storeOtherIncomeDao.softDelete(id, user.getUserId(), operatorName);

        int recordType = existing.getRecordType() == null ? StoreOtherIncomeEntity.TYPE_INCOME : existing.getRecordType();
        String typeLabel = recordType == StoreOtherIncomeEntity.TYPE_REFUND ? "退费" : "其他收入";
        StoreOtherIncomeLogEntity log = new StoreOtherIncomeLogEntity();
        log.setIncomeId(id);
        log.setRecordType(recordType);
        log.setStoreAddrId(existing.getStoreAddrId());
        log.setActionType("DELETE");
        log.setBeforeAmount(existing.getAmount());
        log.setAfterAmount(null);
        log.setBeforePayMethod(safeText(existing.getPayMethod()));
        log.setAfterPayMethod("");
        log.setBeforeItemName(safeText(existing.getItemName()));
        log.setAfterItemName("");
        log.setBeforeIncomeTime(existing.getIncomeTime());
        log.setAfterIncomeTime(null);
        log.setBeforeRemark(safeText(existing.getRemark()));
        log.setAfterRemark("");
        log.setBeforeVoucherUrls(safeText(existing.getVoucherUrls()));
        log.setAfterVoucherUrls("");
        log.setChangeSummary("删除" + typeLabel + "：" + safeText(existing.getItemName()) + "（" + formatMoney(existing.getAmount()) + "元）");
        log.setOperatorId(user.getUserId());
        log.setOperatorName(operatorName);
        storeOtherIncomeDao.insertLog(log);
    }

    @Override
    public List<Map<String, Object>> queryLogs(SysUserEntity user, Long incomeId) {
        if (user == null || user.getUserId() == null) {
            throw new RRException("未登录", StoreScopeHelper.HTTP_UNAUTHORIZED);
        }
        if (incomeId == null || incomeId <= 0L) {
            throw new RRException("缺少合法的记录ID");
        }
        StoreOtherIncomeEntity existing = storeOtherIncomeDao.queryById(incomeId);
        if (existing == null) {
            throw new RRException("记录不存在或已删除", 404);
        }
        StoreScopeHelper.assertStoreAddrAllowed(user, existing.getStoreAddrId());

        List<StoreOtherIncomeLogEntity> logs = storeOtherIncomeDao.queryLogsByIncomeId(incomeId);
        if (logs == null || logs.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>(logs.size());
        for (StoreOtherIncomeLogEntity item : logs) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("id", item.getId());
            m.put("actionType", safeText(item.getActionType()));
            m.put("beforeAmount", item.getBeforeAmount() == null ? "" : formatMoney(item.getBeforeAmount()));
            m.put("afterAmount", item.getAfterAmount() == null ? "" : formatMoney(item.getAfterAmount()));
            m.put("beforePayMethod", safeText(item.getBeforePayMethod()));
            m.put("afterPayMethod", safeText(item.getAfterPayMethod()));
            m.put("beforeItemName", safeText(item.getBeforeItemName()));
            m.put("afterItemName", safeText(item.getAfterItemName()));
            m.put("beforeIncomeTime", safeText(item.getBeforeIncomeTime()));
            m.put("afterIncomeTime", safeText(item.getAfterIncomeTime()));
            m.put("beforeRemark", safeText(item.getBeforeRemark()));
            m.put("afterRemark", safeText(item.getAfterRemark()));
            m.put("changeSummary", safeText(item.getChangeSummary()));
            m.put("operatorId", item.getOperatorId());
            m.put("operatorName", safeText(item.getOperatorName()));
            m.put("createdAt", safeText(item.getCreatedAt()));
            result.add(m);
        }
        return result;
    }

    @Override
    public Map<String, Object> queryAuditLogs(SysUserEntity user, Integer recordType, String actionType, Long storeAddrId,
                                              String sdate, String edate, String keyword, Integer page, Integer limit) {
        StoreScopeHelper.StoreScope scope = StoreScopeHelper.resolveStoreAddrScope(user, storeAddrId);
        List<Long> storeIds = scope.isUnrestricted() ? null : new ArrayList<Long>(scope.getStoreAddrIds());

        Integer normalizedType = null;
        if (recordType != null) {
            normalizedType = normalizeRecordType(recordType);
        }
        String normalizedAction = null;
        if (StringUtils.isNotBlank(actionType)) {
            String upper = actionType.trim().toUpperCase();
            if (!"UPDATE".equals(upper) && !"DELETE".equals(upper)) {
                throw new RRException("操作类型不合法");
            }
            normalizedAction = upper;
        }
        String[] range = (StringUtils.isBlank(sdate) && StringUtils.isBlank(edate))
                ? new String[] { null, null }
                : normalizeDateRange(sdate, edate);

        int currentPage = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int pageSize = (limit == null || limit < 1) ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        long offsetLong = ((long) currentPage - 1) * pageSize;

        Map<String, Object> query = new HashMap<String, Object>();
        query.put("recordType", normalizedType);
        query.put("actionType", normalizedAction);
        query.put("storeAddrIds", storeIds);
        query.put("sdate", range[0]);
        query.put("edate", range[1]);
        if (StringUtils.isNotBlank(keyword)) {
            query.put("keyword", keyword.trim());
        }

        long totalCount = storeOtherIncomeDao.countAuditLogs(query);
        List<Map<String, Object>> list;
        if (totalCount == 0L || offsetLong >= totalCount) {
            list = Collections.emptyList();
        } else {
            query.put("offset", (int) offsetLong);
            query.put("limit", pageSize);
            list = storeOtherIncomeDao.queryAuditLogs(query);
            if (list == null) {
                list = Collections.emptyList();
            }
        }

        int totalPage = totalCount == 0L ? 0 : (int) ((totalCount + pageSize - 1L) / pageSize);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("totalCount", totalCount);
        result.put("list", list);
        result.put("page", currentPage);
        result.put("limit", pageSize);
        result.put("totalPage", totalPage);
        return result;
    }

    private boolean isHistoryAdmin(SysUserEntity user) {
        if (StoreScopeHelper.isSuperAdmin(user)) {
            return true;
        }
        if (user == null || user.getUserId() == null) {
            return false;
        }
        List<String> roleNames = storeOtherIncomeDao.queryUserRoleNames(user.getUserId());
        if (roleNames == null || roleNames.isEmpty()) {
            return false;
        }
        for (String roleName : roleNames) {
            if (StringUtils.isBlank(roleName)) {
                continue;
            }
            String trimmed = roleName.trim();
            if (trimmed.contains("管理") || trimmed.contains("超管")) {
                return true;
            }
        }
        return false;
    }

    private boolean isTodayDateTime(String dateTimeStr) {
        if (StringUtils.isBlank(dateTimeStr) || dateTimeStr.trim().length() < 10) {
            return false;
        }
        String today = LocalDate.now().format(DATE_FMT);
        return today.equals(dateTimeStr.trim().substring(0, 10));
    }

    private StoreOtherIncomeEntity validateAndBuild(SysUserEntity user, Map<String, Object> body,
                                                    int recordType, boolean canEditHistory) {
        boolean isRefund = recordType == StoreOtherIncomeEntity.TYPE_REFUND;
        Long storeAddrId = parsePositiveLong(body.get("storeAddrId"), "请选择归属门店");
        StoreScopeHelper.assertStoreAddrAllowed(user, storeAddrId);
        if (storeOtherIncomeDao.countStoreAddrExists(storeAddrId) <= 0) {
            throw new RRException("归属门店不存在");
        }

        BigDecimal amount = parseAmount(body.get("amount"), isRefund ? "退费金额" : "收款金额");
        String payMethod = cleanRequiredText(body.get("payMethod"), isRefund ? "请填写退费方式" : "请填写收款方式", 64);
        String itemName;
        if (isRefund && (body.get("itemName") == null || StringUtils.isBlank(body.get("itemName").toString()))) {
            itemName = "退费";
        } else {
            itemName = cleanRequiredText(body.get("itemName"), isRefund ? "请填写退费项目" : "请填写收入类目", 128);
        }
        String incomeTime = normalizeIncomeTime(body.get("incomeTime"), canEditHistory);
        String remark = cleanOptionalText(body.get("remark"), 500);
        String voucherUrls = normalizeVoucherUrls(body.get("voucherUrls"));

        StoreOtherIncomeEntity entity = new StoreOtherIncomeEntity();
        entity.setStoreAddrId(storeAddrId);
        entity.setAmount(amount);
        entity.setPayMethod(payMethod);
        entity.setItemName(itemName);
        entity.setIncomeTime(incomeTime);
        entity.setRemark(remark);
        entity.setVoucherUrls(voucherUrls);
        return entity;
    }

    private String buildUpdateSummary(StoreOtherIncomeEntity before, StoreOtherIncomeEntity after, int recordType) {
        boolean isRefund = recordType == StoreOtherIncomeEntity.TYPE_REFUND;
        String methodLabel = isRefund ? "退费方式" : "收款方式";
        String itemLabel = isRefund ? "退费项目" : "收入项目";
        String timeLabel = isRefund ? "退费时间" : "入账时间";

        List<String> changes = new ArrayList<String>();
        if (before.getAmount() == null || after.getAmount() == null || before.getAmount().compareTo(after.getAmount()) != 0) {
            changes.add("金额：" + formatMoney(before.getAmount()) + "元 → " + formatMoney(after.getAmount()) + "元");
        }
        if (!safeText(before.getPayMethod()).equals(safeText(after.getPayMethod()))) {
            changes.add(methodLabel + "：" + safeText(before.getPayMethod()) + " → " + safeText(after.getPayMethod()));
        }
        if (!safeText(before.getItemName()).equals(safeText(after.getItemName()))) {
            changes.add(itemLabel + "：" + safeText(before.getItemName()) + " → " + safeText(after.getItemName()));
        }
        if (before.getStoreAddrId() != null && !before.getStoreAddrId().equals(after.getStoreAddrId())) {
            String oldStore = safeText(before.getStoreName());
            String newStore = safeText(storeOtherIncomeDao.queryStoreNameByAddrId(after.getStoreAddrId()));
            changes.add("归属门店：" + (oldStore.isEmpty() ? before.getStoreAddrId() : oldStore)
                    + " → " + (newStore.isEmpty() ? after.getStoreAddrId() : newStore));
        }
        if (!safeText(before.getIncomeTime()).equals(safeText(after.getIncomeTime()))) {
            changes.add(timeLabel + "：" + safeText(before.getIncomeTime()) + " → " + safeText(after.getIncomeTime()));
        }
        if (!safeText(before.getRemark()).equals(safeText(after.getRemark()))) {
            changes.add("备注：" + (safeText(before.getRemark()).isEmpty() ? "空" : safeText(before.getRemark()))
                    + " → " + (safeText(after.getRemark()).isEmpty() ? "空" : safeText(after.getRemark())));
        }
        if (!safeText(before.getVoucherUrls()).equals(safeText(after.getVoucherUrls()))) {
            int oldCnt = splitVouchers(before.getVoucherUrls()).size();
            int newCnt = splitVouchers(after.getVoucherUrls()).size();
            changes.add("凭证图片：" + oldCnt + "张 → " + newCnt + "张");
        }
        String joined = changes.isEmpty() ? "重新保存记录（内容无变化）" : StringUtils.join(changes, "；");
        return joined.length() > 950 ? joined.substring(0, 950) + "..." : joined;
    }

    private String normalizeVoucherUrls(Object raw) {
        if (raw == null) {
            return "";
        }
        Set<String> valid = new LinkedHashSet<String>();
        if (raw instanceof List) {
            for (Object elem : (List<?>) raw) {
                addVoucherKey(valid, elem == null ? null : elem.toString());
            }
        } else {
            String text = raw.toString().trim();
            if (!text.isEmpty()) {
                for (String part : text.split(",")) {
                    addVoucherKey(valid, part);
                }
            }
        }
        if (valid.size() > MAX_VOUCHERS) {
            throw new RRException("最多上传" + MAX_VOUCHERS + "张凭证图片");
        }
        return StringUtils.join(valid, ",");
    }

    private void addVoucherKey(Set<String> bucket, String rawKey) {
        if (StringUtils.isBlank(rawKey)) {
            return;
        }
        String key = rawKey.trim();
        voucherStorage.validateKey(key);
        bucket.add(key);
    }

    private List<String> splitVouchers(String csv) {
        if (StringUtils.isBlank(csv)) {
            return Collections.emptyList();
        }
        List<String> list = new ArrayList<String>();
        for (String part : csv.split(",")) {
            if (StringUtils.isNotBlank(part)) {
                list.add(part.trim());
            }
        }
        return list;
    }

    private int normalizeRecordType(Integer type) {
        if (type == null || type == StoreOtherIncomeEntity.TYPE_INCOME) {
            return StoreOtherIncomeEntity.TYPE_INCOME;
        }
        if (type == StoreOtherIncomeEntity.TYPE_REFUND) {
            return StoreOtherIncomeEntity.TYPE_REFUND;
        }
        throw new RRException("记录类型不合法");
    }

    private Integer parseOptionalInt(Object val) {
        if (val == null || StringUtils.isBlank(val.toString())) {
            return null;
        }
        try {
            return Integer.valueOf(val.toString().trim());
        } catch (NumberFormatException e) {
            throw new RRException("记录类型不合法");
        }
    }

    private BigDecimal parseAmount(Object val, String label) {
        if (val == null || StringUtils.isBlank(val.toString())) {
            throw new RRException("请输入" + label);
        }
        try {
            BigDecimal amount = new BigDecimal(val.toString().trim());
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new RRException(label + "必须大于0");
            }
            if (amount.compareTo(MAX_AMOUNT) > 0) {
                throw new RRException("单笔" + label + "不能超过9999999.99元");
            }
            if (amount.scale() > 2) {
                throw new RRException(label + "最多保留两位小数");
            }
            return amount.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new RRException(label + "格式不正确");
        }
    }

    private String cleanRequiredText(Object val, String emptyMsg, int maxLen) {
        String text = val == null ? "" : val.toString().trim();
        if (text.isEmpty()) {
            throw new RRException(emptyMsg);
        }
        if (text.length() > maxLen) {
            throw new RRException("输入长度不能超过" + maxLen + "字");
        }
        return text;
    }

    private String cleanOptionalText(Object val, int maxLen) {
        String text = val == null ? "" : val.toString().trim();
        if (text.length() > maxLen) {
            throw new RRException("备注长度不能超过" + maxLen + "字");
        }
        return text;
    }

    private String normalizeIncomeTime(Object val, boolean canEditHistory) {
        LocalDateTime parsed;
        if (val == null || StringUtils.isBlank(val.toString())) {
            parsed = LocalDateTime.now().withNano(0);
        } else {
            String text = val.toString().trim().replace('T', ' ');
            try {
                if (text.length() == 10) {
                    LocalDate d = LocalDate.parse(text, DATE_FMT);
                    parsed = d.atTime(LocalDateTime.now().toLocalTime().withNano(0));
                } else if (text.length() == 16) {
                    parsed = LocalDateTime.parse(text, DATETIME_MIN_FMT);
                } else {
                    parsed = LocalDateTime.parse(text, DATETIME_FMT);
                }
            } catch (DateTimeParseException e) {
                throw new RRException("时间格式需为 yyyy-MM-dd HH:mm:ss");
            }
        }
        if (parsed.isAfter(LocalDateTime.now().plusMinutes(5))) {
            throw new RRException("入账/退费时间不能晚于当前时间");
        }
        if (!canEditHistory && !parsed.toLocalDate().equals(LocalDate.now())) {
            throw new RRException("管家仅可录入或修改当天的数据，历史日期请联系管理员", StoreScopeHelper.HTTP_FORBIDDEN);
        }
        return parsed.format(DATETIME_FMT);
    }

    private String[] normalizeDateRange(String sdate, String edate) {
        LocalDate today = LocalDate.now();
        String startText = StringUtils.isBlank(sdate) ? today.format(DATE_FMT) : sdate.trim();
        String endText = StringUtils.isBlank(edate) ? startText : edate.trim();

        LocalDateTime start = parseBoundary(startText, true);
        LocalDateTime end = parseBoundary(endText, false);
        if (start.isAfter(end)) {
            throw new RRException("开始时间不能晚于结束时间");
        }
        return new String[] { start.format(DATETIME_FMT), end.format(DATETIME_FMT) };
    }

    private LocalDateTime parseBoundary(String text, boolean isStart) {
        try {
            if (text.length() == 10) {
                LocalDate d = LocalDate.parse(text, DATE_FMT);
                return isStart ? d.atStartOfDay() : d.atTime(23, 59, 59);
            }
            return LocalDateTime.parse(text.replace('T', ' '), DATETIME_FMT);
        } catch (DateTimeParseException e) {
            throw new RRException("日期格式不合法");
        }
    }

    private Long parsePositiveLong(Object val, String errMsg) {
        if (val == null || StringUtils.isBlank(val.toString())) {
            throw new RRException(errMsg);
        }
        try {
            long id = Long.parseLong(val.toString().trim());
            if (id <= 0L) {
                throw new RRException(errMsg);
            }
            return id;
        } catch (NumberFormatException e) {
            throw new RRException(errMsg);
        }
    }

    private String resolveOperatorName(SysUserEntity user) {
        if (StringUtils.isNotBlank(user.getUsername())) {
            return user.getUsername().trim();
        }
        return "管理员#" + user.getUserId();
    }

    private Map<String, Object> formatRow(StoreOtherIncomeEntity row, boolean canEditHistory, String todayStr, long seqNo) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        String incomeTime = safeText(row.getIncomeTime());
        boolean isToday = incomeTime.length() >= 10 && todayStr.equals(incomeTime.substring(0, 10));
        item.put("id", row.getId());
        item.put("seqNo", seqNo);
        item.put("recordType", row.getRecordType() == null ? StoreOtherIncomeEntity.TYPE_INCOME : row.getRecordType());
        item.put("storeAddrId", row.getStoreAddrId());
        item.put("storeName", safeText(row.getStoreName()));
        item.put("amount", formatMoney(row.getAmount()));
        item.put("payMethod", safeText(row.getPayMethod()));
        item.put("itemName", safeText(row.getItemName()));
        item.put("incomeTime", incomeTime);
        item.put("remark", safeText(row.getRemark()));
        item.put("voucherUrls", splitVouchers(row.getVoucherUrls()));
        item.put("editCount", row.getEditCount() == null ? 0 : row.getEditCount());
        item.put("operatorId", row.getOperatorId());
        item.put("operatorName", safeText(row.getOperatorName()));
        item.put("updatedByName", safeText(row.getUpdatedByName()));
        item.put("canEdit", canEditHistory || isToday);
        return item;
    }

    private String safeText(String s) {
        return s == null ? "" : s;
    }

    private BigDecimal toMoney(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal) {
            return (BigDecimal) val;
        }
        try {
            return new BigDecimal(val.toString().trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private String formatMoney(BigDecimal val) {
        BigDecimal safe = val == null ? BigDecimal.ZERO : val;
        return safe.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private long toLong(Object val) {
        if (val == null) {
            return 0L;
        }
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        try {
            return Long.parseLong(val.toString().trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
