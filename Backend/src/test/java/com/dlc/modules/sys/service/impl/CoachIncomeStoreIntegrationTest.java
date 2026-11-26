package com.dlc.modules.sys.service.impl;

import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.sys.dao.SysPrivateSettlementDao;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import java.io.InputStream;
import java.sql.Connection;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** 显式指定独立本机空库；验证跨店汇总、退款补差、编辑关联、权限和分页，不访问业务库。 */
public class CoachIncomeStoreIntegrationTest {
    private static SqlSessionFactory factory;
    private SqlSession session;
    private SysPrivateSettlementDao report;
    private Map<String,Object> query;

    @BeforeClass public static void setupDatabase() throws Exception {
        String url=System.getProperty("incomeStore.testJdbcUrl"); assumeNotNull(url);
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/income_store_regression(?:\\?.*)?"));
        DriverManagerDataSource source=new DriverManagerDataSource(url,"root","");
        JdbcTemplate jdbc=new JdbcTemplate(source);
        try(Connection connection=source.getConnection()) {
            ScriptUtils.executeSqlScript(connection,new ClassPathResource("lesson-commission-regression.sql"));
            jdbc.execute("DROP TABLE pt_private_settlement_adjustment");
            for(String resource:Arrays.asList("V20260912_02__private_settlement_adjustments.sql",
                    "V20261029_01__private_income_edit.sql","V20261029_02__coach_income_store.sql")) {
                ScriptUtils.executeSqlScript(connection,new ClassPathResource("db/migration/"+resource));
            }
        }
        jdbc.execute("ALTER TABLE store_address ADD status INT DEFAULT 1");
        jdbc.execute("CREATE TABLE pt_coach_store_rel(coach_id BIGINT,store_id BIGINT)");
        jdbc.update("INSERT INTO pt_coach_store_rel VALUES(4,79),(4,87)");
        jdbc.update("INSERT INTO pt_private_settlement_detail(id,order_id,appointment_id,coach_id,store_id,trade_no) VALUES(100,1,2,4,87,'PT_LESSON_2'),(101,1,NULL,4,79,'PT_MONTHLY_7_4_79')");
        jdbc.update("INSERT INTO pt_private_settlement_adjustment(id,settlement_detail_id,before_amount,actual_amount,operator_id,remark) VALUES(20,101,20,15,1,'test')");
        jdbc.update("INSERT INTO pt_coach_income_adjustment(id,coach_id,store_id,request_no,sale_refund,subsidy,net_amount,operator_id,remark,created_at) VALUES(9,4,79,'income-9',10,70,60,1,'test','2026-10-13'),(10,4,NULL,'legacy-10',0,7,7,1,'legacy','2026-10-13')");
        jdbc.update("INSERT INTO pt_coach_income_edit(id,income_id,request_no,before_snapshot,after_snapshot,operator_id) VALUES(30,9,'edit-30','{}','{}',1)");
        String[] numbers={"PT_LESSON_2","PT_LESSON_REPAIR_100","PT_MONTHLY_7_4_79","PT_MONTHLY_ADJUST_20","PT_MONTHLY_REPAIR_101","PT_SALE_1_DOWN","PT_OTHER_SUBSIDY_9","PT_SALE_REFUND_9","PT_OTHER_SUBSIDY_EDIT_30","PT_OTHER_SUBSIDY_10"};
        int[] amounts={100,10,20,-5,2,30,50,-10,20,7};
        for(int i=0;i<numbers.length;i++) {
            jdbc.update("INSERT INTO coach_trade_detail(orderNo,coachId,transactionNumber,tradeType,money,status,transactionTime,createTime) VALUES(?,4,?,?,?,1,'2026-10-13 12:00:00','2026-10-13 12:00:00')",
                    i<6?"SYNTHETIC_LESSON":null,numbers[i],amounts[i]<0?2:1,Math.abs(amounts[i]));
        }
        Configuration config=new Configuration();
        config.setEnvironment(new Environment("isolated-income-store",new JdbcTransactionFactory(),source));
        // API mapper first verifies cross-namespace includes resolve regardless of loading order.
        for(String path:Arrays.asList("mapper/api/CoachApiDao.xml","mapper/sys/SysPrivateSettlementDao.xml")) {
            try(InputStream in=new ClassPathResource(path).getInputStream()) {
                new XMLMapperBuilder(in,config,path,config.getSqlFragments()).parse();
            }
        }
        factory=new SqlSessionFactoryBuilder().build(config);
    }
    @Before public void open() {
        session=factory.openSession(); report=session.getMapper(SysPrivateSettlementDao.class);
        query=new HashMap<>(); query.put("beginDate","2026-10-01");query.put("endDate","2026-10-31");
        query.put("offset",0);query.put("limit",20);
    }
    @After public void close() { if(session!=null){session.rollback();session.close();} }

    @Test public void storeGroupsMatchSignedLedgerWithoutDuplicatingMultiStoreCoach() {
        List<Map<String,Object>> rows=report.storeIncomeSummary(query); assertEquals(3,rows.size());
        Map<String,Object> purchase=row(rows,79L);money("17",purchase.get("lessonAmount"));
        money("20",purchase.get("saleAmount"));money("70",purchase.get("otherAmount"));money("107",purchase.get("totalAmount"));
        money("110",row(rows,87L).get("totalAmount"));money("7",row(rows,null).get("totalAmount"));
    }
    @Test public void phoneListShowsTheSameStoreForOriginalRepairRefundAndEdit() {
        List<Map<String,Object>> rows=income(0,20);assertEquals(10,rows.size());
        BigDecimal total=BigDecimal.ZERO;
        for(Map<String,Object> item:rows) {
            total=total.add((BigDecimal)item.get("amount"));
            String no=(String)item.get("transactionNumber");
            if(no.equals("PT_OTHER_SUBSIDY_10")){assertNull(item.get("storeId"));continue;}
            long expected=no.startsWith("PT_LESSON_")?87:79;
            assertEquals(expected,((Number)item.get("storeId")).longValue());assertNotNull(item.get("storeName"));
        }
        money("224",total);
        assertEquals(2,income(0,2).size());assertEquals(2,income(2,2).size());
        assertNotEquals(income(0,2).get(0).get("id"),income(2,2).get(0).get("id"));
    }
    @Test public void scopeAndStoreFilterUseIncomeStoreNotCurrentCoachMembership() {
        query.put("scopeStoreIds",Collections.singletonList(87L));
        List<Map<String,Object>> rows=report.storeIncomeSummary(query);assertEquals(1,rows.size());money("110",rows.get(0).get("totalAmount"));
        assertEquals(0,report.countIncomeAdjustments(query));
        query.put("storeId",79L);assertTrue(report.storeIncomeSummary(query).isEmpty());
        assertNull(report.scopedStore(query));
        query.put("id",9L);assertNull(report.scopedIncome(query));
    }
    @Test public void legacyIncomeRemainsUnassignedAndCanBeCorrectedWithoutNewTrade() {
        query.put("id",10L);Map<String,Object> original=report.lockIncome(10L);assertNull(original.get("storeId"));
        original.put("storeId",87L);original.put("expectedVersion",0);assertEquals(1,report.updateIncome(original));
        List<Map<String,Object>> rows=report.storeIncomeSummary(query);assertEquals(2,rows.size());money("117",row(rows,87L).get("totalAmount"));
        Map<String,Object> item=income(0,20).get(0);assertEquals(87L,((Number)item.get("storeId")).longValue());
    }
    private List<Map<String,Object>> income(int offset,int limit) {
        return session.getMapper(CoachApiDao.class).queryCoachIncomeList(4L,"all","2026-10-01","2026-11-01",offset,limit);
    }
    private Map<String,Object> row(List<Map<String,Object>> rows,Long store) {
        return rows.stream().filter(r->store==null?r.get("storeId")==null:r.get("storeId")!=null&&((Number)r.get("storeId")).longValue()==store).findFirst().get();
    }
    private void money(String expected,Object value){assertEquals(0,new BigDecimal(expected).compareTo((BigDecimal)value));}
}
