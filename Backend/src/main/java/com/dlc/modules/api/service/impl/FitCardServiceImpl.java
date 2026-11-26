package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.entity.Device;
import com.dlc.modules.api.dao.DeviceMapper;
import com.dlc.modules.api.service.FitCardPricingService;
import com.dlc.modules.sys.service.SysIncomePayDetailService;
import com.dlc.modules.api.service.StudentCertificationService;
import com.dlc.common.utils.ConfigConstant;
import com.dlc.common.utils.R;
import com.dlc.modules.api.dao.CouponMapper;
import com.dlc.modules.api.dao.DataMapMapper;
import com.dlc.modules.api.dao.FitCardMapper;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.entity.DataMap;
import com.dlc.modules.api.entity.FitCard;
import com.dlc.modules.api.service.FitCardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * @Auther:YD
 * @Date: Creat in  2018/9/11/011
 */
@Service
@Transactional
public class FitCardServiceImpl implements FitCardService {

    @Autowired
    private StudentCertificationService studentCertificationService;
    @Autowired
    private FitCardPricingService pricingService;
    @Autowired
    private DeviceMapper deviceMapper;

    @Autowired
    private FitCardMapper fitCardMapper;
    @Autowired
    private DataMapMapper dataMapMapper;
    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private SysIncomePayDetailService sysIncomePayDetailService;

    /**
     *  @Auther:YD
     *  @parameters:
     *  查询健身卡列表
     */
    @Override
    public List<Map<String, Object>> queryFitCardList(FitCard fitCard, Long userId) {
        List<Map<String,Object>> list = fitCardMapper.queryFitCardList(fitCard);
        int isNewUser = 1;
        if(userId != null && sysIncomePayDetailService.hasValidCardPurchase(userId)) {
            isNewUser = 0;
        }
        boolean isStudent = studentCertificationService.isStudent(userId);
        Device device = userId == null ? null : deviceMapper.selectUserValidity(userId);
        if(list != null) {
            for(Map<String, Object> item : list) {
                item.put("isNewUser", isNewUser);
                applyQuote(item, isNewUser == 1, isStudent, device);
            }
        }
        return list;
    }

    /**
     *  @Auther:YD
     *  @parameters: id： 健身卡id
     *  查询健身卡详情
     */
    @Override
    public Map<String, Object> queryFitCardInfo(Long id) {
        return queryFitCardInfo(id, null);
    }

    @Override
    public Map<String, Object> queryFitCardInfo(Long id, Long userId) {
        Map<String,Object> map = fitCardMapper.queryFitCardInfo(id);
        if (map == null) throw new RRException("卡套餐不存在");
        boolean isNewUser = userId == null || !sysIncomePayDetailService.hasValidCardPurchase(userId);
        map.put("isNewUser", isNewUser ? 1 : 0);
        applyQuote(map, isNewUser, studentCertificationService.isStudent(userId),
                userId == null ? null : deviceMapper.selectUserValidity(userId));
        // 查询手环价格
        Map<String,Object> dataMap = dataMapMapper.findBraceletPrice();
        //BigDecimal braceletPrice = BigDecimal.valueOf((Integer) dataMap.get("price"));
        map.put("price",dataMap.get("price"));
        map.put("braceletName",dataMap.get("dataName"));
        return map;
    }

    private void applyQuote(Map<String, Object> item, boolean isNewUser, boolean isStudent,
                            Device device) {
        FitCard card = JSON.parseObject(JSON.toJSONString(item), FitCard.class);
        FitCardPricingService.Quote quote = pricingService.quote(card, isNewUser, isStudent, device);
        item.put("salePrice", quote.getPrice());
        item.put("studentPriceApplied", quote.isStudentPriceApplied());
        item.put("isStudent", isStudent);
        // 未认证、认证过期或被停用的会员不展示学生专属价格。
        if (!isStudent) {
            item.remove("studentPrice");
        }
    }

    @Override
    public Coupon queryByCouponId(Long couponId) {
        Coupon coupon = couponMapper.selectByCouponId(couponId);
        return coupon;
    }
}
