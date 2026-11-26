package com.dlc.modules.api.schedule;

import com.dlc.modules.api.service.OrderTaskService;
import com.dlc.modules.api.service.CardOrderCancelService;
import com.dlc.modules.api.dao.CardOrderMapper;
import com.dlc.modules.api.entity.CardOrder;
import com.dlc.common.utils.ConfigConstant;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 更新订单状态定时任务
 */
public class UpdateOrderStatusTask {

    private Logger log =  LoggerFactory.getLogger(getClass());
    @Autowired
    private OrderTaskService orderTaskService;
    @Autowired private CardOrderMapper cardOrderMapper;
    @Autowired private CardOrderCancelService cardOrderCancelService;

    /** 微信 V2 关单至少间隔五分钟；每分钟只重试已请求取消的会员卡订单。 */
    public void retryCardCancellations() {
        long cutoff = Instant.now().minusSeconds(5 * 60).toEpochMilli();
        for (CardOrder order : cardOrderMapper.selectAllCardOrderByStatus(ConfigConstant.WXAUTOPAY)) {
            if (order.getCreatedDate() == null || order.getCreatedDate().getTime() > cutoff) continue;
            try {
                cardOrderCancelService.retryCancellation(order.getUserId(), order.getOrderNo());
            } catch (RuntimeException e) {
                log.warn("会员卡取消重试未完成,orderNo={}", order.getOrderNo(), e);
            }
        }
    }


    public void updateOrderStatus(){
        log.info("定时任务更新订单状态start...");
        //健身卡订单
        try {
            orderTaskService.selectAllCardOrderByStatus();
        } catch (Exception e) {
            e.printStackTrace();
        }
        //私教购买单(第16步,pt_private_order):待支付超30分钟置3已取消+释放占用优惠券;
        //独立 try/catch + 独立 service 方法(独立事务),不影响上面既有卡/商城/私教课/团课分支。
        //改本类或 OrderTaskServiceImpl 须重启 Tomcat 生效。
        try {
            orderTaskService.cancelTimeoutPrivateOrders();
        } catch (Exception e) {
            log.error("私教订单超时取消分支异常", e);
        }
        log.info("定时任务更新订单状态end...");
    }
}
