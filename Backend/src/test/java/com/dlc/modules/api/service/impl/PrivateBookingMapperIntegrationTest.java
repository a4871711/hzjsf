package com.dlc.modules.api.service.impl;

import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.entity.PtCoachOption;
import com.dlc.modules.sys.dao.SysMemberBenefitDao;
import com.dlc.modules.sys.dao.SysPrivateAppointmentDao;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.io.InputStream;
import java.sql.Connection;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** 仅在显式提供的本机临时空库运行，不读取业务数据库配置。 */
public class PrivateBookingMapperIntegrationTest {
    private static SqlSession session;
    private static CoachApiDao coaches;
    private static SysPrivateAppointmentDao appointments;
    private static SysMemberBenefitDao benefits;

    @BeforeClass
    public static void setup() throws Exception {
        String url = System.getProperty("privateBooking.testJdbcUrl");
        assumeNotNull(url);
        assertTrue("必须使用本机独立测试库", url.matches(
                "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/private_booking_regression(?:\\?.*)?"));
        DriverManagerDataSource source = new DriverManagerDataSource(url, "root", "");
        try (Connection connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("private-booking-regression.sql"));
        }
        Configuration config = new Configuration();
        config.setMapUnderscoreToCamelCase(true);
        config.setEnvironment(new Environment("isolated-booking-test", new JdbcTransactionFactory(), source));
        for (String file : Arrays.asList("api/CoachApiDao.xml", "api/PtPrivateAppointmentDao.xml",
                "sys/SysPrivateAppointmentDao.xml", "sys/SysMemberBenefitDao.xml", "sys/SysPrivateSettlementDao.xml")) {
            String resource = "mapper/" + file;
            try (InputStream input = new ClassPathResource(resource).getInputStream()) {
                new XMLMapperBuilder(input, config, resource, config.getSqlFragments()).parse();
            }
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession();
        coaches = session.getMapper(CoachApiDao.class);
        appointments = session.getMapper(SysPrivateAppointmentDao.class);
        benefits = session.getMapper(SysMemberBenefitDao.class);
    }

    @AfterClass public static void close() { if (session != null) session.close(); }

    @Test public void bookingRuleReadsCoachConfirmationSettingFromProduct() {
        PtPrivateAppointmentDao booking = session.getMapper(PtPrivateAppointmentDao.class);
        assertEquals(Integer.valueOf(0), booking.selectProductRule(1L).getCoachConfirmRequired());
        assertEquals(Integer.valueOf(1), booking.selectProductRule(2L).getCoachConfirmRequired());
    }

    @Test public void memberCanSelectOtherStoresAndNonSalesCoaches() {
        List<Long> ids = coaches.queryBookableCoaches(1L, null).stream()
                .map(PtCoachOption::getId).collect(Collectors.toList());
        assertEquals(Arrays.asList(1L, 2L, 3L), ids);
        assertEquals(1, coaches.countBookableCoach(1L, null, 2L));
        assertEquals(0, coaches.countBookableCoach(1L, 10L, 2L));
        assertEquals(0, coaches.countBookableCoach(1L, null, 4L));
        assertEquals(0, coaches.countBookableCoach(1L, null, 5L));
    }

    @Test public void adminSearchIgnoresCurrentStoreAndSalespersonForPurchasedCourse() {
        List<Map<String, Object>> members = appointments.queryMemberOptions("13900000001", "20", 2L);
        assertEquals(1, members.size());
        assertEquals(100L, ((Number) members.get(0).get("id")).longValue());
        assertEquals(1, appointments.queryProductOptions(2L, 100L, "20").size());
        assertTrue(appointments.queryMemberOptions("13900000001", "10", 2L).isEmpty());
        assertTrue(appointments.queryProductOptions(2L, 100L, "10").isEmpty());
        assertTrue(appointments.queryMemberOptions("13900000002", "20", 2L).isEmpty());
        assertTrue(appointments.queryMemberOptions("13900000003", "20", 2L).isEmpty());
        assertEquals(Long.valueOf(7), session.getMapper(PtPrivateAppointmentDao.class)
                .selectUsableBenefit(100L, 1L).getId());
        assertNull(session.getMapper(PtPrivateAppointmentDao.class).selectUsableBenefit(101L, 1L));
    }

    @Test public void serviceAssignmentsCrossStoresButKeepContractAdminScope() {
        assertEquals(1, benefits.queryCoachOptions("跨店额外", "10").size());
        assertEquals(1, benefits.countCoachChangeableBenefits(Collections.singletonList(7L), 3L, "10"));
        assertEquals(0, benefits.countCoachChangeableBenefits(Collections.singletonList(7L), 3L, "20"));
        assertEquals(0, benefits.countCoachChangeableBenefits(Collections.singletonList(7L), 4L, "10"));
    }

    @Test public void assignedCoachesSeeSameMemberAcrossStoresWithoutOpeningOthersAccess() {
        for (long id : new long[]{1, 3}) {
            assertEquals(1, coaches.countCoachBenefitAccess(id, 7L));
            assertEquals(1, coaches.countCoachMembers(id, null, "active", 100L));
            assertEquals(1, coaches.queryCoachMembers(id, null, "active", 100L, 0, 10).size());
            assertEquals(1, coaches.queryCoachMemberBenefits(id, Collections.singletonList(100L)).size());
        }
        assertEquals(0, coaches.countCoachBenefitAccess(2L, 7L));
        assertEquals(0, coaches.countCoachMembers(2L, null, "active", 100L));
    }
}
