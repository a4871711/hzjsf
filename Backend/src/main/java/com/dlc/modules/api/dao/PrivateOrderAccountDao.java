package com.dlc.modules.api.dao;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

/** 订单课时共享关系；共享不改变订单持有人，也不增加课时。 */
public interface PrivateOrderAccountDao {
    int canUse(@Param("orderId") Long orderId, @Param("memberId") Long memberId);
    List<Map<String, Object>> list(@Param("orderId") Long orderId);
    List<Long> findRegistered(@Param("account") String account);
    int add(@Param("orderId") Long orderId, @Param("memberId") Long memberId, @Param("operatorId") Long operatorId);
    int delete(@Param("orderId") Long orderId, @Param("memberId") Long memberId);
}
