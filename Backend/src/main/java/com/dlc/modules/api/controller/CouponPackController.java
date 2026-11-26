package com.dlc.modules.api.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.CouponPackOrder;
import com.dlc.modules.api.service.CouponPackService;
import com.dlc.modules.api.vo.UserInfoVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import javax.servlet.http.HttpServletRequest;

/** 组合券包：业务校验、金额及发券全部由Service负责。 */
@RestController
@RequestMapping("/api/couponPack")
public class CouponPackController extends BaseController {
    @Autowired
    private CouponPackService couponPackService;

    @RequestMapping("/list")
    public R list() {
        return R.reOk(couponPackService.list());
    }

    @RequestMapping(value = "/create", method = RequestMethod.POST)
    public R create(Long packId, Long couponId, Long purchaseStoreAddrId, HttpServletRequest request) {
        UserInfoVo user = getUserVo(request);
        // 这里只提交本地订单，微信请求由/pay处理；网络失败后原订单可继续支付。
        CouponPackOrder order = couponPackService.create(user, packId == null ? couponId : packId, purchaseStoreAddrId);
        return R.reOk(order);
    }

    @RequestMapping("/purchaseStores")
    public R purchaseStores(HttpServletRequest request) {
        getUserVo(request);
        return R.reOk(couponPackService.purchaseStores());
    }

    @RequestMapping(value = "/pay", method = RequestMethod.POST)
    public R pay(String orderNo, HttpServletRequest request) {
        return R.reOk(couponPackService.preparePayment(getUserVo(request), orderNo, request));
    }

    @RequestMapping(value = "/confirmPayment", method = RequestMethod.POST)
    public R confirmPayment(String orderNo, HttpServletRequest request) {
        return R.reOk(couponPackService.confirmPayment(getUserVo(request).getUserId(), orderNo));
    }

    @RequestMapping("/myOrders")
    public R myOrders(HttpServletRequest request) {
        return R.reOk(couponPackService.myOrders(getUserVo(request).getUserId()));
    }
}
