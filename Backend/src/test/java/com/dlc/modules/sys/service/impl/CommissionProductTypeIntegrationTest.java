package com.dlc.modules.sys.service.impl;

import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.PtProductTypeDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.flywaydb.core.Flyway;
import org.junit.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** 本机独立库：使用实际Flyway解析器执行迁移，核对合并、拒绝冲突及真实MyBatis读写。 */
public class CommissionProductTypeIntegrationTest {
    private DriverManagerDataSource source;
    private JdbcTemplate jdbc;
    private Flyway flyway;

    @Before public void setup() throws Exception {
        String url = System.getProperty("commissionType.testJdbcUrl"); assumeNotNull(url);
        assertTrue("只允许专用本机空库", url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/commission_type_regression(?:\\?.*)?"));
        source = new DriverManagerDataSource(url, "root", ""); jdbc = new JdbcTemplate(source);
        for (String table : Arrays.asList("flyway_schema_history", "pt_coach_fee_rule", "pt_coach_fee_rule_product_backup_20261031",
                "pt_coach_fee_rule_type_stage_20261031", "pt_product", "pt_product_type", "pt_private_order", "pt_coach", "store_address", "store")) {
            jdbc.execute("DROP TABLE IF EXISTS " + table);
        }
        jdbc.execute("CREATE TABLE pt_product_type(id BIGINT PRIMARY KEY,type_name VARCHAR(80),deleted INT DEFAULT 0,status INT DEFAULT 1)");
        jdbc.execute("CREATE TABLE pt_product(id BIGINT PRIMARY KEY,product_type_id BIGINT)");
        jdbc.execute("CREATE TABLE pt_coach(id BIGINT PRIMARY KEY,coach_name VARCHAR(80))");
        jdbc.execute("CREATE TABLE store(storeId BIGINT PRIMARY KEY,storeName VARCHAR(80))");
        jdbc.execute("CREATE TABLE store_address(storeAddrId BIGINT PRIMARY KEY,storeId BIGINT)");
        jdbc.execute("CREATE TABLE pt_private_order(id BIGINT PRIMARY KEY,product_id BIGINT,deleted INT,settlement_version INT,settlement_mode INT,product_type_id BIGINT,order_source INT,order_status INT,settlement_closed_at DATETIME)");
        jdbc.execute("CREATE TABLE pt_coach_fee_rule(id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,coach_id BIGINT UNSIGNED NOT NULL,product_id BIGINT UNSIGNED NOT NULL DEFAULT 0,store_id BIGINT UNSIGNED NOT NULL DEFAULT 0,rule_name VARCHAR(100) NOT NULL DEFAULT '',rule_type INT NOT NULL,lesson_fee DECIMAL(10,2),commission_rate DECIMAL(5,2),standard_lesson_count INT,below_standard_lesson_fee DECIMAL(10,2),effective_time DATETIME,status INT DEFAULT 1,created_by BIGINT,created_at DATETIME DEFAULT CURRENT_TIMESTAMP,updated_by BIGINT,updated_at DATETIME DEFAULT CURRENT_TIMESTAMP,UNIQUE KEY uk_pt_coach_fee_rule(coach_id,product_id,store_id,rule_type))");
        jdbc.execute("INSERT INTO pt_product_type(id,type_name) VALUES(2,'节次套餐'),(3,'包月服务')");
        jdbc.execute("INSERT INTO pt_product VALUES(101,3),(102,3),(103,2)");
        jdbc.execute("INSERT INTO pt_coach VALUES(1,'测试教练')");
        jdbc.execute("INSERT INTO pt_coach_fee_rule(id,coach_id,product_id,store_id,rule_name,rule_type,lesson_fee,commission_rate,standard_lesson_count,below_standard_lesson_fee) VALUES(10,1,101,0,'包月默认',3,0,40,10,50),(20,1,102,0,'包季默认',3,0,40,10,50)");
        jdbc.execute("ALTER TABLE pt_coach_fee_rule AUTO_INCREMENT=100");
        Path directory = Files.createTempDirectory("commission-type-migration-");
        String file = "V20261031_01__commission_rule_product_type.sql";
        try (InputStream input = new ClassPathResource("db/migration/" + file).getInputStream()) {
            Files.copy(input, directory.resolve(file));
        }
        flyway = Flyway.configure().dataSource(source).locations("filesystem:" + directory)
                .baselineOnMigrate(true).baselineVersion("0").load();
    }

    @Test public void migratesIdenticalProductRulesOnceAndPreservesOriginalsAndIds() {
        flyway.migrate();
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule", Integer.class));
        assertEquals(Long.valueOf(3), jdbc.queryForObject("SELECT product_type_id FROM pt_coach_fee_rule WHERE id=10", Long.class));
        assertEquals(Integer.valueOf(2), jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule_product_backup_20261031", Integer.class));
        jdbc.update("INSERT INTO pt_coach_fee_rule(coach_id,product_type_id,store_id,rule_type) VALUES(1,2,0,2)");
        assertEquals(Long.valueOf(100), jdbc.queryForObject("SELECT id FROM pt_coach_fee_rule WHERE rule_type=2", Long.class));
        flyway.migrate();
        assertEquals(Integer.valueOf(2), jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule", Integer.class));
    }

    @Test public void conflictingRatesStopBeforeChangingTheOriginalTable() {
        jdbc.update("UPDATE pt_coach_fee_rule SET commission_rate=50 WHERE id=20");
        rejectMigration("参数冲突");
        assertEquals(Integer.valueOf(2), jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule WHERE product_id>0", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='pt_coach_fee_rule_product_backup_20261031'", Integer.class).intValue());
    }

    @Test public void missingProductStopsWithoutChangingOriginals() {
        jdbc.update("DELETE FROM pt_product WHERE id=101"); rejectMigration("无效商品类型");
        assertEquals(Integer.valueOf(2), jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule", Integer.class));
    }

    @Test public void thresholdDifferencesAlsoStopMigration() {
        jdbc.update("UPDATE pt_coach_fee_rule SET standard_lesson_count=30 WHERE id=20"); rejectMigration("参数冲突");
    }

    @Test public void changedCatalogTypeCannotSilentlyChangeAnActiveOrderRule() {
        jdbc.update("INSERT INTO pt_private_order(id,product_id,deleted,product_type_id,order_status) VALUES(1,101,0,2,1)");
        flyway.migrate();
        assertEquals(Long.valueOf(2),jdbc.queryForObject("SELECT product_type_id FROM pt_private_order WHERE id=1",Long.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule",Integer.class).intValue());
        assertEquals(new BigDecimal("40.00"),jdbc.queryForObject("SELECT commission_rate FROM pt_coach_fee_rule WHERE product_type_id=2",BigDecimal.class));
        assertTrue(jdbc.queryForObject("SELECT id FROM pt_coach_fee_rule WHERE product_type_id=2",Long.class)>=100);
        assertEquals(Long.valueOf(101),jdbc.queryForObject("SELECT product_id FROM pt_coach_fee_rule_product_backup_20261031 WHERE id=10",Long.class));
        flyway.migrate();
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule",Integer.class).intValue());
    }

    @Test public void missingOrderSnapshotStillStopsMigration() {
        jdbc.update("INSERT INTO pt_private_order(id,product_id,deleted,order_status) VALUES(1,101,0,1)");
        rejectMigration("旧订单类型");
    }

    @Test public void preservesLegacySixAndSevenAndIgnoresClosedOrders() {
        jdbc.update("INSERT INTO pt_product_type(id,type_name) VALUES(6,'旧伴练'),(7,'旧包月以上')");
        jdbc.update("INSERT INTO pt_coach_fee_rule(coach_id,product_id,store_id,rule_type,commission_rate) VALUES(1,103,87,1,40)");
        jdbc.update("INSERT INTO pt_private_order(id,product_id,deleted,product_type_id,order_status) VALUES(70,103,0,6,2),(85,103,0,6,2),(71,101,0,7,2),(99,101,0,2,4)");
        flyway.migrate();
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule",Integer.class).intValue());
        assertEquals(new BigDecimal("40.00"),jdbc.queryForObject("SELECT commission_rate FROM pt_coach_fee_rule WHERE product_type_id=6 AND rule_type=1 AND store_id=87",BigDecimal.class));
        assertEquals(Integer.valueOf(10),jdbc.queryForObject("SELECT standard_lesson_count FROM pt_coach_fee_rule WHERE product_type_id=7 AND rule_type=3",Integer.class));
        assertEquals(Integer.valueOf(0),jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule WHERE product_type_id=2 AND rule_type=3",Integer.class));
        assertEquals(Long.valueOf(6),jdbc.queryForObject("SELECT product_type_id FROM pt_private_order WHERE id=70",Long.class));
        assertEquals(Long.valueOf(7),jdbc.queryForObject("SELECT product_type_id FROM pt_private_order WHERE id=71",Long.class));
    }

    @Test public void legacyAliasConflictsMustNotChooseARate() {
        jdbc.update("INSERT INTO pt_private_order(id,product_id,deleted,product_type_id,order_status) VALUES(1,101,0,2,1)");
        jdbc.update("INSERT INTO pt_coach_fee_rule(coach_id,product_id,store_id,rule_type,commission_rate) VALUES(1,103,0,3,50)");
        // 主商品类型3规则正常，旧类型别名与另一商品映射至类型2的销售规则冲突。
        jdbc.update("UPDATE pt_coach_fee_rule SET rule_type=2 WHERE id IN(10,20) OR product_id=103");
        rejectMigration("参数冲突");
    }

    @Test public void failedMigrationCanBeRetriedAfterExplicitConflictResolution() {
        jdbc.update("UPDATE pt_coach_fee_rule SET commission_rate=50 WHERE id=20");
        rejectMigration("参数冲突");
        jdbc.update("UPDATE pt_coach_fee_rule SET commission_rate=40 WHERE id=20");
        flyway.repair();flyway.migrate();
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM pt_coach_fee_rule",Integer.class).intValue());
    }

    @Test public void newProductAutomaticallyUsesTypeRuleAndGroupedEditRoundTrips() throws Exception {
        flyway.migrate();
        Configuration config = new Configuration(); config.setMapUnderscoreToCamelCase(true);
        config.setEnvironment(new Environment("isolated-type", new JdbcTransactionFactory(), source));
        for (String name : Arrays.asList("PtCoachFeeRuleDao", "PtProductTypeDao")) {
            String path = "mapper/sys/" + name + ".xml";
            try (InputStream input = new ClassPathResource(path).getInputStream()) {
                new XMLMapperBuilder(input, config, path, config.getSqlFragments()).parse();
            }
        }
        try (SqlSession session = new SqlSessionFactoryBuilder().build(config).openSession()) {
            SysCoachFeeRuleServiceImpl service = new SysCoachFeeRuleServiceImpl();
            inject(service,"ptCoachFeeRuleDao",session.getMapper(PtCoachFeeRuleDao.class));
            inject(service,"ptProductTypeDao",session.getMapper(PtProductTypeDao.class));
            // 新商品在规则配置后创建，无需再增加规则明细。
            jdbc.update("INSERT INTO pt_product VALUES(999,3)");
            Long type = jdbc.queryForObject("SELECT product_type_id FROM pt_product WHERE id=999", Long.class);
            assertEquals(Long.valueOf(10),service.matchFeeRuleByProductType(1L,type,87L,3).getId());
            assertNull(service.matchFeeRuleByProductType(1L,2L,87L,3));
            PtCoachFeeRuleEntity form = new PtCoachFeeRuleEntity(); form.setRuleName("按类型默认");
            form.setCoachIds(Collections.singletonList(1L)); form.setStoreIds(Arrays.asList(79L,87L));
            form.setProductTypeIds(Collections.singletonList(2L)); form.setRuleType(2);
            form.setCommissionRate(new BigDecimal("12")); form.setStatus(1); service.save(form);
            Map<String,Object> query=new HashMap<>();query.put("ruleType",2);
            List<PtCoachFeeRuleEntity> groups=service.queryGroupedList(query);
            assertEquals(1,groups.size()); PtCoachFeeRuleEntity group=groups.get(0);
            assertEquals("2",group.getProductTypeIdCsv()); assertEquals("节次套餐",group.getProductTypeNameCsv());
            List<Long> ids=new ArrayList<>();for(String id:group.getIdCsv().split(","))ids.add(Long.valueOf(id));
            group.setIds(ids);group.setProductTypeIds(Collections.singletonList(2L));
            group.setStoreIds(Arrays.asList(79L,87L));group.setCoachIds(Collections.singletonList(1L));
            group.setCommissionRate(new BigDecimal("15"));service.update(group);
            assertEquals(0,new BigDecimal("15").compareTo(service.matchFeeRuleByProductType(1L,2L,87L,2).getCommissionRate()));
            assertEquals(2,service.queryList(query).size());
            service.changeStatus(service.queryObject(service.queryList(query).get(0).getId()).getId(),0);
            assertEquals(1,session.getMapper(PtCoachFeeRuleDao.class).countByProductType(3L,null));
            session.rollback();
        }
    }
    @Test public void separatesDefaultScopeAndPreservesSparseCombinationsOnEdit() throws Exception {
        flyway.migrate();
        jdbc.update("INSERT INTO pt_product_type(id,type_name) VALUES(4,'小班课')");
        jdbc.update("INSERT INTO pt_coach VALUES(2,'另一教练')");
        jdbc.update("INSERT INTO pt_coach_fee_rule(coach_id,product_type_id,store_id,rule_name,rule_type,lesson_fee,commission_rate,created_at) VALUES(1,0,79,'范围回归',2,0,10,'2026-01-01'),(1,2,79,'范围回归',2,0,10,'2026-01-01'),(2,4,87,'范围回归',2,0,10,'2026-01-01')");
        Configuration config = new Configuration(); config.setMapUnderscoreToCamelCase(true);
        config.setEnvironment(new Environment("scope-test", new JdbcTransactionFactory(), source));
        for (String name : Arrays.asList("PtCoachFeeRuleDao", "PtProductTypeDao")) {
            String path = "mapper/sys/" + name + ".xml";
            try (InputStream input = new ClassPathResource(path).getInputStream()) {
                new XMLMapperBuilder(input, config, path, config.getSqlFragments()).parse();
            }
        }
        try (SqlSession session = new SqlSessionFactoryBuilder().build(config).openSession()) {
            PtCoachFeeRuleDao dao = session.getMapper(PtCoachFeeRuleDao.class);
            SysCoachFeeRuleServiceImpl service = new SysCoachFeeRuleServiceImpl();
            inject(service,"ptCoachFeeRuleDao",dao);
            inject(service,"ptProductTypeDao",session.getMapper(PtProductTypeDao.class));
            Map<String,Object> query = new HashMap<>(); query.put("ruleType",2);
            List<PtCoachFeeRuleEntity> groups = service.queryGroupedList(query);
            assertEquals(2,groups.size()); assertEquals(2,dao.queryGroupedTotal(query));
            query.put("offset",0); query.put("limit",1);
            assertEquals(1,dao.queryGroupedList(query).size());
            PtCoachFeeRuleEntity specific = groups.stream().filter(g -> g.getProductTypeId()>0).findFirst().get();
            PtCoachFeeRuleEntity defaults = groups.stream().filter(g -> g.getProductTypeId()==0).findFirst().get();
            assertEquals("0",defaults.getProductTypeIdCsv());
            assertTrue(defaults.getProductTypeNameCsv().contains("默认规则"));
            List<Long> ids = new ArrayList<>();
            for (String id : specific.getIdCsv().split(",")) ids.add(Long.valueOf(id));
            specific.setIds(ids); specific.setCoachIds(Arrays.asList(1L,2L));
            specific.setStoreIds(Arrays.asList(79L,87L)); specific.setProductTypeIds(Arrays.asList(2L,4L));
            specific.setCommissionRate(new BigDecimal("12"));
            List<Long> mixed = new ArrayList<>(ids); mixed.add(defaults.getId()); specific.setIds(mixed);
            try { service.update(specific); fail("混合默认范围必须拒绝"); }
            catch (com.dlc.common.exception.RRException expected) { assertTrue(expected.getMessage().contains("同一组")); }
            specific.setIds(ids); service.update(specific);
            query.remove("offset"); query.remove("limit");
            List<PtCoachFeeRuleEntity> rows = service.queryList(query);
            assertEquals(3,rows.size());
            assertEquals(2,rows.stream().filter(r -> r.getProductTypeId()>0).count());
            assertTrue(rows.stream().anyMatch(r -> r.getCoachId()==1 && r.getStoreId()==79 && r.getProductTypeId()==2));
            assertTrue(rows.stream().anyMatch(r -> r.getCoachId()==2 && r.getStoreId()==87 && r.getProductTypeId()==4));
            assertEquals(0,service.queryObject(defaults.getId()).getCommissionRate().compareTo(new BigDecimal("10")));
            session.rollback();
        }
    }

    private void rejectMigration(String message) {
        try { flyway.migrate(); fail("应拒绝迁移"); }
        catch (org.flywaydb.core.api.FlywayException expected) {
            StringBuilder errors=new StringBuilder();for(Throwable e=expected;e!=null;e=e.getCause())errors.append(e.getMessage());
            assertTrue(errors.toString(),errors.toString().contains(message));
        }
    }
    private void inject(Object target,String name,Object value) throws Exception {
        Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,value);
    }
}
