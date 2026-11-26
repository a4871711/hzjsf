package com.dlc.modules.sys.service.impl;

import com.alibaba.fastjson.JSON;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.service.impl.LessonCommissionCalculator;
import com.dlc.modules.api.service.impl.MonthlyGradeCommissionCalculator;
import com.dlc.modules.api.service.impl.PrivateSettlementRules;
import com.dlc.modules.sys.dao.PrivateSettlementRepairDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.PrivateSettlementRepairService;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

/** 补差以“预览指纹+行锁+唯一业务键”执行；原流水不覆盖，原账单快照完整保存在审计表。 */
@Service("privateSettlementRepairService")
public class PrivateSettlementRepairServiceImpl implements PrivateSettlementRepairService {
    private static final String VERSION="COMPONENTS_20261024";
    private static final BigDecimal HUNDRED=new BigDecimal("100");
    private final PrivateSettlementRepairDao dao;
    private final PrivateSettlementDao settlementDao;
    private final SysCoachFeeRuleService rules;
    private final SysCoachTradeDetailService trades;
    // 兼容旧配置注入；未达标不计等级奖励，此配置不再参与金额计算。
    @Value("${private.monthly.gradeBasis:}")
    private String monthlyGradeBasis = "";

    @Autowired public PrivateSettlementRepairServiceImpl(PrivateSettlementRepairDao dao,PrivateSettlementDao settlementDao,
            SysCoachFeeRuleService rules,SysCoachTradeDetailService trades) {
        this.dao=dao; this.settlementDao=settlementDao; this.rules=rules; this.trades=trades;
    }

    @Override public List<Map<String,Object>> preview(Map<String,Object> scope) {
        Map<String,Object> query=new HashMap<>(scope);
        if(!query.containsKey("offset"))query.put("offset",0);
        if(!query.containsKey("limit"))query.put("limit",200);
        List<Map<String,Object>> result=new ArrayList<>();
        for(Long id:dao.detailCandidates(query)) result.add(previewOne(1,id,query));
        for(Long id:dao.salesCandidates(query)) result.add(previewOne(2,id,query));
        return result;
    }

    private Map<String,Object> previewOne(int type,Long id,Map<String,Object> scope) {
        Map<String,Object> query=query(type,id,scope);
        Map<String,Object> source=type==1?dao.detail(query):dao.sale(query);
        if(source==null)throw new RRException("补差记录不存在或无权查看");
        try { return plan(type,source,false); }
        catch(RRException ex) {
            Map<String,Object> row=base(type,source); row.put("status","blocked"); row.put("reason",ex.getMessage()); return row;
        }
    }

    @Override public Map<String,Object> repair(int type,Long id,String expectedHash,Long operatorId,Map<String,Object> scope) {
        if((type!=1 && type!=2) || id==null || id<=0 || operatorId==null || operatorId<0
                || expectedHash==null || !expectedHash.matches("[0-9a-f]{64}"))throw new RRException("请先预览有效的补差方案");
        Map<String,Object> query=query(type,id,scope);
        Map<String,Object> initial=type==1?dao.detail(query):dao.sale(query);
        if(initial==null)throw new RRException("补差记录不存在或无权操作");
        // 与提现及人工调整采用同一教练锁；订单锁串行化付款、退款和补结。
        if(dao.lockCoach(number(initial,"coachId"))==null || dao.lockOrder(number(initial,"orderId"))==null)
            throw new RRException("补差关联教练或订单不存在");
        Map<String,Object> prior=dao.priorRepair(query);
        if(prior!=null) {
            if(!expectedHash.equals(prior.get("planHash")))throw new RRException("该记录已按另一方案补差，请刷新核对");
            Map<String,Object> done=JSON.parseObject(String.valueOf(prior.get("afterSnapshot")));
            done.put("alreadyApplied",true); return done;
        }
        Map<String,Object> source=type==1?dao.lockDetail(query):dao.lockSale(query);
        Map<String,Object> target=plan(type,source,true);
        if(!expectedHash.equals(target.get("planHash")))throw new RRException("金额或分成配置已变化，请重新预览补差方案");
        query.putAll(target); query.put("operatorId",operatorId);
        query.put("beforeSnapshot",JSON.toJSONString(source)); query.put("afterSnapshot",JSON.toJSONString(target));
        dao.insertRepair(query);
        int updated=type==1?dao.updateDetail(query):dao.completeSale(query);
        if(updated!=1)throw new RRException("原结算记录已变化，未执行重复补差");
        if(type==1) saveDifference(target);
        return target;
    }

    private Map<String,Object> plan(int type,Map<String,Object> source,boolean locking) {
        if(source==null)throw new RRException("原结算记录不存在");
        Map<String,Object> result=type==1?detailPlan(source,locking):salePlan(source,locking);
        result.put("status","ready"); result.put("repairVersion",VERSION);
        // 只对实际影响金额的规范化字段取指纹；范围、显示名称和服务器当前时间不参与。
        Map<String,Object> digest=new LinkedHashMap<>();
        for(String key:Arrays.asList("targetType","id","orderId","coachId","storeId","ruleId","basis",
                "courseRate","gradeRate","courseAmount","gradeAmount","beforeCalculatedAmount",
                "beforeActualAmount","targetCalculatedAmount","targetActualAmount","differenceAmount"))
            digest.put(key,result.get(key));
        // 按节保留已执行方案的原指纹格式；包月额外冻结整期分组输入和已明确的政策。
        if(result.containsKey("monthlyInputs"))digest.put("monthlyInputs",result.get("monthlyInputs"));
        result.put("planHash",DigestUtils.sha256Hex(JSON.toJSONString(digest))); return result;
    }

    private Map<String,Object> detailPlan(Map<String,Object> source,boolean locking) {
        if(number(source,"settlementVersion")!=1 || source.get("courseAmount")!=null)
            throw new RRException("仅修复尚未拆分课程与等级的新账记录，已修复记录不重复补发");
        BigDecimal actual=money(source.get("actualAmount")),calculated=money(source.get("calculatedAmount"));
        if(source.get("originalLedger")==null || money(source.get("originalLedger")).add(money(source.get("manualDelta"))).compareTo(actual)!=0)
            throw new RRException("账单与原始到账流水不一致，请先核对账务");
        if(number(source,"settlementType")==2)return monthlyDetailPlan(source,locking,actual,calculated);
        if(number(source,"settlementType")!=1)throw new RRException("不支持该结算类型补差");
        PtCoachFeeRuleEntity rule=rule(source,1,locking);
        BigDecimal grade=decimal(source.get("gradeRate"));
        LessonCommissionCalculator.Result components=LessonCommissionCalculator.calculate(decimal(source.get("paidAmount")),
                (int)number(source,"totalLessons"),rule,grade);
        Map<String,Object> result=base(1,source);
        result.put("ruleId",rule.getId()); result.put("basis",components.getBasis());
        result.put("courseRate",components.getCourseRate()); result.put("gradeRate",components.getGradeRate());
        result.put("courseAmount",components.getCourseAmount()); result.put("gradeAmount",components.getGradeAmount());
        result.put("beforeCalculatedAmount",calculated); result.put("beforeActualAmount",actual);
        result.put("targetCalculatedAmount",components.getTotal());
        BigDecimal target=components.getTotal().add(money(source.get("manualDelta"))).max(BigDecimal.ZERO);
        result.put("targetActualAmount",target); result.put("differenceAmount",target.subtract(actual));
        result.put("repairTradeNo","PT_LESSON_REPAIR_"+number(source,"id"));
        result.put("basisPolicy","当前实收单价及有效课程规则，等级取原结算快照"); return result;
    }

    private Map<String,Object> monthlyDetailPlan(Map<String,Object> source,boolean locking,BigDecimal actual,BigDecimal calculated) {
        if(source.get("cycleId")==null || number(source,"cycleStatus")!=1 || number(source,"totalPeriodLessons")<=0)
            throw new RRException("包月周期尚未结算或授课量异常，不能补差");
        List<Map<String,Object>> peers=dao.monthlyPeers(source);
        List<MonthlyGradeCommissionCalculator.Result> raw=new ArrayList<>();
        List<Map<String,Object>> inputs=new ArrayList<>();Set<Long> stores=new HashSet<>();
        BigDecimal currentGrade=null;int ownLessons=0,targetIndex=-1;boolean gradeFromRepairedPeer=false;
        if(source.get("standardLessonCount")==null) {
            // 同教练整期等级一致；已补差门店的等级快照同时冻结本组尚未处理门店，避免补差期间改等级串期。
            for(Map<String,Object> peer:peers)if(peer.get("courseAmount")!=null) {
                BigDecimal saved=decimal(peer.get("gradeRate"));
                if(currentGrade!=null && currentGrade.compareTo(saved)!=0)throw new RRException("同周期教练等级快照不一致，请核对整期");
                currentGrade=saved;gradeFromRepairedPeer=true;
            }
        }
        for(int i=0;i<peers.size();i++) {
            Map<String,Object> peer=peers.get(i);long storeId=number(peer,"storeId");int lessons=(int)number(peer,"usedLessons");
            if(lessons<=0 || lessons!=number(peer,"actualLessons") || !stores.add(storeId))
                throw new RRException("同周期教练门店的结算课时与完成记录不一致，请核对整期");
            ownLessons+=lessons;if(number(peer,"id")==number(source,"id"))targetIndex=i;
            PtCoachFeeRuleEntity course=monthlyCourse(source,peer,locking);
            BigDecimal grade;
            if(source.get("standardLessonCount")!=null || peer.get("courseAmount")!=null)grade=decimal(peer.get("gradeRate"));
            else {
                // 该旧路径的grade_rate实际保存课程比例；没有等级快照时明确按当前等级预览，不能把40%误作等级。
                if(currentGrade==null) {
                    Map<String,Object> query=new HashMap<>(source);query.put("locking",locking);
                    currentGrade=dao.currentGrade(query);
                }
                grade=currentGrade;
            }
            if(!PrivateSettlementRules.validRate(grade))throw new RRException("包月等级授课提成比例缺失或无效");
            MonthlyGradeCommissionCalculator.GradeBasis policy=monthlyPolicy((int)number(source,"totalPeriodLessons"),course.getStandardLessonCount(),grade);
            raw.add(MonthlyGradeCommissionCalculator.calculate(decimal(source.get("periodAmount")),lessons,
                    (int)number(source,"totalPeriodLessons"),course.getStandardLessonCount(),course.getCommissionRate(),course.getBelowStandardLessonFee(),grade,policy));
            Map<String,Object> input=new LinkedHashMap<>();input.put("id",peer.get("id"));input.put("storeId",storeId);
            input.put("lessons",lessons);input.put("ruleId",course.getId());input.put("standard",course.getStandardLessonCount());
            input.put("courseRate",course.getCommissionRate());input.put("fixedFee",course.getBelowStandardLessonFee());input.put("gradeRate",grade);
            input.put("policy",policy.name());inputs.add(input);
        }
        if(targetIndex<0 || ownLessons!=number(source,"coachPeriodLessons"))throw new RRException("包月教练分组快照不完整，不能逐笔猜测补差");
        List<MonthlyGradeCommissionCalculator.Result> allocated=MonthlyGradeCommissionCalculator.allocateForCoach(raw);
        for(int i=0;i<peers.size();i++) {
            Map<String,Object> peer=peers.get(i);
            if(peer.get("courseAmount")!=null && (decimal(peer.get("courseAmount")).compareTo(allocated.get(i).getCourseAmount())!=0
                    || peer.get("gradeAmount")==null || decimal(peer.get("gradeAmount")).compareTo(allocated.get(i).getGradeAmount())!=0))
                throw new RRException("同周期已有分项快照与当前方案不一致，请核对整期，不能混用不同补差方案");
        }
        MonthlyGradeCommissionCalculator.Result part=allocated.get(targetIndex);Map<String,Object> result=base(1,source);
        result.put("basis",part.getBasis());result.put("courseRate",part.getCourseRate());result.put("gradeRate",part.getGradeRate());
        result.put("courseAmount",part.getCourseAmount());result.put("gradeAmount",part.getGradeAmount());
        result.put("beforeCalculatedAmount",calculated);result.put("beforeActualAmount",actual);result.put("targetCalculatedAmount",part.getTotal());
        BigDecimal target=part.getTotal().add(money(source.get("manualDelta"))).max(BigDecimal.ZERO);
        result.put("targetActualAmount",target);result.put("differenceAmount",target.subtract(actual));
        result.put("repairTradeNo","PT_MONTHLY_REPAIR_"+number(source,"id"));
        result.put("basisPolicy",source.get("standardLessonCount")!=null?"周期原实收及课程参数、原等级快照，按教练分组舍入":
                gradeFromRepairedPeer?"周期原实收基数、当前课程规则及本组已补差等级快照":"周期原实收基数，当前课程及等级规则，按教练分组舍入");
        if(part.getCourseRate()==null)result.put("basisPolicy",result.get("basisPolicy")+"；未达标仅结固定课时费，等级奖励为0");
        Map<String,Object> frozen=new LinkedHashMap<>();frozen.put("periodAmount",source.get("periodAmount"));
        frozen.put("totalLessons",source.get("totalPeriodLessons"));frozen.put("peers",inputs);result.put("monthlyInputs",frozen);return result;
    }

    private PtCoachFeeRuleEntity monthlyCourse(Map<String,Object> source,Map<String,Object> peer,boolean locking) {
        PtCoachFeeRuleEntity course;
        if(source.get("standardLessonCount")!=null) {
            course=new PtCoachFeeRuleEntity();course.setStandardLessonCount((int)number(source,"standardLessonCount"));
            course.setCommissionRate(source.get("cycleRate")==null?null:decimal(source.get("cycleRate")));
            course.setBelowStandardLessonFee(source.get("belowStandardFee")==null?null:decimal(source.get("belowStandardFee")));
        } else {Map<String,Object> query=new HashMap<>(source);query.put("storeId",peer.get("storeId"));course=rule(query,3,locking);}
        if(course==null || course.getStandardLessonCount()==null || course.getStandardLessonCount()<=0
                || !PrivateSettlementRules.validRate(course.getCommissionRate()) || course.getBelowStandardLessonFee()==null
                || course.getBelowStandardLessonFee().signum()<0)throw new RRException("该教练在门店"+peer.get("storeId")+"缺少有效包月课程规则");
        return course;
    }

    private MonthlyGradeCommissionCalculator.GradeBasis monthlyPolicy(int total,int standard,BigDecimal grade) {
        // 未达标只结固定课时费，不再等待或使用旧的等级奖励基数配置。
        return total >= standard ? MonthlyGradeCommissionCalculator.GradeBasis.ACTUAL_SHARE
                : MonthlyGradeCommissionCalculator.GradeBasis.NO_GRADE_BELOW_STANDARD;
    }

    private Map<String,Object> salePlan(Map<String,Object> source,boolean locking) {
        if(number(source,"status")!=0 || money(source.get("actualAmount")).signum()!=0)
            throw new RRException("仅补结尚未到账的销售收款，不追溯覆盖已到账销售提成");
        PtCoachFeeRuleEntity rule=rule(source,2,locking);
        if(rule==null || !PrivateSettlementRules.validRate(rule.getCommissionRate()))throw new RRException("请先配置有效销售提成规则");
        if(source.get("receivedAmount")==null || decimal(source.get("receivedAmount")).signum()<0)
            throw new RRException("原销售实收金额缺失或为负数，请先核对收款记录");
        BigDecimal rate=rule.getCommissionRate(),received=money(source.get("receivedAmount"));
        Map<String,Object> totalsQuery=new HashMap<>(source); totalsQuery.put("rate",rate); totalsQuery.put("locking",locking);
        Map<String,Object> totals=dao.salesTotals(totalsQuery);
        BigDecimal priorReceived=money(totals.get("received")),priorPaid=money(totals.get("paid"));
        BigDecimal amount=priorReceived.add(received).multiply(rate).divide(HUNDRED,2,RoundingMode.HALF_UP).subtract(priorPaid).max(BigDecimal.ZERO);
        Map<String,Object> result=base(2,source); result.put("ruleId",rule.getId()); result.put("basis",received);
        result.put("courseRate",rate); result.put("courseAmount",amount); result.put("gradeAmount",BigDecimal.ZERO.setScale(2));
        result.put("beforeActualAmount",BigDecimal.ZERO.setScale(2)); result.put("targetActualAmount",amount);
        result.put("targetCalculatedAmount",amount); result.put("differenceAmount",amount); result.put("repairTradeNo",source.get("tradeNo"));
        return result;
    }

    private PtCoachFeeRuleEntity rule(Map<String,Object> source,int type,boolean locking) {
        if(!locking)return rules.matchFeeRuleByProductType(number(source,"coachId"),number(source,"productTypeId"),number(source,"storeId"),type);
        Map<String,Object> query=new HashMap<>(source);query.put("ruleType",type);query.put("locking",true);
        return dao.currentRule(query);
    }

    private Map<String,Object> base(int type,Map<String,Object> source) {
        Map<String,Object> row=new LinkedHashMap<>(); row.put("targetType",type);
        for(String key:Arrays.asList("id","orderId","orderNo","productName","coachId","coachName","storeId","storeName","settlementType"))row.put(key,source.get(key));
        row.put("actualAmount",source.get("actualAmount")); return row;
    }
    private Map<String,Object> query(int type,Long id,Map<String,Object> scope) {
        Map<String,Object> query=new HashMap<>(scope); query.put("id",id); query.put("targetType",type); query.put("repairVersion",VERSION); return query;
    }
    private void saveDifference(Map<String,Object> target) {
        BigDecimal difference=money(target.get("differenceAmount")); if(difference.signum()==0)return;
        SysCoachTradeDetailEntity entry=new SysCoachTradeDetailEntity(); entry.setCoachId(number(target,"coachId"));
        entry.setMoney(difference.abs()); entry.setOrigMoney(money(target.get("basis"))); entry.setTradeType(difference.signum()>0?1:2);
        entry.setStatus(1); entry.setTransactionNumber(String.valueOf(target.get("repairTradeNo"))); entry.setOrderNo(String.valueOf(target.get("orderNo")));
        entry.setReason("历史课程分成与等级提成补差（原始流水保留）");
        Date now=Date.from(Instant.now()); entry.setTransactionTime(now); entry.setCreateTime(now); trades.save(entry);
    }
    private static long number(Map<String,Object> row,String key) {
        Object value=row.get(key); if(!(value instanceof Number))throw new RRException("结算数据缺少有效的"+key); return ((Number)value).longValue();
    }
    private static BigDecimal decimal(Object value) {
        if(!(value instanceof Number))throw new RRException("结算金额或比例缺失"); return new BigDecimal(value.toString());
    }
    private static BigDecimal money(Object value) { return value==null?BigDecimal.ZERO.setScale(2):decimal(value).setScale(2,RoundingMode.HALF_UP); }
}
