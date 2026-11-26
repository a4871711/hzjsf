package com.dlc.modules.api.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.service.CardOrderCancelService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/** 会员卡待支付订单主动取消入口。 */
@RestController
@RequestMapping("/api/cardOrder")
public class CardOrderCancelController extends BaseController {
    @Autowired private CardOrderCancelService cardOrderCancelService;

    @RequestMapping("/cancelUnpaid")
    public R cancelUnpaid(String orderNo, HttpServletRequest request) {
        if (cardOrderCancelService.cancelUnpaid(getUserId(request), orderNo)) return R.reOk();
        return R.reError("订单已支付或状态已变化，请刷新订单");
    }

    @RequestMapping("/pendingCouponOrders")
    public R pendingCouponOrders(Long fitCardId, Long storeAddrId, HttpServletRequest request) {
        return R.reOk(cardOrderCancelService.pendingCouponOrders(getUserId(request), fitCardId, storeAddrId));
    }
}
