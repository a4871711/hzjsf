package com.dlc.tools;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.sys.dao.PrivateSettlementRepairDao;
import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.SysCoachTradeDetailDao;
import com.dlc.modules.sys.service.impl.PrivateSettlementRepairServiceImpl;
import com.dlc.modules.sys.service.impl.SysCoachFeeRuleServiceImpl;
import com.dlc.modules.sys.service.impl.SysCoachTradeDetailServiceImpl;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.flywaydb.core.Flyway;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** 运维入口默认只读预览；应用必须显式指定目标库、已预览文件和apply开关，复用生产补差服务及事务。 */
public final class SettlementRepairMaintenance {
    private SettlementRepairMaintenance() { }

    public static void main(String[] args) throws Exception {
        String mode=System.getProperty("settlementRepair.mode","preview");
        if(!Arrays.asList("preview","apply","migrate").contains(mode))throw new IllegalArgumentException("未知模式");
        Properties config=new Properties();
        try(InputStream in=Files.newInputStream(Paths.get(System.getProperty("settlementRepair.config","src/main/resources/db.properties")))){config.load(in);}
        URI uri=URI.create(config.getProperty("jdbc.url").substring(5));
        String database=uri.getHost()+":"+(uri.getPort()<0?3306:uri.getPort())+uri.getPath();
        if(!mode.equals("preview") && !database.equals(System.getProperty("settlementRepair.expectedDatabase")))
            throw new IllegalArgumentException("必须明确指定与当前配置一致的目标库标识");
        DriverManagerDataSource dataSource=new DriverManagerDataSource(config.getProperty("jdbc.url"),config.getProperty("jdbc.username"),config.getProperty("jdbc.password"));
        if(mode.equals("migrate")) {
            if(!Boolean.getBoolean("settlementRepair.migrate"))throw new IllegalArgumentException("迁移开关未明确开启");
            Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").baselineOnMigrate(true).load().migrate();return;
        }
        Configuration mybatis=new Configuration();mybatis.setMapUnderscoreToCamelCase(true);
        mybatis.setEnvironment(new Environment("authorized-settlement-maintenance",new SpringManagedTransactionFactory(),dataSource));
        for(String file:Arrays.asList("sys/PrivateSettlementRepairDao.xml","api/PrivateSettlementDao.xml","sys/PtCoachFeeRuleDao.xml","sys/CoachTradeDetailDao.xml")) {
            String path="mapper/"+file;
            try(InputStream in=SettlementRepairMaintenance.class.getClassLoader().getResourceAsStream(path)){
                if(in==null)throw new IllegalArgumentException("缺少Mapper: "+path);
                new XMLMapperBuilder(in,mybatis,path,mybatis.getSqlFragments()).parse();
            }
        }
        SqlSessionTemplate session=new SqlSessionTemplate(new SqlSessionFactoryBuilder().build(mybatis));
        SysCoachFeeRuleServiceImpl rules=new SysCoachFeeRuleServiceImpl();inject(rules,"ptCoachFeeRuleDao",session.getMapper(PtCoachFeeRuleDao.class));
        SysCoachTradeDetailServiceImpl trades=new SysCoachTradeDetailServiceImpl();inject(trades,"sysCoachTradeDetailDao",session.getMapper(SysCoachTradeDetailDao.class));
        PrivateSettlementRepairServiceImpl service=new PrivateSettlementRepairServiceImpl(session.getMapper(PrivateSettlementRepairDao.class),session.getMapper(PrivateSettlementDao.class),rules,trades);
        Properties runtime=new Properties();Path runtimeFile=Paths.get(System.getProperty("settlementRepair.runtimeConfig","src/main/resources/config.properties"));
        if(Files.exists(runtimeFile))try(InputStream in=Files.newInputStream(runtimeFile)){runtime.load(in);}
        String monthlyPolicy=System.getProperty("settlementRepair.monthlyGradeBasis",runtime.getProperty("private.monthly.gradeBasis",""));
        if(!monthlyPolicy.isEmpty() && !Arrays.asList("ACTUAL_SHARE","STANDARD_LESSONS").contains(monthlyPolicy))
            throw new IllegalArgumentException("包月等级奖励基数必须使用明确的受支持政策");
        inject(service,"monthlyGradeBasis",monthlyPolicy);
        TransactionTemplate transaction=new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        Path output=Paths.get(System.getProperty("settlementRepair.output","target/settlement-repair-plan.json"));
        JSONObject document=new JSONObject(true);document.put("database",database);document.put("generatedAt",Instant.now().toString());
        document.put("monthlyGradeBasis",monthlyPolicy);
        document.put("hypothetical",Boolean.getBoolean("settlementRepair.hypothetical"));
        if(mode.equals("preview")) {
            transaction.setReadOnly(true);
            Map<String,Object> scope=new HashMap<>();scope.put("offset",0);scope.put("limit",200);
            scope.put("beginDate",System.getProperty("settlementRepair.beginDate","2000-01-01"));
            scope.put("endDate",System.getProperty("settlementRepair.endDate","2099-12-31"));
            List<Map<String,Object>> rows=transaction.execute(status->service.preview(scope));
            document.put("rows",rows);document.put("potentiallyTruncated",rows.size()>=200);printSummary(rows,"preview");
        } else {
            if(!Boolean.getBoolean("settlementRepair.apply"))throw new IllegalArgumentException("应用开关未明确开启");
            String input=System.getProperty("settlementRepair.input");if(input==null)throw new IllegalArgumentException("必须提供已预览方案文件");
            if(output.toAbsolutePath().normalize().equals(Paths.get(input).toAbsolutePath().normalize()))
                throw new IllegalArgumentException("结果文件不能覆盖已审阅的方案文件");
            JSONObject plan=JSON.parseObject(new String(Files.readAllBytes(Paths.get(input)),StandardCharsets.UTF_8));
            if(!database.equals(plan.getString("database")))throw new IllegalArgumentException("预览方案与目标库不一致");
            if(plan.getBooleanValue("hypothetical"))throw new IllegalArgumentException("试算方案禁止执行；确认业务政策后必须重新预览正式方案");
            JSONArray applied=new JSONArray();
            for(Object value:plan.getJSONArray("rows")) {
                JSONObject row=(JSONObject)value;
                if(!"ready".equals(row.getString("status"))){applied.add(row);continue;}
                try {
                    Map<String,Object> result=transaction.execute(status->service.repair(row.getIntValue("targetType"),row.getLong("id"),row.getString("planHash"),0L,Collections.emptyMap()));
                    result.put("status","applied");applied.add(result);
                } catch(RuntimeException ex) {
                    row.put("status","failed");row.put("reason",ex.getMessage());applied.add(row);
                }
            }
            document.put("rows",applied);printSummary(applied.toJavaList(Map.class),"apply");
        }
        Files.write(output,JSON.toJSONString(document,true).getBytes(StandardCharsets.UTF_8));
        System.out.println("Wrote "+output);
    }

    private static void printSummary(List<? extends Map> rows,String mode) {
        int ready=0,blocked=0,applied=0,failed=0,retried=0;BigDecimal difference=BigDecimal.ZERO;
        for(Map row:rows) {
            String status=String.valueOf(row.get("status"));
            if(status.equals("ready"))ready++;if(status.equals("blocked"))blocked++;if(status.equals("failed"))failed++;
            if(status.equals("applied")){if(Boolean.TRUE.equals(row.get("alreadyApplied")))retried++;else applied++;}
            if((status.equals("ready")||status.equals("applied")) && !Boolean.TRUE.equals(row.get("alreadyApplied")))
                difference=difference.add(new BigDecimal(String.valueOf(row.get("differenceAmount"))));
        }
        System.out.println(mode+": ready="+ready+", applied="+applied+", idempotent="+retried+", blocked="+blocked+", failed="+failed+", difference="+difference);
    }
    private static void inject(Object object,String field,Object value)throws Exception{
        Field f=object.getClass().getDeclaredField(field);f.setAccessible(true);f.set(object,value);
    }
}
