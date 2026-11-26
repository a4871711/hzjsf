package com.dlc.tools;

import com.alibaba.fastjson.JSON;
import com.dlc.modules.sys.dao.PtPrivateReportDao;
import com.dlc.modules.sys.dao.SysPrivateSettlementDao;
import com.dlc.modules.sys.vo.PrivateReportRowVo;
import com.dlc.modules.sys.vo.PrivateReportSummaryVo;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.Statement;
import java.util.*;

/** 只读核对当前业务库与真实Mapper；不触发结算、补差或提现，不输出连接凭据和会员明细。 */
public final class SettlementReadOnlyVerification {
    private SettlementReadOnlyVerification() { }
    public static void main(String[] args) throws Exception {
        Properties properties=new Properties();
        try(InputStream in=Files.newInputStream(Paths.get("src/main/resources/db.properties"))){properties.load(in);}
        DriverManagerDataSource source=new DriverManagerDataSource(properties.getProperty("jdbc.url"),
                properties.getProperty("jdbc.username"),properties.getProperty("jdbc.password"));
        Configuration config=new Configuration();
        config.setEnvironment(new Environment("read-only-verification",new JdbcTransactionFactory(),source));
        for(String file:Arrays.asList("mapper/sys/SysPrivateSettlementDao.xml","mapper/sys/PtPrivateReportDao.xml")) {
            try(InputStream in=SettlementReadOnlyVerification.class.getClassLoader().getResourceAsStream(file)) {
                new XMLMapperBuilder(in,config,file,config.getSqlFragments()).parse();
            }
        }
        Map<String,Object> evidence=new LinkedHashMap<>(),query=new HashMap<>();
        query.put("beginDate","2000-01-01");query.put("endDate","2099-12-31");query.put("offset",0);query.put("limit",1000);
        try(SqlSession session=new SqlSessionFactoryBuilder().build(config).openSession()) {
            session.getConnection().setReadOnly(true);
            try(Statement statement=session.getConnection().createStatement()){statement.execute("SET TRANSACTION READ ONLY");}
            SysPrivateSettlementDao settlements=session.getMapper(SysPrivateSettlementDao.class);
            BigDecimal all=BigDecimal.ZERO;
            for(int mode=1;mode<=2;mode++) {
                query.put("mode",mode);List<Map<String,Object>> orders=settlements.queryOrders(query);
                List<Map<String,Object>> details=mode==1?settlements.lessonDetails(query):settlements.monthlyDetails(query);
                require(orders.size()==settlements.countOrders(query),"订单范围被截断");
                require(details.size()==(mode==1?settlements.countLessonDetails(query):settlements.countMonthlyDetails(query)),"明细范围被截断");
                BigDecimal ordered=sum(orders,"settledAmount"),detailed=sum(details,"actualAmount");
                require(ordered.compareTo(detailed)==0,"明细和订单到账不一致");all=all.add(ordered);
                evidence.put(mode==1?"lessonSettled":"monthlySettled",ordered);
            }
            query.remove("mode");require(all.compareTo(decimal(settlements.summary(query).get("settledAmount")))==0,"课程汇总到账不一致");
            evidence.put("totalCourseSettled",all);evidence.put("salesSettled",sum(settlements.salesDetails(query),"actualAmount"));
            PtPrivateReportDao revenue=session.getMapper(PtPrivateReportDao.class);
            PrivateReportSummaryVo summary=revenue.lessonSummary(query);BigDecimal coach=BigDecimal.ZERO,course=BigDecimal.ZERO;
            for(PrivateReportRowVo row:revenue.coachReport(query)){coach=coach.add(row.getCost());verifyUnknown(row);}
            for(PrivateReportRowVo row:revenue.courseReport(query)){course=course.add(row.getCost());verifyUnknown(row);}
            require(coach.compareTo(course)==0 && coach.compareTo(summary.getCost())==0,"教练、课程、消课汇总成本不一致");
            require(summary.getCostUnknownCount()==0 || summary.getGrossProfit()==null && summary.getGrossRate()==null,"成本未知时不能输出完整毛利");
            evidence.put("knownAccruedCost",summary.getCost());evidence.put("costUnknownCount",summary.getCostUnknownCount());
            evidence.put("abnormalRows",revenue.abnormalListTotal(query));
            Map<String,Integer> reasons=new LinkedHashMap<>();
            for(Map<String,Object> row:revenue.abnormalList(query)) {
                String key=row.get("coachId")+"/"+row.get("storeId")+"/"+row.get("productName")+"/"+row.get("abnormalReason");
                reasons.put(key,reasons.containsKey(key)?reasons.get(key)+1:1);
            }
            evidence.put("abnormalGroups",reasons);evidence.put("checksPassed",true);session.rollback(true);
        }
        Path output=Paths.get(System.getProperty("settlementVerification.output","target/settlement-readonly-verification.json"));
        Files.write(output,JSON.toJSONString(evidence,true).getBytes(StandardCharsets.UTF_8));System.out.println(JSON.toJSONString(evidence));
    }
    private static void verifyUnknown(PrivateReportRowVo row) {
        require(row.getCostUnknownCount()==0 || row.getGrossProfit()==null && row.getGrossRate()==null,"成本未知行的毛利不应按0成本计算");
    }
    private static BigDecimal sum(List<Map<String,Object>> rows,String key){BigDecimal result=BigDecimal.ZERO;for(Map<String,Object> row:rows)result=result.add(decimal(row.get(key)));return result;}
    private static BigDecimal decimal(Object value){return value==null?BigDecimal.ZERO:new BigDecimal(value.toString());}
    private static void require(boolean valid,String message){if(!valid)throw new IllegalStateException(message);}
}
