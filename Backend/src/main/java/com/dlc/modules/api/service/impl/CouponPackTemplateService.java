package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSON;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.CouponPackDao;
import com.dlc.modules.api.dao.MkCouponApiDao;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.entity.CouponPackItem;
import com.dlc.modules.api.entity.MkCouponEntity;
import com.dlc.modules.sys.entity.SysCouponEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 配置校验和下单共用同一来源校验，旧券包不改变含义；快照由服务端生成。 */
@Service
public class CouponPackTemplateService {
    @Autowired private CouponPackDao couponPackDao;
    @Autowired private MkCouponApiDao mkCouponApiDao;

    public void snapshot(CouponPackItem item, String source) {
        item.setCouponSource(source);
        item.setLegacySnapshot(null);
        if ("mk".equals(source)) {
            MkCouponEntity c = mkCouponApiDao.selectByIdForUpdate(item.getCouponId());
            if (c == null || !Integer.valueOf(1).equals(c.getStatus())
                    || Integer.valueOf(1).equals(c.getIsNewUserCoupon()) || c.getValidDays() == null || c.getValidDays() < 1) {
                throw new RRException("请选择已上架且非新人专享的有效优惠券");
            }
            item.setCouponName(c.getCouponName()); item.setCouponType(c.getCouponType()); item.setValidDays(c.getValidDays());
            return;
        }
        if (!"sys".equals(source)) { throw new RRException("优惠券来源不合法"); }
        SysCouponEntity c = couponPackDao.lockSysCoupon(item.getCouponId());
        if (c == null || !Long.valueOf(1).equals(c.getCouponStatus()) || Long.valueOf(1).equals(c.getCouponNew())
                || c.getValidity() == null || c.getValidity() < 1 || c.getValidity() > Integer.MAX_VALUE
                || c.getCouponPrice() == null || c.getCouponPrice().signum() <= 0) {
            throw new RRException("请选择优惠券管理中已上架且非新人专享的有效优惠券");
        }
        item.setCouponName(c.getCouponTitle()); item.setCouponType(1); item.setValidDays(c.getValidity().intValue());
        Coupon snapshot = new Coupon();
        snapshot.setCouponTitle(c.getCouponTitle()); snapshot.setCouponPrice(c.getCouponPrice());
        snapshot.setLimitPrice(c.getLimitPrice()); snapshot.setStoreAddrIds(c.getStoreAddrIds());
        snapshot.setFitCardIds(c.getFitCardIds()); snapshot.setPrivateProductIds(c.getPrivateProductIds());
        snapshot.setCouponNew(c.getCouponNew());
        // 券包购买属于普通发券，不能伪装成美团/抖音验券来源；模板团购ID不复制为核销流水。
        snapshot.setCouponType(0);
        item.setLegacySnapshot(JSON.toJSONString(snapshot));
    }
}
