package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.service.MonthlyCommissionSettlementService;
import com.dlc.modules.api.vo.PtCoachLessonStat;
import com.dlc.modules.sys.dao.PtCoachMonthlyCommissionRuleDao;
import com.dlc.modules.sys.dao.SysCoachTradeDetailDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.List;

/**
 * 包月提成以订单为结算单元，事务由 api.service.impl 切面统一管理。
 * 先锁权益，再锁订单；核销和到期任务都遵循同一顺序，避免交叉死锁。
 */
@Service("monthlyCommissionSettlementService")
public class MonthlyCommissionSettlementServiceImpl implements MonthlyCommissionSettlementService {

    private static final Logger log = LoggerFactory.getLogger(MonthlyCommissionSettlementServiceImpl.class);

    @Autowired
    private PtMemberPrivateBenefitDao ptMemberPrivateBenefitDao;
    @Autowired
    private PtPrivateOrderDao ptPrivateOrderDao;
    @Autowired
    private PtPrivateAppointmentDao ptPrivateAppointmentDao;
    @Autowired
    private PtCoachMonthlyCommissionRuleDao ptCoachMonthlyCommissionRuleDao;
    @Autowired
    private SysCoachFeeRuleService sysCoachFeeRuleService;
    @Autowired
    private SysCoachTradeDetailDao sysCoachTradeDetailDao;
    @Autowired
    private SysCoachTradeDetailService sysCoachTradeDetailService;

    @Override
    public void settleIfClosed(Long benefitId) {
        if (benefitId == null) {
            throw new RRException("缺少参数：benefitId");
        }
        PtMemberPrivateBenefitEntity benefit = ptMemberPrivateBenefitDao.selectForUpdate(benefitId);
        if (benefit == null) {
            throw new RRException("私教权益不存在");
        }
        if (!Integer.valueOf(2).equals(benefit.getStatus())
                && !Integer.valueOf(3).equals(benefit.getStatus())) {
            return;
        }
        settleClosedBenefit(benefit);
    }

    @Override
    public boolean expireAndSettle(Long benefitId) {
        if (benefitId == null) {
            return false;
        }
        PtMemberPrivateBenefitEntity benefit = ptMemberPrivateBenefitDao.selectForUpdate(benefitId);
        Date now = new Date();
        if (benefit == null || !Integer.valueOf(1).equals(benefit.getStatus())
                || benefit.getExpireAt() == null || !benefit.getExpireAt().before(now)
                || benefit.getFrozenLessons() == null || benefit.getFrozenLessons() != 0) {
            return false;
        }
        if (ptMemberPrivateBenefitDao.markExpired(benefitId) == 0) {
            return false;
        }
        benefit.setStatus(3);
        settleClosedBenefit(benefit);
        return true;
    }

    private void settleClosedBenefit(PtMemberPrivateBenefitEntity benefit) {
        if (benefit.getOrderId() == null || benefit.getProductId() == null
                || ptCoachMonthlyCommissionRuleDao.countMonthlyProduct(benefit.getProductId()) == 0) {
            return;
        }
        PtPrivateOrderEntity order = ptPrivateOrderDao.selectByIdForUpdate(benefit.getOrderId());
        if (order == null || Integer.valueOf(1).equals(order.getOrderSource())
                || Integer.valueOf(1).equals(order.getSettlementVersion())) {
            return;
        }

        List<PtCoachLessonStat> stats =
                ptPrivateAppointmentDao.queryFinishedLessonStats(order.getId());
        int totalFinishedLessons = 0;
        for (PtCoachLessonStat stat : stats) {
            if (stat.getCoachId() != null && stat.getFinishedLessons() != null
                    && stat.getFinishedLessons() > 0) {
                totalFinishedLessons += stat.getFinishedLessons();
            }
        }
        if (totalFinishedLessons <= 0) {
            return;
        }

        BigDecimal paidAmount = order.getPaidAmount() == null
                ? BigDecimal.ZERO : order.getPaidAmount();
        BigDecimal refundAmount = order.getRefundAmount() == null
                ? BigDecimal.ZERO : order.getRefundAmount();
        BigDecimal netAmount = paidAmount.subtract(refundAmount).max(BigDecimal.ZERO);

        for (PtCoachLessonStat stat : stats) {
            if (stat.getCoachId() == null || stat.getFinishedLessons() == null
                    || stat.getFinishedLessons() <= 0) {
                continue;
            }
            PtCoachFeeRuleEntity rule = sysCoachFeeRuleService.matchFeeRule(
                    stat.getCoachId(), order.getProductId(), order.getStoreId(), 3);
            if (rule == null) {
                log.warn("包月课包结束但未匹配到教练提成规则 orderNo={},coachId={},productId={}",
                        order.getOrderNo(), stat.getCoachId(), order.getProductId());
                continue;
            }
            MonthlyCommissionCalculator.Result target = MonthlyCommissionCalculator.calculate(
                    netAmount, stat.getFinishedLessons(), totalFinishedLessons,
                    rule.getStandardLessonCount(), rule.getCommissionRate(),
                    rule.getBelowStandardLessonFee());

            BigDecimal settled = sysCoachTradeDetailDao.sumMonthlyCommissionNet(
                    stat.getCoachId(), order.getOrderNo());
            if (settled == null) {
                settled = BigDecimal.ZERO;
            }
            BigDecimal difference = target.getCommission().subtract(settled)
                    .setScale(2, RoundingMode.HALF_UP);
            if (difference.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            saveAdjustment(benefit, order, stat.getCoachId(), target, difference);
        }
    }

    /**
     * 历史版本可能已经逐节发过包月提成。最终目标高于历史累计时补发，
     * 低于历史累计时用 tradeType=2 记录冲减，收入和提现查询会按退款类型扣回。
     */
    private void saveAdjustment(PtMemberPrivateBenefitEntity benefit,
                                PtPrivateOrderEntity order,
                                Long coachId,
                                MonthlyCommissionCalculator.Result target,
                                BigDecimal difference) {
        SysCoachTradeDetailEntity detail = new SysCoachTradeDetailEntity();
        boolean increase = difference.compareTo(BigDecimal.ZERO) > 0;
        detail.setCoachId(coachId);
        detail.setTradeType(increase ? 1 : 2);
        detail.setMoney(difference.abs());
        detail.setOrigMoney(target.getOriginalAmount());
        detail.setPercent(target.getPercent());
        detail.setTransactionNumber("PT_MONTHLY_FINAL_" + benefit.getId() + "_" + coachId);
        detail.setReason(increase ? "包月课包结束提成补结" : "包月课包结束提成冲减");
        detail.setOrderNo(order.getOrderNo());
        detail.setStatus(1);
        detail.setTransactionTime(new Date());
        detail.setCreateTime(new Date());
        sysCoachTradeDetailService.save(detail);
    }
}
