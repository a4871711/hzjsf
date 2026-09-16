package com.dlc.modules.api.service.impl;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.service.PrivateSettlementService;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
    private static final BigDecimal SALES_RATE = new BigDecimal("5");
    @Autowired private PrivateSettlementDao dao;
    @Autowired private PtPrivateOrderDao orderDao;
    @Autowired private PtMemberPrivateBenefitDao benefitDao;
    @Autowired private SysCoachTradeDetailService tradeService;

    @Override
    public void snapshot(PtPrivateOrderEntity order, PtProduct product) {
        int mode=product.getSettlementMode()==null ? 1 : product.getSettlementMode();
        int limitType=product.getLessonLimitType()==null ? 1 : product.getLessonLimitType();
        if(mode!=1 && mode!=2 || limitType!=1 && limitType!=2 || mode!=2 && limitType==2)
            throw new RRException("商品结算方式或次数限制不正确");
        PrivateSettlementRules.periods(mode,product.getSettlementCycleConfig(),product.getValidityDays());
        order.setSettlementVersion(1); order.setSettlementMode(mode);
        order.setSettlementCycleConfig(product.getSettlementCycleConfig()); order.setLessonLimitType(limitType);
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
        BigDecimal rate=requireGrade(apt.getCoachId());
        if(Integer.valueOf(2).equals(order.getSettlementMode())) {
            if(benefit.getExpireAt()!=null && !lessonAt(apt).before(benefit.getExpireAt()))
                throw new RRException("该上课时间超出已付款开放的课程有效期，请先完成续期付款");
            List<Map<String,Object>> cycles=dao.cycles(order.getId());
            if(cycles.isEmpty()) cycles=startCycles(order,apt);
            Date lessonAt=lessonAt(apt);
            for(Map<String,Object> cycle:cycles) {
                if(!lessonAt.before(date(cycle,"startAt")) && lessonAt.before(date(cycle,"endAt"))) {
                    if(number(cycle,"status")!=0) throw new RRException("该授课日期的周期已结算，不能重复追加课时");
                    return true;
                }
            }
            throw new RRException("上课日期不在课程结算有效期内");
        }
        if(order.getLessonCount()==null || order.getLessonCount()<=0) throw new RRException("订单总课时异常，无法结算");
        // 一次预约计一节授课量；新订单不按时长折算多节。
        BigDecimal basis=money(order.getPaidAmount()).divide(BigDecimal.valueOf(order.getLessonCount()),8,RoundingMode.HALF_UP);
        BigDecimal amount=basis.multiply(rate).divide(HUNDRED,2,RoundingMode.HALF_UP);
        String tradeNo="PT_LESSON_"+apt.getId();
        saveDetail(order,apt.getBenefitId(),null,apt.getId(),apt.getCoachId(),apt.getStoreId(),1,1,rate,amount,tradeNo);
        saveTrade(order,apt.getCoachId(),amount,basis,rate,tradeNo,"按节授课等级提成");
        return true;
    }

    private List<Map<String,Object>> startCycles(PtPrivateOrderEntity order,PtPrivateAppointmentEntity apt) {
        JSONArray configs=PrivateSettlementRules.periods(2,order.getSettlementCycleConfig(),order.getValidityDays());
        LocalDate start=LocalDate.parse(apt.getAppointmentDate());
        Date first=atStart(start);
        List<Map<String,Object>> result=new ArrayList<>();
        BigDecimal assigned=BigDecimal.ZERO;
        for(int i=0;i<configs.size();i++) {
            JSONObject config=configs.getJSONObject(i);
            LocalDate end=start.plusDays(config.getIntValue("days"));
            BigDecimal amount=i==configs.size()-1 ? money(order.getPaidAmount()).subtract(assigned)
                : money(order.getPaidAmount()).multiply(config.getBigDecimal("amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN);
            assigned=assigned.add(amount);
            Map<String,Object> row=new LinkedHashMap<>();
            row.put("orderId",order.getId()); row.put("benefitId",apt.getBenefitId());
            row.put("cycleNo",i+1); row.put("totalCycles",configs.size()); row.put("startAt",atStart(start)); row.put("endAt",atStart(end));
            row.put("amountPercent",config.getBigDecimal("amountPercent")); row.put("periodAmount",amount);
            row.put("standardLessonCount",config.getInteger("standardLessonCount"));
            row.put("commissionRate",config.getBigDecimal("commissionRate"));
            row.put("belowStandardLessonFee",config.getBigDecimal("belowStandardLessonFee")); row.put("status",0);
            dao.insertCycle(row); result.add(row); start=end;
        }
        Date accessEnd=atStart(start);
        Integer paidAccessDays=dao.paidAccessDays(order.getId());
        if(paidAccessDays!=null) {
            if(paidAccessDays<=0) throw new RRException("分期订单尚未付款开放课程有效期");
            accessEnd=atStart(LocalDate.parse(apt.getAppointmentDate()).plusDays(paidAccessDays));
        }
        // 周期表预排全合同；会员可用期另按已付款账单开放，不因结算排期提前解锁未来权益。
        dao.startOrder(order.getId(),apt.getBenefitId(),first,accessEnd);
        return result;
    }

    @Override
    public void settleSales(PtPrivateOrderEntity order,BigDecimal receivedAmount,String paymentKey) {
        if(order==null || order.getCoachId()==null || Integer.valueOf(1).equals(order.getOrderSource())) return;
        // 使用真实到账增量；分期按账单键幂等，绝不按应付总额提前记收入。
        String tradeNo="PT_SALE_"+order.getId()+(paymentKey==null ? "" : "_"+paymentKey);
        BigDecimal received=money(receivedAmount);
        if(received.compareTo(BigDecimal.ZERO)<0) throw new RRException("销售实收金额不可为负数");
        PtPrivateOrderEntity latest=orderDao.selectByIdForUpdate(order.getId());
        if(latest==null) throw new RRException("销售订单不存在");
        if(dao.countTrade(tradeNo)>0) return;
        // 累计实付只舍入一次，再扣已经发过的销售收入；分期最后一笔自动吸收分币尾差。
        BigDecimal target=money(latest.getPaidAmount()).multiply(SALES_RATE).divide(HUNDRED,2,RoundingMode.HALF_UP);
        BigDecimal already=money(dao.sumSalesIncome(order.getCoachId(),order.getOrderNo()));
        BigDecimal increment=target.subtract(already).max(BigDecimal.ZERO);
        saveTrade(order,order.getCoachId(),increment,received,SALES_RATE,tradeNo,"私教销售提成5%");
    }

    @Override
    public void settleDue(Long benefitId) {
        PtMemberPrivateBenefitEntity benefit=benefitDao.selectForUpdate(benefitId);
        if(benefit==null || Integer.valueOf(5).equals(benefit.getStatus())) return;
        PtPrivateOrderEntity order=orderDao.selectByIdForUpdate(benefit.getOrderId());
        if(order==null || order.getSettlementClosedAt()!=null || !Integer.valueOf(1).equals(order.getSettlementVersion())) return;
        // 分期未结清只记录授课、不发周期提成；退款登记另走已到账基数的即时关账。
        if (!Integer.valueOf(2).equals(order.getPayStatus()) || order.getPayableAmount()==null
                || money(order.getPaidAmount()).compareTo(order.getPayableAmount())<0) return;
        Date now=now();
        for(Map<String,Object> cycle:dao.cycles(order.getId())) {
            if(number(cycle,"status")!=0 || settlementDueAt(date(cycle,"endAt")).after(now)) continue;
            // 未签课不能自动视为已完成，也不能先关周期再让管理员补签造成漏结。
            if(dao.pendingLessons(order.getId(),date(cycle,"endAt"))>0) continue;
            settleCycle(order,cycle,date(cycle,"endAt"));
        }
    }

    @Override public List<Long> dueBenefitIds() { return dao.dueBenefitIds(); }

    private void settleCycle(PtPrivateOrderEntity order,Map<String,Object> cycle,Date cutoff) {
        // 正常结算已收齐；退款关账使用累计实收，不减退费金额。已结算周期不会进入此分支。
        BigDecimal periodAmount = periodAmount(order, cycle);
        dao.updatePeriodAmount(id(cycle,"id"), periodAmount);
        cycle.put("periodAmount", periodAmount);
        List<Map<String,Object>> stats=dao.lessonStats(order.getId(),date(cycle,"startAt"),cutoff);
        int total=0;
        for(Map<String,Object> stat:stats) total+=number(stat,"lessonCount");
        Map<Long,List<Map<String,Object>>> byCoach=new LinkedHashMap<>();
        for(Map<String,Object> stat:stats) {
            Long coachId=id(stat,"coachId");
            if(coachId==null || id(stat,"storeId")==null) throw new RRException("周期授课教练或门店缺失，无法结算");
            if(!byCoach.containsKey(coachId)) byCoach.put(coachId,new ArrayList<Map<String,Object>>());
            byCoach.get(coachId).add(stat);
        }
        for(Map.Entry<Long,List<Map<String,Object>>> entry:byCoach.entrySet()) {
            Long coachId=entry.getKey(); List<Map<String,Object>> stores=entry.getValue();
            int coachLessons=0;
            for(Map<String,Object> stat:stores) coachLessons+=number(stat,"lessonCount");
            BigDecimal grade=requireGrade(coachId),basis=decimal(cycle,"periodAmount");
            BigDecimal coachAmount;
            if(total<number(cycle,"standardLessonCount")) coachAmount=decimal(cycle,"belowStandardLessonFee").multiply(BigDecimal.valueOf(coachLessons));
            else coachAmount=basis.multiply(decimal(cycle,"commissionRate")).divide(HUNDRED,12,RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(coachLessons)).divide(BigDecimal.valueOf(total),12,RoundingMode.HALF_UP)
                    .multiply(grade).divide(HUNDRED,2,RoundingMode.HALF_UP);
            coachAmount=coachAmount.setScale(2,RoundingMode.HALF_UP);
            BigDecimal allocated=BigDecimal.ZERO;
            // 结算主体是教练；先确定教练总额，再分配门店，最后门店吸收尾差。
            for(int i=0;i<stores.size();i++) {
                Map<String,Object> stat=stores.get(i); int lessons=number(stat,"lessonCount"); Long storeId=id(stat,"storeId");
                BigDecimal amount=i==stores.size()-1?coachAmount.subtract(allocated):coachAmount.multiply(BigDecimal.valueOf(lessons))
                        .divide(BigDecimal.valueOf(coachLessons),2,RoundingMode.DOWN);
                allocated=allocated.add(amount);
                String tradeNo="PT_MONTHLY_"+id(cycle,"id")+"_"+coachId+"_"+storeId;
                saveDetail(order,id(cycle,"benefitId"),id(cycle,"id"),null,coachId,storeId,lessons,2,grade,amount,tradeNo);
                saveTrade(order,coachId,amount,basis,grade,tradeNo,"第"+number(cycle,"cycleNo")+"期课程提成");
            }
        }
        // 零授课同样结束本周期，但不虚构教练或0元收入记录。
        dao.finishCycle(id(cycle,"id"),1);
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
        Date now=benefit!=null && number(benefit,"status")==5 && benefit.get("pauseStartedAt")!=null
                ? date(benefit,"pauseStartedAt") : now();
        if(Integer.valueOf(1).equals(order.getSettlementVersion()) && order.getSettlementClosedAt()==null) {
            for(Map<String,Object> cycle:dao.cycles(orderId)) {
                if(number(cycle,"status")!=0) continue;
                if(date(cycle,"startAt").after(now)) dao.finishCycle(id(cycle,"id"),2);
                else settleCycle(order,cycle,date(cycle,"endAt").before(now)?date(cycle,"endAt"):now);
            }
        }
        // 退费登记结束课程；理论基数仍是原周期实付分摊，销售退费由其它收入人工登记。
        dao.cancelAppointments(orderId); dao.closeBenefits(orderId);
        dao.closeInstallmentBills(orderId); dao.closeInstallments(orderId); dao.closeOrder(orderId);
    }

    @Override public void extendPausedCycles(List<Long> benefitIds) { dao.extendPausedCycles(benefitIds); }
    @Override public void assertAdjustable(List<Long> benefitIds) {
        if(dao.countMultiCycle(benefitIds)>0) throw new RRException("包多月课程按既定周期结算，不支持批量调整课时或有效期；可使用请假顺延");
    }

    /** 各期先截到分，最后一期吸收尾差，避免低价多期出现负数或占比加总不等于实付。 */
    private BigDecimal periodAmount(PtPrivateOrderEntity order, Map<String,Object> cycle) {
        BigDecimal paid=money(order.getPaidAmount());
        if (number(cycle,"cycleNo")<number(cycle,"totalCycles"))
            return paid.multiply(decimal(cycle,"amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN);
        JSONArray configs=PrivateSettlementRules.periods(2,order.getSettlementCycleConfig(),order.getValidityDays());
        BigDecimal prior=BigDecimal.ZERO;
        for(int i=0;i<configs.size()-1;i++) prior=prior.add(paid.multiply(configs.getJSONObject(i)
                .getBigDecimal("amountPercent")).divide(HUNDRED,2,RoundingMode.DOWN));
        return paid.subtract(prior);
    }

    private void saveDetail(PtPrivateOrderEntity order,Long benefitId,Long cycleId,Long appointmentId,Long coachId,Long storeId,
                            int lessons,int type,BigDecimal grade,BigDecimal amount,String tradeNo) {
        Map<String,Object> row=new LinkedHashMap<>();
        row.put("orderId",order.getId()); row.put("benefitId",benefitId); row.put("cycleId",cycleId); row.put("appointmentId",appointmentId);
        row.put("coachId",coachId); row.put("storeId",storeId); row.put("lessonCount",lessons); row.put("settlementType",type);
        row.put("gradeRate",grade); row.put("theoreticalAmount",amount); row.put("tradeNo",tradeNo); dao.insertDetail(row);
    }

    private void saveTrade(PtPrivateOrderEntity order,Long coachId,BigDecimal amount,BigDecimal basis,BigDecimal rate,String tradeNo,String reason) {
        SysCoachTradeDetailEntity detail=new SysCoachTradeDetailEntity();
        detail.setCoachId(coachId); detail.setTradeType(1); detail.setMoney(amount); detail.setOrigMoney(basis.setScale(2,RoundingMode.HALF_UP));
        detail.setPercent(rate.doubleValue()); detail.setTransactionNumber(tradeNo); detail.setReason(reason);
        detail.setOrderNo(order.getOrderNo()); detail.setStatus(1); detail.setTransactionTime(now()); detail.setCreateTime(now()); tradeService.save(detail);
    }
    private BigDecimal requireGrade(Long coachId) {
        BigDecimal rate=coachId==null?null:dao.gradeRate(coachId);
        if(!PrivateSettlementRules.validRate(rate)) throw new RRException("教练"+coachId+"的等级授课提成比例未配置，请先在教练等级中设置");
        return rate;
    }
    /** 请假精确顺延课包边界；现金结算统一在边界后的首个零点起执行，避免当天提前结算。 */
    private static Date settlementDueAt(Date endAt) {
        LocalDateTime end = endAt.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
        LocalDate day = end.toLocalDate();
        return atStart(end.toLocalTime().equals(java.time.LocalTime.MIDNIGHT) ? day : day.plusDays(1));
    }
    private static Date lessonAt(PtPrivateAppointmentEntity apt) {
        return Date.from(LocalDateTime.parse(apt.getAppointmentDate()+"T"+apt.getStartTime()).atZone(ZoneId.systemDefault()).toInstant());
    }
    private static Date atStart(LocalDate day) { return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant()); }
    private static Date now() { return Date.from(java.time.Instant.now()); }
    private static BigDecimal money(BigDecimal value) { return value==null?BigDecimal.ZERO.setScale(2):value.setScale(2,RoundingMode.HALF_UP); }
    private static BigDecimal decimal(Map<String,Object> row,String key) { return new BigDecimal(String.valueOf(row.get(key))); }
    private static int number(Map<String,Object> row,String key) { return ((Number)row.get(key)).intValue(); }
    private static Long id(Map<String,Object> row,String key) { return row.get(key)==null?null:((Number)row.get(key)).longValue(); }
    private static Date date(Map<String,Object> row,String key) { return (Date)row.get(key); }
}
