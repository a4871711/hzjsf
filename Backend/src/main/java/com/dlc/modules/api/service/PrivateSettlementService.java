package com.dlc.modules.api.service;

import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtProduct;
import java.math.BigDecimal;
import java.util.List;

/** 新私教结算入口；沿用服务层事务，任何账单与资金流水必须同时落库。 */
public interface PrivateSettlementService {
    void snapshot(PtPrivateOrderEntity order, PtProduct product);
    boolean completeLesson(PtPrivateAppointmentEntity appointment);
    void settleSales(PtPrivateOrderEntity order, BigDecimal receivedAmount, String paymentKey);
    void lockRefundScope(Long orderId);
    void closeForRefund(Long orderId);
    void settleDue(Long benefitId);
    List<Long> dueBenefitIds();
    void extendPausedCycles(List<Long> benefitIds, String endedAt);
    void adjustFinalCycle(List<Long> benefitIds, int offsetDays);
    void assertAdjustable(List<Long> benefitIds);
    /** 修改订单结算金额后，同步重算尚未结算的包月/多周期分摊金额。 */
    void syncOpenCycleAmounts(Long orderId);
}
