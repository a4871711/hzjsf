package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.CouponPackOrder;
import com.dlc.modules.api.entity.CouponPackItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Map;

@Mapper
@Repository
public interface CouponPackOrderDao {
    int save(CouponPackOrder order);
    int saveItem(@Param("orderId") Long orderId, @Param("item") CouponPackItem item);
    List<CouponPackItem> items(@Param("ids") List<Long> ids);
    CouponPackOrder selectByOrderNo(@Param("orderNo") String orderNo);
    CouponPackOrder selectByOrderNoForUpdate(@Param("orderNo") String orderNo);
    CouponPackOrder selectPending(@Param("memberId") Long memberId, @Param("packId") Long packId,
                                  @Param("purchaseStoreAddrId") Long purchaseStoreAddrId);
    List<Map<String, Object>> purchaseStores();
    Long purchaseStoreId(@Param("storeAddrId") Long storeAddrId);
    List<CouponPackOrder> myOrders(@Param("memberId") Long memberId);
    int markPaid(@Param("id") Long id, @Param("transactionId") String transactionId);
    int grantSysCoupon(@Param("order") CouponPackOrder order, @Param("coupon") com.dlc.modules.api.entity.Coupon coupon, @Param("seq") int seq);
    int grantCoupon(@Param("order") CouponPackOrder order, @Param("seq") int seq);
}
