package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.ConfigConstant;
import com.dlc.common.utils.OrderNoGenerator;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.dao.PtOrderInstallmentPlanDao;
import com.dlc.modules.api.dao.PtOrderInstallmentBillDao;
import com.dlc.modules.api.entity.PtOrderInstallmentPlanEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.service.IncomePayDetailService;
import com.dlc.modules.api.service.MemberPrivateBenefitService;
import com.dlc.modules.sys.dao.SysPrivateOrderDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import com.dlc.modules.sys.service.SysPrivateOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 私教购买记录后台 Service 实现。
 * createManual/deleteCascade 显式声明事务，保证订单、权益、流水和计数要么全部成功，要么全部回滚。
 * recordRefund 登记本地退款并关闭剩余权益、结算已完成课程；不触发支付渠道退款。
 */
@Service("sysPrivateOrderService")
public class SysPrivateOrderServiceImpl implements SysPrivateOrderService {

    @Autowired
    private com.dlc.modules.api.service.PrivateSettlementService privateSettlementService;

    @Autowired
    private com.dlc.modules.api.dao.PrivateOrderAccountDao privateOrderAccountDao;
    @Autowired
    private com.dlc.modules.api.dao.UserInfoMapper sharedUserInfoMapper;
    @Autowired
    private com.dlc.modules.api.dao.MemberBlacklistMapper memberBlacklistMapper;

    @Override
    public void addSharedAccount(Long orderId, String account, Long operatorId, String storeIds) {
        if (orderId == null || account == null || !account.matches("[0-9]{1,20}")) {
            throw new RRException("请输入注册手机号或会员ID");
        }
        if (!existsInScope(orderId, storeIds)) throw new RRException("订单不存在");
        PtPrivateOrderEntity order = ptPrivateOrderDao.queryObject(orderId);
        if (order == null || (!Integer.valueOf(1).equals(order.getOrderStatus()) && !Integer.valueOf(2).equals(order.getOrderStatus()))) {
            throw new RRException("仅已付款且未取消、未退款的课程可关联账号");
        }
        List<Long> members = privateOrderAccountDao.findRegistered(account);
        if (members.isEmpty()) throw new RRException("该账号未注册，请联系注册后再关联");
        if (members.size() > 1) throw new RRException("匹配到多个账号，请使用会员ID关联");
        Long memberId = members.get(0);
        sharedUserInfoMapper.lockUser(memberId);
        com.dlc.modules.api.entity.UserInfo member = sharedUserInfoMapper.selectByPrimaryKey(memberId);
        if (member == null) throw new RRException("该账号未注册，请联系注册后再关联");
        if (Integer.valueOf(2).equals(member.getAuditStatus()) || memberBlacklistMapper.countActiveByUserId(memberId) > 0) {
            throw new RRException("该账号已被拉黑，无法关联");
        }
        if (memberId.equals(order.getMemberId())) throw new RRException("购买人已默认关联，无需重复添加");
        privateOrderAccountDao.add(orderId, memberId, operatorId);
    }

    @Override
    public void removeSharedAccount(Long orderId, Long memberId, String storeIds) {
        if (orderId == null || memberId == null) throw new RRException("缺少订单或会员ID");
        if (!existsInScope(orderId, storeIds)) throw new RRException("订单不存在或无权操作");
        if (privateOrderAccountDao.delete(orderId, memberId) == 0) throw new RRException("关联账号不存在");
    }

    private static final Logger log = LoggerFactory.getLogger(SysPrivateOrderServiceImpl.class);
    private static final BigDecimal MAX_MANUAL_AMOUNT = new BigDecimal("99999999.99");

    @Autowired
    private SysPrivateOrderDao sysPrivateOrderDao;
    @Autowired
    private PtPrivateOrderDao ptPrivateOrderDao;
    @Autowired
    private PtOrderInstallmentPlanDao installmentPlanDao;
    @Autowired
    private PtOrderInstallmentBillDao installmentBillDao;
    @Autowired
    private MemberPrivateBenefitService memberPrivateBenefitService;
    @Autowired
    private IncomePayDetailService incomePayDetailService;
    @Autowired
    private SysCoachFeeRuleService sysCoachFeeRuleService;
    @Autowired
    private SysCoachTradeDetailService sysCoachTradeDetailService;

    @Override
    public List<Map<String, Object>> queryList(Map<String, Object> params) {
        return sysPrivateOrderDao.queryList(params);
    }

    @Override
    public int queryTotal(Map<String, Object> params) {
        return sysPrivateOrderDao.queryTotal(params);
    }

    @Override
    public Map<String, Object> queryStats(Map<String, Object> params) {
        return sysPrivateOrderDao.queryStats(params);
    }

    @Override
    public Map<String, Object> queryDetail(Long id, String storeIds) {
        Map<String, Object> detail = sysPrivateOrderDao.queryDetail(id, storeIds);
        if (detail != null) {
            detail.put("couponRel", sysPrivateOrderDao.queryCouponRel(id));
            detail.put("sharedAccounts", privateOrderAccountDao.list(id));
            // 订单门店权限校验通过后，再读取该订单的分期账单。
            PtOrderInstallmentPlanEntity plan = installmentPlanDao.selectByOrderId(id);
            detail.put("installmentPlan", plan);
            detail.put("installmentBills", plan == null ? java.util.Collections.emptyList()
                    : installmentBillDao.selectByPlanId(plan.getId()));
        }
        return detail;
    }

    @Override
    public boolean existsInScope(Long id, String storeIds) {
        return sysPrivateOrderDao.countInScope(id, storeIds) > 0;
    }

    @Override
    public List<Map<String, Object>> queryMemberOptions(String keyword, String storeIds) {
        return sysPrivateOrderDao.queryMemberOptions(keyword, storeIds);
    }

    @Override
    public List<Map<String, Object>> queryProductOptions(String keyword, Long storeId, String storeIds) {
        if (storeId == null) {
            throw new RRException("请选择购买门店");
        }
        return sysPrivateOrderDao.queryProductOptions(keyword, storeId, storeIds);
    }

    @Override
    public List<Map<String, Object>> queryCoachOptions(String keyword, Long productId, Long storeId,
                                                       String storeIds) {
        if (productId == null || storeId == null) {
            throw new RRException("请先选择购买门店和商品");
        }
        return sysPrivateOrderDao.queryCoachOptions(keyword, productId, storeId, storeIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createManual(Map<String, Object> params, Long operatorId, String storeIds) {
        Long memberId = requiredLong(params.get("memberId"), "会员");
        Long productId = requiredLong(params.get("productId"), "私教商品");
        Long storeId = requiredLong(params.get("storeId"), "购买门店");
        Long coachId = optionalLong(params.get("coachId"), "销售人");
        BigDecimal paidAmount = requiredAmount(params.get("paidAmount"), "实付金额");
        BigDecimal settlementAmount = optionalAmount(params.get("settlementAmount"), "结算金额", paidAmount);
        Date purchasedAt = parsePurchasedAt(params.get("purchasedAt") != null ? params.get("purchasedAt") : params.get("paidAt"));
        int payMethod = requiredManualPayMethod(params.get("payMethod"));
        String remark = buildManualRemark(params.get("remark"));

        sharedUserInfoMapper.lockUser(memberId);
        Map<String, Object> member = sysPrivateOrderDao.queryMemberSnapshot(memberId, storeIds);
        if (member == null) {
            throw new RRException("会员不存在或不在当前门店权限范围内");
        }
        PtProduct product = sysPrivateOrderDao.queryProductSnapshot(productId, storeId, storeIds);
        if (product == null) {
            throw new RRException("商品不存在或不适用于所选门店");
        }
        if (product.getPurchaseLimit() != null && ptPrivateOrderDao.countMemberProductOrders(memberId, productId) >= product.getPurchaseLimit()) {
            throw new RRException("已达到本课程每人最多购买次数");
        }
        if (product.getMonthlyPurchaseLimit() != null && ptPrivateOrderDao.countMemberMonthlyProductOrders(memberId, productId) >= product.getMonthlyPurchaseLimit()) {
            throw new RRException("已达到本课程每月最多购买次数");
        }
        if (product.getServiceType() == null || product.getLessonCount() == null
                || (product.getLessonCount() <= 0 && !Integer.valueOf(2).equals(product.getLessonLimitType())) || product.getDurationMinutes() == null
                || product.getDurationMinutes() <= 0 || product.getValidityDays() == null
                || (product.getValidityDays() != -1 && product.getValidityDays() <= 0)) {
            throw new RRException("商品课时、时长或有效期配置不完整，无法新增购买记录");
        }
        if (coachId == null) {
            coachId = sysPrivateOrderDao.querySingleCoachId(productId, storeId);
        } else if (sysPrivateOrderDao.countAvailableCoach(coachId, productId, storeId) == 0) {
            throw new RRException("所选销售人不在商品可选范围内或已停用");
        }

        PtPrivateOrderEntity order = buildManualOrder(member, product, memberId, storeId,
                coachId, paidAmount, settlementAmount, purchasedAt, payMethod, remark, operatorId);
        order.setOrderNo(genOrderNo());
        try {
            sysPrivateOrderDao.saveManualOrder(order);
        } catch (DuplicateKeyException e) {
            // 全局订单号理论上唯一；极小概率撞号时仅重试一次，其他数据库错误继续抛出。
            order.setOrderNo(genOrderNo());
            sysPrivateOrderDao.saveManualOrder(order);
        }

        if (ptPrivateOrderDao.increaseProductSoldCount(productId) == 0) {
            throw new RRException("商品库存不足，无法新增购买记录");
        }
        memberPrivateBenefitService.activate(order.getId(), memberId, productId, storeId, coachId,
                order.getLessonCount(), order.getValidityDays());
        grantGroupBenefit(order);
        if (paidAmount.compareTo(BigDecimal.ZERO) > 0) {
            incomePayDetailService.saveIncomePayDetail(order.getOrderNo(),
                    "MANUAL_PT_" + order.getId(), paidAmount, payMethod);
        }
        if (paidAmount.compareTo(BigDecimal.ZERO) > 0 || settlementAmount.compareTo(BigDecimal.ZERO) > 0) {
            settleWholeOrderCommission(order, paidAmount);
        }
        log.info("后台手工新增私教购买记录 orderId={},orderNo={},operatorId={}",
                order.getId(), order.getOrderNo(), operatorId);
        return order.getOrderNo();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCascade(Long orderId, String confirmOrderNo, Long operatorId, String storeIds) {
        if (orderId == null || confirmOrderNo == null || confirmOrderNo.trim().isEmpty()) {
            throw new RRException("缺少参数:orderId/confirmOrderNo");
        }
        PtPrivateOrderEntity order = sysPrivateOrderDao.queryOrderForDelete(orderId, storeIds);
        if (order == null) {
            throw new RRException("订单不存在或不在当前门店权限范围内");
        }
        if (!order.getOrderNo().equals(confirmOrderNo.trim())) {
            throw new RRException("确认订单号不一致，已取消删除");
        }

        // 先锁定并检查整棵赠课关系，再执行删除，任一订单有消费或结算就保留全部数据。
        List<PtPrivateOrderEntity> giftOrders = sysPrivateOrderDao.queryGiftOrdersForDelete(orderId);
        assertDeletable(order);
        for (PtPrivateOrderEntity giftOrder : giftOrders) {
            assertDeletable(giftOrder);
        }
        for (PtPrivateOrderEntity giftOrder : giftOrders) {
            deleteOneOrder(giftOrder, false);
        }
        deleteOneOrder(order, Integer.valueOf(1).equals(order.getOrderSource()));

        log.warn("后台永久删除私教购买记录 orderId={},orderNo={},operatorId={},giftOrderCount={}",
                orderId, order.getOrderNo(), operatorId, giftOrders.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordRefund(Long orderId, BigDecimal refundAmount, String remark,
                             Long operatorId, String storeIds) {
        if (orderId == null || operatorId == null) {
            throw new RRException("缺少参数:orderId/operatorId");
        }
        BigDecimal amount = normalizeRefundAmount(refundAmount);
        String refundRemark = normalizeRefundRemark(remark);

        // 行锁内同时完成门店权限、订单状态和累计金额校验，避免重复点击或并发登记超额。
        privateSettlementService.lockRefundScope(orderId);
        PtPrivateOrderEntity order = sysPrivateOrderDao.queryOrderForRefund(orderId, storeIds);
        if (order == null) {
            throw new RRException("订单不存在或不在当前门店权限范围内");
        }
        if (Integer.valueOf(1).equals(order.getOrderSource())) {
            throw new RRException("赠送订单没有实付金额，不支持退款登记");
        }
        if (order.getOrderStatus() == null
                || (order.getOrderStatus() != 1 && order.getOrderStatus() != 2)) {
            throw new RRException("仅首付已付或已结清订单支持退款登记");
        }

        BigDecimal paid = money(order.getPaidAmount());
        BigDecimal refunded = money(order.getRefundAmount());
        BigDecimal refundable = paid.subtract(refunded);
        if (refundable.compareTo(BigDecimal.ZERO) <= 0 || amount.compareTo(refundable) > 0) {
            throw new RRException("退款登记金额不可超过剩余可登记金额"
                    + refundable.max(BigDecimal.ZERO).toPlainString() + "元");
        }

        BigDecimal newRefunded = refunded.add(amount).setScale(2, RoundingMode.UNNECESSARY);
        boolean fullRefund = newRefunded.compareTo(paid) == 0;
        if (sysPrivateOrderDao.recordRefund(orderId, newRefunded, refunded, fullRefund,
                refundRemark, operatorId) != 1) {
            throw new RRException("订单状态已变化，请刷新后重试");
        }

        // 这条流水只是本系统的退款登记凭证，不代表微信、支付宝等渠道已经退回资金。
        int tradeType = order.getPayMethod() == null ? 9 : order.getPayMethod();
        if (incomePayDetailService.savePtOrderRefund(order.getOrderNo(), amount,
                order.getMemberId(), order.getStoreId(), tradeType) != 1) {
            throw new RRException("退款登记流水保存失败");
        }
        privateSettlementService.closeForRefund(orderId);
        log.info("后台人工退款登记成功 orderId={},orderNo={},amount={},operatorId={}",
                orderId, order.getOrderNo(), amount, operatorId);
    }

    private PtPrivateOrderEntity buildManualOrder(Map<String, Object> member, PtProduct product,
                                                   Long memberId, Long storeId, Long coachId,
                                                   BigDecimal paidAmount, BigDecimal settlementAmount, Date purchasedAt,
                                                   int payMethod, String remark, Long operatorId) {
        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        order.setMemberId(memberId);
        order.setMemberName(text(member.get("name")));
        order.setMemberMobile(text(member.get("mobile")));
        order.setProductId(product.getId());
        order.setProductName(product.getProductName());
        order.setProductTypeId(product.getProductTypeId());
        order.setProductTypeName(product.getTypeName());
        order.setServiceType(product.getServiceType());
        order.setStoreId(storeId);
        order.setCoachId(coachId);
        order.setLessonCount(product.getLessonCount());
        order.setDurationMinutes(product.getDurationMinutes());
        order.setValidityDays(product.getValidityDays());
        privateSettlementService.snapshot(order, product);
        order.setOriginalAmount(paidAmount);
        order.setPayableAmount(paidAmount);
        order.setPaidAmount(paidAmount);
        order.setSettlementAmount(settlementAmount);
        order.setPaidAt(purchasedAt);
        order.setSettledAt(purchasedAt);
        order.setRefundAmount(BigDecimal.ZERO);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setMarketingType(0);
        order.setCouponDiscountAmount(BigDecimal.ZERO);
        order.setPayMethod(payMethod);
        order.setPayStatus(2);
        order.setOrderStatus(2);
        order.setOrderSource(0);
        order.setRemark(remark);
        order.setCreatedBy(operatorId);
        order.setUpdatedBy(operatorId);
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRemark(Long orderId, String remark, Long operatorId, String storeIds) {
        if (orderId == null || orderId <= 0) {
            throw new RRException("缺少订单ID");
        }
        String value = remark == null ? "" : remark.trim();
        if (value.length() > 255) {
            throw new RRException("备注不能超过255个字符");
        }
        // 锁住订单后校验门店权限，避免并发变更门店或删除订单绕过范围校验。
        if (sysPrivateOrderDao.queryOrderForDelete(orderId, storeIds) == null) {
            throw new RRException("订单不存在或不在当前门店权限范围内");
        }
        sysPrivateOrderDao.updateRemark(orderId, value.isEmpty() ? null : value, operatorId, storeIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSettlementAmount(Long orderId, BigDecimal settlementAmount, Long operatorId, String storeIds) {
        if (orderId == null || orderId <= 0 || operatorId == null) {
            throw new RRException("缺少参数:orderId");
        }
        BigDecimal normalized = requiredAmount(settlementAmount, "结算金额");
        PtPrivateOrderEntity order = sysPrivateOrderDao.queryOrderForDelete(orderId, storeIds);
        if (order == null) {
            throw new RRException("订单不存在或不在当前门店权限范围内");
        }
        if (Integer.valueOf(1).equals(order.getOrderSource())) {
            throw new RRException("赠送订单不支持修改结算金额");
        }
        if (sysPrivateOrderDao.updateSettlementAmount(orderId, normalized, operatorId, storeIds) != 1) {
            throw new RRException("订单状态已变化，请刷新后重试");
        }
        privateSettlementService.syncOpenCycleAmounts(orderId);
        log.info("修改私教订单结算金额 orderId={},orderNo={},settlementAmount={},operatorId={}",
                orderId, order.getOrderNo(), normalized, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setClientHidden(Long orderId, Integer clientHidden, Long operatorId, String storeIds) {
        if (orderId == null || operatorId == null
                || (!Integer.valueOf(0).equals(clientHidden) && !Integer.valueOf(1).equals(clientHidden))) {
            throw new RRException("订单及显示状态参数不正确");
        }
        // 行锁内先做门店权限校验；设置目标值而非翻转，重复点击保持幂等。
        if (sysPrivateOrderDao.queryOrderForDelete(orderId, storeIds) == null) {
            throw new RRException("订单不存在或不在当前门店权限范围内");
        }
        sysPrivateOrderDao.setClientHidden(orderId, clientHidden, operatorId, storeIds);
        log.info("修改私教订单客户端显示 orderId={},clientHidden={},operatorId={}",
                orderId, clientHidden, operatorId);
    }

    private void assertDeletable(PtPrivateOrderEntity order) {
        // 核销先更新预约再更新权益，按相同顺序取锁，确保校验看见已完成的消费。
        sysPrivateOrderDao.lockAppointments(order.getId());
        sysPrivateOrderDao.lockPrivateBenefits(order.getId());
        sysPrivateOrderDao.lockGroupBenefits(order.getId());
        if (sysPrivateOrderDao.countDeleteBlocked(order.getId()) > 0) {
            throw new RRException("订单或其赠课订单已产生消费或结算，不支持删除，请使用隐藏功能");
        }
    }

    private void deleteOneOrder(PtPrivateOrderEntity order, boolean restoreGiftLessons) {
        if (restoreGiftLessons && order.getSourceBenefitId() != null
                && order.getLessonCount() != null && order.getLessonCount() > 0) {
            if (sysPrivateOrderDao.restoreSourceBenefitLessons(
                    order.getSourceBenefitId(), order.getLessonCount()) == 0) {
                throw new RRException("赠送来源权益不存在，无法安全删除赠送订单");
            }
        }
        sysPrivateOrderDao.deleteAppointments(order.getId());
        sysPrivateOrderDao.deleteCoachTradeDetails(order.getOrderNo());
        sysPrivateOrderDao.deleteMemberGroupBenefitFlows(order.getId());
        sysPrivateOrderDao.deleteMemberGroupBenefits(order.getId());
        sysPrivateOrderDao.restoreMemberCoupon(order.getId());
        sysPrivateOrderDao.deleteCouponRel(order.getId());
        sysPrivateOrderDao.deleteIncomeDetails(order.getId(), order.getOrderNo());
        sysPrivateOrderDao.deleteInstallmentBills(order.getId());
        sysPrivateOrderDao.deleteInstallmentPlan(order.getId());
        sysPrivateOrderDao.deleteBenefitServiceCoaches(order.getId());
        sysPrivateOrderDao.deletePrivateBenefit(order.getId());

        if (isCountedSale(order)) {
            sysPrivateOrderDao.decreaseProductSoldCount(order.getProductId());
            if (Integer.valueOf(1).equals(order.getMarketingType()) && order.getMarketingActivityId() != null) {
                sysPrivateOrderDao.decreaseGroupBuySoldCount(order.getMarketingActivityId());
            } else if (Integer.valueOf(2).equals(order.getMarketingType())
                    && order.getMarketingActivityId() != null) {
                sysPrivateOrderDao.decreaseFlashSaleSoldCount(order.getMarketingActivityId());
            }
        }
        if (sysPrivateOrderDao.deleteOrder(order.getId()) != 1) {
            throw new RRException("订单删除失败，请刷新后重试");
        }
    }

    private boolean isCountedSale(PtPrivateOrderEntity order) {
        if (Integer.valueOf(1).equals(order.getOrderSource())) {
            return false;
        }
        Integer status = order.getOrderStatus();
        return Integer.valueOf(1).equals(status)
                || Integer.valueOf(2).equals(status)
                || Integer.valueOf(4).equals(status);
    }

    private void grantGroupBenefit(PtPrivateOrderEntity order) {
        Map<String, Object> rule = ptPrivateOrderDao.selectGroupBenefitRule(order.getProductId());
        if (rule == null || ptPrivateOrderDao.countMemberGroupBenefitByOrder(order.getId()) > 0) {
            return;
        }
        int giftCount = number(rule.get("giftCount"));
        int validityDays = number(rule.get("validityDays"));
        if (giftCount <= 0 || validityDays <= 0) {
            log.warn("后台建单附赠团课规则不完整，跳过发放 productId={}", order.getProductId());
            return;
        }
        ptPrivateOrderDao.insertMemberGroupBenefit(order.getMemberId(), order.getId(),
                order.getProductId(), giftCount, validityDays);
        Long benefitId = ptPrivateOrderDao.selectMemberGroupBenefitIdByOrder(order.getId());
        ptPrivateOrderDao.insertMemberGroupBenefitFlow(
                benefitId, order.getMemberId(), giftCount, order.getId());
    }

    private void settleWholeOrderCommission(PtPrivateOrderEntity order, BigDecimal paidAmount) {
        privateSettlementService.settleSales(order, paidAmount, null);
    }

    private Long requiredLong(Object value, String label) {
        Long result = optionalLong(value, label);
        if (result == null) {
            throw new RRException("请选择" + label);
        }
        return result;
    }

    private Long optionalLong(Object value, String label) {
        if (value == null || value.toString().trim().isEmpty()) {
            return null;
        }
        try {
            long result = Long.parseLong(value.toString().trim());
            if (result <= 0) {
                throw new NumberFormatException();
            }
            return result;
        } catch (NumberFormatException e) {
            throw new RRException(label + "参数不正确");
        }
    }

    private int requiredManualPayMethod(Object value) {
        if (value == null) throw new RRException("请选择支付方式");
        int code;
        try { code = Integer.parseInt(value.toString().trim()); }
        catch (NumberFormatException ex) { throw new RRException("支付方式不正确"); }
        // 与客户端 1/2/3/4 支付码分开，收支报表据此识别后台手工收款。
        if (code != 12 && code != 15 && code != 16 && code != 17)
            throw new RRException("支付方式不正确");
        return code;
    }

    private BigDecimal requiredAmount(Object value, String label) {
        if (value == null || value.toString().trim().isEmpty()) {
            throw new RRException("请输入" + label);
        }
        try {
            BigDecimal amount = value instanceof BigDecimal ? (BigDecimal) value
                    : new BigDecimal(value.toString().trim());
            if (amount.stripTrailingZeros().scale() > 2 || amount.compareTo(BigDecimal.ZERO) < 0
                    || amount.compareTo(MAX_MANUAL_AMOUNT) > 0) {
                throw new RRException(label + "须为0至99999999.99，且最多两位小数");
            }
            return amount.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new RRException(label + "格式不正确");
        }
    }

    private BigDecimal optionalAmount(Object value, String label, BigDecimal fallback) {
        if (value == null || value.toString().trim().isEmpty()) {
            return fallback;
        }
        return requiredAmount(value, label);
    }

    private Date parsePurchasedAt(Object value) {
        if (value == null || value.toString().trim().isEmpty()) {
            return new Date();
        }
        String raw = value.toString().trim();
        try {
            LocalDateTime ldt;
            if (raw.length() == 10) {
                ldt = LocalDate.parse(raw, DateTimeFormatter.ofPattern("yyyy-MM-dd")).atStartOfDay();
            } else if (raw.length() == 16) {
                ldt = LocalDateTime.parse(raw, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            } else {
                ldt = LocalDateTime.parse(raw, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            }
            return Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant());
        } catch (DateTimeParseException ex) {
            throw new RRException("购买时间格式不正确，请使用 yyyy-MM-dd HH:mm:ss");
        }
    }

    private BigDecimal normalizeRefundAmount(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0
                || value.compareTo(MAX_MANUAL_AMOUNT) > 0) {
            throw new RRException("退款登记金额须大于0且不超过99999999.99");
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new RRException("退款登记金额最多保留两位小数");
        }
    }

    private BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2)
                : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizeRefundRemark(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String remark = value.trim();
        if (remark.length() > 200) {
            throw new RRException("退款登记备注不能超过200个字符");
        }
        return remark;
    }

    private String buildManualRemark(Object value) {
        String suffix = value == null ? "" : value.toString().trim();
        String remark = suffix.isEmpty() ? "后台手工新增" : "后台手工新增：" + suffix;
        if (remark.length() > 255) {
            throw new RRException("备注不能超过247个字符");
        }
        return remark;
    }

    private String genOrderNo() {
        return "PT" + OrderNoGenerator.getOrderIdByTime() + ConfigConstant.PT_PRIVATE_ORDER_TYPE;
    }

    private String text(Object value) {
        return value == null ? null : value.toString();
    }

    private int number(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }
}
