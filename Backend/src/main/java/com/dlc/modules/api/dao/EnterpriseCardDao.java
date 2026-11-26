package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.EnterpriseCardOrder;
import com.dlc.modules.api.entity.EnterpriseCardOrderEdit;
import com.dlc.modules.api.entity.Device;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

public interface EnterpriseCardDao {
    Map<String,Object> member(@Param("id") Long id);
    List<Map<String,Object>> membersByPhone(@Param("phone") String phone);
    Long lockMember(@Param("id") Long id);
    List<Map<String,Object>> stores();
    List<Map<String,Object>> products();
    EnterpriseCardOrder byRequest(@Param("requestNo") String requestNo);
    int insertOrder(EnterpriseCardOrder order);
    int insertCards(@Param("order") EnterpriseCardOrder order, @Param("numbers") List<String> numbers);
    List<Map<String,Object>> orders(Map<String,Object> params);
    int orderCount(Map<String,Object> params);
    Map<String,Object> orderInfo(Map<String,Object> params);
    EnterpriseCardOrder order(@Param("id") Long id, @Param("lock") boolean lock);
    List<Map<String,Object>> orderCards(@Param("orderId") Long orderId);
    List<Map<String,Object>> lockOrderCards(@Param("orderId") Long orderId);
    int updateOrder(EnterpriseCardOrderEdit form);
    int movePendingCards(@Param("orderId") Long orderId, @Param("ownerId") Long ownerId);
    Long cardOrderId(@Param("cardId") Long cardId);
    List<Map<String,Object>> cards(Map<String,Object> params);
    int cardCount(Map<String,Object> params);
    Map<String,Object> summary(@Param("userId") Long userId);
    Map<String,Object> card(@Param("id") Long id, @Param("lock") boolean lock);
    List<Device> activeDevices(@Param("userId") Long userId, @Param("today") String today, @Param("lock") boolean lock);
    int paused(@Param("userId") Long userId);
    int extendDevice(@Param("id") Long id, @Param("userId") Long userId, @Param("days") int days, @Param("oldEnd") java.util.Date oldEnd);
    int insertDevice(Device device);
    int activateMember(@Param("id") Long id);
    int finishCard(Map<String,Object> params);
}
