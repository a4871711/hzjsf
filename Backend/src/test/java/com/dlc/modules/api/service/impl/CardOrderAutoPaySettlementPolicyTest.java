package com.dlc.modules.api.service.impl;

import com.dlc.common.utils.ConfigConstant;
import com.dlc.modules.api.entity.CardOrder;
import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;

/**
 * 微信委托代扣订单结算边界。
 * 本测试不连接微信和数据库，专门防止状态放宽后误恢复普通取消订单。
 */
public class CardOrderAutoPaySettlementPolicyTest {

    @Test
    public void shouldSettlePendingAutoPayOrder() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_APPLIED,
                evaluate(order(0, 1, null, null), "199.00", "wx-1001"));
    }

    @Test
    public void shouldRecoverCanceledAutoPayOrder() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_APPLIED,
                evaluate(order(5, 1, null, null), "199.00", "wx-1002"));
    }

    @Test
    public void shouldRejectCanceledNormalOrder() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_REJECTED,
                evaluate(order(5, 0, null, null), "199.00", "wx-1003"));
    }

    @Test
    public void shouldRejectAmountMismatch() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_REJECTED,
                evaluate(order(0, 1, null, null), "99.00", "wx-1004"));
    }

    @Test
    public void shouldTreatSameCompletedPaymentAsIdempotent() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_IDEMPOTENT,
                evaluate(order(4, 1, ConfigConstant.WXAUTOPAY, "wx-1005"), "199.00", "wx-1005"));
    }

    @Test
    public void shouldRejectDifferentTransactionForCompletedOrder() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_REJECTED,
                evaluate(order(4, 1, ConfigConstant.WXAUTOPAY, "wx-1006"), "199.00", "wx-other"));
    }

    @Test
    public void shouldRejectMissingTransactionId() {
        assertEquals(CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_REJECTED,
                evaluate(order(0, 1, null, null), "199.00", ""));
    }

    private int evaluate(CardOrder cardOrder, String amount, String transactionId) {
        return CardOrderServiceImpl.evaluateAutoPaySettlement(
                cardOrder, new BigDecimal(amount), transactionId);
    }

    private CardOrder order(int status, int autoPay, Integer payType, String transactionNo) {
        CardOrder cardOrder = new CardOrder();
        cardOrder.setStatus(status);
        cardOrder.setAutoPay(autoPay);
        cardOrder.setPayType(payType);
        cardOrder.setTransactionNo(transactionNo);
        cardOrder.setRealPayment(new BigDecimal("199.00"));
        return cardOrder;
    }
}
