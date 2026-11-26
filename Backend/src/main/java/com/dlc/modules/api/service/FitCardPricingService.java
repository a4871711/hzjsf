package com.dlc.modules.api.service;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.CommonUtil;
import com.dlc.modules.api.dao.DeviceMapper;
import com.dlc.modules.api.dao.FitCardMapper;
import com.dlc.modules.api.entity.Device;
import com.dlc.modules.api.entity.FitCard;
import com.dlc.modules.sys.service.SysIncomePayDetailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;

/** 会员卡展示、下单和券试算使用同一价格口径，秒杀继续按活动一口价。 */
@Service
public class FitCardPricingService {
    @Autowired private StudentCertificationService students;
    @Autowired private DeviceMapper deviceMapper;
    @Autowired private FitCardMapper fitCardMapper;
    @Autowired private SysIncomePayDetailService incomeService;

    public Quote quote(Long fitCardId, Long userId) {
        FitCard card = fitCardMapper.getFitCardInfo(fitCardId);
        if (card == null) throw new RRException("卡套餐不存在");
        return quote(card, userId == null || !incomeService.hasValidCardPurchase(userId),
                students.isStudent(userId), userId == null ? null : deviceMapper.selectUserValidity(userId));
    }

    public Quote quote(FitCard card, boolean isNewUser, boolean isStudent, Device validDevice) {
        BigDecimal base = card.resolveSalePrice(isNewUser);
        if (validDevice != null && card.getFitCardId().equals(validDevice.getFitCardId())) {
            base = renewalPrice(base, validDevice.getBuyCount(), card.getNextPriceTitle(), card.getNextPrice(),
                    card.getNextPriceTitle2(), card.getNextPrice2(), card.getNextPrice3(), validDevice.getNextPrice3());
        }
        return applyStudent(card, base, isStudent);
    }

    public Quote autoPayQuote(FitCard card, Device device) {
        // devicePrice 是上次实付，可能已含学生优惠及券。保留优惠前快照，过期后恢复此价。
        BigDecimal base = device.getStudentBasePrice() == null ? device.getDevicePrice() : device.getStudentBasePrice();
        base = renewalPrice(base, device.getBuyCount(), device.getNextPriceTitle(), device.getNextPrice(),
                device.getNextPriceTitle2(), device.getNextPrice2(), device.getNextPrice3(), device.getNextPrice3());
        return applyStudent(card, base, students.isStudent(device.getProxyId()));
    }

    private BigDecimal renewalPrice(BigDecimal base, Integer buyCount, String title, BigDecimal price,
                                    String title2, BigDecimal price2, BigDecimal price3, BigDecimal storedPrice3) {
        int count = buyCount == null ? 0 : buyCount;
        int first = CommonUtil.tryStrings(title).length;
        int second = CommonUtil.tryStrings(title2).length;
        if (first > 0 && count >= 1 && positive(price)) base = price;
        if (count > first && positive(price2)) base = price2;
        if (count > first + second && positive(price3) && positive(storedPrice3)) base = storedPrice3;
        return base;
    }

    private Quote applyStudent(FitCard card, BigDecimal base, boolean isStudent) {
        if (base == null) throw new RRException("会员卡价格未配置，请联系客服");
        BigDecimal price = base;
        if (isStudent && positive(card.getStudentPrice()) && card.getStudentPrice().compareTo(base) < 0) {
            price = card.getStudentPrice();
        }
        return new Quote(base, price);
    }

    private boolean positive(BigDecimal value) { return value != null && value.compareTo(BigDecimal.ZERO) > 0; }

    public static class Quote {
        private final BigDecimal basePrice;
        private final BigDecimal price;
        public Quote(BigDecimal basePrice, BigDecimal price) { this.basePrice = basePrice; this.price = price; }
        public BigDecimal getBasePrice() { return basePrice; }
        public BigDecimal getPrice() { return price; }
        public boolean isStudentPriceApplied() { return price.compareTo(basePrice) < 0; }
    }
}
