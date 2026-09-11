package com.dlc.modules.api.service;

import com.dlc.modules.api.entity.Coupon;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface LegacyCouponScopeService {
    Coupon validate(Long couponId, Long userId, Long productId, int bizType, Long storeId, BigDecimal amount);
    List<Map<String,Object>> usableForPrivate(Long userId, Long productId, Long storeId, BigDecimal amount);
    void validateScope(String cardIds, String privateIds);
    void occupy(Long couponId, Long userId, String orderNo);
    void release(String orderNo);
    void use(String orderNo);
}
