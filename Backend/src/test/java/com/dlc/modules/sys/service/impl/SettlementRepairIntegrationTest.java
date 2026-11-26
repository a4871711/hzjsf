package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.CoachWithdrawalDao;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.service.impl.PrivateSettlementServiceImpl;
import com.dlc.modules.sys.dao.PrivateSettlementRepairDao;
import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.SysCoachTradeDetailDao;
import com.dlc.modules.sys.dao.SysPrivateSettlementDao;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.junit.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.sql.Connection;
import java.sql.Statement;
import java.util.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** 真实MyBatis、Spring事务和隔离MySQL，核对补差到账、防重、越权、回滚和RR快照竞争。 */
public class SettlementRepairIntegrationTest {
    private static DriverManagerDataSource source;
    private static SqlSessionTemplate session;
    private static DataSourceTransactionManager transactions;
    private static JdbcTemplate jdbc;
    private TransactionStatus transaction;
    private PrivateSettlementRepairServiceImpl service;
    private PrivateSettlementRepairDao dao;
    private SysCoachFeeRuleServiceImpl rules;
    private SysCoachTradeDetailServiceImpl trades;

    @BeforeClass public static void setupDatabase() throws Exception {
        String url=System.getProperty("settlementRepair.testJdbcUrl"); assumeNotNull(url);
        assertTrue("必须使用本机独立空库",url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/settlement_repair_regression(?:\\?.*)?"));
        source=new DriverManagerDataSource(url,"root","");jdbc=new JdbcTemplate(source);
        try(Connection c=source.getConnection()) {
            for(String file:Arrays.asList("lesson-commission-regression.sql","db/migration/V20261024_01__lesson_commission_breakdown.sql",
                    "db/migration/V20261024_02__private_settlement_repair_audit.sql"))
                ScriptUtils.executeSqlScript(c,new ClassPathResource(file));
        }
        Configuration config=new Configuration();config.setMapUnderscoreToCamelCase(true);
        config.setEnvironment(new Environment("isolated-repair",new SpringManagedTransactionFactory(),source));
        for(String file:Arrays.asList("sys/PrivateSettlementRepairDao.xml","api/PrivateSettlementDao.xml","sys/PtCoachFeeRuleDao.xml",
                "sys/CoachTradeDetailDao.xml","sys/SysPrivateSettlementDao.xml","api/CoachWithdrawalDao.xml")) {
            String path="mapper/"+file;
            try(InputStream in=new ClassPathResource(path).getInputStream()){new XMLMapperBuilder(in,config,path,config.getSqlFragments()).parse();}
        }
        session=new SqlSessionTemplate(new SqlSessionFactoryBuilder().build(config));transactions=new DataSourceTransactionManager(source);
        jdbc.update("INSERT INTO pt_coach_fee_rule(id,coach_id,product_type_id,store_id,rule_type,commission_rate,lesson_fee) VALUES(3,4,1,87,1,40,0),(4,4,1,79,2,12,0)");
        jdbc.update("INSERT INTO pt_private_settlement_detail(id,order_id,benefit_id,appointment_id,coach_id,store_id,lesson_count,settlement_type,grade_rate,theoretical_amount,actual_amount,trade_no,settled_at) VALUES(1,1,3,2,4,87,1,1,1,3.50,3.50,'PT_LESSON_2',NOW())");
        jdbc.update("INSERT INTO coach_trade_detail(id,orderNo,coachId,transactionNumber,money,origMoney,percent,status,transactionTime,createTime) VALUES(1,'SYNTHETIC_LESSON',4,'PT_LESSON_2',3.50,350,1,1,NOW(),NOW())");
    }

    @Before public void setupService() throws Exception {
        transaction=transactions.getTransaction(new DefaultTransactionDefinition());
        dao=session.getMapper(PrivateSettlementRepairDao.class);
        rules=new SysCoachFeeRuleServiceImpl();inject(rules,"ptCoachFeeRuleDao",session.getMapper(PtCoachFeeRuleDao.class));
        trades=new SysCoachTradeDetailServiceImpl();inject(trades,"sysCoachTradeDetailDao",session.getMapper(SysCoachTradeDetailDao.class));
        service=new PrivateSettlementRepairServiceImpl(dao,session.getMapper(PrivateSettlementDao.class),rules,trades);
    }
    @After public void rollback() {
        if(transaction!=null && !transaction.isCompleted())transactions.rollback(transaction);
        jdbc.update("UPDATE pt_coach_fee_rule SET commission_rate=40 WHERE id=3");
    }

    @Test public void repairKeepsOriginalLedgerAndUpdatesDetailOrdersAndWithdrawableIncomeTogether() {
        Map<String,Object> plan=preview();service.repair(1,1L,(String)plan.get("planHash"),0L,Collections.emptyMap());
        money("3.50",jdbc.queryForObject("SELECT money FROM coach_trade_detail WHERE id=1",BigDecimal.class));
        money("140",jdbc.queryForObject("SELECT money FROM coach_trade_detail WHERE transactionNumber='PT_LESSON_REPAIR_1'",BigDecimal.class));
        money("143.50",jdbc.queryForObject("SELECT actual_amount FROM pt_private_settlement_detail WHERE id=1",BigDecimal.class));
        money("143.50",session.getMapper(CoachWithdrawalDao.class).queryBalance(4L).get("incomeTotal"));
        money("143.50",session.getMapper(SysPrivateSettlementDao.class).queryOrders(query()).get(0).get("settledAmount"));
        Map<String,Object> detail=session.getMapper(SysPrivateSettlementDao.class).lessonDetails(query()).get(0);
        assertNotNull(detail.get("repairedAt"));money("140",detail.get("courseAmount"));money("3.50",detail.get("gradeAmount"));
        assertEquals(1,count("pt_private_settlement_repair"));
    }
    @Test public void duplicateRequestDoesNotInsertDuplicateMoneyOrAudit() {
        String hash=(String)preview().get("planHash");
        service.repair(1,1L,hash,0L,Collections.emptyMap());service.repair(1,1L,hash,0L,Collections.emptyMap());
        assertEquals(1,count("pt_private_settlement_repair"));assertEquals(2,count("coach_trade_detail"));
    }
    @Test public void purchaseStoreScopeIsEnforcedEvenWhenLessonWasAtAnotherStore() {
        String hash=(String)preview().get("planHash");
        Map<String,Object> denied=new HashMap<>();denied.put("scopeStoreIds",Collections.singletonList(87L));
        assertTrue(service.preview(denied).isEmpty());
        try{service.repair(1,1L,hash,0L,denied);fail("不能用上课门店权限越过购买门店账务权限");}
        catch(RRException ex){assertTrue(ex.getMessage().contains("无权"));}
        assertEquals(0,count("pt_private_settlement_repair"));
    }
    @Test public void pendingSalesIsCompletedAtConfiguredRateAndNeverPaidTwice() {
        jdbc.update("INSERT INTO coach_trade_detail(id,orderNo,coachId,transactionNumber,money,origMoney,status,transactionTime,createTime) VALUES(2,'SYNTHETIC_LESSON',4,'PT_SALE_1_DOWN',0,100,0,NOW(),NOW())");
        Map<String,Object> plan=service.preview(Collections.emptyMap()).stream().filter(r->((Number)r.get("targetType")).intValue()==2).findFirst().get();
        String hash=(String)plan.get("planHash");service.repair(2,2L,hash,0L,Collections.emptyMap());service.repair(2,2L,hash,0L,Collections.emptyMap());
        money("12",jdbc.queryForObject("SELECT money FROM coach_trade_detail WHERE id=2",BigDecimal.class));
        assertEquals(Integer.valueOf(1),jdbc.queryForObject("SELECT status FROM coach_trade_detail WHERE id=2",Integer.class));
        money("15.50",session.getMapper(CoachWithdrawalDao.class).queryBalance(4L).get("incomeTotal"));
        assertEquals(2,count("coach_trade_detail"));assertEquals(1,count("pt_private_settlement_repair"));
    }

    @Test public void monthlySettlementPersistsAdditiveComponentsAndCreditsBothActualLessonStores() throws Exception {
        PrivateSettlementServiceImpl monthly=monthlyFixture(2);monthly.settleDue(3L);monthly.settleDue(3L);
        money("460",session.getMapper(CoachWithdrawalDao.class).queryBalance(4L).get("incomeTotal"));
        money("255",jdbc.queryForObject("SELECT actual_amount FROM pt_private_settlement_detail WHERE store_id=79",BigDecimal.class));
        money("205",jdbc.queryForObject("SELECT actual_amount FROM pt_private_settlement_detail WHERE store_id=87",BigDecimal.class));
        money("450",jdbc.queryForObject("SELECT SUM(course_amount) FROM pt_private_settlement_detail",BigDecimal.class));
        money("10",jdbc.queryForObject("SELECT SUM(grade_amount) FROM pt_private_settlement_detail",BigDecimal.class));
        assertEquals(2,count("coach_trade_detail"));assertEquals(2,count("pt_private_settlement_detail"));
        Map<String,Object> query=query();query.put("mode",2);
        money("460",session.getMapper(SysPrivateSettlementDao.class).queryOrders(query).get(0).get("settledAmount"));
        List<Map<String,Object>> rows=session.getMapper(SysPrivateSettlementDao.class).monthlyDetails(query);
        assertEquals(2,rows.size());for(Map<String,Object> row:rows){assertEquals("courseAndGrade",row.get("commissionBreakdown"));money("1",row.get("gradeRate"));}
    }

    @Test public void belowStandardClosesCycleAndCreditsOnlyFixedCourseFee() throws Exception {
        PrivateSettlementServiceImpl monthly=monthlyFixture(10);monthly.settleDue(3L);
        money("100",jdbc.queryForObject("SELECT SUM(money) FROM coach_trade_detail",BigDecimal.class));
        money("0",jdbc.queryForObject("SELECT SUM(grade_amount) FROM pt_private_settlement_detail",BigDecimal.class));
        assertEquals(Integer.valueOf(1),jdbc.queryForObject("SELECT status FROM pt_private_settlement_cycle WHERE id=10",Integer.class));
    }

    @Test public void historicalMonthlyRepairUsesOneCoachPlanAndBothInitialHashesRemainValid() throws Exception {
        historicalMonthlyFixture(2);List<Map<String,Object>> plans=service.preview(Collections.emptyMap());
        assertEquals(2,plans.size());
        for(Map<String,Object> plan:plans){assertEquals("ready",plan.get("status"));money("5",plan.get("differenceAmount"));}
        for(Map<String,Object> plan:plans)service.repair(1,((Number)plan.get("id")).longValue(),(String)plan.get("planHash"),0L,Collections.emptyMap());
        money("460",session.getMapper(CoachWithdrawalDao.class).queryBalance(4L).get("incomeTotal"));
        money("450",jdbc.queryForObject("SELECT SUM(course_amount) FROM pt_private_settlement_detail",BigDecimal.class));
        money("10",jdbc.queryForObject("SELECT SUM(grade_amount) FROM pt_private_settlement_detail",BigDecimal.class));
        assertEquals(2,count("pt_private_settlement_repair"));assertEquals(4,count("coach_trade_detail"));
        money("250",jdbc.queryForObject("SELECT money FROM coach_trade_detail WHERE transactionNumber='PT_MONTHLY_10_4_79'",BigDecimal.class));
    }

    @Test public void historicalMonthlyBelowStandardIsReadyWithoutConfiguration() throws Exception {
        historicalMonthlyFixture(10);
        for(Map<String,Object> plan:service.preview(Collections.emptyMap())) {
            assertEquals("ready",plan.get("status"));money("0",plan.get("gradeAmount"));money("0",plan.get("differenceAmount"));
        }
        assertEquals(0,count("pt_private_settlement_repair"));assertEquals(2,count("coach_trade_detail"));
    }

    @Test public void historicalMonthlyIgnoresLegacyGradePolicy() throws Exception {
        historicalMonthlyFixture(10);inject(service,"monthlyGradeBasis","ACTUAL_SHARE");
        for(Map<String,Object> plan:service.preview(Collections.emptyMap()))
            service.repair(1,((Number)plan.get("id")).longValue(),(String)plan.get("planHash"),0L,Collections.emptyMap());
        money("100",session.getMapper(CoachWithdrawalDao.class).queryBalance(4L).get("incomeTotal"));
        money("100",jdbc.queryForObject("SELECT SUM(course_amount) FROM pt_private_settlement_detail",BigDecimal.class));
        money("0",jdbc.queryForObject("SELECT SUM(grade_amount) FROM pt_private_settlement_detail",BigDecimal.class));
    }

    @Test public void historicalMonthlyStandardLessonPolicyPreservesOriginalGradeAndCourseParameters() throws Exception {
        historicalMonthlyFixture(10);inject(service,"monthlyGradeBasis","STANDARD_LESSONS");
        jdbc.update("UPDATE pt_private_settlement_cycle SET standard_lesson_count=10,commission_rate=40,below_standard_lesson_fee=50 WHERE id=10");
        jdbc.update("UPDATE pt_private_settlement_detail SET grade_rate=1");jdbc.update("UPDATE pt_coach_level SET lesson_commission_rate=9");
        for(Map<String,Object> plan:service.preview(Collections.emptyMap())) {
            money("1",plan.get("gradeRate"));money("0",plan.get("differenceAmount"));
            service.repair(1,((Number)plan.get("id")).longValue(),(String)plan.get("planHash"),0L,Collections.emptyMap());
        }
        money("100",session.getMapper(CoachWithdrawalDao.class).queryBalance(4L).get("incomeTotal"));
    }

    @Test public void changingMonthlyThresholdInvalidatesThePreviewBeforeWriting() throws Exception {
        historicalMonthlyFixture(10);Map<String,Object> plan=preview();
        jdbc.update("UPDATE pt_coach_fee_rule SET standard_lesson_count=2 WHERE rule_type=3");
        try{service.repair(1,((Number)plan.get("id")).longValue(),(String)plan.get("planHash"),0L,Collections.emptyMap());fail("应拒绝过期方案");}
        catch(RRException ex){assertTrue(ex.getMessage().contains("重新预览"));}
        assertEquals(0,count("pt_private_settlement_repair"));assertEquals(2,count("coach_trade_detail"));
    }

    @Test public void inconsistentMonthlyLessonCountsBlockTheWholeCoachPlan() throws Exception {
        historicalMonthlyFixture(2);jdbc.update("DELETE FROM pt_private_appointment WHERE id=3");
        for(Map<String,Object> plan:service.preview(Collections.emptyMap())) {
            assertEquals("blocked",plan.get("status"));assertTrue(String.valueOf(plan.get("reason")).contains("完成记录不一致"));
        }
        assertEquals(0,count("pt_private_settlement_repair"));
    }
    @Test public void failureWritingTheDifferenceRollsBackAuditAndDetailAsOneTransaction() {
        String hash=(String)preview().get("planHash");
        SysCoachTradeDetailService fail=(SysCoachTradeDetailService)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SysCoachTradeDetailService.class},(p,m,a)->{throw new RRException("合成写入失败");});
        PrivateSettlementRepairServiceImpl failing=new PrivateSettlementRepairServiceImpl(dao,session.getMapper(PrivateSettlementDao.class),rules,fail);
        try{failing.repair(1,1L,hash,0L,Collections.emptyMap());fail("应失败");}catch(RRException expected){assertEquals("合成写入失败",expected.getMessage());}
        transactions.rollback(transaction);transaction=null;
        assertEquals(0,count("pt_private_settlement_repair"));assertEquals(1,count("coach_trade_detail"));
        money("3.50",jdbc.queryForObject("SELECT actual_amount FROM pt_private_settlement_detail WHERE id=1",BigDecimal.class));
    }
    @Test public void lockingCurrentReadDetectsRuleChangeHiddenByAnOlderRepeatableReadSnapshot() throws Exception {
        String hash=(String)preview().get("planHash");
        PrivateSettlementRepairDao raced=(PrivateSettlementRepairDao)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{PrivateSettlementRepairDao.class},(p,m,a)->{
                    if(m.getName().equals("lockCoach")) {
                        try(Connection other=source.getConnection();Statement st=other.createStatement()) {
                            st.executeUpdate("UPDATE pt_coach_fee_rule SET commission_rate=45 WHERE id=3");
                        }
                    }
                    try{return m.invoke(dao,a);}catch(java.lang.reflect.InvocationTargetException ex){throw ex.getCause();}
                });
        PrivateSettlementRepairServiceImpl racing=new PrivateSettlementRepairServiceImpl(raced,session.getMapper(PrivateSettlementDao.class),rules,trades);
        try{racing.repair(1,1L,hash,0L,Collections.emptyMap());fail("应检测到快照后修改的规则");}
        catch(RRException ex){assertTrue(ex.getMessage().contains("重新预览"));}
        assertEquals(0,count("pt_private_settlement_repair"));assertEquals(1,count("coach_trade_detail"));
    }
    private Map<String,Object> preview(){return service.preview(Collections.emptyMap()).get(0);}
    private void historicalMonthlyFixture(int threshold) throws Exception {
        monthlyFixture(threshold);jdbc.update("UPDATE pt_private_settlement_cycle SET status=1 WHERE id=10");
        BigDecimal first=new BigDecimal(threshold<=2?"250":"50"),second=new BigDecimal(threshold<=2?"200":"50");
        jdbc.update("INSERT INTO pt_private_settlement_detail(id,order_id,benefit_id,cycle_id,coach_id,store_id,lesson_count,settlement_type,grade_rate,theoretical_amount,actual_amount,trade_no,settled_at) VALUES(2,1,3,10,4,79,1,2,50,?,?,'PT_MONTHLY_10_4_79',NOW()),(3,1,3,10,4,87,1,2,40,?,?,'PT_MONTHLY_10_4_87',NOW())",first,first,second,second);
        jdbc.update("INSERT INTO coach_trade_detail(id,orderNo,coachId,transactionNumber,money,origMoney,percent,status,transactionTime,createTime) VALUES(2,'SYNTHETIC_LESSON',4,'PT_MONTHLY_10_4_79',?,500,50,1,NOW(),NOW()),(3,'SYNTHETIC_LESSON',4,'PT_MONTHLY_10_4_87',?,500,40,1,NOW(),NOW())",first,second);
    }
    private PrivateSettlementServiceImpl monthlyFixture(int threshold) throws Exception {
        // 仅改当前合成测试事务内的数据；@After回滚恢复，不接触业务连接配置。
        jdbc.update("DELETE FROM pt_private_settlement_detail");jdbc.update("DELETE FROM coach_trade_detail");
        jdbc.update("UPDATE pt_private_order SET settlement_mode=2,product_type_id=3,paid_amount=1000");
        jdbc.update("INSERT INTO pt_private_settlement_cycle(id,order_id,benefit_id,period_amount,status,cycle_no,total_cycles,amount_percent,start_at,end_at) VALUES(10,1,3,1000,0,1,1,100,'2026-10-12','2026-10-20')");
        jdbc.update("INSERT INTO pt_coach_fee_rule(id,coach_id,product_type_id,store_id,rule_type,commission_rate,standard_lesson_count,below_standard_lesson_fee) VALUES(5,4,3,79,3,50,?,50),(6,4,3,87,3,40,?,50)",threshold,threshold);
        jdbc.update("INSERT INTO pt_private_appointment(id,order_id,coach_id,store_id,appointment_no,created_at,appointment_date,start_time) VALUES(3,1,4,79,'SYNTHETIC_MONTHLY','2026-10-12','2026-10-14','10:00:00')");
        PtPrivateOrderEntity order=new PtPrivateOrderEntity();order.setId(1L);order.setOrderNo("SYNTHETIC_LESSON");
        order.setProductId(21L);order.setProductTypeId(3L);order.setSettlementVersion(1);order.setSettlementMode(2);order.setPayStatus(2);order.setValidityDays(30);
        order.setPaidAmount(new BigDecimal("1000"));order.setPayableAmount(new BigDecimal("1000"));
        PtMemberPrivateBenefitEntity benefit=new PtMemberPrivateBenefitEntity();benefit.setId(3L);benefit.setOrderId(1L);benefit.setStatus(1);
        PrivateSettlementServiceImpl monthly=new PrivateSettlementServiceImpl();
        inject(monthly,"dao",session.getMapper(PrivateSettlementDao.class));inject(monthly,"tradeService",trades);inject(monthly,"coachFeeRuleService",rules);
        inject(monthly,"orderDao",Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{PtPrivateOrderDao.class},(p,m,a)->order));
        inject(monthly,"benefitDao",Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{PtMemberPrivateBenefitDao.class},(p,m,a)->benefit));
        inject(monthly,"clock",Clock.fixed(Instant.parse("2026-10-24T00:00:00Z"),ZoneId.of("Asia/Shanghai")));return monthly;
    }
    private int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    private Map<String,Object> query(){Map<String,Object> q=new HashMap<>();q.put("beginDate","2026-10-01");q.put("endDate","2026-10-31");q.put("offset",0);q.put("limit",10);q.put("mode",1);return q;}
    private void money(String expected,Object value){assertNotNull(value);assertEquals(0,new BigDecimal(expected).compareTo((BigDecimal)value));}
    private static void inject(Object object,String name,Object value)throws Exception{Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value);}
}
