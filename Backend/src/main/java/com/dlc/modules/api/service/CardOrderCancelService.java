package com.dlc.modules.api.service;

/** 会员主动取消未支付会员卡订单。 */
public interface CardOrderCancelService {
    boolean cancelUnpaid(Long userId, String orderNo);

    /** 只重试会员已请求取消的订单；与主动取消使用同一订单锁。 */
    boolean retryCancellation(Long userId, String orderNo);

    /** 同一张旧券、同一商品和金额重试下单时沿用原单，兼容未升级的小程序。 */
    java.util.Map<String, Object> reusePendingCouponOrder(com.dlc.modules.api.entity.CardOrder requested);

    java.util.List<java.util.Map<String, Object>> pendingCouponOrders(Long userId, Long cardId, Long storeAddressId);

    java.util.Map<String, Object> preparePayment(Long userId, String openId, String orderNo,
                                                 javax.servlet.http.HttpServletRequest request) throws Exception;
}
