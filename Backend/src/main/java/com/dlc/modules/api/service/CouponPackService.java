package com.dlc.modules.api.service;

import com.dlc.modules.api.entity.CouponPackOrder;
import com.dlc.modules.api.entity.CouponPack;
import com.dlc.modules.api.vo.UserInfoVo;
import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface CouponPackService {
    List<CouponPack> list();
    CouponPackOrder create(UserInfoVo user, Long packId);
    CouponPackOrder create(UserInfoVo user, Long packId, Long purchaseStoreAddrId);
    List<Map<String, Object>> purchaseStores();
    Map<String, Object> preparePayment(UserInfoVo user, String orderNo, HttpServletRequest request);
    Map<String, Object> confirmPayment(Long memberId, String orderNo);
    List<CouponPackOrder> myOrders(Long memberId);
    int settle(String orderNo, BigDecimal amount, String transactionId);
}
