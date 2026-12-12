package com.dlc.modules.sys.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 私教购买记录后台 Service：列表/详情/退款登记，以及后台手工建单和关联数据删除。
 *
 * @author claude
 */
public interface SysPrivateOrderService {
    void addSharedAccount(Long orderId, String account, Long operatorId, String storeIds);

    void removeSharedAccount(Long orderId, Long memberId, String storeIds);


    List<Map<String, Object>> queryList(Map<String, Object> params);

    int queryTotal(Map<String, Object> params);

    /** 按列表筛选及门店权限统计订单、已支付订单、实付和退款金额。 */
    Map<String, Object> queryStats(Map<String, Object> params);

    /** 详情(订单+权益课时+券明细);查不到或不在 storeIds 门店范围返回 null(controller 按 404 处理) */
    Map<String, Object> queryDetail(Long id, String storeIds);

    /** 门店范围内判存。 */
    boolean existsInScope(Long id, String storeIds);

    /** 后台建单会员候选；仅返回当前管理员管辖门店的会员。 */
    List<Map<String, Object>> queryMemberOptions(String keyword, String storeIds);

    /** 后台建单商品候选；仅返回所选门店可购买的上架商品。 */
    List<Map<String, Object>> queryProductOptions(String keyword, Long storeId, String storeIds);

    /** 后台建单教练候选；仅返回可在所选门店服务该商品的正常教练。 */
    List<Map<String, Object>> queryCoachOptions(String keyword, Long productId, Long storeId,
                                                String storeIds);

    /**
     * 后台手工创建已结清订单，并同步创建权益、销量、入账、提成及附赠权益等本地业务数据。
     * 返回生成的订单号。
     */
    String createManual(Map<String, Object> params, Long operatorId, String storeIds);

    /** 保存或清空订单备注，保留销售归属、权益和账务数据。 */
    void updateRemark(Long orderId, String remark, Long operatorId, String storeIds);

    /** 修改订单结算金额（可大于或小于商品售卖金额），同步重算未结包月周期分摊金额。 */
    void updateSettlementAmount(Long orderId, BigDecimal settlementAmount, Long operatorId, String storeIds);

    /** 隐藏或恢复会员端订单展示，后台数据与权益保持不变。 */
    void setClientHidden(Long orderId, Integer clientHidden, Long operatorId, String storeIds);

    /**
     * 仅允许删除未消费、未结算的订单，确认订单号必须完全一致。
     * 第三方支付平台的真实资金不会因本操作自动退款。
     */
    void deleteCascade(Long orderId, String confirmOrderNo, Long operatorId, String storeIds);

    /**
     * 人工退款登记：只记录累计退款金额、时间、操作人、备注及退款流水。
     * 不调用第三方退款接口，不恢复课时，不回滚佣金、库存或其他业务数据。
     */
    void recordRefund(Long orderId, BigDecimal refundAmount, String remark,
                      Long operatorId, String storeIds);
}
