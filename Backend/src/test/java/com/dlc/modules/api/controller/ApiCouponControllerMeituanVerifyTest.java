package com.dlc.modules.api.controller;

import com.alibaba.fastjson.JSONObject;
import com.dlc.modules.sys.entity.SysCouponEntity;
import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;

/**
 * 美团团购验券金额提取（方案A：顾客真实支付口径）回归测试。
 */
public class ApiCouponControllerMeituanVerifyTest {

    private static SysCouponEntity buildMonthlyCoupon() {
        SysCouponEntity coupon = new SysCouponEntity();
        coupon.setSysCouponId(5550L);
        coupon.setCouponPrice(new BigDecimal("158.99"));
        coupon.setCouponTitle("通用新人月卡优惠券");
        return coupon;
    }

    @Test
    public void shenquanAndMerchantDiscountExcluded_returns134InsteadOf139() {
        JSONObject prepare = JSONObject.parseObject(
                "{\"dealGroupId\":655586413,\"dealMarketPrice\":999.0,\"dealPrice\":239.0,"
                        + "\"dealTitle\":\"【全平台新人优惠】30天健身月卡-24小时不限次数\"}");

        // 无论「美团神券活动 -5.00」返回 2(抵用券)、6(立减) 还是 15(美团立减)，均不加回，实收为 134.00
        int[] shenquanTypes = {2, 6, 12, 15, 8};
        for (int sqType : shenquanTypes) {
            JSONObject hexiaoOuterData = JSONObject.parseObject(
                    "{\"result\":[{\"dealGroupId\":655586413,\"dealMarketPrice\":999.0,\"dealPrice\":239.0,"
                            + "\"dealTitle\":\"【全平台新人优惠】30天健身月卡-24小时不限次数\","
                            + "\"paymentDetail\":["
                            + "{\"amountType\":17,\"amount\":\"100.00\",\"paymentDetailId\":\"1\"},"
                            + "{\"amountType\":" + sqType + ",\"amount\":\"5.00\",\"paymentDetailId\":\"2\"},"
                            + "{\"amountType\":10,\"amount\":\"134.00\",\"paymentDetailId\":\"3\"}"
                            + "]}]}");

            ApiCouponController.MeituanVerifyMeta meta = ApiCouponController.extractMeituanVerifyMeta(
                    prepare, ApiCouponController.extractFirstJsonObject(hexiaoOuterData), buildMonthlyCoupon());

            assertEquals("amountType=" + sqType, new BigDecimal("134.00"), meta.payAmount);
            assertEquals(new BigDecimal("999.00"), meta.originalAmount);
            assertEquals("【全平台新人优惠】30天健身月卡-24小时不限次数", meta.dealTitle);
        }
    }

    @Test
    public void multiVoucherWholeOrderPaymentDetail_dividesByVoucherCount() {
        JSONObject prepare = JSONObject.parseObject(
                "{\"dealGroupId\":655586413,\"dealMarketPrice\":999.0,\"dealPrice\":239.0}");
        JSONObject hexiao = JSONObject.parseObject(
                "{\"dealPrice\":239.0,\"paymentDetail\":["
                        + "{\"amountType\":10,\"amount\":\"268.00\"},"
                        + "{\"amountType\":17,\"amount\":\"200.00\"},"
                        + "{\"amountType\":2,\"amount\":\"10.00\"}"
                        + "]}");

        ApiCouponController.MeituanVerifyMeta meta = ApiCouponController.extractMeituanVerifyMeta(
                prepare, hexiao, buildMonthlyCoupon());

        assertEquals(new BigDecimal("134.00"), meta.payAmount);
    }

    @Test
    public void zeroRealPayOrder_returnsZero() {
        JSONObject hexiaoWithZeroRealPay = JSONObject.parseObject(
                "{\"dealPrice\":10.0,\"paymentDetail\":["
                        + "{\"amountType\":2,\"amount\":\"10.00\"},"
                        + "{\"amountType\":10,\"amount\":\"0.00\"}"
                        + "]}");
        ApiCouponController.MeituanVerifyMeta meta1 = ApiCouponController.extractMeituanVerifyMeta(
                new JSONObject(), hexiaoWithZeroRealPay, buildMonthlyCoupon());
        assertEquals(new BigDecimal("0.00"), meta1.payAmount);

        JSONObject hexiaoFullDiscountWithoutType10 = JSONObject.parseObject(
                "{\"dealPrice\":239.0,\"paymentDetail\":["
                        + "{\"amountType\":2,\"amount\":\"134.00\"},"
                        + "{\"amountType\":17,\"amount\":\"105.00\"}"
                        + "]}");
        ApiCouponController.MeituanVerifyMeta meta2 = ApiCouponController.extractMeituanVerifyMeta(
                new JSONObject(), hexiaoFullDiscountWithoutType10, buildMonthlyCoupon());
        assertEquals(new BigDecimal("0.00"), meta2.payAmount);
    }

    @Test
    public void discountOnlyWithoutRealPayItem_subtractsFromDealPrice() {
        JSONObject hexiao = JSONObject.parseObject(
                "{\"dealPrice\":239.0,\"paymentDetail\":["
                        + "{\"amountType\":17,\"amount\":\"100.00\"},"
                        + "{\"amountType\":2,\"amount\":\"5.00\"}"
                        + "]}");
        ApiCouponController.MeituanVerifyMeta meta = ApiCouponController.extractMeituanVerifyMeta(
                new JSONObject(), hexiao, buildMonthlyCoupon());
        assertEquals(new BigDecimal("134.00"), meta.payAmount);
    }

    @Test
    public void fallbackToDealPriceWhenNoPaymentDetail() {
        JSONObject hexiao = JSONObject.parseObject("{\"dealPrice\":1.0,\"dealTitle\":\"体验券\"}");
        ApiCouponController.MeituanVerifyMeta meta = ApiCouponController.extractMeituanVerifyMeta(
                new JSONObject(), hexiao, buildMonthlyCoupon());
        assertEquals(new BigDecimal("1.00"), meta.payAmount);
        assertEquals(new BigDecimal("1.00"), meta.originalAmount);
    }
}
