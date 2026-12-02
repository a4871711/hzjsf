package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.Constant;
import com.dlc.modules.sys.dao.SysManagerStatsDao;
import com.dlc.modules.sys.entity.SysUserEntity;
import com.dlc.modules.sys.service.SysManagerStatsService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import com.dlc.modules.sys.shiro.StoreScopeHelper;
import org.apache.commons.lang.StringUtils;
import org.apache.shiro.subject.Subject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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
 * 管理端小程序全渠道营收总览与交易明细 Service 实现。
 * 门店权限规则与 StoreScopeHelper 严格一致：
 *   - 仅 userId == 1 (Constant.SUPER_ADMIN) 拥有全库无门店限制权限；
 *   - 其他账号必须配置有效 storeAddrIds（为空一律拒绝对全库的访问）；
 *   - 请求指定 storeAddrId 时必须在授权集合内，否则直接抛出 403。
 */
@Service("sysManagerStatsService")
public class SysManagerStatsServiceImpl implements SysManagerStatsService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private static final String BIZ_ALL = "ALL";
    private static final String BIZ_SELF_CARD = "self_card";
    private static final String BIZ_AUTO_RENEW = "auto_renew";
    private static final String BIZ_MEITUAN = "meituan";
    private static final String BIZ_DOUYIN = "douyin";
    private static final String BIZ_PT = "pt";
    private static final String BIZ_VIP_CARD = "vip_card";
    private static final String BIZ_VIP_TRANSFER = "vip_transfer";
    private static final String BIZ_PAUSE_FEE = "pause_fee";
    private static final String BIZ_COUPON_PACK = "coupon_pack";
    private static final String BIZ_OTHER_INCOME = "other_income";
    private static final String BIZ_OTHER_REFUND = "other_refund";

    private static final CategoryMeta[] CATEGORIES = new CategoryMeta[] {
        new CategoryMeta(BIZ_SELF_CARD, "自助购卡", "笔"),
        new CategoryMeta(BIZ_AUTO_RENEW, "自动续费", "笔"),
        new CategoryMeta(BIZ_MEITUAN, "美团核销", "张"),
        new CategoryMeta(BIZ_DOUYIN, "抖音核销", "张"),
        new CategoryMeta(BIZ_PT, "私教收入", "笔"),
        new CategoryMeta(BIZ_VIP_CARD, "VIP权益卡", "张"),
        new CategoryMeta(BIZ_VIP_TRANSFER, "转让手续费", "笔"),
        new CategoryMeta(BIZ_PAUSE_FEE, "请假/停卡费", "笔"),
        new CategoryMeta(BIZ_COUPON_PACK, "优惠券包", "笔"),
        new CategoryMeta(BIZ_OTHER_INCOME, "其他收入", "笔"),
        new CategoryMeta(BIZ_OTHER_REFUND, "退费", "笔")
    };

    @Autowired
    private SysManagerStatsDao sysManagerStatsDao;

    @Override
    public Map<String, Object> overview(SysUserEntity user, Long storeAddrId, String sdate, String edate) {
        List<Long> storeScope = resolveStoreAddrScope(user, storeAddrId);
        String[] range = normalizeDateRange(sdate, edate);

        Map<String, Object> query = new HashMap<String, Object>();
        query.put("storeAddrIds", storeScope);
        query.put("sdate", range[0]);
        query.put("edate", range[1]);

        List<Map<String, Object>> rows = sysManagerStatsDao.queryOverviewStats(query);
        Map<String, Map<String, Object>> rowByType = new HashMap<String, Map<String, Object>>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (row != null && row.get("bizType") != null) {
                    rowByType.put(String.valueOf(row.get("bizType")), row);
                }
            }
        }

        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalRefund = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;
        long totalCount = 0L;
        List<Map<String, Object>> categories = new ArrayList<Map<String, Object>>(CATEGORIES.length);

        for (CategoryMeta meta : CATEGORIES) {
            Map<String, Object> row = rowByType.get(meta.key);
            BigDecimal gross = toMoney(row == null ? null : row.get("grossAmount"));
            BigDecimal refund = toMoney(row == null ? null : row.get("refundAmount"));
            BigDecimal net = toMoney(row == null ? null : row.get("netAmount"));
            long cnt = toLong(row == null ? null : row.get("cnt"));

            totalGross = totalGross.add(gross);
            totalRefund = totalRefund.add(refund);
            totalNet = totalNet.add(net);
            totalCount += cnt;

            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("key", meta.key);
            item.put("label", meta.label);
            item.put("amount", formatMoney(net));
            item.put("count", cnt);
            item.put("unit", meta.unit);
            categories.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("totalAmount", formatMoney(totalNet));
        result.put("grossAmount", formatMoney(totalGross));
        result.put("refundAmount", formatMoney(totalRefund));
        result.put("totalCount", totalCount);
        result.put("categories", categories);
        return result;
    }

    @Override
    public Map<String, Object> transactions(SysUserEntity user, Long storeAddrId, String sdate, String edate,
                                            String bizType, Integer page, Integer limit) {
        List<Long> storeScope = resolveStoreAddrScope(user, storeAddrId);
        String[] range = normalizeDateRange(sdate, edate);
        String normalizedBizType = normalizeBizType(bizType);

        int currentPage = (page == null || page < 1) ? DEFAULT_PAGE : page;
        int pageSize = (limit == null || limit < 1) ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        long offsetLong = ((long) currentPage - 1) * pageSize;

        Map<String, Object> query = new HashMap<String, Object>();
        query.put("storeAddrIds", storeScope);
        query.put("sdate", range[0]);
        query.put("edate", range[1]);

        BigDecimal totalAmount;
        long totalCount;
        if (BIZ_ALL.equals(normalizedBizType)) {
            List<Map<String, Object>> overviewRows = sysManagerStatsDao.queryOverviewStats(query);
            BigDecimal sumNet = BigDecimal.ZERO;
            long sumCnt = 0L;
            if (overviewRows != null) {
                for (Map<String, Object> row : overviewRows) {
                    if (row != null) {
                        sumNet = sumNet.add(toMoney(row.get("netAmount")));
                        sumCnt += toLong(row.get("cnt"));
                    }
                }
            }
            totalAmount = sumNet;
            totalCount = sumCnt;
        } else {
            Map<String, Object> summary = querySingleCategorySummary(normalizedBizType, query);
            totalAmount = toMoney(summary == null ? null : summary.get("totalAmount"));
            totalCount = toLong(summary == null ? null : summary.get("totalCount"));
        }

        List<Map<String, Object>> rawList;
        if (totalCount == 0L || offsetLong >= totalCount) {
            rawList = Collections.emptyList();
        } else {
            query.put("offset", (int) offsetLong);
            query.put("limit", pageSize);
            rawList = queryTransactionsByBizType(normalizedBizType, query);
        }

        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>(rawList.size());
        for (Map<String, Object> row : rawList) {
            list.add(formatTransactionRow(row));
        }

        int totalPage = totalCount == 0L ? 0 : (int) ((totalCount + pageSize - 1L) / pageSize);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("totalAmount", formatMoney(totalAmount));
        result.put("totalCount", totalCount);
        result.put("list", list);
        result.put("page", currentPage);
        result.put("limit", pageSize);
        result.put("totalPage", totalPage);
        return result;
    }

    private Map<String, Object> querySingleCategorySummary(String bizType, Map<String, Object> query) {
        if (BIZ_SELF_CARD.equals(bizType)) {
            return sysManagerStatsDao.querySelfCardSummary(query);
        } else if (BIZ_AUTO_RENEW.equals(bizType)) {
            return sysManagerStatsDao.queryAutoRenewSummary(query);
        } else if (BIZ_MEITUAN.equals(bizType)) {
            return sysManagerStatsDao.queryMeituanSummary(query);
        } else if (BIZ_DOUYIN.equals(bizType)) {
            return sysManagerStatsDao.queryDouyinSummary(query);
        } else if (BIZ_PT.equals(bizType)) {
            return sysManagerStatsDao.queryPtSummary(query);
        } else if (BIZ_VIP_CARD.equals(bizType)) {
            return sysManagerStatsDao.queryVipCardSummary(query);
        } else if (BIZ_VIP_TRANSFER.equals(bizType)) {
            return sysManagerStatsDao.queryVipTransferSummary(query);
        } else if (BIZ_PAUSE_FEE.equals(bizType)) {
            return sysManagerStatsDao.queryPauseFeeSummary(query);
        } else if (BIZ_COUPON_PACK.equals(bizType)) {
            return sysManagerStatsDao.queryCouponPackSummary(query);
        } else if (BIZ_OTHER_INCOME.equals(bizType)) {
            return sysManagerStatsDao.queryOtherIncomeSummary(query);
        } else if (BIZ_OTHER_REFUND.equals(bizType)) {
            return sysManagerStatsDao.queryOtherRefundSummary(query);
        }
        throw new RRException("不支持的业务类型");
    }

    private List<Map<String, Object>> queryTransactionsByBizType(String bizType, Map<String, Object> query) {
        List<Map<String, Object>> rows;
        if (BIZ_ALL.equals(bizType)) {
            rows = sysManagerStatsDao.queryAllTransactions(query);
        } else if (BIZ_SELF_CARD.equals(bizType)) {
            rows = sysManagerStatsDao.querySelfCardTransactions(query);
        } else if (BIZ_AUTO_RENEW.equals(bizType)) {
            rows = sysManagerStatsDao.queryAutoRenewTransactions(query);
        } else if (BIZ_MEITUAN.equals(bizType)) {
            rows = sysManagerStatsDao.queryMeituanTransactions(query);
        } else if (BIZ_DOUYIN.equals(bizType)) {
            rows = sysManagerStatsDao.queryDouyinTransactions(query);
        } else if (BIZ_PT.equals(bizType)) {
            rows = sysManagerStatsDao.queryPtTransactions(query);
        } else if (BIZ_VIP_CARD.equals(bizType)) {
            rows = sysManagerStatsDao.queryVipCardTransactions(query);
        } else if (BIZ_VIP_TRANSFER.equals(bizType)) {
            rows = sysManagerStatsDao.queryVipTransferTransactions(query);
        } else if (BIZ_PAUSE_FEE.equals(bizType)) {
            rows = sysManagerStatsDao.queryPauseFeeTransactions(query);
        } else if (BIZ_COUPON_PACK.equals(bizType)) {
            rows = sysManagerStatsDao.queryCouponPackTransactions(query);
        } else if (BIZ_OTHER_INCOME.equals(bizType)) {
            rows = sysManagerStatsDao.queryOtherIncomeTransactions(query);
        } else if (BIZ_OTHER_REFUND.equals(bizType)) {
            rows = sysManagerStatsDao.queryOtherRefundTransactions(query);
        } else {
            throw new RRException("不支持的业务类型");
        }
        return rows == null ? Collections.<Map<String, Object>>emptyList() : rows;
    }

    @Override
    public Map<String, Object> memberSummary(SysUserEntity user, Long storeAddrId) {
        List<Long> storeScope = resolveStoreAddrScope(user, storeAddrId);
        boolean isSuper = StoreScopeHelper.isSuperAdmin(user);
        Subject subject = null;
        try {
            subject = ShiroUtils.getSubject();
        } catch (Exception ignored) {
            // 单元测试或非 Shiro 上下文兜底
        }

        boolean canStudentCertList = isSuper || hasPerm(subject, "sys:studentCertification:list");
        boolean canStudentCertInfo = isSuper || hasPerm(subject, "sys:studentCertification:info");
        boolean canStudentCertReview = isSuper || hasPerm(subject, "sys:studentCertification:review");
        boolean canStudentCertManage = isSuper || hasPerm(subject, "sys:studentCertification:manage");
        boolean canVipTransferList = isSuper || hasPerm(subject, "sys:vipTransfer:list");
        boolean canVipTransferAudit = isSuper || hasPerm(subject, "sys:vipTransfer:audit");
        boolean canCoachCommentList = isSuper || hasPerm(subject, "sys:coachComment:list");
        boolean canCoachCommentReply = isSuper || hasPerm(subject, "sys:coachComment:reply");
        boolean canCoachCommentDelete = isSuper || hasPerm(subject, "sys:coachComment:delete");

        Map<String, Object> query = new HashMap<String, Object>();
        query.put("storeAddrIds", storeScope);
        query.put("todayStart", LocalDate.now().format(DATE_FMT) + " 00:00:00");

        long todayScanCount = sysManagerStatsDao.countTodayOpenDoorRecords(query);
        long pendingStudentCertCount = canStudentCertList ? sysManagerStatsDao.countPendingStudentCerts() : 0L;
        long pendingVipTransferCount = canVipTransferList ? sysManagerStatsDao.countPendingVipTransfers(query) : 0L;
        long unrepliedCoachCommentCount = canCoachCommentList ? sysManagerStatsDao.countUnrepliedCoachComments(query) : 0L;

        Map<String, Object> perms = new LinkedHashMap<String, Object>();
        perms.put("studentCertList", canStudentCertList);
        perms.put("studentCertInfo", canStudentCertInfo);
        perms.put("studentCertReview", canStudentCertReview);
        perms.put("studentCertManage", canStudentCertManage);
        perms.put("vipTransferList", canVipTransferList);
        perms.put("vipTransferAudit", canVipTransferAudit);
        perms.put("coachCommentList", canCoachCommentList);
        perms.put("coachCommentReply", canCoachCommentReply);
        perms.put("coachCommentDelete", canCoachCommentDelete);

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("todayScanCount", todayScanCount);
        result.put("pendingStudentCertCount", pendingStudentCertCount);
        result.put("pendingVipTransferCount", pendingVipTransferCount);
        result.put("unrepliedCoachCommentCount", unrepliedCoachCommentCount);
        result.put("perms", perms);
        return result;
    }

    private boolean hasPerm(Subject subject, String perm) {
        if (subject == null || StringUtils.isBlank(perm)) {
            return false;
        }
        try {
            return subject.isPermitted(perm);
        } catch (Exception e) {
            return false;
        }
    }

    private Map<String, Object> formatTransactionRow(Map<String, Object> row) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("id", text(row.get("id")));
        item.put("bizType", text(row.get("bizType")));
        item.put("bizLabel", text(row.get("bizLabel")));
        item.put("storeAddrId", toNullableLong(row.get("storeAddrId")));
        item.put("storeName", text(row.get("storeName")));
        item.put("itemName", text(row.get("itemName")));
        item.put("amount", formatMoney(toMoney(row.get("amount"))));
        item.put("isRefund", toBoolean(row.get("isRefund")));
        item.put("memberName", text(row.get("memberName")));
        item.put("phone", text(row.get("phone")));
        item.put("extra", text(row.get("extra")));
        item.put("tradeTime", text(row.get("tradeTime")));
        item.put("orderNo", text(row.get("orderNo")));
        return item;
    }

    /**
     * 解析当前管理员生效的门店地址ID过滤集合。
     * 返回 null 表示超管查询全部门店；返回非空集合表示限定查询集合内的门店。
     */
    private List<Long> resolveStoreAddrScope(SysUserEntity user, Long requestStoreAddrId) {
        if (user == null || user.getUserId() == null) {
            throw new RRException("未登录", 401);
        }
        if (requestStoreAddrId != null && requestStoreAddrId <= 0L) {
            throw new RRException("门店参数不合法");
        }

        boolean isSuperAdmin = Long.valueOf(Constant.SUPER_ADMIN).equals(user.getUserId());
        if (isSuperAdmin) {
            return requestStoreAddrId == null ? null : Collections.singletonList(requestStoreAddrId);
        }

        Set<Long> allowed = parseStoreAddrIds(user.getStoreAddrIds());
        if (allowed.isEmpty()) {
            throw new RRException("请先配置管理员门店权限");
        }
        if (requestStoreAddrId != null) {
            if (!allowed.contains(requestStoreAddrId)) {
                throw new RRException("无权操作该门店数据", 403);
            }
            return Collections.singletonList(requestStoreAddrId);
        }
        return new ArrayList<Long>(allowed);
    }

    private Set<Long> parseStoreAddrIds(String raw) {
        Set<Long> ids = new LinkedHashSet<Long>();
        if (StringUtils.isBlank(raw)) {
            return ids;
        }
        for (String token : raw.split(",")) {
            String trimmed = token == null ? "" : token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                long id = Long.parseLong(trimmed);
                if (id > 0L) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignore) {
                // 忽略脏字符，确保最终仅保留合法正整数门店ID
            }
        }
        return ids;
    }

    private String[] normalizeDateRange(String sdate, String edate) {
        LocalDate today = LocalDate.now();
        String startText = StringUtils.trimToNull(sdate);
        String endText = StringUtils.trimToNull(edate);

        LocalDateTime startDt;
        LocalDateTime endDt;
        if (startText == null && endText == null) {
            startDt = today.atStartOfDay();
            endDt = today.atTime(23, 59, 59);
        } else if (startText == null || endText == null) {
            throw new RRException("请提供完整的起止时间");
        } else {
            startDt = parseDateTime(startText, false);
            endDt = parseDateTime(endText, true);
        }
        if (startDt.isAfter(endDt)) {
            throw new RRException("开始时间不能晚于结束时间");
        }
        return new String[] { startDt.format(DATETIME_FMT), endDt.format(DATETIME_FMT) };
    }

    private LocalDateTime parseDateTime(String value, boolean endOfDay) {
        try {
            if (value.length() == 10) {
                LocalDate date = LocalDate.parse(value, DATE_FMT);
                return endOfDay ? date.atTime(23, 59, 59) : date.atStartOfDay();
            }
            return LocalDateTime.parse(value, DATETIME_FMT);
        } catch (DateTimeParseException e) {
            throw new RRException("时间格式不合法，应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private String normalizeBizType(String bizType) {
        String trimmed = StringUtils.trimToNull(bizType);
        if (trimmed == null || BIZ_ALL.equalsIgnoreCase(trimmed)) {
            return BIZ_ALL;
        }
        for (CategoryMeta meta : CATEGORIES) {
            if (meta.key.equals(trimmed)) {
                return meta.key;
            }
        }
        throw new RRException("不支持的业务类型: " + trimmed);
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

    private Long toNullableLong(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        try {
            return Long.valueOf(val.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean toBoolean(Object val) {
        if (val == null) {
            return false;
        }
        if (val instanceof Boolean) {
            return (Boolean) val;
        }
        if (val instanceof Number) {
            return ((Number) val).intValue() != 0;
        }
        String text = val.toString().trim();
        return "1".equals(text) || "true".equalsIgnoreCase(text);
    }

    private String text(Object val) {
        return val == null ? "" : val.toString();
    }

    private static final class CategoryMeta {
        private final String key;
        private final String label;
        private final String unit;

        private CategoryMeta(String key, String label, String unit) {
            this.key = key;
            this.label = label;
            this.unit = unit;
        }
    }
}
