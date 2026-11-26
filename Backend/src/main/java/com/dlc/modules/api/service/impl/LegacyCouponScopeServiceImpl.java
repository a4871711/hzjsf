package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.LegacyCouponScopeDao;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.service.LegacyCouponScopeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.*;

@Service
public class LegacyCouponScopeServiceImpl implements LegacyCouponScopeService {
    @Autowired private LegacyCouponScopeDao dao;

    @Override
    public Coupon validate(Long id, Long userId, Long productId, int bizType, Long storeId, BigDecimal amount) {
        Coupon c = dao.find(id);
        if (c == null || !Objects.equals(c.getUserId(), userId) || !Integer.valueOf(0).equals(c.getCouponStatus())
                || c.getValidityTime() == null || !c.getValidityTime().after(new Date())
                || !applicable(c, productId, bizType, storeId, amount)
                || (bizType == 1 && dao.countProduct(productId, 1) == 0)) {
            throw new RRException("优惠券不可用于当前商品或已失效");
        }
        return c;
    }

    private boolean applicable(Coupon c, Long productId, int bizType, Long storeId, BigDecimal amount) {
        if (productId == null || storeId == null || amount == null || c.getCouponPrice() == null
                || c.getCouponPrice().signum() <= 0 || amount.signum() <= 0) return false;
        if (c.getLimitPrice() != null && c.getLimitPrice().compareTo(amount) > 0) return false;
        if (!blank(c.getStoreAddrIds()) && !contains(c.getStoreAddrIds(), storeId)) return false;
        // 历史空范围只支持原会员卡；明确选了体验课的券不能因会员卡列表为空而全卡通用。
        if (bizType == 1) return contains(c.getPrivateProductIds(), productId);
        if (!blank(c.getFitCardIds()) || !blank(c.getPrivateProductIds())) return contains(c.getFitCardIds(), productId);
        return true;
    }

    @Override
    public List<Map<String,Object>> usableForPrivate(Long userId, Long productId, Long storeId, BigDecimal amount) {
        List<Map<String,Object>> result = new ArrayList<>();
        if (productId == null || dao.countProduct(productId, 1) == 0) return result;
        for (Coupon c : dao.available(userId)) {
            if (!applicable(c, productId, 1, storeId, amount)) continue;
            Map<String,Object> row = new HashMap<>();
            row.put("couponId", c.getCouponId()); row.put("couponTitle", c.getCouponTitle());
            row.put("discountAmount", c.getCouponPrice().min(amount)); result.add(row);
        }
        return result;
    }

    @Override
    public void validateScope(String cardIds, String privateIds) {
        validateIds(cardIds, 2); validateIds(privateIds, 1);
    }
    private void validateIds(String ids, int type) {
        if (blank(ids)) return;
        if (ids.length() > 1000) throw new RRException("选择的商品过多");
        Set<Long> seen = new HashSet<>();
        for (String text : ids.split(",", -1)) {
            if (!text.matches("[1-9][0-9]{0,17}")) throw new RRException("商品编号格式错误");
            Long id = Long.valueOf(text);
            if (!seen.add(id) || dao.countProduct(id, type) != 1) throw new RRException("会员卡不存在或所选私教商品不是体验课");
        }
    }
    private boolean blank(String s) { return s == null || s.trim().isEmpty(); }
    private boolean contains(String ids, Long id) {
        return id != null && !blank(ids) && Arrays.asList(ids.split(",")).contains(String.valueOf(id));
    }
    @Override public void occupy(Long id, Long userId, String orderNo) {
        if (dao.occupy(id, userId, orderNo) != 1) throw new RRException("优惠券已使用、已失效或已关联待支付订单，请继续支付原订单或取消后重试");
    }
    @Override public void release(String orderNo) { dao.release(orderNo); }
    @Override public void use(String orderNo) {
        if (dao.use(orderNo) != 1) throw new RRException("优惠券核销失败，请联系管理员");
    }
}
