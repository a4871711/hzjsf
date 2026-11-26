package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.RedisUtils;
import com.dlc.modules.api.dao.*;
import com.dlc.modules.api.entity.*;
import com.dlc.modules.api.service.FriendInviteService;
import com.dlc.modules.api.service.FitCardPricingService;
import com.dlc.modules.api.service.StudentCertificationService;
import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.sys.dao.SysCouponPurchaseDao;
import com.dlc.modules.sys.entity.CouponPurchaseStoreForm;
import com.dlc.modules.sys.service.SysCouponPurchaseService;
import com.dlc.modules.sys.service.impl.SysCouponPurchaseServiceImpl;
import com.dlc.modules.sys.service.impl.SysFriendInviteServiceImpl;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.jedis.JedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.interceptor.*;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** 显式指定隔离实例后运行；不读取项目数据库/Redis配置，也不调用微信服务。 */
public class ProblemDocumentIntegrationTest {
    private static DriverManagerDataSource dataSource;
    private static JdbcTemplate jdbc;
    private static SqlSessionTemplate sessions;

    @BeforeClass public static void migrateAndLoadMappers() throws Exception {
        String url = System.getProperty("hzjsf.problem.jdbcUrl");
        Assume.assumeNotNull(url);
        if (!url.startsWith("jdbc:mysql://127.0.0.1:23316/hzjsf_problem?")) throw new IllegalArgumentException("仅允许专用隔离测试库");
        dataSource = new DriverManagerDataSource(url, "root", "");
        dataSource.setDriverClassName("com.mysql.cj.jdbc.Driver"); jdbc = new JdbcTemplate(dataSource);
        for (Map<String, Object> row : jdbc.queryForList("SHOW TABLES")) {
            String table = String.valueOf(row.values().iterator().next());
            jdbc.execute("DROP TABLE `" + table.replace("`", "``") + "`");
        }
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("problem-document-fixture.sql"));
            for (String migration : new String[]{"V20261005_01__add_student_certification.sql", "V20261005_05__add_coupon_pack_purchase.sql",
                    "V20261005_06__add_mixed_coupon_pack.sql", "V20261005_08__add_friend_invitation_rewards.sql", "V20261006_01__coupon_pack_sys_coupon_source.sql"}) {
                ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/" + migration));
            }
        }
        jdbc.update("INSERT INTO member_student_certification(user_id,real_name,school_name,graduation_date,photo_key,status,reviewed_at,create_time,update_time) VALUES(100,'测试学生','测试学校','2030-06-30','test',2,'2026-10-11 10:00:00',NOW(),NOW())");
        jdbc.update("INSERT INTO mk_invite_activity(id,title,status) VALUES(90,'历史营销券活动',0)");
        jdbc.update("INSERT INTO mk_invite_tier(id,activity_id,threshold_count,coupon_id,coupon_quantity,coupon_name,coupon_type,valid_days) VALUES(90,90,1,7,1,'其他营销券',1,30)");
        jdbc.update("INSERT INTO mk_coupon_pack_order(id,order_no,member_id,coupon_id,coupon_name,coupon_type,valid_days,pack_quantity,payable_amount,order_status,paid_time) VALUES(77,'CPLEGACY77d',100,7,'历史券包',1,30,1,111,1,NOW()),(78,'CPLEGACY78d',100,7,'历史券包',1,30,1,111,1,NOW())");
        jdbc.update("INSERT INTO income_pay_detail(userId,orderNo,storeId,payType,money) VALUES(100,'CPLEGACY77d',100,16,111),(100,'CPLEGACY78d',300,16,111)");
        Flyway flyway = new Flyway(); flyway.setDataSource(dataSource); flyway.setLocations("classpath:db/migration");
        flyway.setBaselineOnMigrate(true); flyway.setBaselineVersion(MigrationVersion.fromVersion("20261011"));
        assertEquals(4, flyway.migrate()); flyway.validate();
        Configuration configuration = new Configuration(); configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("problem-document", new SpringManagedTransactionFactory(), dataSource));
        for (String file : new String[]{"api/StudentCertificationDao.xml", "api/CouponPackDao.xml", "api/CouponPackOrderDao.xml",
                "api/FriendInviteDao.xml", "api/DeviceMapper.xml", "api/PtPrivateAppointmentDao.xml", "sys/SysCouponPurchaseDao.xml"}) {
            String resource = "mapper/" + file;
            try (java.io.InputStream input = new ClassPathResource(resource).getInputStream()) {
                new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
            }
        }
        sessions = new SqlSessionTemplate(new SqlSessionFactoryBuilder().build(configuration));
    }

    @Test public void historicalCertificationAndMenusAreMigrated() {
        StudentCertification application = sessions.getMapper(StudentCertificationDao.class).latest(100L);
        assertEquals("2026-10-11", application.getCertifiedDate()); assertEquals("2027-10-10", application.getExpiresDate());
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT appointment_qr_enabled FROM about_us WHERE id=1", Integer.class));
        assertEquals(Integer.valueOf(3), jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu WHERE perms IN ('sys:studentCertification:manage','sys:couponPurchase:list','sys:couponStoreChange:list')", Integer.class));
        assertEquals("mk", sessions.getMapper(FriendInviteDao.class).tiers(90L).get(0).getCouponSource());
        assertEquals(Long.valueOf(10), jdbc.queryForObject("SELECT purchase_store_addr_id FROM mk_coupon_pack_order WHERE id=77", Long.class));
        assertNull(jdbc.queryForObject("SELECT purchase_store_addr_id FROM mk_coupon_pack_order WHERE id=78", Long.class));
    }

    @Test public void nativeAppointmentQueriesRespectTheExactTwoHourWindowAndOwner() {
        PtPrivateAppointmentDao dao = sessions.getMapper(PtPrivateAppointmentDao.class);
        assertNull(dao.queryCurrentDoorAppointment(100L,"2026-10-12 14:29:59"));
        assertNotNull(dao.queryNextDoorAppointment(100L,"2026-10-12 14:29:59"));
        assertNotNull(dao.queryCurrentDoorAppointment(100L,"2026-10-12 14:30:00"));
        assertNotNull(dao.queryCurrentDoorAppointment(100L,"2026-10-12 16:29:59"));
        assertNull(dao.queryCurrentDoorAppointment(100L,"2026-10-12 16:30:00"));
        assertNotNull(dao.queryExpiredTodayDoorAppointment(100L,"2026-10-12 16:30:00"));
        assertNull(dao.queryDoorAppointmentById(9L,200L));
    }

    @Test public void studentStatusChangesDriveActualCardPricingAndListFilters() throws Exception {
        jdbc.update("DELETE FROM member_student_certification WHERE user_id=200");
        jdbc.update("INSERT INTO member_student_certification(user_id,real_name,school_name,graduation_date,photo_key,status,pending_user_id,create_time,update_time) VALUES(200,'测试学生乙','测试学校','2027-06-30','test',1,200,NOW(),NOW())");
        StudentCertificationServiceImpl target = new StudentCertificationServiceImpl(); field(target,"dao",sessions.getMapper(StudentCertificationDao.class));
        field(target,"clock",Clock.fixed(Instant.parse("2026-10-12T02:00:00Z"),ZoneId.of("Asia/Shanghai")));
        StudentCertificationService service = transactional(target);
        Long id = sessions.getMapper(StudentCertificationDao.class).latest(200L).getId(); service.review(id,true,null,"2027-06-30",1L);
        FitCard card = new FitCard(); card.setFitCardId(11L); card.setCardPrice(new BigDecimal("399")); card.setStudentPrice(new BigDecimal("299"));
        FitCardPricingService pricing = new FitCardPricingService();
        assertEquals(new BigDecimal("299"),pricing.quote(card,false,service.isStudent(200L),null).getPrice());
        service.changeStatus(id,"freeze",1L); assertEquals(new BigDecimal("399"),pricing.quote(card,false,service.isStudent(200L),null).getPrice());
        Map<String,Object> filter = new HashMap<>(); filter.put("status","6"); filter.put("offset",0); filter.put("limit",10);
        assertEquals(1,service.queryTotal(filter)); assertEquals(1,service.queryList(filter).size());
        service.changeStatus(id,"enable",1L); assertTrue(service.isStudent(200L));
        assertEquals("2027-10-11",sessions.getMapper(StudentCertificationDao.class).latest(200L).getExpiresDate());
        service.changeStatus(id,"cancel",1L); assertFalse(service.isStudent(200L));
    }

    @Test public void invitationSearchSaveAndGrantUseSysCouponsWithoutChangingLegacyIds() throws Exception {
        CouponPackTemplateService template = new CouponPackTemplateService(); field(template,"couponPackDao",sessions.getMapper(CouponPackDao.class));
        SysFriendInviteServiceImpl admin = new SysFriendInviteServiceImpl(); field(admin,"couponPackDao",sessions.getMapper(CouponPackDao.class));
        field(admin,"couponPackTemplateService",template); field(admin,"friendInviteDao",sessions.getMapper(FriendInviteDao.class));
        List<CouponPackItem> found = admin.options("高盛"); assertEquals(1,found.size()); assertEquals("sys",found.get(0).getCouponSource());
        InviteTier tier = new InviteTier(); tier.setThresholdCount(1); tier.setRewardDays(0); tier.setCouponId(7L); tier.setCouponQuantity(1); tier.setCouponSource("sys");
        InviteActivity activity = new InviteActivity(); activity.setTitle("测试邀请活动"); activity.setStatus(0); activity.setTiers(Collections.singletonList(tier)); admin.save(activity);
        InviteMember member = new InviteMember(); member.setActivityId(activity.getId()); member.setMemberId(100L); member.setInviteCode("11111111111111111111111111111111");
        FriendInviteDao dao = sessions.getMapper(FriendInviteDao.class); dao.saveMember(member); dao.saveEvent(member.getId(),200L,55L,"2222222222222222222222222222222222222222222222222222222222222222");
        FriendInviteServiceImpl target = new FriendInviteServiceImpl(); field(target,"friendInviteDao",dao); FriendInviteService service = transactional(target);
        service.process(member.getId()); service.process(member.getId());
        assertEquals(Integer.valueOf(1),jdbc.queryForObject("SELECT COUNT(*) FROM coupon WHERE invite_reward_id IS NOT NULL",Integer.class));
        assertEquals("高盛店60回归券",jdbc.queryForObject("SELECT couponTitle FROM coupon WHERE invite_reward_id IS NOT NULL",String.class));
        assertEquals("10",jdbc.queryForObject("SELECT storeAddrIds FROM coupon WHERE invite_reward_id IS NOT NULL",String.class));
        assertEquals(Integer.valueOf(0),jdbc.queryForObject("SELECT COUNT(*) FROM mk_member_coupon WHERE invite_reward_id IS NOT NULL",Integer.class));
    }

    @Test public void ordersRecordSelectedStoreAndOnlyPaidOrdersEnterPurchaseHistory() throws Exception {
        jdbc.update("INSERT INTO mk_coupon_pack(id,coupon_name,sale_price,original_price,status,coupon_source) VALUES(1,'测试组合',111,120,1,'sys')");
        jdbc.update("INSERT INTO mk_coupon_pack_item(pack_id,coupon_id,quantity) VALUES(1,7,1)");
        CouponPackTemplateService template = new CouponPackTemplateService(); field(template,"couponPackDao",sessions.getMapper(CouponPackDao.class));
        CouponPackServiceImpl service = new CouponPackServiceImpl(); field(service,"couponPackOrderDao",sessions.getMapper(CouponPackOrderDao.class));
        field(service,"couponPackDao",sessions.getMapper(CouponPackDao.class)); field(service,"couponPackTemplateService",template);
        UserInfoVo user = new UserInfoVo(); user.setUserId(300L); user.setOpenId("test-open-id");
        CouponPackOrder first = service.create(user,1L,10L); assertEquals(first.getId(),service.create(user,1L,10L).getId());
        CouponPackOrder other = service.create(user,1L,20L); assertNotEquals(first.getId(),other.getId());
        assertTrue(sessions.getMapper(CouponPackOrderDao.class).myOrders(300L).isEmpty());
        jdbc.update("UPDATE mk_coupon_pack_order SET order_status=1,paid_time=NOW() WHERE id=?",first.getId());
        assertEquals(1,sessions.getMapper(CouponPackOrderDao.class).myOrders(300L).size());
        assertEquals("门店甲",sessions.getMapper(CouponPackOrderDao.class).myOrders(300L).get(0).getPurchaseStoreName());
    }

    @Test public void actualTransactionsRollBackBothStoreAndAccountingWhenAuditFails() throws Exception {
        String number = "CPauditrollbackd";
        jdbc.update("INSERT INTO mk_coupon_pack_order(order_no,member_id,coupon_id,coupon_name,coupon_type,valid_days,pack_quantity,payable_amount,order_status,purchase_store_addr_id,paid_time) VALUES(?,100,7,'测试券',1,180,1,111,1,10,NOW())",number);
        Long id = jdbc.queryForObject("SELECT id FROM mk_coupon_pack_order WHERE order_no=?",Long.class,number);
        jdbc.update("INSERT INTO income_pay_detail(userId,orderNo,storeId,payType,money) VALUES(100,?,100,16,111)",number);
        SysCouponPurchaseServiceImpl target = new SysCouponPurchaseServiceImpl(); field(target,"dao",sessions.getMapper(SysCouponPurchaseDao.class));
        SysCouponPurchaseService service = transactional(target); CouponPurchaseStoreForm form = new CouponPurchaseStoreForm();
        form.setId(id); form.setStoreAddrId(20L); form.setExpectedStoreAddrId(10L); form.setReason("测试调整");
        try { service.changeStore(form,999L,"10,20"); fail("不存在的操作账号须导致审计写入失败"); }
        catch (RuntimeException expected) { assertEquals(Long.valueOf(10),jdbc.queryForObject("SELECT purchase_store_addr_id FROM mk_coupon_pack_order WHERE id=?",Long.class,id)); }
        assertEquals(Long.valueOf(100),jdbc.queryForObject("SELECT storeId FROM income_pay_detail WHERE orderNo=?",Long.class,number));
        service.changeStore(form,2L,"10,20");
        assertEquals(Long.valueOf(20),jdbc.queryForObject("SELECT purchase_store_addr_id FROM mk_coupon_pack_order WHERE id=?",Long.class,id));
        assertEquals(Long.valueOf(200),jdbc.queryForObject("SELECT storeId FROM income_pay_detail WHERE orderNo=?",Long.class,number));
        assertEquals("storeOperator",jdbc.queryForObject("SELECT operator_account FROM coupon_purchase_store_change WHERE order_id=?",String.class,id));
        assertEquals("门店甲",jdbc.queryForObject("SELECT before_store_name FROM coupon_purchase_store_change WHERE order_id=?",String.class,id));
        try { service.changeStore(form,2L,"10,20"); fail("过期的门店快照须拒绝"); } catch (RRException expected) { assertTrue(expected.getMessage().contains("已变化")); }
        assertEquals(Integer.valueOf(1),jdbc.queryForObject("SELECT COUNT(*) FROM coupon_purchase_store_change WHERE order_id=?",Integer.class,id));
        Map<String,Object> params = new HashMap<>(); params.put("storeAddrId","20");
        assertEquals(1,service.orders(params,2L,"20").getTotalCount()); assertEquals(0,service.orders(params,2L,"30").getTotalCount());
        assertEquals(1,service.changes(params,2L,"10").getTotalCount());
    }

    @Test public void redisNonceCreationIsAtomicAndDoesNotRefreshAnExistingExpiry() throws Exception {
        JedisConnectionFactory connection = new JedisConnectionFactory(); connection.setHostName("127.0.0.1"); connection.setPort(16385); connection.afterPropertiesSet();
        ThreadPoolExecutor pool = new ThreadPoolExecutor(4,4,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<Runnable>(16));
        try {
            RedisTemplate<String,String> redis = new RedisTemplate<>(); redis.setConnectionFactory(connection); redis.setDefaultSerializer(new StringRedisSerializer()); redis.afterPropertiesSet();
            RedisUtils util = new RedisUtils(); field(util,"redisTemplate",redis); String key = "problem:nonce:" + UUID.randomUUID();
            List<Future<String>> futures = new ArrayList<>();
            for (int i=0;i<8;i++) { final String candidate = UUID.randomUUID().toString(); futures.add(pool.submit(() -> util.getOrSetExpiring(key,candidate,15))); }
            Set<String> values = new HashSet<>(); for (Future<String> future : futures) values.add(future.get(10,TimeUnit.SECONDS));
            assertEquals(1,values.size()); assertEquals(values.iterator().next(),util.getOrSetExpiring(key,"replacement",3600));
            assertTrue(redis.getExpire(key,TimeUnit.SECONDS) <= 15); redis.delete(key);
        } finally { pool.shutdownNow(); connection.destroy(); }
    }

    @SuppressWarnings("unchecked") private <T> T transactional(Object target) {
        MatchAlwaysTransactionAttributeSource source = new MatchAlwaysTransactionAttributeSource();
        RuleBasedTransactionAttribute attribute = new RuleBasedTransactionAttribute(); attribute.setRollbackRules(Collections.singletonList(new RollbackRuleAttribute(Exception.class))); source.setTransactionAttribute(attribute);
        ProxyFactory proxy = new ProxyFactory(target); proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(dataSource),source)); return (T)proxy.getProxy();
    }
    private static void field(Object target,String name,Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target,value);
    }
}
