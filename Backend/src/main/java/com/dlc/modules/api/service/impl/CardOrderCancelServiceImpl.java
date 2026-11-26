package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.ConfigConstant;
import com.dlc.common.utils.RedisUtils;
import org.apache.commons.lang.StringUtils;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.dlc.modules.api.dao.CardOrderMapper;
import com.dlc.modules.api.dao.CouponMapper;
import com.dlc.modules.api.dao.MkMemberCouponApiDao;
import com.dlc.modules.api.entity.CardOrder;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.entity.MkMemberCouponEntity;
import com.dlc.modules.api.service.CardOrderCancelService;
import com.dlc.modules.api.service.LegacyCouponScopeService;
import com.dlc.modules.api.service.WxPayService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CardOrderCancelServiceImpl implements CardOrderCancelService {
    private static final Logger log = LoggerFactory.getLogger(CardOrderCancelServiceImpl.class);
    private static final String CANCEL_REQUEST_KEY = "card_order_cancel_requested:";
    private static final long CANCEL_REQUEST_TTL_SECONDS = 24 * 60 * 60;
    @Autowired private RedisUtils redisUtils;
    @Autowired private CardOrderMapper cardOrderMapper;
    @Autowired private CouponMapper couponMapper;
    @Autowired private MkMemberCouponApiDao memberCouponDao;
    @Autowired private LegacyCouponScopeService legacyCouponScopeService;
    // 支付服务经订单服务依赖本服务，延迟解析以避免注入尚未完成事务代理的对象。
    @Autowired @Lazy private WxPayService wxPayService;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Map<String, Object> preparePayment(Long userId, String openId, String orderNo,
                                              HttpServletRequest request) throws Exception {
        if (userId == null || orderNo == null || orderNo.trim().isEmpty()) {
            throw new RRException("缺少订单号");
        }
        CardOrder order = cardOrderMapper.selectByOrderNoForUpdate(orderNo.trim());
        if (order == null || !userId.equals(order.getUserId())) {
            throw new RRException("订单不存在");
        }
        if (!Integer.valueOf(0).equals(order.getStatus()) || order.getRealPayment() == null
                || order.getRealPayment().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RRException("订单已结束或支付金额无效，请刷新订单");
        }
        // 预支付与取消共用订单行锁；金额只取订单快照，客户端改价不会影响微信下单。
        Map<String, Object> product = new HashMap<>();
        product.put("orderNo", order.getOrderNo());
        product.put("body", "矢历运动");
        product.put("totalFee", order.getRealPayment().toPlainString());
        product.put("openId", openId);
        Map<String, Object> payment = wxPayService.doPay(product, request);
        // 用户继续支付时撤销取消意图；与取消任务共用行锁，避免后台随后关闭正在支付的单。
        clearCancelRequest(order.getOrderNo());
        return payment;
    }

    @Override
    public List<Map<String, Object>> pendingCouponOrders(Long userId, Long cardId, Long storeAddressId) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (userId == null) return result;
        for (CardOrder order : cardOrderMapper.selectPendingCouponOrders(userId, cardId, storeAddressId)) {
            if (order.getPaySum() == null || order.getRealPayment() == null) continue;
            BigDecimal discount = order.getPaySum().subtract(order.getRealPayment());
            if (discount.compareTo(BigDecimal.ZERO) <= 0) continue;
            Map<String, Object> row = new HashMap<>();
            row.put("pendingOrderNo", order.getOrderNo());
            row.put("pendingPaySum", order.getRealPayment());
            row.put("fitCardId", order.getCardId());
            row.put("storeAddrId", order.getStoreAddressId());
            row.put("couponPrice", discount);
            row.put("couponStatus", 0);
            if (order.getCouponId() != null) {
                Coupon coupon = couponMapper.selectByCouponId(order.getCouponId());
                if (coupon == null || !userId.equals(coupon.getUserId())
                        || (!Integer.valueOf(0).equals(coupon.getCouponStatus())
                            && !Integer.valueOf(3).equals(coupon.getCouponStatus()))
                        || !order.getOrderNo().equals(coupon.getReservedOrderNo())) continue;
                row.put("couponId", coupon.getCouponId());
                row.put("couponSource", "legacy");
                row.put("couponKey", "legacy:" + coupon.getCouponId());
                row.put("couponTitle", coupon.getCouponTitle());
                row.put("couponType", coupon.getCouponType());
                row.put("limitPrice", coupon.getLimitPrice());
                row.put("validityTime", coupon.getValidityTime() == null ? ""
                        : new SimpleDateFormat("yyyy-MM-dd").format(coupon.getValidityTime()));
                row.put("displayKind", "amount");
            } else if (order.getMemberCouponId() != null) {
                MkMemberCouponEntity coupon = memberCouponDao.selectByIdWithCoupon(
                        order.getMemberCouponId(), userId);
                if (coupon == null || !Integer.valueOf(3).equals(coupon.getUseStatus())
                        || !Integer.valueOf(2).equals(coupon.getUsedOrderType())
                        || !order.getCardOrderId().equals(coupon.getUsedOrderId())) continue;
                row.put("memberCouponId", coupon.getId());
                row.put("couponSource", "marketing");
                row.put("couponKey", "marketing:" + coupon.getId());
                row.put("couponTitle", coupon.getCouponName());
                row.put("couponType", coupon.getCouponType());
                row.put("discountRate", coupon.getDiscountRate());
                row.put("limitPrice", coupon.getUseThresholdAmount());
                row.put("validityTime", coupon.getExpireTime());
                row.put("displayKind", Integer.valueOf(2).equals(coupon.getCouponType()) ? "discount" : "amount");
            } else {
                continue;
            }
            result.add(row);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reusePendingCouponOrder(CardOrder requested) {
        if (requested.getCouponId() == null) return null;
        Coupon coupon = couponMapper.selectByCouponId(requested.getCouponId());
        if (coupon == null || !Objects.equals(requested.getUserId(), coupon.getUserId())
                || StringUtils.isBlank(coupon.getReservedOrderNo())) return null;
        CardOrder existing = cardOrderMapper.selectByOrderNoForUpdate(coupon.getReservedOrderNo());
        if (existing == null || !Objects.equals(requested.getUserId(), existing.getUserId())
                || !Objects.equals(requested.getCouponId(), existing.getCouponId())) {
            throw new RRException("优惠券关联订单异常，请联系客服");
        }
        if (!Integer.valueOf(0).equals(existing.getStatus())) {
            throw new RRException("优惠券关联订单已结束，请重新选择优惠券");
        }
        if (Integer.valueOf(ConfigConstant.WXAUTOPAY).equals(existing.getPayType())) {
            throw new RRException("微信扣款处理中，请稍后查看订单结果");
        }
        if (!Objects.equals(requested.getCardId(), existing.getCardId())
                || !Objects.equals(requested.getStoreAddressId(), existing.getStoreAddressId())
                || existing.getPaySum() == null || existing.getRealPayment() == null
                || requested.getPaySum().compareTo(existing.getPaySum()) != 0
                || requested.getRealPayment().compareTo(existing.getRealPayment()) != 0) {
            throw new RRException("优惠券仍关联其他待支付订单，请先取消原订单");
        }
        clearCancelRequest(existing.getOrderNo());
        Map<String, Object> result = new HashMap<>();
        result.put("orderNo", existing.getOrderNo());
        result.put("paySum", existing.getRealPayment().toPlainString());
        return result;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean retryCancellation(Long userId, String orderNo) {
        if (!StringUtils.equals(String.valueOf(userId), redisUtils.get(CANCEL_REQUEST_KEY + orderNo))) return false;
        return cancelUnpaidInternal(userId, orderNo, false);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean cancelUnpaid(Long userId, String orderNo) {
        return cancelUnpaidInternal(userId, orderNo, true);
    }

    private void clearCancelRequest(String orderNo) {
        try {
            redisUtils.delete(CANCEL_REQUEST_KEY + orderNo);
        } catch (RuntimeException e) {
            // 缓存不是券状态来源；下轮任务仍会在订单锁内核对数据库的最终状态。
            log.warn("清理取消订单标记失败,orderNo={}", orderNo, e);
            throw e;
        }
    }

    private boolean cancelUnpaidInternal(Long userId, String orderNo, boolean requested) {
        if (userId == null || orderNo == null || orderNo.trim().isEmpty()) {
            throw new RRException("缺少订单号");
        }
        String normalizedOrderNo = orderNo.trim();
        // 先锁订单再查微信，避免查单后另一个请求创建新的微信预支付单。
        CardOrder order = cardOrderMapper.selectByOrderNoForUpdate(normalizedOrderNo);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new RRException("订单不存在");
        }
        if (!requested && !StringUtils.equals(String.valueOf(userId),
                redisUtils.get(CANCEL_REQUEST_KEY + normalizedOrderNo))) return false;
        if (!Integer.valueOf(0).equals(order.getStatus())) {
            clearCancelRequest(normalizedOrderNo);
            return Integer.valueOf(5).equals(order.getStatus());
        }
        // 微信代扣是异步资金请求，普通支付查单不能证明代扣失败，不能提前释放优惠券。
        if (Integer.valueOf(ConfigConstant.WXAUTOPAY).equals(order.getPayType())) {
            throw new RRException("微信扣款处理中，请稍后查看订单结果");
        }

        // 阿里规约：取消意图保留 24 小时；微信短时间内无法关单或网络异常时，由任务重试。
        // Redis 标记不决定券是否可用，只有数据库订单锁和微信确认后的事务才能释放券。
        if (requested) redisUtils.set(CANCEL_REQUEST_KEY + normalizedOrderNo, String.valueOf(userId),
                CANCEL_REQUEST_TTL_SECONDS);
        // 阿里规约：微信状态未知时保持占券，只有确认未支付并关单后才释放。
        Map<String, String> query = wxPayService.queryPayOrder(normalizedOrderNo);
        if ("SUCCESS".equals(query.get("result_code"))) {
            String tradeState = query.get("trade_state");
            if ("SUCCESS".equals(tradeState)) {
                clearCancelRequest(normalizedOrderNo);
                return false;
            }
            if ("USERPAYING".equals(tradeState)) {
                throw new RRException("微信正在处理支付，请稍后再取消");
            }
            if (!"NOTPAY".equals(tradeState) && !"CLOSED".equals(tradeState)
                    && !"REVOKED".equals(tradeState)) {
                throw new RRException("微信订单状态尚未确认，请稍后查看订单");
            }
            if ("NOTPAY".equals(tradeState)) {
                Map<String, String> close = wxPayService.closePayOrder(normalizedOrderNo);
                if (!"SUCCESS".equals(close.get("result_code"))
                        && !"ORDERCLOSED".equals(close.get("err_code"))) {
                    if ("ORDERPAID".equals(close.get("err_code"))) return false;
                    log.warn("微信关单暂未成功，等待重试,orderNo={},errCode={}", normalizedOrderNo, close.get("err_code"));
                    throw new RRException("取消处理中，优惠券暂由原订单保留，可再次点击继续支付");
                }
            }
        } else if (!"ORDERNOTEXIST".equals(query.get("err_code"))) {
            throw new RRException("微信支付状态查询失败，请稍后重试");
        }

        // 与支付回调使用同一订单行锁；状态条件更新成功后才释放本订单的券。
        if (cardOrderMapper.cancelPendingOrder(order.getCardOrderId()) != 1) {
            throw new RRException("订单状态已变化，请刷新后重试");
        }
        if (order.getCouponId() != null) legacyCouponScopeService.release(normalizedOrderNo);
        if (order.getMemberCouponId() != null) {
            memberCouponDao.releaseForCardOrder(order.getMemberCouponId(), order.getCardOrderId());
        }
        clearCancelRequest(normalizedOrderNo);
        return true;
    }
}
