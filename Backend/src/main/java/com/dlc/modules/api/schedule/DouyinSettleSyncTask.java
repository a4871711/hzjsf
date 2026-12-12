package com.dlc.modules.api.schedule;

import com.dlc.common.utils.DouyinOpenService;
import com.dlc.modules.api.dao.CouponMapper;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 定时从抖音分账明细接口（query_record_by_cert）回填核销券的「预计收入」（fund_amount.goods，
 * 即扣除平台软件服务费、达人佣金等后的商家货款）。
 *
 * 抖音官方规定核销后约 1 小时才生成分账单：
 * - 核销当下先按 prepare.pay_amount（顾客实付）暂记，保证报表立即可见；
 * - 本任务每 10 分钟扫描核销满 45 分钟且 7 天内未同步的抖音券，批量（每批最多 50 张）拉取预计收入覆盖 verify_amount。
 */
public class DouyinSettleSyncTask {

    private static final Logger log = LoggerFactory.getLogger(DouyinSettleSyncTask.class);

    static final int MIN_AGE_MINUTES = 45;
    static final int MAX_AGE_DAYS = 7;
    static final int BATCH_SIZE = 50;
    static final int MAX_BATCHES_PER_RUN = 10;

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private DouyinOpenService douyinOpenService;

    public void syncExpectedIncome() {
        Long afterCouponId = null;
        int totalSynced = 0;
        boolean apiError = false;

        try {
            for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
                List<Map<String, Object>> pending = couponMapper.selectPendingDouyinSettleSync(
                        MIN_AGE_MINUTES, MAX_AGE_DAYS, afterCouponId, BATCH_SIZE);
                if (pending == null || pending.isEmpty()) {
                    break;
                }

                Map<String, List<Long>> certToCouponIds = new LinkedHashMap<String, List<Long>>();
                for (Map<String, Object> row : pending) {
                    Long couponId = toLong(row.get("couponId"));
                    if (couponId != null && (afterCouponId == null || couponId.longValue() > afterCouponId.longValue())) {
                        afterCouponId = couponId;
                    }
                    String certId = row.get("verifyCertId") == null ? null : String.valueOf(row.get("verifyCertId")).trim();
                    if (couponId == null || StringUtils.isBlank(certId)) {
                        continue;
                    }
                    List<Long> ids = certToCouponIds.get(certId);
                    if (ids == null) {
                        ids = new ArrayList<Long>();
                        certToCouponIds.put(certId, ids);
                    }
                    ids.add(couponId);
                }

                if (certToCouponIds.isEmpty()) {
                    if (pending.size() < BATCH_SIZE) {
                        break;
                    }
                    continue;
                }

                Map<String, BigDecimal> goodsByCert;
                try {
                    goodsByCert = douyinOpenService.queryLedgerGoodsByCertIds(certToCouponIds.keySet());
                } catch (Exception e) {
                    apiError = true;
                    log.warn("抖音分账预计收入查询失败（请确认抖音开放平台已开通团购对账 life.capacity.billing 权限并完成商家授权）: {}",
                            e.getMessage());
                    break;
                }

                if (goodsByCert != null && !goodsByCert.isEmpty()) {
                    for (Map.Entry<String, BigDecimal> entry : goodsByCert.entrySet()) {
                        BigDecimal expectedIncome = entry.getValue();
                        List<Long> couponIds = certToCouponIds.get(entry.getKey());
                        if (expectedIncome == null || couponIds == null) {
                            continue;
                        }
                        for (Long couponId : couponIds) {
                            int updated = couponMapper.updateDouyinSettleAmount(couponId, expectedIncome);
                            if (updated > 0) {
                                totalSynced++;
                            }
                        }
                    }
                }

                if (pending.size() < BATCH_SIZE) {
                    break;
                }
            }

            if (!apiError) {
                int expired = couponMapper.markExpiredDouyinSettleSync(MAX_AGE_DAYS);
                if (totalSynced > 0 || expired > 0) {
                    log.info("抖音预计收入同步完成: synced={}, expired={}", totalSynced, expired);
                }
            }
        } catch (Exception e) {
            log.error("抖音预计收入定时同步异常", e);
        }
    }

    private static Long toLong(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        try {
            return Long.valueOf(String.valueOf(val).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
