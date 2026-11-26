package com.dlc.modules.api.service.impl;

import com.dlc.common.utils.PrivateContractDates;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.sys.dao.SysMemberBenefitDao;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.Statement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** 使用独立的本机空库验证日期边界，不读取业务库配置。 */
public class PrivateContractDateMapperTest {
    private static SqlSession session;
    private static PtMemberPrivateBenefitDao api;
    private static SysMemberBenefitDao admin;
    private static PrivateSettlementDao settlement;

    @BeforeClass public static void setup() throws Exception {
        String url = System.getProperty("privateContractDate.testJdbcUrl");
        assumeNotNull(url);
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/private_contract_date_regression(?:\\?.*)?"));
        DriverManagerDataSource source = new DriverManagerDataSource(url, "root", "");
        try (Connection connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("private-contract-date-regression.sql"));
        }
        Configuration config = new Configuration();
        config.setMapUnderscoreToCamelCase(true);
        config.setEnvironment(new Environment("contract-date-test", new JdbcTransactionFactory(), source));
        for (String file : Arrays.asList("api/PtMemberPrivateBenefitDao.xml", "sys/SysMemberBenefitDao.xml",
                "api/PrivateSettlementDao.xml")) {
            String resource = "mapper/" + file;
            try (InputStream input = new ClassPathResource(resource).getInputStream()) {
                new XMLMapperBuilder(input, config, resource, config.getSqlFragments()).parse();
            }
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession();
        api = session.getMapper(PtMemberPrivateBenefitDao.class);
        admin = session.getMapper(SysMemberBenefitDao.class);
        settlement = session.getMapper(PrivateSettlementDao.class);
    }

    @AfterClass public static void close() { if (session != null) session.close(); }

    @Before public void reset() throws Exception {
        session.rollback();
        // 固定数据库的当前时间，确保午夜边界不会受测试运行时刻影响。
        execute("SET timestamp = UNIX_TIMESTAMP('2026-11-18 22:00:00')");
        execute("DELETE FROM pt_member_private_benefit");
        execute("DELETE FROM pt_private_order");
        execute("DELETE FROM pt_private_settlement_cycle");
        execute("INSERT INTO pt_private_order(id,order_no) VALUES(1,'DATE_TEST')");
        execute("INSERT INTO pt_member_private_benefit(id,order_id,effective_at,expire_at) "
                + "VALUES(1,1,'2026-10-28 20:11:48','2026-11-18 20:11:49')");
    }

    @Test public void expirationDayRemainsUsableUntilTheNextDay() throws Exception {
        assertTrue(api.queryExpirableIds(100).isEmpty());
        assertEquals(0, api.markExpired(1L));
        execute("SET timestamp = UNIX_TIMESTAMP('2026-11-19 00:00:00')");
        assertEquals(Collections.singletonList(1L), api.queryExpirableIds(100));
        assertEquals(1, api.markExpired(1L));
    }

    @Test public void effectiveDayStartsAtMidnightAndOnlyDatesAreReturned() throws Exception {
        execute("UPDATE pt_member_private_benefit SET effective_at='2026-11-18 23:59:59'");
        Map<String,Object> row = admin.queryList(Collections.emptyMap()).get(0);
        assertEquals("2026-11-18", row.get("effectiveAt"));
        assertEquals("2026-11-18", row.get("expireAt"));
        assertEquals(0, ((Number)row.get("activationPending")).intValue());
        Map<String,Object> stat = admin.queryStat(Collections.emptyMap());
        assertEquals(1, ((Number)stat.get("activeCount")).intValue());
        assertEquals(0, ((Number)stat.get("pendingCount")).intValue());
        assertEquals(Collections.singletonList(1L), admin.lockPausableBenefitIds(Collections.singletonList(1L), null));
    }

    @Test public void futureAndUndatedContractsArePendingInBothListAndStats() throws Exception {
        execute("UPDATE pt_member_private_benefit SET effective_at='2026-11-19 00:00:00'");
        Map<String,Object> params = new HashMap<>(); params.put("status",6);
        assertEquals(1, admin.queryList(params).size());
        assertEquals(1, ((Number)admin.queryStat(params).get("pendingCount")).intValue());
        execute("UPDATE pt_member_private_benefit SET effective_at=NULL");
        session.clearCache();
        assertEquals(1, admin.queryList(params).size());
        Map<String,Object> stat = admin.queryStat(params);
        assertEquals(0, ((Number)stat.get("activeCount")).intValue());
        assertEquals(1, ((Number)stat.get("pendingCount")).intValue());
    }

    @Test public void earlyActivationPreservesCalendarDatesRegardlessOfTimes() throws Exception {
        execute("UPDATE pt_member_private_benefit SET effective_at='2026-10-28 20:11:48'");
        Date completedAt = Date.from(LocalDate.of(2026,10,26).atTime(23,59)
                .atZone(java.time.ZoneId.systemDefault()).toInstant());
        assertEquals(1, api.activateOnFirstCompletion(1L, completedAt));
        assertEquals(LocalDate.of(2026,10,26), PrivateContractDates.date(api.queryObject(1L).getEffectiveAt()));
        assertEquals(LocalDate.of(2026,11,16), PrivateContractDates.date(api.queryObject(1L).getExpireAt()));
        assertEquals(0, api.activateOnFirstCompletion(1L, completedAt));
    }

    @Test public void extendingOnExpirationDayUsesTheOriginalDate() {
        assertEquals(1, api.extendValidityByOrderId(1L, 2));
        assertEquals(LocalDate.of(2026,11,20), PrivateContractDates.date(api.queryObject(1L).getExpireAt()));
    }

    @Test public void reducingToTodayDoesNotExpireButReducingToYesterdayDoes() {
        assertEquals(1, admin.updateExpireDateBatch(Collections.singletonList(1L), 0, null));
        assertEquals(Integer.valueOf(1), api.queryObject(1L).getStatus());
        assertEquals(1, admin.updateExpireDateBatch(Collections.singletonList(1L), -1, null));
        assertEquals(Integer.valueOf(3), api.queryObject(1L).getStatus());
        assertEquals(1, admin.updateExpireDateBatch(Collections.singletonList(1L), 1, null));
        assertEquals(Integer.valueOf(1), api.queryObject(1L).getStatus());
    }

    @Test public void lastCycleCandidateWaitsForTheWholeExpirationDay() throws Exception {
        execute("INSERT INTO pt_private_settlement_cycle(id,benefit_id,order_id,cycle_no,total_cycles,start_at,end_at) "
                + "VALUES(1,1,1,1,1,'2026-10-28','2026-11-18 00:00:00')");
        assertTrue(settlement.dueBenefitIds(PrivateContractDates.atStart(LocalDate.of(2026,11,18))).isEmpty());
        assertEquals(Collections.singletonList(1L), settlement.dueBenefitIds(
                PrivateContractDates.atStart(LocalDate.of(2026,11,19))));
    }

    @Test public void threeDayPauseStartsTodayAndRestoresAfterTheInclusiveEndDate() throws Exception {
        startThreeDayPause();
        Map<String,Object> row = admin.queryList(Collections.emptyMap()).get(0);
        assertEquals("2026-10-29", row.get("pauseStartedAt"));
        assertEquals("2026-10-31", row.get("pauseEndsAt"));
        assertEquals(Integer.valueOf(5), api.queryObject(1L).getStatus());
        execute("SET timestamp=UNIX_TIMESTAMP('2026-10-31 23:59:59')");
        assertNull(admin.lockDuePause(1L));
        execute("SET timestamp=UNIX_TIMESTAMP('2026-11-01 00:00:00')");
        assertEquals(1, ((Number)admin.lockDuePause(1L).get("ended")).intValue());
        // 延迟两天扫描也只能顺延原计划的3天。
        assertEquals(1, admin.endPauseBatch(Collections.singletonList(1L), null, "2026-11-03 10:00:00"));
        assertEquals(LocalDate.of(2026,11,21), PrivateContractDates.date(api.queryObject(1L).getExpireAt()));
        assertEquals(Integer.valueOf(1), api.queryObject(1L).getStatus());
        assertEquals(0, admin.endPauseBatch(Collections.singletonList(1L), null, "2026-11-03 10:00:00"));
    }

    @Test public void earlyEndExtendsBenefitAndUnsettledCyclesByTheSameCalendarDays() throws Exception {
        startThreeDayPause();
        execute("UPDATE pt_private_order SET settlement_mode=2,settlement_started_at='2026-10-28'");
        execute("INSERT INTO pt_private_settlement_cycle(id,benefit_id,order_id,cycle_no,total_cycles,start_at,end_at,status) "
                + "VALUES(1,1,1,1,3,'2026-10-28','2026-11-28',0),"
                + "(2,1,1,2,3,'2026-11-28','2026-12-28',0),"
                + "(3,1,1,3,3,'2026-09-28','2026-10-28',1)");
        String end = "2026-10-30 14:00:00";
        settlement.extendPausedCycles(Collections.singletonList(1L), end);
        assertEquals(1, admin.endPauseBatch(Collections.singletonList(1L), null, end));
        assertEquals(LocalDate.of(2026,11,20), PrivateContractDates.date(api.queryObject(1L).getExpireAt()));
        assertEquals("2026-11-30", scalar("SELECT DATE(end_at) FROM pt_private_settlement_cycle WHERE id=1"));
        assertEquals("2026-11-30", scalar("SELECT DATE(start_at) FROM pt_private_settlement_cycle WHERE id=2"));
        assertEquals("2026-12-30", scalar("SELECT DATE(end_at) FROM pt_private_settlement_cycle WHERE id=2"));
        assertEquals("2026-10-28", scalar("SELECT DATE(end_at) FROM pt_private_settlement_cycle WHERE id=3"));
    }

    @Test public void singleDayAndFutureCancellationUseWholeDayCompensation() throws Exception {
        execute("SET timestamp=UNIX_TIMESTAMP('2026-10-29 14:00:00')");
        assertEquals(1, admin.startPauseBatch(Collections.singletonList(1L), null,
                "2026-10-29 00:00:00", "2026-10-30 00:00:00"));
        assertEquals(1, admin.endPauseBatch(Collections.singletonList(1L), null,"2026-10-29 15:00:00"));
        assertEquals(LocalDate.of(2026,11,19), PrivateContractDates.date(api.queryObject(1L).getExpireAt()));
        assertEquals(1, admin.startPauseBatch(Collections.singletonList(1L), null,
                "2026-10-30 00:00:00", "2026-11-01 00:00:00"));
        assertEquals(Integer.valueOf(1), api.queryObject(1L).getStatus());
        assertEquals(1, admin.endPauseBatch(Collections.singletonList(1L), null,"2026-10-29 16:00:00"));
        assertEquals(LocalDate.of(2026,11,19), PrivateContractDates.date(api.queryObject(1L).getExpireAt()));
    }

    @Test public void preStartCycleAccumulatesExactlyThreeDaysOnce() throws Exception {
        startThreeDayPause();
        execute("UPDATE pt_private_order SET settlement_mode=2");
        String endedAt = "2026-11-02 14:00:00";
        settlement.accumulatePreStartPause(Collections.singletonList(1L), endedAt);
        assertEquals("259200", scalar("SELECT settlement_pause_seconds FROM pt_private_order WHERE id=1"));
        assertEquals(1, admin.endPauseBatch(Collections.singletonList(1L), null,endedAt));
        settlement.accumulatePreStartPause(Collections.singletonList(1L), endedAt);
        assertEquals("259200", scalar("SELECT settlement_pause_seconds FROM pt_private_order WHERE id=1"));
    }

    private void startThreeDayPause() throws Exception {
        execute("SET timestamp=UNIX_TIMESTAMP('2026-10-29 14:00:00')");
        assertEquals(1, admin.startPauseBatch(Collections.singletonList(1L), null,
                "2026-10-29 00:00:00", "2026-11-01 00:00:00"));
    }

    private String scalar(String sql) throws Exception {
        try (Statement statement = session.getConnection().createStatement(); ResultSet result = statement.executeQuery(sql)) {
            assertTrue(result.next()); return result.getString(1);
        }
    }

    private void execute(String sql) throws Exception {
        try (Statement statement = session.getConnection().createStatement()) { statement.execute(sql); }
        session.clearCache();
    }
}
