package com.dlc.modules.sys.dao;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

public interface SysCouponPurchaseDao {
    List<Map<String, Object>> orders(Map<String, Object> params);
    List<Map<String, Object>> orderItems(@Param("ids") List<Long> ids);
    int orderCount(Map<String, Object> params);
    List<Map<String, Object>> changes(Map<String, Object> params);
    int changeCount(Map<String, Object> params);
    List<Map<String, Object>> stores(@Param("scope") String scope);
    Map<String, Object> store(@Param("id") Long id, @Param("scope") String scope);
    Map<String, Object> lockOrder(@Param("id") Long id, @Param("scope") String scope);
    int changeStore(@Param("id") Long id, @Param("storeAddrId") Long storeAddrId);
    int changeIncomeStore(@Param("orderNo") String orderNo, @Param("memberId") Long memberId, @Param("storeId") Long storeId);
    int saveChange(Map<String, Object> change);
}
