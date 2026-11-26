package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.ConfigConstant;
import com.dlc.modules.api.dao.CouponPackOrderDao;
import com.dlc.modules.api.dao.CouponPackDao;
import com.dlc.modules.api.entity.CouponPack;
import com.dlc.modules.api.entity.CouponPackItem;
import com.dlc.modules.api.entity.CouponPackOrder;
import com.dlc.modules.api.service.CouponPackService;
import com.dlc.modules.api.service.IncomePayDetailService;
import com.dlc.modules.api.service.WxPayService;
import com.dlc.modules.api.vo.UserInfoVo;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 与项目现有api.service.impl一样由spring-jdbc.xml的REQUIRED事务切面管理。 */
@Service("couponPackService")
public class CouponPackServiceImpl implements CouponPackService {
    private static final int STATUS_PENDING = 0;
    private static final int STATUS_PAID = 1;
    private static final int MAX_QUANTITY = 100;
    @Autowired
    private CouponPackOrderDao couponPackOrderDao;
    @Autowired
    private CouponPackDao couponPackDao;
    @Autowired
    private CouponPackTemplateService couponPackTemplateService;
    @Autowired
    private WxPayService wxPayService;
    @Autowired
    private IncomePayDetailService incomePayDetailService;

    @Override
    public List<CouponPack> list() {
        Map<String, Object> params = new HashMap<String, Object>();
        params.put("status", 1);
        params.put("saleable", true);
        params.put("offset", 0);
        params.put("limit", 100);
        List<CouponPack> packs = couponPackDao.list(params);
        List<Long> ids = new ArrayList<Long>();
        Map<Long, CouponPack> byId = new HashMap<Long, CouponPack>();
        for (CouponPack pack : packs) {
            pack.setItems(new ArrayList<CouponPackItem>());
            ids.add(pack.getId());
            byId.put(pack.getId(), pack);
        }
        if (!ids.isEmpty()) {
            for (CouponPackItem item : couponPackDao.items(ids)) {
                byId.get(item.getPackId()).getItems().add(item);
            }
        }
        return packs;
    }

    @Override
    public CouponPackOrder create(UserInfoVo user, Long packId) {
        return create(user, packId, null);
    }

    @Override
    public List<Map<String, Object>> purchaseStores() {
        return couponPackOrderDao.purchaseStores();
    }

    @Override
    public CouponPackOrder create(UserInfoVo user, Long packId, Long purchaseStoreAddrId) {
        if (user == null || user.getUserId() == null || packId == null) {
            throw new RRException("缺少券包或会员信息");
        }
        if (StringUtils.isBlank(user.getOpenId())) { throw new RRException("请先使用微信登录"); }
        if (purchaseStoreAddrId != null && (purchaseStoreAddrId <= 0
                || couponPackOrderDao.purchaseStoreId(purchaseStoreAddrId) == null)) {
            throw new RRException("购买门店不存在，请重新选择");
        }
        // 同一券包的编辑、下单串行；组合商品不会进入健身卡开卡或自动续费流程。
        CouponPack pack = couponPackDao.lock(packId);
        if (pack == null || !Integer.valueOf(1).equals(pack.getStatus())
                || pack.getSalePrice() == null || pack.getSalePrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RRException("券包已下架或不存在");
        }
        CouponPackOrder pending = couponPackOrderDao.selectPending(user.getUserId(), packId, purchaseStoreAddrId);
        if (pending != null) {
            pending.setItems(couponPackOrderDao.items(Collections.singletonList(pending.getId())));
            return pending;
        }
        List<CouponPackItem> items = couponPackDao.items(Collections.singletonList(packId));
        int total = snapshotItems(items);
        CouponPackOrder order = new CouponPackOrder();
        order.setOrderNo("CP" + UUID.randomUUID().toString().replace("-", "").substring(0, 28)
                + ConfigConstant.COUPON_PACK_ORDER_TYPE);
        order.setMemberId(user.getUserId());
        order.setPurchaseStoreAddrId(purchaseStoreAddrId);
        order.setPackId(packId);
        // 保留旧订单摘要列以兼容既有查询；新组合实际发放内容以订单明细为准。
        order.setCouponId(items.get(0).getCouponId());
        order.setCouponName(pack.getCouponName());
        order.setCouponType(items.get(0).getCouponType());
        order.setValidDays(items.get(0).getValidDays());
        order.setPackQuantity(total);
        order.setPayableAmount(pack.getSalePrice());
        order.setOrderStatus(STATUS_PENDING);
        couponPackOrderDao.save(order);
        for (CouponPackItem item : items) { couponPackOrderDao.saveItem(order.getId(), item); }
        order.setItems(items);
        return order;
    }

    private int snapshotItems(List<CouponPackItem> items) {
        if (items == null || items.isEmpty() || items.size() > MAX_QUANTITY) {
            throw new RRException("券包尚未配置关联券");
        }
        Collections.sort(items, Comparator.comparing(CouponPackItem::getCouponId));
        int total = 0;
        for (CouponPackItem item : items) {
            if (item.getQuantity() == null || item.getQuantity() < 1 || item.getQuantity() > MAX_QUANTITY) {
                throw new RRException("关联优惠券张数不合法");
            }
            couponPackTemplateService.snapshot(item, item.getCouponSource());
            total += item.getQuantity();
        }
        if (total > MAX_QUANTITY) { throw new RRException("券包总张数不能超过100张"); }
        return total;
    }

    @Override
    public Map<String, Object> preparePayment(UserInfoVo user, String orderNo, HttpServletRequest request) {
        if (user == null) {
            throw new RRException("请先登录");
        }
        CouponPackOrder order = ownedOrder(user.getUserId(), orderNo);
        if (Integer.valueOf(STATUS_PAID).equals(order.getOrderStatus())) {
            return paymentState(order);
        }
        // 微信可能已经扣款而回调尚未到达，先查单补偿，避免客户端继续支付。
        confirmPending(order);
        if (Integer.valueOf(STATUS_PAID).equals(order.getOrderStatus())) {
            return paymentState(order);
        }
        Map<String, Object> product = new HashMap<String, Object>();
        product.put("orderNo", order.getOrderNo());
        product.put("body", "矢历运动优惠券包");
        product.put("totalFee", order.getPayableAmount().toPlainString());
        product.put("openId", user.getOpenId());
        Map<String, Object> result = paymentState(order);
        try {
            result.put("payParams", wxPayService.doPay(product, request));
        } catch (Exception e) {
            throw new RRException("微信下单失败，请重新点击购买券包", e);
        }
        return result;
    }

    @Override
    public Map<String, Object> confirmPayment(Long memberId, String orderNo) {
        CouponPackOrder order = ownedOrder(memberId, orderNo);
        if (Integer.valueOf(STATUS_PENDING).equals(order.getOrderStatus())) {
            confirmPending(order);
        }
        return paymentState(order);
    }

    @Override
    public List<CouponPackOrder> myOrders(Long memberId) {
        if (memberId == null) {
            throw new RRException("请先登录");
        }
        List<CouponPackOrder> orders = couponPackOrderDao.myOrders(memberId);
        List<Long> ids = new ArrayList<Long>();
        Map<Long, CouponPackOrder> byId = new HashMap<Long, CouponPackOrder>();
        for (CouponPackOrder order : orders) {
            order.setItems(new ArrayList<CouponPackItem>());
            ids.add(order.getId());
            byId.put(order.getId(), order);
        }
        if (!ids.isEmpty()) {
            for (CouponPackItem item : couponPackOrderDao.items(ids)) {
                byId.get(item.getOrderId()).getItems().add(item);
            }
        }
        return orders;
    }

    @Override
    public int settle(String orderNo, BigDecimal amount, String transactionId) {
        validateOrderNo(orderNo);
        // 回调和主动查单均持有同一订单行锁，跨实例也只有一次发券及记账。
        CouponPackOrder order = couponPackOrderDao.selectByOrderNoForUpdate(orderNo);
        if (order == null) {
            throw new RRException("券包订单不存在");
        }
        if (amount == null || order.getPayableAmount().compareTo(amount) != 0
                || StringUtils.isBlank(transactionId)) {
            throw new RRException("券包支付金额或流水不匹配");
        }
        if (Integer.valueOf(STATUS_PAID).equals(order.getOrderStatus())) {
            if (!transactionId.equals(order.getTransactionId())) {
                throw new RRException("券包订单支付流水不匹配");
            }
            return 0;
        }
        if (!Integer.valueOf(STATUS_PENDING).equals(order.getOrderStatus())
                || order.getPackQuantity() == null || order.getPackQuantity() < 1
                || order.getPackQuantity() > MAX_QUANTITY) {
            throw new RRException("券包订单状态异常");
        }
        List<CouponPackItem> items = couponPackOrderDao.items(Collections.singletonList(order.getId()));
        if (order.getPackId() == null) {
            // 兼容上一版单券订单，原订单的名称、有效期及张数不变。
            CouponPackItem legacy = new CouponPackItem();
            legacy.setCouponSource("mk");
            legacy.setCouponId(order.getCouponId());
            legacy.setCouponName(order.getCouponName());
            legacy.setCouponType(order.getCouponType());
            legacy.setValidDays(order.getValidDays());
            legacy.setQuantity(order.getPackQuantity());
            items = Collections.singletonList(legacy);
        }
        grantItems(order, items);
        if (incomePayDetailService.saveIncomePayDetail(orderNo, transactionId, amount, ConfigConstant.WXPAY) != 1
                || couponPackOrderDao.markPaid(order.getId(), transactionId) != 1) {
            throw new RRException("券包结算失败");
        }
        // 上述发券、记账、状态转换属于同一事务；任一步失败全部回滚，微信可重试。
        return 1;
    }

    private void grantItems(CouponPackOrder order, List<CouponPackItem> items) {
        int total = 0;
        for (CouponPackItem item : items) {
            if (item.getQuantity() == null || item.getQuantity() < 1 || item.getQuantity() > MAX_QUANTITY
                    || item.getCouponId() == null || item.getValidDays() == null || item.getValidDays() < 1) {
                throw new RRException("券包订单明细异常");
            }
            total += item.getQuantity();
        }
        if (total != order.getPackQuantity()) { throw new RRException("券包订单张数不匹配"); }
        int seq = 0;
        for (CouponPackItem item : items) {
            CouponPackOrder grant = new CouponPackOrder();
            grant.setId(order.getId());
            grant.setMemberId(order.getMemberId());
            grant.setCouponId(item.getCouponId());
            grant.setCouponName(item.getCouponName());
            grant.setCouponType(item.getCouponType());
            grant.setValidDays(item.getValidDays());
            com.dlc.modules.api.entity.Coupon snapshot = null;
            if ("sys".equals(item.getCouponSource())) {
                if (StringUtils.isBlank(item.getLegacySnapshot())) { throw new RRException("原优惠券快照缺失"); }
                snapshot = com.alibaba.fastjson.JSON.parseObject(item.getLegacySnapshot(), com.dlc.modules.api.entity.Coupon.class);
                if (snapshot == null || snapshot.getCouponPrice() == null || snapshot.getCouponPrice().signum() <= 0) {
                    throw new RRException("原优惠券快照异常");
                }
            } else if (!"mk".equals(item.getCouponSource())) { throw new RRException("优惠券来源异常"); }
            // 所有券种共用递增序号，唯一键(订单ID,序号)防止重复回调多发券。
            for (int i = 0; i < item.getQuantity(); i++) {
                int inserted = snapshot == null ? couponPackOrderDao.grantCoupon(grant, ++seq)
                        : couponPackOrderDao.grantSysCoupon(grant, snapshot, ++seq);
                if (inserted != 1) {
                    throw new RRException("券包发放失败");
                }
            }
        }
    }

    private CouponPackOrder ownedOrder(Long memberId, String orderNo) {
        validateOrderNo(orderNo);
        CouponPackOrder order = couponPackOrderDao.selectByOrderNoForUpdate(orderNo);
        if (order == null || memberId == null || !memberId.equals(order.getMemberId())) {
            throw new RRException("券包订单不存在");
        }
        return order;
    }

    private void confirmPending(CouponPackOrder order) {
        Map<String, String> result = wxPayService.queryPayOrder(order.getOrderNo());
        if (result == null) {
            throw new RRException("微信支付状态查询失败");
        }
        if (!"SUCCESS".equals(result.get("result_code"))) {
            if ("ORDERNOTEXIST".equals(result.get("err_code"))) {
                return;
            }
            throw new RRException("微信支付状态查询失败，请稍后重试");
        }
        if (!"SUCCESS".equals(result.get("trade_state"))) {
            return;
        }
        // queryPayOrder已验证微信签名及商户；仍核对订单号和整数分，不信客户端支付成功标记。
        String fee = result.get("total_fee");
        if (!order.getOrderNo().equals(result.get("out_trade_no")) || fee == null || !fee.matches("[0-9]+")) {
            throw new RRException("微信支付查询结果不匹配");
        }
        settle(order.getOrderNo(), new BigDecimal(fee).movePointLeft(2), result.get("transaction_id"));
        order.setOrderStatus(STATUS_PAID);
    }

    private Map<String, Object> paymentState(CouponPackOrder order) {
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("orderNo", order.getOrderNo());
        result.put("payableAmount", order.getPayableAmount());
        result.put("packQuantity", order.getPackQuantity());
        result.put("paid", Integer.valueOf(STATUS_PAID).equals(order.getOrderStatus()));
        return result;
    }

    private void validateOrderNo(String orderNo) {
        if (StringUtils.isBlank(orderNo) || !orderNo.matches("CP[0-9a-f]{28}" + ConfigConstant.COUPON_PACK_ORDER_TYPE)) {
            throw new RRException("券包订单号不合法");
        }
    }
}
