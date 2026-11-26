package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.sys.dao.PrivateSettlementRepairDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

public class SettlementRepairServiceTest {
    private PrivateSettlementRepairServiceImpl service;
    private final Map<String,Object> source=new LinkedHashMap<>();
    private PtCoachFeeRuleEntity rule;
    private Map<String,Object> audit;
    private final List<SysCoachTradeDetailEntity> ledger=new ArrayList<>();
    private int updates;

    @Before public void setup() {
        source.put("id",1L); source.put("orderId",7L); source.put("orderNo","SYNTHETIC_REPAIR");
        source.put("productId",21L); source.put("productTypeId",2L); source.put("productName","测试课程");
        source.put("coachId",4L); source.put("storeId",87L); source.put("settlementVersion",1);
        source.put("settlementType",1); source.put("totalLessons",4);
        source.put("paidAmount",new BigDecimal("1400")); source.put("gradeRate",new BigDecimal("1"));
        source.put("calculatedAmount",new BigDecimal("3.50")); source.put("actualAmount",new BigDecimal("3.50"));
        source.put("originalLedger",new BigDecimal("3.50")); source.put("manualDelta",BigDecimal.ZERO);
        rule=new PtCoachFeeRuleEntity(); rule.setId(9L); rule.setCommissionRate(new BigDecimal("40"));
        PrivateSettlementRepairDao dao=proxy(PrivateSettlementRepairDao.class,(method,args)->{
            switch(method) {
                case "detailCandidates": return source.get("courseAmount")==null?Collections.singletonList(1L):Collections.emptyList();
                case "salesCandidates": return Collections.emptyList();
                case "detail": case "lockDetail": return new LinkedHashMap<>(source);
                case "lockCoach": case "lockOrder": return args[0];
                case "currentRule": return rule;
                case "currentGrade": return new BigDecimal("1");
                case "monthlyPeers":
                    Map<String,Object> peer=new LinkedHashMap<>(source);
                    peer.put("usedLessons",2);peer.put("actualLessons",2);
                    return Collections.singletonList(peer);
                case "priorRepair": return audit;
                case "insertRepair":
                    Map<?,?> input=(Map<?,?>)args[0]; audit=new HashMap<>(); audit.put("planHash",input.get("planHash"));
                    audit.put("afterSnapshot",input.get("afterSnapshot")); return null;
                case "updateDetail":
                    Map<?,?> values=(Map<?,?>)args[0]; source.put("courseAmount",values.get("courseAmount"));
                    source.put("actualAmount",values.get("targetActualAmount")); updates++; return 1;
                default: throw new AssertionError(method);
            }
        });
        service=new PrivateSettlementRepairServiceImpl(dao,proxy(PrivateSettlementDao.class,(method,args)->{throw new AssertionError(method);}),
                proxy(SysCoachFeeRuleService.class,(method,args)->rule),
                proxy(SysCoachTradeDetailService.class,(method,args)->{ledger.add((SysCoachTradeDetailEntity)args[0]);return null;}));
    }

    @Test public void previewMakesTheOriginalTargetAndDifferenceReviewable() {
        Map<String,Object> plan=preview(); money("3.50",plan.get("actualAmount")); money("140",plan.get("courseAmount"));
        money("3.50",plan.get("gradeAmount")); money("143.50",plan.get("targetActualAmount")); money("140",plan.get("differenceAmount"));
        assertEquals("ready",plan.get("status")); assertNotNull(plan.get("planHash")); assertNull(audit); assertTrue(ledger.isEmpty());
    }
    @Test public void repairAddsOnlyTheDifferenceAndKeepsTheOriginalLedger() {
        Map<String,Object> plan=preview(); service.repair(1,1L,(String)plan.get("planHash"),0L,Collections.emptyMap());
        money("140",ledger.get(0).getMoney()); money("143.50",source.get("actualAmount"));
        money("3.50",source.get("originalLedger")); assertEquals("PT_LESSON_REPAIR_1",ledger.get(0).getTransactionNumber());
        assertNotNull(audit);
    }
    @Test public void retryOfTheSamePlanIsIdempotent() {
        Map<String,Object> plan=preview(); String hash=(String)plan.get("planHash");
        service.repair(1,1L,hash,0L,Collections.emptyMap());
        Map<String,Object> retry=service.repair(1,1L,hash,0L,Collections.emptyMap());
        assertEquals(true,retry.get("alreadyApplied")); assertEquals(1,ledger.size()); assertEquals(1,updates);
    }
    @Test public void ruleChangesInvalidateThePreviewBeforeAnyWrite() {
        String hash=(String)preview().get("planHash"); rule.setCommissionRate(new BigDecimal("45"));
        try { service.repair(1,1L,hash,0L,Collections.emptyMap()); fail("应拒绝过期方案"); }
        catch(RRException ex){assertTrue(ex.getMessage().contains("重新预览"));}
        assertNull(audit); assertTrue(ledger.isEmpty()); assertEquals(0,updates);
    }
    @Test public void missingConfigurationIsBlockedRatherThanInventingAPercentage() {
        rule=null; Map<String,Object> plan=preview(); assertEquals("blocked",plan.get("status"));
        assertTrue(String.valueOf(plan.get("reason")).contains("课程分成规则")); assertNull(plan.get("planHash"));
    }
    @Test public void ledgerMismatchPreventsRepair() {
        source.put("actualAmount",new BigDecimal("4")); assertEquals("blocked",preview().get("status"));
    }
    @Test public void zeroValueRepairCanAddTheSnapshotWithoutInventingIncome() {
        source.put("paidAmount",new BigDecimal("0.01")); source.put("totalLessons",3);
        source.put("actualAmount",BigDecimal.ZERO); source.put("calculatedAmount",BigDecimal.ZERO); source.put("originalLedger",BigDecimal.ZERO);
        String hash=(String)preview().get("planHash"); service.repair(1,1L,hash,0L,Collections.emptyMap());
        assertNotNull(audit); assertEquals(1,updates); assertTrue(ledger.isEmpty());
    }
    @Test public void existingManualReductionIsPreservedInTheNewActualAmount() {
        source.put("manualDelta",new BigDecimal("-1")); source.put("actualAmount",new BigDecimal("2.50"));
        Map<String,Object> plan=preview(); money("142.50",plan.get("targetActualAmount")); money("140",plan.get("differenceAmount"));
    }
    @Test public void screenshotMonthlyRecordIsReadyAndZeroDifferenceCanBeApplied() {
        source.put("settlementType",2);source.put("cycleId",5L);source.put("cycleStatus",1);
        source.put("totalPeriodLessons",2);source.put("coachPeriodLessons",2);
        source.put("periodAmount",new BigDecimal("1"));source.put("gradeRate",new BigDecimal("40"));
        source.put("calculatedAmount",new BigDecimal("100"));source.put("originalLedger",new BigDecimal("100"));
        source.put("actualAmount",new BigDecimal("90"));source.put("manualDelta",new BigDecimal("-10"));
        rule.setStandardLessonCount(10);rule.setBelowStandardLessonFee(new BigDecimal("50"));
        Map<String,Object> plan=preview();assertEquals("ready",plan.get("status"));
        money("100",plan.get("courseAmount"));money("0",plan.get("gradeAmount"));
        money("90",plan.get("targetActualAmount"));money("0",plan.get("differenceAmount"));
        String hash=(String)plan.get("planHash");service.repair(1,1L,hash,0L,Collections.emptyMap());
        assertNotNull(audit);assertEquals(1,updates);assertTrue(ledger.isEmpty());
        assertEquals(true,service.repair(1,1L,hash,0L,Collections.emptyMap()).get("alreadyApplied"));
    }
    private Map<String,Object> preview(){return service.preview(Collections.emptyMap()).get(0);}
    private void money(String expected,Object value){assertNotNull(value);assertEquals(0,new BigDecimal(expected).compareTo((BigDecimal)value));}
    @SuppressWarnings("unchecked") private <T>T proxy(Class<T> type,Call call){return (T)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{type},(p,m,a)->call.invoke(m.getName(),a));}
    private interface Call{Object invoke(String method,Object[]args);}
}
