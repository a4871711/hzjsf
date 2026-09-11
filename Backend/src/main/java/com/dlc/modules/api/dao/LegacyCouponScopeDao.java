package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.Coupon;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/** 旧券商品范围快照和订单占用，范围校验与选券共用。 */
public interface LegacyCouponScopeDao {
    Coupon find(@Param("id") Long id);
    List<Coupon> available(@Param("userId") Long userId);
    int countProduct(@Param("id") Long id, @Param("bizType") int bizType);
    int occupy(@Param("id") Long id, @Param("userId") Long userId, @Param("orderNo") String orderNo);
    int release(@Param("orderNo") String orderNo);
    int use(@Param("orderNo") String orderNo);
}
