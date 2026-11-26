package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.CoachWithdrawalDao;
import com.dlc.modules.sys.dao.SysPrivateSettlementDao;
import com.dlc.modules.sys.entity.PtCoachIncomeAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementAdjustmentForm;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

/** 合成账本核对其它收入正负号、登记幂等及包月调整差额，不写实际账务。 */
public class SysPrivateSettlementIncomeTest {
    private SysPrivateSettlementServiceImpl service;
    private PtCoachIncomeAdjustmentForm form;
    private Map<String,Object> existing;
    private final List<SysCoachTradeDetailEntity> ledger=new ArrayList<>();
    private BigDecimal actual;
    private Map<String,Object> editAudit;
    private boolean scopedAllowed = true;
    private int registered;
    private int adjustments;

    @Before public void setup() throws Exception {
        service=new SysPrivateSettlementServiceImpl(); actual=new BigDecimal("100.00");
        form=new PtCoachIncomeAdjustmentForm(); form.setCoachId(42L); form.setStoreId(79L); form.setRequestNo("SYNTHETIC_INCOME_REQUEST_1");
        form.setSubsidy(new BigDecimal("100")); form.setOtherAmount(new BigDecimal("20"));
        form.setSaleRefund(new BigDecimal("10")); form.setViolation(new BigDecimal("5"));
        form.setLeaveDeduction(new BigDecimal("2")); form.setRemark("合成测试登记");
        inject("coachWithdrawalDao",proxy(CoachWithdrawalDao.class,(method,args)->42L));
        inject("sysCoachTradeDetailService",proxy(SysCoachTradeDetailService.class,(method,args)->{
            ledger.add((SysCoachTradeDetailEntity)args[0]); return null;
        }));
        inject("sysPrivateSettlementDao",proxy(SysPrivateSettlementDao.class,(method,args)->{
            switch(method) {
                case "scopedStore": return Collections.singletonMap("storeAddrId",79L);
                case "scopedCoach": return Collections.singletonMap("id",42L);
                case "findIncomeRequest": return existing;
                case "saveIncomeAdjustment":
                    Map<String,Object> values=(Map<String,Object>)args[0]; values.put("id",9L);
                    existing=new HashMap<>(values); existing.put("version",0); registered++; return 1;
                case "scopedIncome": return scopedAllowed ? existing : null;
                case "lockIncome": return new HashMap<>(existing);
                case "findIncomeEdit": return editAudit;
                case "updateIncome":
                    Map<String,Object> edited=(Map<String,Object>)args[0];
                    existing.putAll(edited); existing.put("version",((Number)edited.get("expectedVersion")).intValue()+1); return 1;
                case "saveIncomeEdit":
                    Map<String,Object> audit=(Map<String,Object>)args[0]; audit.put("auditId",15L);
                    editAudit=new HashMap<>(); editAudit.put("incomeId",audit.get("id")); editAudit.put("afterSnapshot",audit.get("afterSnapshot")); return 1;
                case "scopedDetail":
                    Map<String,Object> scoped=new HashMap<>(); scoped.put("coachId",42L); scoped.put("orderNo","SYNTHETIC_ORDER"); return scoped;
                case "lockDetail":
                    Map<String,Object> detail=new HashMap<>(); detail.put("settlementType",2);
                    detail.put("calculatedAmount",new BigDecimal("200")); detail.put("actualAmount",actual); return detail;
                case "updateActual": actual=(BigDecimal)((Map<?,?>)args[0]).get("actualAmount"); return 1;
                case "saveSettlementAdjustment": ((Map<String,Object>)args[0]).put("auditId",11L); adjustments++; return 1;
                default: throw new AssertionError(method);
            }
        }));
    }

    @Test public void incomeNetMatchesFiveSignedLedgerEntries() {
        service.saveIncomeAdjustment(form,7L,null);
        money("103",existing.get("netAmount")); money("103",ledgerNet());
        assertEquals(5,ledger.size()); assertEquals(1,registered);
        assertEquals(3,ledger.stream().filter(t->t.getTradeType()==2).count());
    }

    @Test public void negativeOtherIncomeIsDeductedOnce() {
        form.setOtherAmount(new BigDecimal("-20")); service.saveIncomeAdjustment(form,7L,null);
        money("63",existing.get("netAmount")); money("63",ledgerNet());
        assertEquals(4,ledger.stream().filter(t->t.getTradeType()==2).count());
    }

    @Test public void retryDoesNotCreateASecondRegistrationOrLedger() {
        service.saveIncomeAdjustment(form,7L,null); service.saveIncomeAdjustment(form,7L,null);
        assertEquals(1,registered); assertEquals(5,ledger.size()); money("103",ledgerNet());
    }

    @Test public void changedRetryCannotReuseTheRequestNumber() {
        service.saveIncomeAdjustment(form,7L,null); form.setSubsidy(new BigDecimal("101"));
        try { service.saveIncomeAdjustment(form,7L,null); fail("应拒绝不同内容复用登记编号"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("编号已使用")); }
        assertEquals(1,registered); assertEquals(5,ledger.size());
    }

    @Test public void zeroNetStillKeepsRealIncomeAndDeductions() {
        form.setSubsidy(new BigDecimal("17")); form.setOtherAmount(BigDecimal.ZERO);
        service.saveIncomeAdjustment(form,7L,null);
        money("0",existing.get("netAmount")); money("0",ledgerNet()); assertEquals(4,ledger.size());
    }

    @Test public void negativeDeductionInputCannotTurnIntoExtraIncome() {
        form.setViolation(new BigDecimal("-5"));
        try { service.saveIncomeAdjustment(form,7L,null); fail("应拒绝负数扣款"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("违规扣款")); }
        assertTrue(ledger.isEmpty()); assertEquals(0,registered);
    }

    @Test public void increasingMonthlyActualAmountAddsOnlyTheDifference() {
        service.adjustActual(adjust("150","100"),7L,null);
        money("150",actual); money("50",ledgerNet()); assertEquals(1,adjustments);
        assertEquals("PT_MONTHLY_ADJUST_11",ledger.get(0).getTransactionNumber());
    }

    @Test public void decreasingMonthlyActualAmountCreatesARefundDifference() {
        service.adjustActual(adjust("80","100"),7L,null);
        money("80",actual); money("-20",ledgerNet()); assertEquals(1,adjustments);
        assertEquals(Integer.valueOf(2),ledger.get(0).getTradeType());
    }

    @Test public void repeatedMonthlyAdjustmentDoesNotWriteAgain() {
        service.adjustActual(adjust("100","100"),7L,null);
        assertTrue(ledger.isEmpty()); assertEquals(0,adjustments);
    }

    @Test public void staleMonthlyAdjustmentIsRejected() {
        try { service.adjustActual(adjust("80","90"),7L,null); fail("应拒绝过期金额"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("其他操作修改")); }
        money("100",actual); assertTrue(ledger.isEmpty());
    }

    @Test public void monthlyActualCannotExceedTheoreticalAmount() {
        try { service.adjustActual(adjust("201","100"),7L,null); fail("应拒绝超额调整"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("不能大于")); }
        money("100",actual); assertTrue(ledger.isEmpty());
    }

    @Test public void missingStoreIsRejectedBeforeWriting() {
        form.setStoreId(null);
        try { service.saveIncomeAdjustment(form,7L,null); fail("门店必填"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("结算门店")); }
        assertTrue(ledger.isEmpty());
    }

    @Test public void changingStoreOnRetryIsNotTheSameRequest() {
        service.saveIncomeAdjustment(form,7L,null); form.setStoreId(87L);
        try { service.saveIncomeAdjustment(form,7L,null); fail("不同门店不能复用请求"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("编号已使用")); }
        assertEquals(79L,existing.get("storeId")); assertEquals(5,ledger.size());
    }

    @Test public void storeCorrectionIsAuditedWithoutChangingCoachBalance() {
        startEdit(); form.setStoreId(87L); service.saveIncomeAdjustment(form,7L,null);
        assertEquals(87L,existing.get("storeId")); assertNotNull(editAudit);
        assertEquals(5,ledger.size()); money("103",ledgerNet());
    }

    private void startEdit() {
        service.saveIncomeAdjustment(form,7L,null);
        form.setId(9L); form.setExpectedVersion(0); form.setRequestNo("SYNTHETIC_INCOME_EDIT_1");
    }

    @Test public void incomeEditWritesOnlySignedCategoryDifferencesAndRetriesOnce() {
        startEdit(); form.setSubsidy(new BigDecimal("50")); form.setSaleRefund(new BigDecimal("20"));
        service.saveIncomeAdjustment(form,7L,null); service.saveIncomeAdjustment(form,7L,null);
        money("43",ledgerNet()); money("43",existing.get("netAmount"));
        assertEquals(7,ledger.size()); assertEquals(1,registered);
        assertNotNull(editAudit); assertEquals(1,existing.get("version"));
    }

    @Test public void clearingMistakenIncomeReversesTheWholeRegistration() {
        startEdit(); form.setSubsidy(BigDecimal.ZERO); form.setOtherAmount(BigDecimal.ZERO);
        form.setSaleRefund(BigDecimal.ZERO); form.setViolation(BigDecimal.ZERO); form.setLeaveDeduction(BigDecimal.ZERO);
        service.saveIncomeAdjustment(form,7L,null); money("0",ledgerNet()); money("0",existing.get("netAmount"));
    }

    @Test public void changingCoachReversesOldCoachAndCreditsNewCoach() {
        startEdit(); form.setCoachId(43L); service.saveIncomeAdjustment(form,7L,null);
        money("0",ledger.stream().filter(t->t.getCoachId().equals(42L)).map(t->t.getTradeType()==2?t.getMoney().negate():t.getMoney()).reduce(BigDecimal.ZERO,BigDecimal::add));
        money("103",ledger.stream().filter(t->t.getCoachId().equals(43L)).map(t->t.getTradeType()==2?t.getMoney().negate():t.getMoney()).reduce(BigDecimal.ZERO,BigDecimal::add));
    }

    @Test public void staleEditAndOutOfScopeRecordCannotChangeLedger() {
        startEdit(); form.setExpectedVersion(1);
        try { service.saveIncomeAdjustment(form,7L,null); fail("过期表单应失败"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("其他操作修改")); }
        form.setExpectedVersion(0); scopedAllowed=false;
        try { service.saveIncomeAdjustment(form,7L,null); fail("越权应失败"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("无权修改")); }
        assertNull(editAudit); assertEquals(5,ledger.size()); money("103",ledgerNet());
    }

    @Test public void remarkOnlyEditKeepsAuditWithoutMoneyMovement() {
        startEdit(); form.setRemark("更正备注"); service.saveIncomeAdjustment(form,7L,null);
        assertNotNull(editAudit); assertEquals(5,ledger.size()); assertEquals("更正备注",existing.get("remark"));
    }

    @Test public void sameNetReclassificationStillCorrectsEachIncomeCategory() {
        startEdit(); form.setSaleRefund(BigDecimal.ZERO); form.setSubsidy(new BigDecimal("90"));
        service.saveIncomeAdjustment(form,7L,null);
        money("103",ledgerNet()); assertEquals(7,ledger.size());
        assertTrue(ledger.get(5).getTransactionNumber().startsWith("PT_SALE_REFUND_EDIT_"));
        assertEquals(Integer.valueOf(1),ledger.get(5).getTradeType());
        assertEquals(Integer.valueOf(2),ledger.get(6).getTradeType());
    }

    @Test public void changedEditRetryCannotReuseRequestNumber() {
        startEdit(); service.saveIncomeAdjustment(form,7L,null);
        form.setSubsidy(new BigDecimal("999"));
        try { service.saveIncomeAdjustment(form,7L,null); fail("不同修改内容不能复用编号"); }
        catch (RRException ex) { assertTrue(ex.getMessage().contains("编号已使用")); }
        money("103",ledgerNet()); assertEquals(5,ledger.size());
    }

    private PtSettlementAdjustmentForm adjust(String amount,String before) {
        PtSettlementAdjustmentForm result=new PtSettlementAdjustmentForm(); result.setId(1L);
        result.setActualAmount(new BigDecimal(amount)); result.setExpectedActualAmount(new BigDecimal(before));
        result.setRemark("合成测试调整"); return result;
    }
    private BigDecimal ledgerNet() {
        return ledger.stream().map(t->t.getTradeType()==2?t.getMoney().negate():t.getMoney()).reduce(BigDecimal.ZERO,BigDecimal::add);
    }
    private void money(String expected,Object value) { assertEquals(0,new BigDecimal(expected).compareTo((BigDecimal)value)); }
    private void inject(String name,Object value) throws Exception {
        Field field=SysPrivateSettlementServiceImpl.class.getDeclaredField(name); field.setAccessible(true); field.set(service,value);
    }
    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type,Call call) {
        return (T)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{type},
                (proxy,method,args)->call.invoke(method.getName(),args));
    }
    private interface Call { Object invoke(String method,Object[] args); }
}
