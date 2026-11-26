package com.dlc.modules.api.dao;

import com.dlc.common.utils.Query;
import com.dlc.modules.api.entity.CardOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Mapper
@Repository
public interface CardOrderMapper {
    int deleteByPrimaryKey(Long cardOrderId);

    int insert(CardOrder record);

    int insertSelective(CardOrder record);

    CardOrder selectByPrimaryKey(Long cardOrderId);

    int updateByPrimaryKeySelective(CardOrder record);

    int updateByPrimaryKey(CardOrder record);

    /**
     * 查询个人卡信息
     * @param userId
     * @return
     */
    Map<String, Object> queryCardDetailByUserId(Long userId);

    CardOrder selectByOrderNo(String orderNo);

    /** 查询当前会员、卡和门店仍占用优惠券的待支付订单。 */
    List<CardOrder> selectPendingCouponOrders(@Param("userId") Long userId,
                                               @Param("cardId") Long cardId,
                                               @Param("storeAddressId") Long storeAddressId);

    /**
     * 支付回调中锁定待处理订单，与超时取消串行，避免优惠券释放后订单又支付成功。
     */
    CardOrder selectByOrderNoForUpdate(String orderNo);

    Map<String,Object> selectCardOrderByUSerId(Long userId);

    List<CardOrder> selectAllCardOrderByStatus(@Param("autoPayType") Integer autoPayType);

    /** 微信代扣请求发出前标记订单，使其不被普通30分钟任务取消。 */
    int markAutoPayProcessing(@Param("orderNo") String orderNo, @Param("autoPayType") Integer autoPayType);

    Long queryStoreIdByAddress(Long storeAddrId);

    CardOrder selectPapCardOrder(Long userId);

    int updateOrderStatus(@Param("orderNo") String orderNo, @Param("status") int status);

    /** 超时取消只允许从待付款0改为已取消5，避免与支付回调并发互相覆盖。 */
    int cancelPendingOrder(@Param("cardOrderId") Long cardOrderId);

	List<Map<String, Object>> queryList(Query query);

	int queryTotal(Query query);

}
