package com.dlc.modules.api.service;

/**
 * 私教包月课时提成最终结算。
 * 一个会员权益对应一个购买订单，权益全部用完或到期后才进行最终分配。
 */
public interface MonthlyCommissionSettlementService {

    /** 权益已用完或已过期时执行幂等结算；未结束时直接返回。 */
    void settleIfClosed(Long benefitId);

    /** 将符合条件的权益置为已过期，并在同一事务内完成包月提成结算。 */
    boolean expireAndSettle(Long benefitId);
}
