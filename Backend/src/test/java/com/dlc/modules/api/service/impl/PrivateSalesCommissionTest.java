package com.dlc.modules.api.service.impl;

import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

public class PrivateSalesCommissionTest {
    private PrivateSettlementServiceImpl service;
    private PtPrivateOrderEntity order;
    private PtCoachFeeRuleEntity rule;
    private final List<SysCoachTradeDetailEntity> ledger=new ArrayList<>();
    private final Set<String> keys=new HashSet<>();

    @Before public void setup() throws Exception {
        service=new PrivateSettlementServiceImpl(); order=new PtPrivateOrderEntity();
        order.setId(7L); order.setOrderNo("SYNTHETIC_SALE"); order.setProductId(21L); order.setProductTypeId(2L);
        order.setStoreId(79L); order.setCoachId(4L);
        rule=new PtCoachFeeRuleEntity(); rule.setCommissionRate(new BigDecimal("12"));
        inject("orderDao",proxy(PtPrivateOrderDao.class,(method,args)->order));
        inject("coachFeeRuleService",proxy(SysCoachFeeRuleService.class,(method,args)->{
            assertArrayEquals(new Object[]{order.getCoachId(),2L,79L,2},args); return rule;
        }));
        inject("tradeService",proxy(SysCoachTradeDetailService.class,(method,args)->{
            SysCoachTradeDetailEntity entry=(SysCoachTradeDetailEntity)args[0];
            ledger.add(entry); assertTrue(keys.add(entry.getTransactionNumber())); return null;
        }));
        inject("dao",proxy(PrivateSettlementDao.class,(method,args)->{
            if("countTrade".equals(method))return keys.contains(args[0])?1:0;
            if("sumSalesReceivedByRate".equals(method) || "sumSalesIncomeByRate".equals(method)) {
                BigDecimal sum=BigDecimal.ZERO;
                for(SysCoachTradeDetailEntity t:ledger) {
                    if(t.getStatus()==1 && t.getTradeType()==1 && Objects.equals(t.getCoachId(),args[1])
                            && t.getPercent()!=null && new BigDecimal(t.getPercent().toString()).compareTo((BigDecimal)args[2])==0)
                        sum=sum.add("sumSalesReceivedByRate".equals(method)?t.getOrigMoney():t.getMoney());
                }
                return sum;
            }
            throw new AssertionError(method);
        }));
    }

    @Test public void configuredRateReplacesHardCodedFivePercent() {
        service.settleSales(order,new BigDecimal("1000"),null);
        money("120",ledger.get(0).getMoney()); assertEquals(Double.valueOf(12),ledger.get(0).getPercent());
    }
    @Test public void newProductWithSameTypeUsesDefaultSalesRule() {
        order.setProductId(999L);
        service.settleSales(order,new BigDecimal("1000"),null);
        money("120",ledger.get(0).getMoney());
    }
    @Test public void samePaymentEventIsNeverPaidTwice() {
        service.settleSales(order,new BigDecimal("1000"),"DOWN");
        service.settleSales(order,new BigDecimal("1000"),"DOWN"); assertEquals(1,ledger.size());
    }
    @Test public void changingRateAffectsNewReceiptsWithoutRepricingOldReceipts() {
        service.settleSales(order,new BigDecimal("100"),"DOWN");
        rule.setCommissionRate(new BigDecimal("20")); service.settleSales(order,new BigDecimal("100"),"BILL_1");
        money("12",ledger.get(0).getMoney()); money("20",ledger.get(1).getMoney());
    }
    @Test public void changingSalespersonDoesNotPayThemThePreviousPersonsReceipts() {
        service.settleSales(order,new BigDecimal("100"),"DOWN");
        order.setCoachId(5L); service.settleSales(order,new BigDecimal("200"),"BILL_2");
        assertEquals(Long.valueOf(5),ledger.get(1).getCoachId()); money("24",ledger.get(1).getMoney());
    }
    @Test public void smallInstallmentsRoundCumulativelyWithinTheSameRateAndPerson() {
        rule.setCommissionRate(new BigDecimal("5"));
        service.settleSales(order,new BigDecimal("0.10"),"DOWN");
        service.settleSales(order,new BigDecimal("0.10"),"BILL_1");
        money("0.01",ledger.get(0).getMoney().add(ledger.get(1).getMoney()));
    }
    @Test public void missingRuleCreatesAPendingReceiptRatherThanLosingItOrFailingPayment() {
        rule=null; service.settleSales(order,new BigDecimal("100"),"DOWN");
        service.settleSales(order,new BigDecimal("100"),"DOWN");
        assertEquals(1,ledger.size()); assertEquals(Integer.valueOf(0),ledger.get(0).getStatus());
        money("100",ledger.get(0).getOrigMoney()); money("0",ledger.get(0).getMoney());
    }
    @Test public void missingSalespersonAndGiftDoNotCreateCommission() {
        order.setCoachId(null); service.settleSales(order,new BigDecimal("100"),null);
        order.setCoachId(4L); order.setOrderSource(1); service.settleSales(order,new BigDecimal("100"),null);
        assertTrue(ledger.isEmpty());
    }
    @Test public void invalidReceiptCannotCreateACommissionOrPendingPayment() {
        for(BigDecimal amount:Arrays.asList(null,new BigDecimal("-0.01"))) {
            try { service.settleSales(order,amount,"DOWN"); fail("无效收款应拒绝"); }
            catch(RRException expected) { assertTrue(ledger.isEmpty()); }
        }
    }
    private void money(String expected,BigDecimal value){assertEquals(0,new BigDecimal(expected).compareTo(value));}
    private void inject(String name,Object value)throws Exception{Field f=PrivateSettlementServiceImpl.class.getDeclaredField(name);f.setAccessible(true);f.set(service,value);}
    @SuppressWarnings("unchecked") private <T>T proxy(Class<T> type,Call call){return (T)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{type},(p,m,a)->call.invoke(m.getName(),a));}
    private interface Call{Object invoke(String method,Object[]args);}
}
