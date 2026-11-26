package com.dlc.modules.api.service.impl;

import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.sys.dao.SysPrivateSettlementDao;
import com.dlc.modules.sys.dao.PtPrivateReportDao;
import com.dlc.modules.sys.vo.PrivateReportRowVo;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** 仅允许显式指定的本机临时空库；验证真实迁移和 MyBatis SQL，不读取业务连接配置。 */
public class LessonCommissionMapperIntegrationTest {
    private static SqlSessionFactory factory;
    private SqlSession session;
    private SysPrivateSettlementDao report;
    private Map<String,Object> query;

    @BeforeClass public static void setup() throws Exception {
        String url=System.getProperty("lessonCommission.testJdbcUrl");
        assumeNotNull(url);
        assertTrue("必须使用本机独立测试库",url.matches(
                "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/lesson_commission_regression(?:\\?.*)?"));
        DriverManagerDataSource source=new DriverManagerDataSource(url,"root","");
        try (Connection connection=source.getConnection()) {
            ScriptUtils.executeSqlScript(connection,new ClassPathResource("lesson-commission-regression.sql"));
            ScriptUtils.executeSqlScript(connection,new ClassPathResource("db/migration/V20261024_01__lesson_commission_breakdown.sql"));
            ScriptUtils.executeSqlScript(connection,new ClassPathResource("db/migration/V20261024_02__private_settlement_repair_audit.sql"));
        }
        Configuration config=new Configuration();
        config.setEnvironment(new Environment("isolated-lesson-commission",new JdbcTransactionFactory(),source));
        for (String resource:Arrays.asList("mapper/api/PrivateSettlementDao.xml","mapper/sys/SysPrivateSettlementDao.xml",
                "mapper/sys/PtPrivateReportDao.xml")) {
            try (InputStream input=new ClassPathResource(resource).getInputStream()) {
                new XMLMapperBuilder(input,config,resource,config.getSqlFragments()).parse();
            }
        }
        factory=new SqlSessionFactoryBuilder().build(config);
    }

    @Before public void open() {
        session=factory.openSession(); report=session.getMapper(SysPrivateSettlementDao.class);
        query=new HashMap<>(); query.put("beginDate","2026-10-01"); query.put("endDate","2026-10-31");
        query.put("offset",0); query.put("limit",10); query.put("mode",1);
    }

    @After public void close() { if (session!=null) { session.rollback(true); session.close(); } }

    @Test public void snapshotsAndActualAmountSurviveLaterRuleChanges() throws Exception {
        Map<String,Object> detail=detail(); detail.put("courseRate",new BigDecimal("40"));
        detail.put("courseAmount",new BigDecimal("140")); detail.put("gradeAmount",new BigDecimal("3.50"));
        detail.put("theoreticalAmount",new BigDecimal("143.50"));
        session.getMapper(PrivateSettlementDao.class).insertDetail(detail);
        execute("UPDATE pt_coach_level SET lesson_commission_rate=10");
        execute("UPDATE pt_coach_fee_rule SET commission_rate=50");
        Map<String,Object> row=report.lessonDetails(query).get(0);
        money("140",row.get("courseAmount")); money("3.50",row.get("gradeAmount"));
        money("143.50",row.get("actualAmount")); money("40",row.get("courseRate")); money("1",row.get("gradeRate"));
        assertEquals("courseAndGrade",row.get("commissionBreakdown"));
    }

    @Test public void remainingEstimateUsesCoursePlusGradeAndExactCourseStoreRule() {
        Map<String,Object> row=report.queryOrders(query).get(0);
        money("574.00",row.get("unsettledAmount")); // (350*41%) * (3剩余+1冻结)
        money("574.00",report.summary(query).get("unsettledAmount"));
    }

    @Test public void absentCourseRuleIsUnknownRatherThanOnePercent() throws Exception {
        execute("DELETE FROM pt_coach_fee_rule");
        assertNull(report.queryOrders(query).get(0).get("unsettledAmount"));
        assertEquals(1,((Number)report.summary(query).get("unsettledUnknownCount")).intValue());
    }

    @Test public void fixedFeeEstimateAddsGradeAmount() throws Exception {
        execute("UPDATE pt_coach_fee_rule SET commission_rate=0,lesson_fee=80 WHERE id=1");
        money("334.00",report.queryOrders(query).get(0).get("unsettledAmount"));
    }

    @Test public void oldGradeOnlySnapshotIsNeverRecomputedUsingCurrentCourseRule() {
        session.getMapper(PrivateSettlementDao.class).insertDetail(detail());
        Map<String,Object> row=report.lessonDetails(query).get(0);
        assertNull(row.get("courseAmount")); money("3.50",row.get("gradeAmount")); money("3.50",row.get("actualAmount"));
        assertEquals("gradeOnly",row.get("commissionBreakdown"));
    }

    @Test public void historicalTradeWithoutSnapshotIsNotFalselySplit() throws Exception {
        execute("INSERT INTO coach_trade_detail(orderNo,coachId,transactionNumber,money,transactionTime) VALUES ('SYNTHETIC_LESSON',4,'PT_LESSON_2',140,NOW())");
        Map<String,Object> row=report.lessonDetails(query).get(0);
        assertNull(row.get("courseAmount")); assertNull(row.get("gradeAmount")); money("140",row.get("actualAmount"));
        assertEquals("legacy",row.get("commissionBreakdown"));
    }

    @Test public void monthlyEstimateUsesLatestReceiptsInsteadOfFirstPaymentCycleSnapshot() throws Exception {
        monthlyEstimateSetup();
        execute("INSERT INTO pt_private_settlement_cycle(id,order_id,period_amount,status) VALUES (1,1,100,0)");
        money("410",report.queryOrders(query).get(0).get("unsettledAmount"));
    }

    @Test public void monthlyEstimateSubtractsClosedPeriodsWithoutCountingThemAgain() throws Exception {
        monthlyEstimateSetup();
        execute("INSERT INTO pt_private_settlement_cycle(id,order_id,period_amount,status) VALUES (1,1,100,0),(2,1,400,1)");
        money("246",report.queryOrders(query).get(0).get("unsettledAmount"));
    }

    @Test public void monthlyEstimateWithoutGradeIsUnknownRatherThanCourseOnly() throws Exception {
        monthlyEstimateSetup();execute("DELETE FROM pt_coach_level");
        assertNull(report.queryOrders(query).get(0).get("unsettledAmount"));
        assertEquals(1,((Number)report.summary(query).get("unsettledUnknownCount")).intValue());
    }

    @Test public void monthlyEstimateWithoutAssignedCoachIsUnknownEvenIfAllCourseRatesAgree() throws Exception {
        monthlyEstimateSetup();execute("UPDATE pt_member_private_benefit SET coach_id=NULL");
        assertNull(report.queryOrders(query).get(0).get("unsettledAmount"));
    }

    @Test public void unsplitMonthlySnapshotsDoNotLabelTheOldCourseRateAsGradeRate() throws Exception {
        monthlyEstimateSetup();
        execute("INSERT INTO pt_private_settlement_cycle(id,order_id,period_amount,status,cycle_no,total_cycles) VALUES(1,1,1000,1,1,1)");
        Map<String,Object> row=detail();row.put("appointmentId",null);row.put("cycleId",1L);
        row.put("settlementType",2);row.put("gradeRate",new BigDecimal("40"));
        session.getMapper(PrivateSettlementDao.class).insertDetail(row);
        Map<String,Object> monthly=report.monthlyDetails(query).get(0);
        assertNull(monthly.get("courseAmount"));assertNull(monthly.get("gradeRate"));assertNull(monthly.get("gradeAmount"));
        assertEquals("legacy",monthly.get("commissionBreakdown"));money("3.50",monthly.get("actualAmount"));
        assertEquals(1,report.countMonthlyDetails(query));
    }

    @Test public void pendingSalesShowsReceiptTimeButNeverPretendsToBeSettled() throws Exception {
        execute("INSERT INTO coach_trade_detail(orderNo,coachId,transactionNumber,money,origMoney,status,transactionTime,createTime) VALUES('SYNTHETIC_LESSON',4,'PT_SALE_1_DOWN',0,100,0,NOW(),NOW())");
        Map<String,Object> row=report.salesDetails(query).get(0);
        assertNotNull(row.get("receivedAt"));assertNull(row.get("settledAt"));assertNull(row.get("actualAmount"));
        assertEquals("待配置/待补结",row.get("settlementStatus"));assertEquals(1,report.countSalesDetails(query));
    }

    @Test public void coachAndCourseAccruedCostsBothIncludeTheGradeReward() throws Exception {
        lessonCostSetup(); PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        PrivateReportRowVo coach=revenue.coachReport(query).get(0);
        money("143.50",coach.getCost()); money("350",coach.getIncome()); money("206.50",coach.getGrossProfit());
        money("143.50",revenue.courseReport(query).get(0).getCost());
        money("143.50",revenue.lessonSummary(query).getCost());
    }

    @Test public void missingGradeIsReportedInsteadOfSilentlyPayingCourseOnly() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_coach_level SET lesson_commission_rate=NULL");
        PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        money("0",revenue.coachReport(query).get(0).getCost());
        assertEquals(Long.valueOf(1),revenue.coachReport(query).get(0).getCostUnknownCount());
        assertNull(revenue.coachReport(query).get(0).getGrossProfit());assertNull(revenue.lessonSummary(query).getGrossRate());
        assertEquals(1,revenue.abnormalListTotal(query));
        assertTrue(String.valueOf(revenue.abnormalList(query).get(0).get("abnormalReason")).contains("等级授课提成"));
    }

    @Test public void monthlyCostWithoutACompleteSnapshotNeverBorrowsThePerLessonRule() throws Exception {
        monthlyEstimateSetup();execute("INSERT INTO pt_coach_fee_rule(id,coach_id,product_type_id,store_id,rule_type,commission_rate) VALUES(4,4,1,87,1,40)");
        PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        PrivateReportRowVo row=revenue.coachReport(query).get(0);
        assertEquals(Long.valueOf(1),row.getCostUnknownCount());assertNull(row.getGrossProfit());
        assertTrue(String.valueOf(revenue.abnormalList(query).get(0).get("abnormalReason")).contains("包月成本待核对"));
    }

    @Test public void monthlySnapshotCostsRetainBothComponentsAndAllocateTheExactPennyRemainder() throws Exception {
        monthlyEstimateSetup();execute("UPDATE pt_private_order SET paid_amount=0.10");
        execute("INSERT INTO pt_private_appointment(id,order_id,coach_id,store_id,appointment_no,created_at,appointment_date,start_time) VALUES(3,1,4,87,'SYNTHETIC_3','2026-10-12','2026-10-14','10:00:00'),(4,1,4,87,'SYNTHETIC_4','2026-10-12','2026-10-15','10:00:00')");
        execute("INSERT INTO pt_private_settlement_cycle(id,order_id,period_amount,status,start_at,end_at) VALUES(1,1,0.10,1,'2026-10-12','2026-11-12')");
        Map<String,Object> detail=detail();detail.put("appointmentId",null);detail.put("cycleId",1L);detail.put("settlementType",2);
        detail.put("lessonCount",3);detail.put("courseRate",new BigDecimal("40"));detail.put("courseAmount",new BigDecimal("0.04"));
        detail.put("gradeAmount",BigDecimal.ZERO);detail.put("theoreticalAmount",new BigDecimal("0.04"));
        session.getMapper(PrivateSettlementDao.class).insertDetail(detail);
        execute("DELETE FROM pt_coach_fee_rule");execute("DELETE FROM pt_coach_level");
        PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        money("0.04",revenue.coachReport(query).get(0).getCost());money("0.04",revenue.courseReport(query).get(0).getCost());
        assertEquals(Long.valueOf(0),revenue.lessonSummary(query).getCostUnknownCount());assertEquals(0,revenue.abnormalListTotal(query));
        execute("UPDATE pt_private_appointment SET finish_at='2026-10-14 11:00:00' WHERE id=4");
        query.put("endDate","2026-10-13");money("0.02",revenue.lessonSummary(query).getCost());
        query.put("beginDate","2026-10-14");query.put("endDate","2026-10-14");money("0.02",revenue.lessonSummary(query).getCost());
        execute("DELETE FROM pt_private_appointment WHERE id=4");query.put("beginDate","2026-10-01");query.put("endDate","2026-10-31");
        assertEquals(Long.valueOf(2),revenue.lessonSummary(query).getCostUnknownCount());assertNull(revenue.lessonSummary(query).getGrossProfit());
    }

    @Test public void giftLessonNeverAccruesFixedCourseFeeOrGradeReward() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_private_order SET order_source=1,paid_amount=0");
        execute("UPDATE pt_coach_fee_rule SET commission_rate=0,lesson_fee=80 WHERE id=3");
        PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        money("0",revenue.coachReport(query).get(0).getCost());
        money("0",revenue.coachReport(query).get(0).getIncome());
    }

    @Test public void invalidCourseRuleDoesNotAccrueOnlyTheGradeReward() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_coach_fee_rule SET commission_rate=0,lesson_fee=0 WHERE id=3");
        PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        money("0",revenue.coachReport(query).get(0).getCost()); assertEquals(1,revenue.abnormalListTotal(query));
    }

    @Test public void legacyRevenueCostKeepsItsOriginalCourseRule() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_private_order SET settlement_version=0");
        money("140",session.getMapper(PtPrivateReportDao.class).coachReport(query).get(0).getCost());
    }

    @Test public void accruedCostUsesTheSamePerLessonRoundingAsSettlement() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_private_order SET paid_amount=1,lesson_count=3");
        execute("UPDATE pt_coach_fee_rule SET commission_rate=1.5 WHERE id=3");
        execute("UPDATE pt_coach_level SET lesson_commission_rate=1.5");
        money("0.01",session.getMapper(PtPrivateReportDao.class).lessonSummary(query).getCost());
    }

    @Test public void fixedCourseCostAddsTheGradeOnTheSamePaidBasis() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_coach_fee_rule SET commission_rate=0,lesson_fee=80 WHERE id=3");
        money("83.50",session.getMapper(PtPrivateReportDao.class).lessonSummary(query).getCost());
    }

    @Test public void zeroGradeIsAValidConfigurationAndStillAccruesCourseCost() throws Exception {
        lessonCostSetup(); execute("UPDATE pt_coach_level SET lesson_commission_rate=0");
        PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
        money("140",revenue.lessonSummary(query).getCost()); assertEquals(0,revenue.abnormalListTotal(query));
    }

    private void monthlyEstimateSetup() throws Exception {
        execute("UPDATE pt_private_order SET settlement_mode=2,product_type_id=3,paid_amount=1000");
        execute("INSERT INTO pt_coach_fee_rule(id,coach_id,product_type_id,store_id,rule_type,commission_rate,lesson_fee) VALUES(3,4,3,79,3,40,0)");
        query.put("mode",2);
    }

    private void lessonCostSetup() throws Exception {
        execute("INSERT INTO pt_coach_fee_rule(id,coach_id,product_type_id,store_id,rule_type,commission_rate,lesson_fee) VALUES(3,4,1,87,1,40,0)");
    }

    private Map<String,Object> detail() {
        Map<String,Object> row=new HashMap<>(); row.put("orderId",1L); row.put("benefitId",3L);
        row.put("appointmentId",2L); row.put("coachId",4L); row.put("storeId",87L);
        row.put("lessonCount",1); row.put("settlementType",1); row.put("gradeRate",new BigDecimal("1"));
        row.put("theoreticalAmount",new BigDecimal("3.50")); row.put("tradeNo","PT_LESSON_2"); return row;
    }

    private void execute(String sql) throws Exception {
        try (java.sql.Statement statement=session.getConnection().createStatement()) { statement.execute(sql); }
        session.clearCache();
    }

    private void money(String expected,Object actual) {
        assertNotNull(actual); assertEquals(0,new BigDecimal(expected).compareTo((BigDecimal)actual));
    }
}
