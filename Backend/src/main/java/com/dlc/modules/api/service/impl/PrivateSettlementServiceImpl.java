package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.common.exception.RRException;
import com.dlc.common.utils.PrivateContractDates;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.service.PrivateSettlementService;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 新订单使用版本1结算。旧订单保留原计算器，历史到账不因发布重新计算。
 * 阿里规约：金额使用BigDecimal，日期计算用java.time；Date仅用于既有MyBatis边界。
 * 完课按预约→权益→订单取锁，结算任务按权益→订单取锁，账单与收入流水由同一事务提交。
 */
@Service("privateSettlementService")
public class PrivateSettlementServiceImpl implements PrivateSettlementService {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    // 生产使用当前时间；测试可固定该时钟，立即推进到任意结算边界。
    private Clock clock = Clock.systemDefaultZone();
    @Autowired private PrivateSettlementDao dao;
    @Autowired private PtPrivateOrderDao orderDao;
    @Autowired private PtMemberPrivateBenefitDao benefitDao;
    @Autowired private SysCoachTradeDetailService tradeService;
    @Autowired private SysCoachFeeRuleService coachFeeRuleService;
    // 未确认时保持空值；只阻止基数存在歧义的未达标周期，不猜测应付金额。
    // 兼容旧配置注入；未达标不计等级奖励，此配置不再参与金额计算。
    @Value("${private.monthly.gradeBasis:}")
    private String monthlyGradeBasis = "";

    @Override
    public void snapshot(PtPrivateOrderEntity order, PtProduct product) {
        int mode=PrivateSettlementRules.resolveProductMode(product.getProductTypeId(), product.getSettlementMode());
        int limitType=product.getLessonLimitType()==null ? 1 : product.getLessonLimitType();
        if((mode!=1 && mode!=2 && mode!=3) || (limitType!=1 && limitType!=2) || (mode!=2 && limitType==2))
            throw new RRException("商品结算方式或次数限制不正确");
        JSONArray periods=PrivateSettlementRules.periods(mode,product.getSettlementCycleConfig(),product.getValidityDays());
        order.setSettlementVersion(1); order.setSettlementMode(mode);
        // 新订单只冻结周期长度和实付分摊；旧周期保留课程参数快照，授课提成统一课程加等级。
        JSONArray cycleSnapshot=new JSONArray();
        if (mode==2 && product.getSettlementCycleConfig()!=null && !product.getSettlementCycleConfig().trim().isEmpty()) {
            for (int i=0;i<periods.size();i++) {
                JSONObject source=periods.getJSONObject(i), row=new JSONObject();
                row.put("days",source.getInteger("days")); row.put("amountPercent",source.getBigDecimal("amountPercent"));
                cycleSnapshot.add(row);
            }
        }
        order.setSettlementCycleConfig(cycleSnapshot.isEmpty()?null:cycleSnapshot.toJSONString());
        order.setLessonLimitType(limitType);
    }

    @Override
    public boolean completeLesson(PtPrivateAppointmentEntity apt) {
        PtPrivateOrderEntity snapshot=orderDao.queryObject(apt.getOrderId());
        if(snapshot==null || !Integer.valueOf(1).equals(snapshot.getSettlementVersion())) return false;
        if(Integer.valueOf(1).equals(snapshot.getOrderSource())) return true;
        PtMemberPrivateBenefitEntity benefit=benefitDao.selectForUpdate(apt.getBenefitId());
        if(benefit==null) throw new RRException("课程权益不存在");
        PtPrivateOrderEntity order=orderDao.selectByIdForUpdate(apt.getOrderId());
        if(order.getSettlementClosedAt()!=null) throw new RRException("订单已结束结算，不能继续签课");
        if(Integer.valueOf(2).equals(order.getSettlementMode())) {
            if(PrivateContractDates.expired(benefit.getExpireAt(), LocalDate.parse(apt.getAppointmentDate())))
                throw new RRException("该上课时间超出已付款开放的课程有效期，请先完成续期付款");
            List<Map<String,Object>> cycles=dao.cycles(order.getId());
            if(cycles.isEmpty()) cycles=startCycles(order,apt);
            Date lessonAt=lessonAt(apt);
            for(Map<String,Object> cycle:cycles) {
                if(!lessonAt.before(date(cycle,"startAt")) && lessonAt.before(cycleEnd(cycle, benefit))) {
                    if(number(cycle,"status")!=0) throw new RRException("该授课日期的周期已结算，不能重复追加课时");
                    return true;
                }
            }
            throw new RRException("上课日期不在课程结算有效期内");
        }
        if(Integer.valueOf(3).equals(order.getSettlementMode())) {
            return completeSpecialPackageLesson(order, benefit, apt);
        }
        if(order.getLessonCount()==null || order.getLessonCount()<=0) throw new RRException("订单总课时异常，无法结算");
        BigDecimal rate=requireGrade(apt.getCoachId());
        PtCoachFeeRuleEntity rule=coachFeeRuleService.matchFeeRuleByProductType(apt.getCoachId(),order.getProductTypeId(),apt.getStoreId(),1);
        if (rule == null && Long.valueOf(3L).equals(order.getProductTypeId())) {
            throw new RRException("订单" + order.getId() + "为历史按节结算的包月商品，请配置历史课时提成或核对迁移方案，勿重复配置包月分成");
        }
        // 闭环按节结算：单节本金 = 未结算总金额 ÷ 当前剩余未完结课时（含本次待核销的冻结课时），课时加减或结算金额调整自动均摊闭环。
        BigDecimal totalBasis=settlementBasis(order);
        BigDecimal priorSettled=money(dao.sumSettledBasis(order.getId()));
        BigDecimal unsettledBefore=totalBasis.subtract(priorSettled).max(BigDecimal.ZERO);
        int thisLessons=apt.getLessonCount()==null || apt.getLessonCount()<=0 ? 1 : apt.getLessonCount();
        int remainingBefore;
        if(benefit.getRemainingLessons()==null && benefit.getFrozenLessons()==null) {
            remainingBefore=order.getLessonCount();
        } else {
            int rem=benefit.getRemainingLessons()==null ? 0 : benefit.getRemainingLessons();
            int frz=benefit.getFrozenLessons()==null ? 0 : benefit.getFrozenLessons();
            remainingBefore=rem + frz;
            if(remainingBefore<=0) { remainingBefore=thisLessons; }
        }
        BigDecimal unitBasis;
        BigDecimal consumedBasis;
        if(thisLessons >= remainingBefore) {
            consumedBasis=unsettledBefore.setScale(2,RoundingMode.HALF_UP);
            unitBasis=unsettledBefore.divide(BigDecimal.valueOf(thisLessons),8,RoundingMode.HALF_UP);
        } else {
            unitBasis=unsettledBefore.divide(BigDecimal.valueOf(remainingBefore),8,RoundingMode.HALF_UP);
            consumedBasis=unitBasis.multiply(BigDecimal.valueOf(thisLessons)).setScale(2,RoundingMode.HALF_UP)
                    .min(unsettledBefore);
        }
        BigDecimal settledAfter=priorSettled.add(consumedBasis).setScale(2,RoundingMode.HALF_UP);
        BigDecimal unsettledAfter=totalBasis.subtract(settledAfter).max(BigDecimal.ZERO).setScale(2,RoundingMode.HALF_UP);
        LessonCommissionCalculator.Result calculated=LessonCommissionCalculator.calculateFromBasis(
                unitBasis,thisLessons,rule,rate);
        String tradeNo="PT_LESSON_"+apt.getId();
        Map<String,Object> detail=settlementDetail(order,apt.getBenefitId(),null,apt.getId(),
                apt.getCoachId(),apt.getStoreId(),thisLessons,1,rate,calculated.getTotal(),tradeNo);
        detail.put("courseRate",calculated.getCourseRate());
        detail.put("courseAmount",calculated.getCourseAmount());
        detail.put("gradeAmount",calculated.getGradeAmount());
        detail.put("settledBasis",consumedBasis);
        detail.put("orderSettledBasisTotal",settledAfter);
        detail.put("orderUnsettledBasis",unsettledAfter);
        putLessonSnapshot(detail,benefit,order,remainingBefore,thisLessons);
        dao.insertDetail(detail);
        BigDecimal combinedRate=calculated.getCourseRate()==null?null:calculated.getCourseRate().add(rate);
        saveTrade(order,apt.getCoachId(),calculated.getTotal(),calculated.getBasis(),combinedRate,tradeNo,"按节课程分成+等级提成");
        return true;
    }

    /** 特殊节次套餐（含体验服务与特殊节次套餐）：按周期阶梯固定单价结算，合同有效期变更全部并入最后一个结算周期。 */
    private boolean completeSpecialPackageLesson(PtPrivateOrderEntity order, PtMemberPrivateBenefitEntity benefit,
                                                 PtPrivateAppointmentEntity apt) {
        PtCoachFeeRuleEntity rule=coachFeeRuleService.matchFeeRuleByProductType(
                apt.getCoachId(),order.getProductTypeId(),apt.getStoreId(),4);
        if(rule==null || rule.getSpecialCycleConfig()==null || rule.getSpecialCycleConfig().trim().isEmpty()) {
            throw new RRException("缺少该教练在上课门店的特殊节次套餐课时提成规则，请先配置");
        }
        List<SpecialPackageCommissionCalculator.CycleRule> cycles=
                SpecialPackageCommissionCalculator.parseAndValidate(rule.getSpecialCycleConfig());
        LocalDate lessonDate=apt.getAppointmentDate()==null
                ? LocalDate.now(clock) : LocalDate.parse(apt.getAppointmentDate());
        LocalDate anchorDate;
        if(order.getSettlementStartedAt()!=null) {
            anchorDate=toLocalDate(order.getSettlementStartedAt());
        } else if(benefit.getEffectiveAt()!=null) {
            LocalDate eff=toLocalDate(benefit.getEffectiveAt());
            anchorDate=eff.isAfter(lessonDate) ? lessonDate : eff;
            dao.markSettlementStarted(order.getId(),atStart(anchorDate));
        } else {
            anchorDate=lessonDate;
            dao.markSettlementStarted(order.getId(),atStart(anchorDate));
        }
        SpecialPackageCommissionCalculator.CycleMatch match=
                SpecialPackageCommissionCalculator.resolveCycle(anchorDate,lessonDate,cycles);
        String startDateStr=match.getCycleNo()==1 ? null : match.getCycleStart().toString();
        String endDateStr=match.getCycleEnd()==null ? null : match.getCycleEnd().toString();
        int priorLessons=dao.countSpecialCycleLessons(order.getId(),startDateStr,endDateStr,apt.getId());
        int thisLessons=apt.getLessonCount()==null || apt.getLessonCount()<=0 ? 1 : apt.getLessonCount();
        BigDecimal fee=SpecialPackageCommissionCalculator.calculateFee(match.getRule(),priorLessons,thisLessons);
        int lessonSeq=priorLessons + 1;
        String remark="第"+match.getCycleNo()+"周期第"+lessonSeq+"节（前"+match.getRule().getThresholdLessons()
                +"节¥"+match.getRule().getInThresholdFee().stripTrailingZeros().toPlainString()
                +"/节，超出¥"+match.getRule().getOverThresholdFee().stripTrailingZeros().toPlainString()+"/节）";
        String tradeNo="PT_LESSON_"+apt.getId();
        Map<String,Object> detail=settlementDetail(order,apt.getBenefitId(),null,apt.getId(),
                apt.getCoachId(),apt.getStoreId(),thisLessons,3,BigDecimal.ZERO.setScale(2),fee,tradeNo);
        detail.put("courseRate",null);
        detail.put("courseAmount",fee);
        detail.put("gradeAmount",BigDecimal.ZERO.setScale(2));
        detail.put("cycleNo",match.getCycleNo());
        detail.put("cycleLessonSeq",lessonSeq);
        detail.put("remark",remark);
        int specialRemaining=(benefit.getRemainingLessons()==null?0:benefit.getRemainingLessons())
                +(benefit.getFrozenLessons()==null?0:benefit.getFrozenLessons());
        putLessonSnapshot(detail,benefit,order,Math.max(specialRemaining,thisLessons),thisLessons);
        dao.insertDetail(detail);
        saveTrade(order,apt.getCoachId(),fee,fee,null,tradeNo,"特殊节次套餐授课提成："+remark);
        return true;
    }

    private List<Map<String,Object>> startCycles(PtPrivateOrderEntity order,PtPrivateAppointmentEntity apt) {
        JSONArray configs=PrivateSettlementRules.periods(2,order.getSettlementCycleConfig(),order.getValidityDays());
        LocalDate start=LocalDate.parse(apt.getAppointmentDate());
        Date first=atStart(start);
        List<Map<String,Object>> result=new ArrayList<>();
        BigDecimal assigned=BigDecimal.ZERO;
        int adjustDays=order.getSettlementAdjustDays()==null?0:order.getSettlementAdjustDays();
        long pauseSeconds=order.getSettlementPauseSeconds()==null?0L:order.getSettlementPauseSeconds();
        BigDecimal orderBasis=settlementBasis(order);
        for(int i=0;i<configs.size();i++) {
            JSONObject config=configs.getJSONObject(i);
            int days=config.getIntValue("days")+(i==configs.size()-1?adjustDays:0);
            if (days<=0) throw new RRException("有效期调整后最后结算周期不足一天");
            LocalDate end=start.plusDays(days);
            BigDecimal amount=i==configs.size()-1 ? orderBasis.subtract(assigned).max(BigDecimal.ZERO)
                : orderBasis.multiply(config.getBigDecimal("amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN);
            assigned=assigned.add(amount);
            Map<String,Object> row=new LinkedHashMap<>();
            row.put("orderId",order.getId()); row.put("benefitId",apt.getBenefitId());
            // 建周期前累计的请假补入第一期，后续期整体顺延，保持相邻周期首尾衔接。
            Date cycleStart=Date.from(atStart(start).toInstant().plusSeconds(i==0?0L:pauseSeconds));
            Date cycleEnd=Date.from(atStart(end).toInstant().plusSeconds(pauseSeconds));
            row.put("cycleNo",i+1); row.put("totalCycles",configs.size()); row.put("startAt",cycleStart); row.put("endAt",cycleEnd);
            row.put("amountPercent",config.getBigDecimal("amountPercent")); row.put("periodAmount",amount);
            row.put("standardLessonCount",config.getInteger("standardLessonCount"));
            row.put("commissionRate",config.getBigDecimal("commissionRate"));
            row.put("belowStandardLessonFee",config.getBigDecimal("belowStandardLessonFee")); row.put("status",0);
            dao.insertCycle(row); result.add(row); start=end;
        }
        Date accessEnd=Date.from(atStart(start).toInstant().plusSeconds(pauseSeconds));
        Integer paidAccessDays=dao.paidAccessDays(order.getId());
        if(paidAccessDays!=null) {
            if(paidAccessDays<=0) throw new RRException("分期订单尚未付款开放课程有效期");
            boolean fullyPaid=Integer.valueOf(2).equals(order.getPayStatus())
                    && money(order.getPaidAmount()).compareTo(money(order.getPayableAmount()))>=0;
            accessEnd=Date.from(atStart(LocalDate.parse(apt.getAppointmentDate())
                    .plusDays(paidAccessDays+(fullyPaid?adjustDays:0))).toInstant().plusSeconds(pauseSeconds));
        }
        // 周期表预排全合同；会员可用期另按已付款账单开放，不因结算排期提前解锁未来权益。
        dao.startOrder(order.getId(),apt.getBenefitId(),first,accessEnd);
        return result;
    }

    @Override
    public void settleSales(PtPrivateOrderEntity order,BigDecimal receivedAmount,String paymentKey) {
        if(order==null || Integer.valueOf(1).equals(order.getOrderSource())) return;
        // 使用真实到账增量；分期按账单键幂等，绝不按应付总额提前记收入。
        String tradeNo="PT_SALE_"+order.getId()+(paymentKey==null ? "" : "_"+paymentKey);
        if(receivedAmount==null)throw new RRException("销售实收金额不能为空");
        BigDecimal received=money(receivedAmount);
        if(received.compareTo(BigDecimal.ZERO)<0) throw new RRException("销售实收金额不可为负数");
        PtPrivateOrderEntity latest=orderDao.selectByIdForUpdate(order.getId());
        if(latest==null) throw new RRException("销售订单不存在");
        // 与后台销售人变更共用订单行锁，付款后按锁内的当前销售人归属。
        if(latest.getCoachId()==null) return;
        if(dao.countTrade(tradeNo)>0) return;
        PtCoachFeeRuleEntity rule=coachFeeRuleService.matchFeeRuleByProductType(
                latest.getCoachId(),latest.getProductTypeId(),latest.getStoreId(),2);
        if(rule==null || !PrivateSettlementRules.validRate(rule.getCommissionRate())) {
            // 收款成功不能因提成缺配回滚；保留本次收款及销售人快照，进入待补结队列而非默默漏发。
            SysCoachTradeDetailEntity pending=new SysCoachTradeDetailEntity();
            pending.setCoachId(latest.getCoachId()); pending.setTradeType(1); pending.setMoney(BigDecimal.ZERO.setScale(2));
            pending.setOrigMoney(received); pending.setTransactionNumber(tradeNo); pending.setOrderNo(latest.getOrderNo());
            pending.setStatus(0); pending.setReason("销售提成待结算：缺少有效的销售分成规则");
            pending.setTransactionTime(now()); pending.setCreateTime(now()); tradeService.save(pending);
            return;
        }
        BigDecimal rate=rule.getCommissionRate();
        // 销售提成按订单结算金额计算（默认等于实收金额）；分期订单按本次实收占应付比例折算结算基数。
        BigDecimal target;
        BigDecimal already=money(dao.sumSalesIncomeByRate(latest.getOrderNo(),latest.getCoachId(),rate));
        if(paymentKey==null) {
            BigDecimal salesBasis=latest.getSettlementAmount()!=null ? money(latest.getSettlementAmount()) : received;
            target=salesBasis.multiply(rate).divide(HUNDRED,2,RoundingMode.HALF_UP);
        } else {
            BigDecimal receivedWithSales=money(dao.sumSalesReceivedByRate(latest.getOrderNo(),latest.getCoachId(),rate)).add(received);
            BigDecimal basisForRate=receivedWithSales;
            if(latest.getSettlementAmount()!=null && latest.getPayableAmount()!=null && latest.getPayableAmount().signum()>0) {
                basisForRate=receivedWithSales.multiply(money(latest.getSettlementAmount()))
                        .divide(money(latest.getPayableAmount()),8,RoundingMode.HALF_UP);
            }
            target=basisForRate.multiply(rate).divide(HUNDRED,2,RoundingMode.HALF_UP);
        }
        BigDecimal increment=target.subtract(already).max(BigDecimal.ZERO);
        saveTrade(latest,latest.getCoachId(),increment,received,rate,tradeNo,"私教销售提成（配置比例"+rate.stripTrailingZeros().toPlainString()+"%）");
    }

    @Override
    public void settleDue(Long benefitId) {
        PtMemberPrivateBenefitEntity benefit=benefitDao.selectForUpdate(benefitId);
        if(benefit==null || Integer.valueOf(5).equals(benefit.getStatus())) return;
        // 计划开始已到但扫描尚未切状态时，先等待请假处理，避免按顺延前的周期边界结算。
        if (benefit.getPauseStartedAt() != null
                && !benefit.getPauseStartedAt().toInstant().isAfter(clock.instant())) return;
        PtPrivateOrderEntity order=orderDao.selectByIdForUpdate(benefit.getOrderId());
        if(order==null || order.getSettlementClosedAt()!=null || !Integer.valueOf(1).equals(order.getSettlementVersion())) return;
        // 分期未结清只记录授课、不发周期提成；退款登记另走已到账基数的即时关账。
        if (!Integer.valueOf(2).equals(order.getPayStatus()) || order.getPayableAmount()==null
                || money(order.getPaidAmount()).compareTo(order.getPayableAmount())<0) return;
        Date now=now();
        for(Map<String,Object> cycle:dao.cycles(order.getId())) {
            Date endAt = cycleEnd(cycle, benefit);
            if(number(cycle,"status")!=0 || settlementDueAt(endAt).after(now)) continue;
            // 未签课不能自动视为已完成，也不能先关周期再让管理员补签造成漏结。
            if(dao.pendingLessons(order.getId(),endAt)>0) continue;
            settleCycle(order,cycle,endAt);
        }
    }

    @Override public List<Long> dueBenefitIds() { return dao.dueBenefitIds(now()); }

    private void settleCycle(PtPrivateOrderEntity order,Map<String,Object> cycle,Date cutoff) {
        // 正常结算已收齐；退款关账使用累计实收，不减退费金额。已结算周期不会进入此分支。
        BigDecimal periodAmount=periodAmount(order,cycle);
        List<Map<String,Object>> stats=dao.lessonStats(order.getId(),date(cycle,"startAt"),cutoff);
        int total=0;
        Map<Long,List<Map<String,Object>>> byCoach=new LinkedHashMap<>();
        for(Map<String,Object> stat:stats) {
            Long coachId=id(stat,"coachId");
            if(coachId==null || id(stat,"storeId")==null || number(stat,"lessonCount")<=0)
                throw new RRException("周期授课教练、门店或课时缺失，无法结算");
            total+=number(stat,"lessonCount");
            if(!byCoach.containsKey(coachId))byCoach.put(coachId,new ArrayList<Map<String,Object>>());
            byCoach.get(coachId).add(stat);
        }
        // 先验证整期所有门店，再产生任何收入；一个门店缺配不能留下部分已发的周期。
        Map<Long,List<MonthlyGradeCommissionCalculator.Result>> plans=new LinkedHashMap<>();
        for(Map.Entry<Long,List<Map<String,Object>>> entry:byCoach.entrySet()) {
            Long coachId=entry.getKey(); BigDecimal grade=requireGrade(coachId);
            List<MonthlyGradeCommissionCalculator.Result> parts=new ArrayList<>();
            for(Map<String,Object> stat:entry.getValue()) {
                PtCoachFeeRuleEntity rule=monthlyCourseRule(order,cycle,coachId,id(stat,"storeId"));
                MonthlyGradeCommissionCalculator.GradeBasis policy=monthlyPolicy(total,rule.getStandardLessonCount(),grade);
                parts.add(MonthlyGradeCommissionCalculator.calculate(periodAmount,number(stat,"lessonCount"),total,
                        rule.getStandardLessonCount(),rule.getCommissionRate(),rule.getBelowStandardLessonFee(),grade,policy));
            }
            plans.put(coachId,MonthlyGradeCommissionCalculator.allocateForCoach(parts));
        }
        dao.updatePeriodAmount(id(cycle,"id"),periodAmount);cycle.put("periodAmount",periodAmount);
        for(Map.Entry<Long,List<Map<String,Object>>> entry:byCoach.entrySet()) {
            Long coachId=entry.getKey(); List<Map<String,Object>> stores=entry.getValue();
            for(int i=0;i<stores.size();i++) {
                Map<String,Object> stat=stores.get(i);Long storeId=id(stat,"storeId");
                MonthlyGradeCommissionCalculator.Result calculated=plans.get(coachId).get(i);
                String tradeNo="PT_MONTHLY_"+id(cycle,"id")+"_"+coachId+"_"+storeId;
                Map<String,Object> detail=settlementDetail(order,id(cycle,"benefitId"),id(cycle,"id"),null,
                        coachId,storeId,number(stat,"lessonCount"),2,calculated.getGradeRate(),calculated.getTotal(),tradeNo);
                detail.put("courseRate",calculated.getCourseRate());detail.put("courseAmount",calculated.getCourseAmount());
                detail.put("gradeAmount",calculated.getGradeAmount());dao.insertDetail(detail);
                BigDecimal rate=calculated.getCourseRate()==null?null:calculated.getCourseRate().add(calculated.getGradeRate());
                String policy=calculated.getCourseRate()!=null?"ACTUAL_SHARE":
                        "NO_GRADE_BELOW_STANDARD";
                saveTrade(order,coachId,calculated.getTotal(),calculated.getBasis(),rate,tradeNo,
                        "第"+number(cycle,"cycleNo")+"期课程分成+等级提成（等级基数策略："+policy+"，基数"
                                +calculated.getGradeBasis().toPlainString()+"元）");
            }
        }
        // 零授课同样结束本周期，但不虚构教练或0元收入记录。
        dao.finishCycle(id(cycle,"id"),1);
    }

    private PtCoachFeeRuleEntity monthlyCourseRule(PtPrivateOrderEntity order,Map<String,Object> cycle,Long coachId,Long storeId) {
        PtCoachFeeRuleEntity rule;
        if(cycle.get("standardLessonCount")!=null) {
            rule=new PtCoachFeeRuleEntity();rule.setStandardLessonCount(number(cycle,"standardLessonCount"));
            rule.setCommissionRate(cycle.get("commissionRate")==null?null:decimal(cycle,"commissionRate"));
            rule.setBelowStandardLessonFee(cycle.get("belowStandardLessonFee")==null?null:decimal(cycle,"belowStandardLessonFee"));
        } else {
            // 新周期按实际授课门店匹配type=3；旧周期保留已冻结的课程阈值、比例和固定费。
            rule=coachFeeRuleService.matchFeeRuleByProductType(coachId,order.getProductTypeId(),storeId,3);
        }
        if(rule==null || rule.getStandardLessonCount()==null || rule.getStandardLessonCount()<=0
                || !PrivateSettlementRules.validRate(rule.getCommissionRate())
                || rule.getBelowStandardLessonFee()==null || rule.getBelowStandardLessonFee().signum()<0)
            throw new RRException("教练"+coachId+"在门店"+storeId+"缺少有效的包月课时分成规则");
        return rule;
    }

    private MonthlyGradeCommissionCalculator.GradeBasis monthlyPolicy(int total,int standard,BigDecimal grade) {
        // 未达标只结固定课时费，不再等待或使用旧的等级奖励基数配置。
        return total >= standard ? MonthlyGradeCommissionCalculator.GradeBasis.ACTUAL_SHARE
                : MonthlyGradeCommissionCalculator.GradeBasis.NO_GRADE_BELOW_STANDARD;
    }

    @Override
    public void lockRefundScope(Long orderId) {
        dao.lockAppointments(orderId); dao.lockBenefitByOrder(orderId);
    }

    @Override
    public void closeForRefund(Long orderId) {
        Map<String,Object> benefit=dao.lockBenefitByOrder(orderId);
        PtPrivateOrderEntity order=orderDao.selectByIdForUpdate(orderId);
        if(order==null) throw new RRException("退款订单不存在");
        Date now = now();
        if (benefit != null && benefit.get("pauseStartedAt") != null
                && !date(benefit, "pauseStartedAt").after(now)) {
            now = date(benefit, "pauseStartedAt");
        }
        if(Integer.valueOf(1).equals(order.getSettlementVersion()) && order.getSettlementClosedAt()==null) {
            PtMemberPrivateBenefitEntity contract = new PtMemberPrivateBenefitEntity();
            if (benefit != null && benefit.get("expireAt") != null) contract.setExpireAt(date(benefit,"expireAt"));
            for(Map<String,Object> cycle:dao.cycles(orderId)) {
                if(number(cycle,"status")!=0) continue;
                if(date(cycle,"startAt").after(now)) dao.finishCycle(id(cycle,"id"),2);
                else {
                    Date endAt = cycleEnd(cycle, contract);
                    settleCycle(order,cycle,endAt.before(now)?endAt:now);
                }
            }
        }
        // 退费登记结束课程；理论基数仍是原周期实付分摊，销售退费由其它收入人工登记。
        dao.cancelAppointments(orderId); dao.closeBenefits(orderId);
        dao.closeInstallmentBills(orderId); dao.closeInstallments(orderId); dao.closeOrder(orderId);
    }

    @Override public void extendPausedCycles(List<Long> benefitIds, String endedAt) {
        dao.extendPausedCycles(benefitIds, endedAt);
        dao.accumulatePreStartPause(benefitIds, endedAt);
    }
    @Override public void adjustFinalCycle(List<Long> benefitIds, int offsetDays) {
        for (Map<String,Object> row : dao.lockFinalCycleAdjustments(benefitIds)) {
            Integer validityDays = row.get("validityDays") == null ? null : number(row,"validityDays");
            JSONArray periods = PrivateSettlementRules.periods(2,
                    (String) row.get("settlementCycleConfig"), validityDays);
            int lastDays = periods.getJSONObject(periods.size()-1).getIntValue("days");
            int adjustedDays = row.get("settlementAdjustDays") == null ? 0 : number(row,"settlementAdjustDays");
            if ((long) lastDays + adjustedDays + offsetDays <= 0) {
                throw new RRException("有效期调整后最后结算周期不足一天");
            }
            if (row.get("cycleStatus") != null) {
                if (number(row,"cycleStatus") != 0) {
                    throw new RRException("最后一期已结算，不能调整有效期");
                }
                Date endAt = date(row,"endAt");
                LocalDateTime newEnd = LocalDateTime.ofInstant(endAt.toInstant(), clock.getZone())
                        .plusDays(offsetDays);
                if (!Date.from(newEnd.atZone(clock.getZone()).toInstant())
                        .after(date(row,"startAt"))) {
                    throw new RRException("有效期调整后最后结算周期不足一天");
                }
            }
        }
        dao.adjustOrderCycleDays(benefitIds,offsetDays);
        dao.adjustFinalCycleEnd(benefitIds,offsetDays);
    }
    @Override public void assertAdjustable(List<Long> benefitIds) {
        if(dao.countMultiCycle(benefitIds)>0) throw new RRException("包多月课程按既定周期结算，不支持批量调整课时");
    }

    @Override
    public void syncOpenCycleAmounts(Long orderId) {
        if(orderId==null) return;
        PtPrivateOrderEntity order=orderDao.selectByIdForUpdate(orderId);
        if(order==null || !Integer.valueOf(1).equals(order.getSettlementVersion())
                || !Integer.valueOf(2).equals(order.getSettlementMode())) return;
        List<Map<String,Object>> cycles=dao.cycles(orderId);
        if(cycles==null || cycles.isEmpty()) return;
        for(Map<String,Object> cycle:cycles) {
            if(number(cycle,"status")!=0) continue;
            BigDecimal newAmount=periodAmount(order,cycle,cycles);
            dao.updatePeriodAmount(id(cycle,"id"),newAmount);
            cycle.put("periodAmount",newAmount);
        }
    }

    /** 各期先截到分，最后一期吸收尾差；以订单结算金额（默认等于实付）拆分，总和严格等于结算金额。 */
    private BigDecimal periodAmount(PtPrivateOrderEntity order, Map<String,Object> cycle) {
        return periodAmount(order, cycle, null);
    }

    private BigDecimal periodAmount(PtPrivateOrderEntity order, Map<String,Object> cycle, List<Map<String,Object>> allCycles) {
        BigDecimal totalBasis=settlementBasis(order);
        int cycleNo=number(cycle,"cycleNo");
        int totalCycles=number(cycle,"totalCycles");
        if(totalCycles<=1) { return totalBasis; }
        if(cycleNo < totalCycles) {
            return totalBasis.multiply(decimal(cycle,"amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN);
        }
        BigDecimal prior=BigDecimal.ZERO;
        if(allCycles!=null && !allCycles.isEmpty()) {
            for(Map<String,Object> other:allCycles) {
                if(number(other,"cycleNo") >= cycleNo) continue;
                if(number(other,"status")!=0) {
                    prior=prior.add(decimal(other,"periodAmount"));
                } else {
                    prior=prior.add(totalBasis.multiply(decimal(other,"amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN));
                }
            }
        } else {
            JSONArray configs=PrivateSettlementRules.periods(2,order.getSettlementCycleConfig(),order.getValidityDays());
            for(int i=0;i<configs.size()-1;i++) {
                prior=prior.add(totalBasis.multiply(configs.getJSONObject(i)
                        .getBigDecimal("amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN));
            }
        }
        return totalBasis.subtract(prior).max(BigDecimal.ZERO);
    }

    private BigDecimal settlementBasis(PtPrivateOrderEntity order) {
        return order.getSettlementAmount()!=null ? money(order.getSettlementAmount()) : money(order.getPaidAmount());
    }

    /** 结算当时的总课时与本节后剩余课时快照；后台再增减课时，历史明细不随之变化。 */
    private void putLessonSnapshot(Map<String,Object> detail,PtMemberPrivateBenefitEntity benefit,PtPrivateOrderEntity order,
                                   int remainingBefore,int thisLessons) {
        Integer total=benefit.getTotalLessons()!=null ? benefit.getTotalLessons() : order.getLessonCount();
        detail.put("orderTotalLessons",total);
        detail.put("remainingLessonsAfter",Math.max(remainingBefore-thisLessons,0));
    }

    private LocalDate toLocalDate(Date d) {
        return d.toInstant().atZone(clock.getZone()).toLocalDate();
    }

    private Map<String,Object> settlementDetail(PtPrivateOrderEntity order,Long benefitId,Long cycleId,Long appointmentId,
                                                Long coachId,Long storeId,int lessons,int type,BigDecimal grade,
                                                BigDecimal amount,String tradeNo) {
        Map<String,Object> row=new LinkedHashMap<>();
        row.put("orderId",order.getId()); row.put("benefitId",benefitId); row.put("cycleId",cycleId); row.put("appointmentId",appointmentId);
        row.put("coachId",coachId); row.put("storeId",storeId); row.put("lessonCount",lessons); row.put("settlementType",type);
        row.put("gradeRate",grade); row.put("theoreticalAmount",amount); row.put("tradeNo",tradeNo);
        return row;
    }

    private void saveTrade(PtPrivateOrderEntity order,Long coachId,BigDecimal amount,BigDecimal basis,BigDecimal rate,String tradeNo,String reason) {
        SysCoachTradeDetailEntity detail=new SysCoachTradeDetailEntity();
        detail.setCoachId(coachId); detail.setTradeType(1); detail.setMoney(amount); detail.setOrigMoney(basis.setScale(2,RoundingMode.HALF_UP));
        detail.setPercent(rate==null?null:rate.doubleValue()); detail.setTransactionNumber(tradeNo); detail.setReason(reason);
        detail.setOrderNo(order.getOrderNo()); detail.setStatus(1); detail.setTransactionTime(now()); detail.setCreateTime(now()); tradeService.save(detail);
    }
    private BigDecimal requireGrade(Long coachId) {
        BigDecimal rate=coachId==null?null:dao.gradeRate(coachId);
        if(!PrivateSettlementRules.validRate(rate)) throw new RRException("教练"+coachId+"的等级授课提成比例未配置，请先在教练等级中设置");
        return rate;
    }
    /** 最后一期覆盖合同到期日全天；中间期仍按原半开区间衔接，避免重复计算授课。 */
    private Date cycleEnd(Map<String,Object> cycle, PtMemberPrivateBenefitEntity benefit) {
        Date endAt = date(cycle,"endAt");
        if (number(cycle,"cycleNo") == number(cycle,"totalCycles") && benefit.getExpireAt() != null) {
            Date contractEnd = atStart(benefit.getExpireAt().toInstant().atZone(clock.getZone())
                    .toLocalDate().plusDays(1));
            if (contractEnd.after(endAt)) return contractEnd;
        }
        return endAt;
    }

    /** 请假精确顺延周期边界；现金结算在边界后的首个零点起执行。 */
    private Date settlementDueAt(Date endAt) {
        LocalDateTime end = endAt.toInstant().atZone(clock.getZone()).toLocalDateTime();
        LocalDate day = end.toLocalDate();
        return atStart(end.toLocalTime().equals(java.time.LocalTime.MIDNIGHT) ? day : day.plusDays(1));
    }
    private Date lessonAt(PtPrivateAppointmentEntity apt) {
        return Date.from(LocalDateTime.parse(apt.getAppointmentDate()+"T"+apt.getStartTime()).atZone(clock.getZone()).toInstant());
    }
    private Date atStart(LocalDate day) { return Date.from(day.atStartOfDay(clock.getZone()).toInstant()); }
    private Date now() { return Date.from(clock.instant()); }
    private static BigDecimal money(BigDecimal value) { return value==null?BigDecimal.ZERO.setScale(2):value.setScale(2,RoundingMode.HALF_UP); }
    private static BigDecimal decimal(Map<String,Object> row,String key) { return new BigDecimal(String.valueOf(row.get(key))); }
    private static int number(Map<String,Object> row,String key) { return ((Number)row.get(key)).intValue(); }
    private static Long id(Map<String,Object> row,String key) { return row.get(key)==null?null:((Number)row.get(key)).longValue(); }
    private Date date(Map<String,Object> row,String key) {
        Object value = row.get(key);
        // MySQL 8 驱动通过 Map 返回 DATETIME 时可能是 LocalDateTime；新建周期内存值仍是 Date。
        // 阿里规约：在数据访问边界转换日期，避免已有周期第二次签课时强转异常。
        if (value instanceof Date) return (Date) value;
        if (value instanceof LocalDateTime) {
            return Date.from(((LocalDateTime) value).atZone(clock.getZone()).toInstant());
        }
        throw new RRException("结算日期数据异常，请联系管理员核对");
    }
}
