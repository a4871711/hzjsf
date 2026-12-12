package com.dlc.modules.sys.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.sys.dao.*;
import com.dlc.modules.sys.entity.*;
import com.dlc.modules.sys.service.SysPtProductService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.HashSet;
import java.util.Set;

/**
 * 私教商品 Service 实现。一次表单事务内维护主表 + 适用门店/指定教练关联 + 分期规则(1:1) +
 * 附赠团课权益规则(1:1，含指定团课商品关联)。事务由 sys.service.impl 切面统一管理（REQUIRED）。
 *
 * @author claude
 */
@Service("sysPtProductService")
public class SysPtProductServiceImpl implements SysPtProductService {

    @Autowired
    private PtProductDao ptProductDao;
    @Autowired
    private PtProductTypeDao ptProductTypeDao;
    @Autowired
    private PtProductCategoryDao ptProductCategoryDao;
    @Autowired
    private PtProductStoreRelDao ptProductStoreRelDao;
    @Autowired
    private PtProductCoachRelDao ptProductCoachRelDao;
    @Autowired
    private PtInstallmentRuleDao ptInstallmentRuleDao;
    @Autowired
    private PtProductGroupBenefitDao ptProductGroupBenefitDao;
    @Autowired
    private PtProductGroupBenefitRelDao ptProductGroupBenefitRelDao;
    @Autowired
    private PtProductBenefitPriceDao ptProductBenefitPriceDao;
    @Autowired
    private VipBenefitCardDao vipBenefitCardDao;
    @Autowired
    private PtCoachDao ptCoachDao;
    @Autowired
    private PtCoachScheduleDao ptCoachScheduleDao;
    /** 跨模块注入 api dao(现有惯例):交易/权益引用护栏。预约必有订单,订单/权益两道计数已隐含覆盖预约引用 */
    @Autowired
    private PtPrivateOrderDao ptPrivateOrderDao;
    @Autowired
    private PtMemberPrivateBenefitDao ptMemberPrivateBenefitDao;
    @Autowired
    private PtCoachMonthlyCommissionRuleDao ptCoachMonthlyCommissionRuleDao;

    @Override
    public PtProductEntity queryObject(Long id) {
        PtProductEntity p = ptProductDao.queryObject(id);
        if (p == null) {
            return null;
        }
        p.setPurchaseLimitEnabled(p.getPurchaseLimit() != null || p.getMonthlyPurchaseLimit() != null ? 1 : 0);
        fillSubConfigs(p);
        return p;
    }

    @Override
    public List<PtProductEntity> queryList(Map<String, Object> map) {
        return ptProductDao.queryList(map);
    }

    @Override
    public int queryTotal(Map<String, Object> map) {
        return ptProductDao.queryTotal(map);
    }

    @Override
    public Map<String, Object> queryStats(Map<String, Object> map) {
        return ptProductDao.queryStats(map);
    }

    @Override
    public void save(PtProductEntity entity) {
        normalizeVisibleGroups(entity, false);
        normalizeSettlement(entity);
        validateBase(entity);
        applyDefaults(entity);
        Date now = new Date();
        entity.setSoldCount(0);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        if (Integer.valueOf(1).equals(entity.getListingStatus())) {
            entity.setListingAt(now);
        }
        int retry = 0;
        while (true) {
            entity.setProductNo(genProductNo());
            try {
                ptProductDao.save(entity);
                break;
            } catch (DuplicateKeyException e) {
                if (++retry >= 3) {
                    throw new RRException("商品编号生成冲突，请重试");
                }
            }
        }
        saveStoreRels(entity.getId(), entity.getStoreIds());
        saveCoachRels(entity.getId(), entity.getCoachIds());
        saveBenefitPrices(entity.getId(), entity.getBenefitPrices(), now);
        upsertSubConfigs(entity.getId(), entity, entity.getCreatedBy(), now);
        if (Integer.valueOf(1).equals(entity.getListingStatus())) {
            checkCanList(entity.getId());
        }
    }

    @Override
    public void update(PtProductEntity entity) {
        PtProductEntity old = ptProductDao.queryObject(entity.getId());
        if (old == null || Integer.valueOf(1).equals(old.getDeleted())) {
            throw new RRException("商品不存在");
        }
        if (entity.getProductTypeId() != null
                && !Long.valueOf(3L).equals(entity.getProductTypeId())
                && ptCoachMonthlyCommissionRuleDao.countByProduct(entity.getId()) > 0) {
            throw new RRException("该包月课程已配置教练提成，请先在分成规则中解除配置");
        }
        // 兼容旧调用方未提交新字段：编辑时保留原每日预约上限。
        if (entity.getDailyLessonLimit() == null) {
            entity.setDailyLessonLimit(old.getDailyLessonLimit());
        }
        if (entity.getMaxLessonsPerDay() == null) {
            entity.setMaxLessonsPerDay(old.getMaxLessonsPerDay());
        }
        if (entity.getLessonLimitPeriodDays() == null) {
            entity.setLessonLimitPeriodDays(old.getLessonLimitPeriodDays());
        }
        // 兼容旧后台或其他调用方未提交新开关：保留商品当前配置，不能把已隐藏状态重置为显示。
        if (entity.getLessonCountVisible() == null) {
            entity.setLessonCountVisible(old.getLessonCountVisible());
        }
        if (entity.getPurchaseLimitEnabled() == null) {
            if (entity.getPurchaseLimit() == null) entity.setPurchaseLimit(old.getPurchaseLimit());
            if (entity.getMonthlyPurchaseLimit() == null) entity.setMonthlyPurchaseLimit(old.getMonthlyPurchaseLimit());
        }
        if (entity.getProductTypeId() == null) entity.setProductTypeId(old.getProductTypeId());
        boolean legacySettlementFields = entity.getSettlementMode() == null;
        if (legacySettlementFields) entity.setSettlementMode(old.getSettlementMode());
        if (entity.getLessonLimitType() == null) entity.setLessonLimitType(old.getLessonLimitType());
        // 旧调用方没有模式字段时，不能清空已有多周期配置。
        if (entity.getSettlementCycleConfig() == null && legacySettlementFields)
            entity.setSettlementCycleConfig(old.getSettlementCycleConfig());
        normalizeVisibleGroups(entity, true);
        normalizeSettlement(entity);
        validateBase(entity);
        applyDefaults(entity);
        Date now = new Date();
        entity.setUpdatedAt(now);
        ptProductDao.update(entity);
        ptProductStoreRelDao.deleteByProductId(entity.getId());
        saveStoreRels(entity.getId(), entity.getStoreIds());
        ptProductCoachRelDao.deleteByProductId(entity.getId());
        saveCoachRels(entity.getId(), entity.getCoachIds());
        // 旧调用方未提交 benefitPrices 时保留原配置；新表单会明确提交 [] 表示清空。
        if (entity.getBenefitPrices() != null) {
            ptProductBenefitPriceDao.deleteByProductId(entity.getId());
            saveBenefitPrices(entity.getId(), entity.getBenefitPrices(), now);
        }
        upsertSubConfigs(entity.getId(), entity, entity.getUpdatedBy(), now);
        if (Integer.valueOf(1).equals(entity.getListingStatus())) {
            checkCanList(entity.getId());
        }
    }

    @Override
    public void deleteBatch(Long[] ids) {
        // 第14步回填：存在交易引用(pt_private_order / pt_member_private_benefit)的商品不可删除——
        // 订单与权益是会员资产/账务凭证,商品行须保留供快照回溯(下架用 offCard,不要删)。
        for (Long id : ids) {
            if (ptCoachMonthlyCommissionRuleDao.countByProduct(id) > 0) {
                PtProductEntity product = ptProductDao.queryObject(id);
                String productName = product == null ? String.valueOf(id) : product.getProductName();
                throw new RRException("商品[" + productName + "]已配置教练分成规则，请先解除配置");
            }
            if (ptPrivateOrderDao.countByProduct(id) > 0
                    || ptMemberPrivateBenefitDao.countByProduct(id) > 0) {
                throw new RRException("商品[" + id + "]已产生购买订单或会员权益，不可删除，请改用下架");
            }
        }
        for (Long id : ids) {
            ptProductStoreRelDao.deleteByProductId(id);
            ptProductCoachRelDao.deleteByProductId(id);
            ptProductBenefitPriceDao.deleteByProductId(id);
            ptInstallmentRuleDao.deleteByProductId(id);
            PtProductGroupBenefitEntity gb = ptProductGroupBenefitDao.queryByProductId(id);
            if (gb != null) {
                ptProductGroupBenefitRelDao.deleteByBenefitId(gb.getId());
                ptProductGroupBenefitDao.deleteByProductId(id);
            }
        }
        ptProductDao.deleteBatch(ids);
    }

    @Override
    public void onCard(Long[] ids) {
        if (ids == null) {
            return;
        }
        Date now = new Date();
        for (Long id : ids) {
            checkCanList(id);
            PtProductEntity u = new PtProductEntity();
            u.setId(id);
            u.setListingStatus(1);
            u.setListingAt(now);
            u.setUpdatedAt(now);
            ptProductDao.update(u);
        }
    }

    @Override
    public void offCard(Long[] ids) {
        if (ids == null) {
            return;
        }
        Date now = new Date();
        for (Long id : ids) {
            PtProductEntity u = new PtProductEntity();
            u.setId(id);
            u.setListingStatus(0);
            u.setUnlistingAt(now);
            u.setUpdatedAt(now);
            ptProductDao.update(u);
        }
    }

    @Override
    public void copy(Long id) {
        PtProductEntity src = ptProductDao.queryObject(id);
        if (src == null || Integer.valueOf(1).equals(src.getDeleted())) {
            throw new RRException("商品不存在");
        }
        List<Long> storeIds = ptProductStoreRelDao.queryStoreIds(id);
        List<Long> coachIds = ptProductCoachRelDao.queryCoachIds(id);
        PtInstallmentRuleEntity ir = ptInstallmentRuleDao.queryByProductId(id);
        PtProductGroupBenefitEntity gb = ptProductGroupBenefitDao.queryByProductId(id);
        List<Long> groupProductIds = gb == null ? null : ptProductGroupBenefitRelDao.queryGroupProductIds(gb.getId());
        List<PtProductBenefitPriceEntity> benefitPrices = ptProductBenefitPriceDao.queryByProductId(id);

        Date now = new Date();
        PtProductEntity copy = new PtProductEntity();
        copy.setProductName(src.getProductName() + "-副本");
        copy.setProductSubtitle(src.getProductSubtitle());
        copy.setProductTypeId(src.getProductTypeId());
        copy.setServiceType(src.getServiceType());
        copy.setCategoryName(src.getCategoryName());
        copy.setCoverUrl(src.getCoverUrl());
        copy.setProductIntro(src.getProductIntro());
        copy.setProductDetail(src.getProductDetail());
        copy.setTargetDesc(src.getTargetDesc());
        copy.setOriginalPrice(src.getOriginalPrice());
        copy.setSalePrice(src.getSalePrice());
        copy.setMemberPrice(src.getMemberPrice());
        copy.setNewUserPrice(src.getNewUserPrice());
        copy.setSettlementMode(src.getSettlementMode());
        copy.setSettlementCycleConfig(src.getSettlementCycleConfig());
        copy.setLessonLimitType(src.getLessonLimitType());
        copy.setLessonCount(src.getLessonCount());
        copy.setLessonCountVisible(src.getLessonCountVisible());
        copy.setDurationMinutes(src.getDurationMinutes());
        copy.setValidityDays(src.getValidityDays());
        copy.setRefundType(src.getRefundType());
        copy.setRefundRule(src.getRefundRule());
        copy.setVisibleGroups(src.getVisibleGroups());
        copy.setPurchaseLimit(src.getPurchaseLimit());
        copy.setMonthlyPurchaseLimit(src.getMonthlyPurchaseLimit());
        copy.setSaleStock(src.getSaleStock());
        copy.setSoldCount(0);
        copy.setBookingGapMinutes(src.getBookingGapMinutes());
        copy.setBookingCapacity(src.getBookingCapacity());
        copy.setLessonLimitPeriodDays(src.getLessonLimitPeriodDays());
        copy.setDailyLessonLimit(src.getDailyLessonLimit());
        copy.setMaxLessonsPerDay(src.getMaxLessonsPerDay());
        copy.setLatestBookingHours(src.getLatestBookingHours());
        copy.setLatestFreeCancelHours(src.getLatestFreeCancelHours());
        copy.setNoShowDeduct(src.getNoShowDeduct());
        copy.setCoachConfirmRequired(src.getCoachConfirmRequired());
        copy.setListingStatus(0);
        copy.setSortNo(src.getSortNo());
        copy.setCreatedBy(src.getUpdatedBy());
        copy.setUpdatedBy(src.getUpdatedBy());
        copy.setCreatedAt(now);
        copy.setUpdatedAt(now);
        int retry = 0;
        while (true) {
            copy.setProductNo(genProductNo());
            try {
                ptProductDao.save(copy);
                break;
            } catch (DuplicateKeyException e) {
                if (++retry >= 3) {
                    throw new RRException("商品编号生成冲突，请重试");
                }
            }
        }
        saveStoreRels(copy.getId(), storeIds);
        saveCoachRels(copy.getId(), coachIds);
        saveBenefitPrices(copy.getId(), benefitPrices, now);

        if (ir != null) {
            PtInstallmentRuleEntity newIr = new PtInstallmentRuleEntity();
            newIr.setProductId(copy.getId());
            newIr.setIsEnabled(ir.getIsEnabled());
            newIr.setDownPaymentAmount(ir.getDownPaymentAmount());
            newIr.setInstallmentCount(ir.getInstallmentCount());
            newIr.setInstallmentIntervalMonths(ir.getInstallmentIntervalMonths());
            newIr.setPeriodConfig(ir.getPeriodConfig());
            newIr.setOverduePauseBooking(ir.getOverduePauseBooking());
            newIr.setStatus(ir.getStatus());
            newIr.setCreatedBy(copy.getCreatedBy());
            newIr.setUpdatedBy(copy.getCreatedBy());
            newIr.setCreatedAt(now);
            newIr.setUpdatedAt(now);
            ptInstallmentRuleDao.save(newIr);
        }
        if (gb != null) {
            PtProductGroupBenefitEntity newGb = new PtProductGroupBenefitEntity();
            newGb.setProductId(copy.getId());
            newGb.setIsEnabled(gb.getIsEnabled());
            newGb.setGiftCount(gb.getGiftCount());
            newGb.setValidityDays(gb.getValidityDays());
            newGb.setScopeType(gb.getScopeType());
            newGb.setStatus(gb.getStatus());
            newGb.setCreatedBy(copy.getCreatedBy());
            newGb.setUpdatedBy(copy.getCreatedBy());
            newGb.setCreatedAt(now);
            newGb.setUpdatedAt(now);
            ptProductGroupBenefitDao.save(newGb);
            if (groupProductIds != null) {
                for (Long gpId : groupProductIds) {
                    PtProductGroupBenefitRelEntity rel = new PtProductGroupBenefitRelEntity();
                    rel.setBenefitId(newGb.getId());
                    rel.setGroupProductId(gpId);
                    rel.setCreatedAt(now);
                    ptProductGroupBenefitRelDao.save(rel);
                }
            }
        }
    }

    @Override
    public List<PtProductEntity> groupClassOptions() {
        return ptProductGroupBenefitDao.queryGroupProductOptions();
    }

    @Override
    public List<VipBenefitCardEntity> benefitCardOptions() {
        return vipBenefitCardDao.queryPriceOptions();
    }

    /* ============ 私有辅助方法 ============ */

    private void fillSubConfigs(PtProductEntity p) {
        p.setStoreIds(ptProductStoreRelDao.queryStoreIds(p.getId()));
        p.setCoachIds(ptProductCoachRelDao.queryCoachIds(p.getId()));
        p.setBenefitPrices(ptProductBenefitPriceDao.queryByProductId(p.getId()));
        PtInstallmentRuleEntity ir = ptInstallmentRuleDao.queryByProductId(p.getId());
        if (ir != null) {
            p.setInstallmentEnabled(ir.getIsEnabled());
            p.setInstallmentDownPaymentAmount(ir.getDownPaymentAmount());
            p.setInstallmentCount(ir.getInstallmentCount());
            p.setInstallmentIntervalMonths(ir.getInstallmentIntervalMonths());
            p.setInstallmentOverduePauseBooking(ir.getOverduePauseBooking());
            p.setInstallmentPeriods(readInstallmentPeriods(ir, p.getSalePrice()));
        }
        PtProductGroupBenefitEntity gb = ptProductGroupBenefitDao.queryByProductId(p.getId());
        if (gb != null) {
            p.setGroupBenefitEnabled(gb.getIsEnabled());
            p.setGroupBenefitGiftCount(gb.getGiftCount());
            p.setGroupBenefitValidityDays(gb.getValidityDays());
            p.setGroupBenefitScopeType(gb.getScopeType());
            p.setGroupProductIds(ptProductGroupBenefitRelDao.queryGroupProductIds(gb.getId()));
        }
    }

    private void validateBase(PtProductEntity e) {
        if (e.getPurchaseLimitEnabled() != null && e.getPurchaseLimitEnabled() != 0 && e.getPurchaseLimitEnabled() != 1) {
            throw new RRException("限购开关只能为是或否");
        }
        if (Integer.valueOf(0).equals(e.getPurchaseLimitEnabled())) {
            e.setPurchaseLimit(null); e.setMonthlyPurchaseLimit(null);
        }
        if ((e.getPurchaseLimit() != null && e.getPurchaseLimit() <= 0) ||
                (e.getMonthlyPurchaseLimit() != null && e.getMonthlyPurchaseLimit() <= 0)) {
            throw new RRException("限购次数必须为正整数");
        }
        if (Integer.valueOf(1).equals(e.getPurchaseLimitEnabled()) && e.getPurchaseLimit() == null && e.getMonthlyPurchaseLimit() == null) {
            throw new RRException("开启限购后，请至少填写一种购买次数限制");
        }
        if (StringUtils.isBlank(e.getProductName())) {
            throw new RRException("商品名称不能为空");
        }
        int nameLen = e.getProductName().trim().length();
        if (nameLen < 2 || nameLen > 30) {
            throw new RRException("商品名称长度需为 2-30 字");
        }
        if (e.getProductTypeId() == null) {
            throw new RRException("请选择商品类型");
        }
        PtProductTypeEntity type = ptProductTypeDao.queryObject(e.getProductTypeId());
        if (type == null || Integer.valueOf(1).equals(type.getDeleted())) {
            throw new RRException("商品类型不存在");
        }
        if (!Integer.valueOf(1).equals(type.getStatus())) {
            throw new RRException("商品类型已停用，不能选择");
        }
        normalizeCategory(e);
        if (e.getServiceType() == null || (!Integer.valueOf(1).equals(e.getServiceType()) && !Integer.valueOf(2).equals(e.getServiceType()))) {
            throw new RRException("请选择服务类型");
        }
        if (Integer.valueOf(2).equals(e.getServiceType())) {
            if (e.getBookingCapacity() == null || e.getBookingCapacity() <= 1) {
                throw new RRException("服务类型为一对多时，可预约人数必须填写大于1的整数");
            }
        }
        if (e.getSalePrice() == null || e.getSalePrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new RRException("售价不合法");
        }
        validateBenefitPrices(e.getBenefitPrices(), e.getSalePrice());
        if (e.getLessonCount() == null || (e.getLessonCount() <= 0 && !Integer.valueOf(2).equals(e.getLessonLimitType()))) {
            throw new RRException("课时数量必须大于0");
        }
        if (e.getLessonCountVisible() != null
                && !Integer.valueOf(0).equals(e.getLessonCountVisible())
                && !Integer.valueOf(1).equals(e.getLessonCountVisible())) {
            throw new RRException("手机端课时显示开关不合法");
        }
        if (e.getValidityDays() == null || (e.getValidityDays() != -1 && e.getValidityDays() <= 0)) {
            throw new RRException("有效期不合法（长期请填 -1）");
        }
        if (e.getLessonLimitPeriodDays() != null
                && (e.getLessonLimitPeriodDays() < 1 || e.getLessonLimitPeriodDays() > 3650)) {
            throw new RRException("预约周期天数必须为1-3650天");
        }
        if (e.getDailyLessonLimit() != null
                && (e.getDailyLessonLimit() < 1 || e.getDailyLessonLimit() > 99)) {
            throw new RRException("周期预约上限必须为1-99节");
        }
        if (e.getMaxLessonsPerDay() != null
                && (e.getMaxLessonsPerDay() < 1 || e.getMaxLessonsPerDay() > 99)) {
            throw new RRException("每日预约上限必须为1-99节");
        }
        if (Integer.valueOf(1).equals(e.getRefundType()) && StringUtils.isBlank(e.getRefundRule())) {
            throw new RRException("支持退款时必须填写退款规则");
        }
        if (e.getStoreIds() == null || e.getStoreIds().isEmpty()) {
            throw new RRException("请至少选择一个适用门店");
        }
        if (Integer.valueOf(1).equals(e.getInstallmentEnabled())) {
            validateInstallmentPeriods(e);
        }
        if (Integer.valueOf(1).equals(e.getGroupBenefitEnabled())) {
            if (e.getGroupBenefitGiftCount() == null || e.getGroupBenefitGiftCount() <= 0) {
                throw new RRException("请填写赠送团课次数");
            }
            if (e.getGroupBenefitValidityDays() == null || e.getGroupBenefitValidityDays() <= 0) {
                throw new RRException("请填写团课权益有效期");
            }
            if (Integer.valueOf(2).equals(e.getGroupBenefitScopeType())
                    && (e.getGroupProductIds() == null || e.getGroupProductIds().isEmpty())) {
                throw new RRException("适用范围为指定团课商品时必须选择至少一个团课");
            }
            if (Integer.valueOf(2).equals(e.getGroupBenefitScopeType())) {
                for (Long groupProductId : e.getGroupProductIds()) {
                    if (groupProductId == null) {
                        throw new RRException("指定团课商品不能为空");
                    }
                    if (e.getId() != null && e.getId().equals(groupProductId)) {
                        throw new RRException("指定团课商品不能选择当前商品自身");
                    }
                    PtProductEntity groupProduct = ptProductDao.queryObject(groupProductId);
                    if (groupProduct == null || Integer.valueOf(1).equals(groupProduct.getDeleted())
                            || !Integer.valueOf(2).equals(groupProduct.getServiceType())) {
                        throw new RRException("指定团课商品不存在或不是一对多商品");
                    }
                }
            }
        }
        if (e.getCoachIds() != null) {
            for (Long coachId : e.getCoachIds()) {
                PtCoachEntity coach = ptCoachDao.queryObject(coachId);
                if (coach == null || Integer.valueOf(1).equals(coach.getDeleted())) {
                    throw new RRException("指定教练不存在");
                }
                if (!Integer.valueOf(1).equals(coach.getStatus())) {
                    throw new RRException("指定教练已停用/离职：" + coach.getCoachName());
                }
            }
        }
    }

    /**
     * 权益价必须逐张绑定有效的 VIP 权益卡；同一卡不可重复，价格不能为负且不能高于普通售价。
     * 允许绑定已下架卡以兼容历史配置和临时下架场景，会员只有持有正常未过期权益时才会命中。
     */
    private void validateBenefitPrices(List<PtProductBenefitPriceEntity> prices, BigDecimal salePrice) {
        if (prices == null || prices.isEmpty()) {
            return;
        }
        Set<Long> cardIds = new HashSet<Long>();
        for (PtProductBenefitPriceEntity price : prices) {
            if (price == null || price.getVipCardId() == null) {
                throw new RRException("请选择权益价对应的 VIP 权益卡");
            }
            if (!cardIds.add(price.getVipCardId())) {
                throw new RRException("同一 VIP 权益卡不能重复配置权益价");
            }
            VipBenefitCardEntity card = vipBenefitCardDao.queryObject(price.getVipCardId());
            if (card == null) {
                throw new RRException("绑定的 VIP 权益卡不存在");
            }
            if (price.getBenefitPrice() == null || price.getBenefitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new RRException("权益价不能小于0");
            }
            if (price.getBenefitPrice().compareTo(salePrice) > 0) {
                throw new RRException("权益价不能高于商品售价");
            }
        }
    }

    private void saveBenefitPrices(Long productId, List<PtProductBenefitPriceEntity> prices, Date now) {
        if (prices == null) {
            return;
        }
        for (PtProductBenefitPriceEntity source : prices) {
            PtProductBenefitPriceEntity rel = new PtProductBenefitPriceEntity();
            rel.setProductId(productId);
            rel.setVipCardId(source.getVipCardId());
            rel.setBenefitPrice(source.getBenefitPrice());
            rel.setCreatedAt(now);
            rel.setUpdatedAt(now);
            ptProductBenefitPriceDao.save(rel);
        }
    }

    /**
     * 分类由服务端配置决定名称，避免前端伪造或分类改名后 ID/名称不一致。
     * 分类保持选填；未选择时同时清空 ID 和名称快照。
     */
    private void normalizeCategory(PtProductEntity entity) {
        if (entity.getCategoryId() == null) {
            entity.setCategoryName(null);
            return;
        }
        PtProductCategoryEntity category = ptProductCategoryDao.queryObject(entity.getCategoryId());
        if (category == null || Integer.valueOf(1).equals(category.getDeleted())) {
            throw new RRException("商品分类不存在");
        }
        if (!Integer.valueOf(1).equals(category.getStatus())) {
            throw new RRException("商品分类已停用，不能选择");
        }
        entity.setCategoryName(category.getCategoryName());
    }

    private void applyDefaults(PtProductEntity e) {
        if (e.getSoldCount() == null) { e.setSoldCount(0); }
        // 历史商品及旧调用方默认保持原有展示效果，避免升级后课时数量突然消失。
        if (e.getLessonCountVisible() == null) { e.setLessonCountVisible(1); }
        // 周期天数默认 1，确保历史商品仍保持原来的“每日预约上限”语义。
        if (e.getLessonLimitPeriodDays() == null) { e.setLessonLimitPeriodDays(1); }
        if (e.getListingStatus() == null) { e.setListingStatus(0); }
        if (e.getSortNo() == null) { e.setSortNo(0); }
        if (e.getRefundType() == null) { e.setRefundType(2); }
        if (e.getBookingGapMinutes() == null) { e.setBookingGapMinutes(0); }
        if (e.getDailyLessonLimit() == null) { e.setDailyLessonLimit(1); }
        if (e.getMaxLessonsPerDay() == null) { e.setMaxLessonsPerDay(1); }
        if (e.getLatestBookingHours() == null) { e.setLatestBookingHours(2); }
        if (e.getLatestFreeCancelHours() == null) { e.setLatestFreeCancelHours(2); }
        if (e.getNoShowDeduct() == null) { e.setNoShowDeduct(1); }
        if (e.getCoachConfirmRequired() == null) { e.setCoachConfirmRequired(0); }
        if (e.getDurationMinutes() == null || e.getDurationMinutes() <= 0) { e.setDurationMinutes(60); }
        // 服务类型为一对一时，单时段可预约人数固定为1；一对多时必须大于1
        if (Integer.valueOf(1).equals(e.getServiceType())) {
            e.setBookingCapacity(1);
        } else if (e.getBookingCapacity() == null || e.getBookingCapacity() <= 1) {
            e.setBookingCapacity(2);
        }
    }

    /**
     * visible_groups 是 MySQL JSON 字段，统一保存为 JSON 数组字符串。
     * 新增未选择人群时写入 []；编辑请求未携带该字段时保持原值，避免部分更新误清空。
     */
    private void normalizeVisibleGroups(PtProductEntity entity, boolean keepNullOnUpdate) {
        String visibleGroups = entity.getVisibleGroups();
        if (visibleGroups == null) {
            if (!keepNullOnUpdate) {
                entity.setVisibleGroups("[]");
            }
            return;
        }
        if (StringUtils.isBlank(visibleGroups)) {
            entity.setVisibleGroups("[]");
            return;
        }
        try {
            JSONArray groups = JSON.parseArray(visibleGroups);
            if (groups == null) {
                throw new RRException("可见人群格式不正确");
            }
            entity.setVisibleGroups(groups.toJSONString());
        } catch (RRException e) {
            throw e;
        } catch (Exception e) {
            throw new RRException("可见人群格式不正确");
        }
    }

    /** 商品上架前校验：需求 8.2（名称/售价/课时/有效期/门店/指定教练状态/可约教练/预约规则完整） */
    private void checkCanList(Long productId) {
        PtProductEntity p = ptProductDao.queryObject(productId);
        if (p == null || Integer.valueOf(1).equals(p.getDeleted())) {
            throw new RRException("商品不存在");
        }
        if (StringUtils.isBlank(p.getProductName())) {
            throw new RRException("商品名称未填写，不能上架");
        }
        if (p.getSalePrice() == null || p.getSalePrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new RRException("售价不合法，不能上架");
        }
        if (p.getLessonCount() == null || (p.getLessonCount() <= 0 && !Integer.valueOf(2).equals(p.getLessonLimitType()))) {
            throw new RRException("课时数量不合法，不能上架");
        }
        if (p.getValidityDays() == null || (p.getValidityDays() != -1 && p.getValidityDays() <= 0)) {
            throw new RRException("有效期不合法，不能上架");
        }
        if (p.getDurationMinutes() == null || p.getDurationMinutes() <= 0) {
            throw new RRException("单次服务时长不合法，不能上架");
        }
        if (Integer.valueOf(2).equals(p.getServiceType())) {
            if (p.getBookingCapacity() == null || p.getBookingCapacity() <= 1) {
                throw new RRException("一对多商品单时段可预约人数必须大于1，不能上架");
            }
        } else if (p.getBookingCapacity() == null || p.getBookingCapacity() < 1) {
            throw new RRException("单时段可预约人数不合法，不能上架");
        }
        List<Long> storeIds = ptProductStoreRelDao.queryStoreIds(productId);
        if (storeIds.isEmpty()) {
            throw new RRException("至少需要一个适用门店，不能上架");
        }
        List<Long> coachIds = ptProductCoachRelDao.queryCoachIds(productId);
        if (!coachIds.isEmpty()) {
            for (Long coachId : coachIds) {
                PtCoachEntity coach = ptCoachDao.queryObject(coachId);
                if (coach == null || !Integer.valueOf(1).equals(coach.getStatus())) {
                    throw new RRException("指定教练已停用/离职，不能上架");
                }
            }
        }
        int bookable = ptCoachScheduleDao.countBookableCoaches(joinIds(storeIds), coachIds.isEmpty() ? null : joinIds(coachIds));
        if (bookable <= 0) {
            throw new RRException("不存在有排班的可约教练，不能上架");
        }
    }

    /** 分期规则、附赠团课权益规则 1:1 upsert（不存在则插入，存在则更新） */
    private void upsertSubConfigs(Long productId, PtProductEntity e, Long operatorId, Date now) {
        PtInstallmentRuleEntity existingIr = ptInstallmentRuleDao.queryByProductId(productId);
        Integer installmentEnabled = e.getInstallmentEnabled() == null ? 0 : e.getInstallmentEnabled();
        Integer installmentIntervalMonths = e.getInstallmentIntervalMonths() == null ? 1 : e.getInstallmentIntervalMonths();
        String periodConfig = e.getInstallmentPeriods() == null ? null : JSON.toJSONString(e.getInstallmentPeriods());
        if (existingIr == null) {
            PtInstallmentRuleEntity ir = new PtInstallmentRuleEntity();
            ir.setProductId(productId);
            ir.setIsEnabled(installmentEnabled);
            ir.setDownPaymentAmount(e.getInstallmentDownPaymentAmount());
            ir.setInstallmentCount(e.getInstallmentCount());
            ir.setInstallmentIntervalMonths(installmentIntervalMonths);
            ir.setPeriodConfig(periodConfig);
            ir.setOverduePauseBooking(1);
            ir.setStatus(1);
            ir.setCreatedBy(operatorId);
            ir.setUpdatedBy(operatorId);
            ir.setCreatedAt(now);
            ir.setUpdatedAt(now);
            ptInstallmentRuleDao.save(ir);
        } else {
            PtInstallmentRuleEntity u = new PtInstallmentRuleEntity();
            u.setId(existingIr.getId());
            u.setIsEnabled(installmentEnabled);
            u.setDownPaymentAmount(e.getInstallmentDownPaymentAmount());
            u.setInstallmentCount(e.getInstallmentCount());
            u.setInstallmentIntervalMonths(installmentIntervalMonths);
            u.setPeriodConfig(periodConfig);
            u.setUpdatedBy(operatorId);
            u.setUpdatedAt(now);
            ptInstallmentRuleDao.update(u);
        }

        PtProductGroupBenefitEntity existingGb = ptProductGroupBenefitDao.queryByProductId(productId);
        Integer groupBenefitEnabled = e.getGroupBenefitEnabled() == null ? 0 : e.getGroupBenefitEnabled();
        Integer scopeType = e.getGroupBenefitScopeType() == null ? 1 : e.getGroupBenefitScopeType();
        Long benefitId;
        if (existingGb == null) {
            PtProductGroupBenefitEntity gb = new PtProductGroupBenefitEntity();
            gb.setProductId(productId);
            gb.setIsEnabled(groupBenefitEnabled);
            gb.setGiftCount(e.getGroupBenefitGiftCount());
            gb.setValidityDays(e.getGroupBenefitValidityDays());
            gb.setScopeType(scopeType);
            gb.setStatus(1);
            gb.setCreatedBy(operatorId);
            gb.setUpdatedBy(operatorId);
            gb.setCreatedAt(now);
            gb.setUpdatedAt(now);
            ptProductGroupBenefitDao.save(gb);
            benefitId = gb.getId();
        } else {
            PtProductGroupBenefitEntity u = new PtProductGroupBenefitEntity();
            u.setId(existingGb.getId());
            u.setIsEnabled(groupBenefitEnabled);
            u.setGiftCount(e.getGroupBenefitGiftCount());
            u.setValidityDays(e.getGroupBenefitValidityDays());
            u.setScopeType(scopeType);
            u.setUpdatedBy(operatorId);
            u.setUpdatedAt(now);
            ptProductGroupBenefitDao.update(u);
            benefitId = existingGb.getId();
        }
        // 指定团课商品：全删全插
        ptProductGroupBenefitRelDao.deleteByBenefitId(benefitId);
        if (Integer.valueOf(2).equals(scopeType) && e.getGroupProductIds() != null) {
            for (Long gpId : e.getGroupProductIds()) {
                if (gpId == null) { continue; }
                PtProductGroupBenefitRelEntity rel = new PtProductGroupBenefitRelEntity();
                rel.setBenefitId(benefitId);
                rel.setGroupProductId(gpId);
                rel.setCreatedAt(now);
                ptProductGroupBenefitRelDao.save(rel);
            }
        }
    }

    /**
     * 新版分期按“每期有效天数 + 每期金额”配置。这里同时把首期金额和总期数回填到旧字段，
     * 让旧查询和历史接口仍能识别该商品支持分期。
     */
    private void validateInstallmentPeriods(PtProductEntity e) {
        List<Map<String, Object>> periods = e.getInstallmentPeriods();
        if (periods == null) {
            // 兼容尚未升级的旧调用方，旧字段仍按原规则校验。
            if (e.getInstallmentDownPaymentAmount() == null
                    || e.getInstallmentDownPaymentAmount().compareTo(BigDecimal.ZERO) <= 0
                    || e.getInstallmentCount() == null || e.getInstallmentCount() < 2) {
                throw new RRException("请至少配置2期分期方案");
            }
            return;
        }
        if (periods.size() < 2) {
            throw new RRException("请至少配置2期分期方案");
        }
        List<Map<String, Object>> normalized = new ArrayList<Map<String, Object>>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (int i = 0; i < periods.size(); i++) {
            Map<String, Object> item = periods.get(i);
            int durationDays = positiveInt(item == null ? null : item.get("durationDays"), "第" + (i + 1) + "期有效天数");
            if (durationDays > 3650) {
                throw new RRException("第" + (i + 1) + "期有效天数不能超过3650天");
            }
            BigDecimal amount = positiveAmount(item == null ? null : item.get("amount"), "第" + (i + 1) + "期金额");
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("periodNo", i + 1);
            row.put("durationDays", durationDays);
            row.put("amount", amount);
            normalized.add(row);
            total = total.add(amount);
        }
        BigDecimal salePrice = e.getSalePrice().setScale(2, BigDecimal.ROUND_HALF_UP);
        if (total.compareTo(salePrice) != 0) {
            throw new RRException("各期金额合计必须等于商品售价" + salePrice.toPlainString() + "元");
        }
        e.setInstallmentPeriods(normalized);
        e.setInstallmentDownPaymentAmount((BigDecimal) normalized.get(0).get("amount"));
        e.setInstallmentCount(normalized.size());
        // 旧字段不再参与新版到期日计算，仅保留1作为兼容值。
        e.setInstallmentIntervalMonths(1);
    }

    /** 编辑旧商品时把固定首付规则转换成可编辑的逐期行，不改数据库中的历史订单。 */
    private List<Map<String, Object>> readInstallmentPeriods(PtInstallmentRuleEntity rule, BigDecimal salePrice) {
        if (StringUtils.isNotBlank(rule.getPeriodConfig())) {
            try {
                JSONArray array = JSON.parseArray(rule.getPeriodConfig());
                List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
                for (int i = 0; i < array.size(); i++) {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("periodNo", i + 1);
                    row.put("durationDays", array.getJSONObject(i).getInteger("durationDays"));
                    row.put("amount", array.getJSONObject(i).getBigDecimal("amount"));
                    result.add(row);
                }
                if (!result.isEmpty()) {
                    return result;
                }
            } catch (Exception ignore) {
                // 配置损坏时继续按旧字段回显，管理员可在页面重新保存修复。
            }
        }
        List<Map<String, Object>> legacy = new ArrayList<Map<String, Object>>();
        int count = rule.getInstallmentCount() == null ? 0 : rule.getInstallmentCount();
        if (count < 2 || salePrice == null || rule.getDownPaymentAmount() == null) {
            return legacy;
        }
        BigDecimal sale = salePrice.setScale(2, BigDecimal.ROUND_HALF_UP);
        BigDecimal first = rule.getDownPaymentAmount().setScale(2, BigDecimal.ROUND_HALF_UP);
        BigDecimal rest = sale.subtract(first);
        BigDecimal each = rest.divide(new BigDecimal(count - 1), 2, BigDecimal.ROUND_HALF_UP);
        BigDecimal assigned = first;
        int days = Math.max(1, rule.getInstallmentIntervalMonths() == null ? 30 : rule.getInstallmentIntervalMonths() * 30);
        for (int i = 1; i <= count; i++) {
            BigDecimal amount = i == 1 ? first : (i == count ? sale.subtract(assigned) : each);
            if (i > 1 && i < count) {
                assigned = assigned.add(amount);
            }
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("periodNo", i);
            row.put("durationDays", days);
            row.put("amount", amount);
            legacy.add(row);
        }
        return legacy;
    }

    private int positiveInt(Object value, String label) {
        try {
            BigDecimal number = new BigDecimal(String.valueOf(value));
            if (number.scale() > 0 && number.stripTrailingZeros().scale() > 0) {
                throw new NumberFormatException();
            }
            int result = number.intValueExact();
            if (result <= 0) {
                throw new NumberFormatException();
            }
            return result;
        } catch (Exception ex) {
            throw new RRException(label + "必须是大于0的整数");
        }
    }

    private BigDecimal positiveAmount(Object value, String label) {
        try {
            BigDecimal amount = new BigDecimal(String.valueOf(value)).setScale(2, BigDecimal.ROUND_HALF_UP);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new NumberFormatException();
            }
            return amount;
        } catch (Exception ex) {
            throw new RRException(label + "必须大于0");
        }
    }

    private void saveStoreRels(Long productId, List<Long> storeIds) {
        if (storeIds == null) { return; }
        Date now = new Date();
        for (Long storeId : storeIds) {
            if (storeId == null) { continue; }
            PtProductStoreRelEntity rel = new PtProductStoreRelEntity();
            rel.setProductId(productId);
            rel.setStoreId(storeId);
            rel.setCreatedAt(now);
            ptProductStoreRelDao.save(rel);
        }
    }

    private void saveCoachRels(Long productId, List<Long> coachIds) {
        if (coachIds == null || coachIds.isEmpty()) { return; }
        Date now = new Date();
        for (Long coachId : coachIds) {
            if (coachId == null) { continue; }
            PtProductCoachRelEntity rel = new PtProductCoachRelEntity();
            rel.setProductId(productId);
            rel.setCoachId(coachId);
            rel.setCreatedAt(now);
            ptProductCoachRelDao.save(rel);
        }
    }

    private String genProductNo() {
        String prefix = "SJ" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        int rand = new Random().nextInt(9000) + 1000;
        return prefix + rand;
    }

    private String joinIds(List<Long> ids) {
        return StringUtils.join(ids, ",");
    }
    private void normalizeSettlement(PtProductEntity entity) {
        entity.setSettlementMode(com.dlc.modules.api.service.impl.PrivateSettlementRules.resolveProductMode(
                entity.getProductTypeId(), entity.getSettlementMode()));
        if (entity.getLessonLimitType() == null) entity.setLessonLimitType(1);
        if ((!Integer.valueOf(1).equals(entity.getSettlementMode()) && !Integer.valueOf(2).equals(entity.getSettlementMode())
                && !Integer.valueOf(3).equals(entity.getSettlementMode()))
                || (!Integer.valueOf(1).equals(entity.getLessonLimitType()) && !Integer.valueOf(2).equals(entity.getLessonLimitType()))
                || (Integer.valueOf(2).equals(entity.getLessonLimitType()) && !Integer.valueOf(2).equals(entity.getSettlementMode())))
            throw new RRException("课程结算方式或次数限制不正确");
        if (Integer.valueOf(2).equals(entity.getLessonLimitType())) entity.setLessonCount(0);
        com.dlc.modules.api.service.impl.PrivateSettlementRules.periods(entity.getSettlementMode(), entity.getSettlementCycleConfig(), entity.getValidityDays());
        if (entity.getSettlementCycleConfig() != null && (entity.getSettlementCycleConfig().trim().isEmpty()
                || "[]".equals(entity.getSettlementCycleConfig().trim()))) entity.setSettlementCycleConfig(null);
    }
}
