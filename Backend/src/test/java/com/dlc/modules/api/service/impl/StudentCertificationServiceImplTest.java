package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.StudentCertificationDao;
import com.dlc.modules.api.entity.StudentCertification;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import static org.junit.Assert.*;

public class StudentCertificationServiceImplTest {
    private StudentCertification application;
    private StudentCertification latest;
    private Object[] reviewArgs;
    private int changedRows = 1;

    private StudentCertificationServiceImpl service(String instant) throws Exception {
        application = new StudentCertification();
        application.setId(10L); application.setUserId(100L); application.setStatus(StudentCertification.APPROVED);
        application.setGraduationDate("2026-10-01"); application.setCertifiedDate("2026-10-12"); application.setExpiresDate("2027-10-11");
        latest = application;
        StudentCertificationDao dao = (StudentCertificationDao) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{StudentCertificationDao.class}, (proxy, method, args) -> {
                    if ("latest".equals(method.getName())) return latest;
                    if ("findById".equals(method.getName())) return application;
                    if ("lockMember".equals(method.getName())) return 100L;
                    if ("review".equals(method.getName())) { reviewArgs = args; return 1; }
                    if ("changeStatus".equals(method.getName())) {
                        assertEquals(application.getStatus().intValue(), args[1]);
                        if (changedRows == 1) application.setStatus((Integer) args[2]);
                        return changedRows;
                    }
                    throw new AssertionError("Unexpected DAO call: " + method.getName());
                });
        StudentCertificationServiceImpl service = new StudentCertificationServiceImpl();
        field(service, "dao", dao);
        field(service, "clock", Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Shanghai")));
        return service;
    }

    @Test public void certificationUsesItsOneYearDeadlineRatherThanGraduationDate() throws Exception {
        StudentCertificationServiceImpl service = service("2027-10-11T15:59:59Z");
        assertTrue(service.isStudent(100L));
        field(service, "clock", Clock.fixed(Instant.parse("2027-10-11T16:00:00Z"), ZoneId.of("Asia/Shanghai")));
        assertFalse(service.isStudent(100L));
        assertEquals(StudentCertification.EXPIRED, service.myStatus(100L).get("status"));
    }

    @Test public void approvingCertificationRecordsOneCalendarYearAcrossLeapYear() throws Exception {
        StudentCertificationServiceImpl service = service("2023-10-12T02:00:00Z");
        application.setStatus(StudentCertification.PENDING);
        service.review(10L, true, null, "2027-06-30", 1L);
        assertEquals("2023-10-12", reviewArgs[6]);
        assertEquals("2024-10-11", reviewArgs[7]);
    }

    @Test public void freezingAndBlacklistingStopStudentPriceAndEnablingKeepsOriginalDeadline() throws Exception {
        StudentCertificationServiceImpl service = service("2026-10-12T02:00:00Z");
        service.changeStatus(10L, "freeze", 1L); assertFalse(service.isStudent(100L));
        service.changeStatus(10L, "blacklist", 1L); assertFalse(service.isStudent(100L));
        service.changeStatus(10L, "enable", 1L); assertTrue(service.isStudent(100L));
        assertEquals("2027-10-11", application.getExpiresDate());
        service.changeStatus(10L, "cancel", 1L); assertFalse(service.isStudent(100L));
    }

    @Test public void enablingExpiredCertificationDoesNotGrantAnotherYear() throws Exception {
        StudentCertificationServiceImpl service = service("2027-10-12T02:00:00Z");
        application.setStatus(StudentCertification.FROZEN);
        service.changeStatus(10L, "enable", 1L);
        assertFalse(service.isStudent(100L)); assertEquals(StudentCertification.EXPIRED, service.displayStatus(application));
    }

    @Test public void frozenAndBlacklistedMembersCannotBypassStatusBySubmittingAgain() throws Exception {
        StudentCertificationServiceImpl service = service("2026-10-12T02:00:00Z");
        StudentCertification form = new StudentCertification();
        form.setRealName("测试学生"); form.setSchoolName("测试学校"); form.setGraduationDate("2027-06-30");
        application.setStatus(StudentCertification.FROZEN);
        rejected(() -> service.submit(100L, form), "冻结");
        application.setStatus(StudentCertification.BLACKLISTED);
        rejected(() -> service.submit(100L, form), "拉黑");
    }

    @Test public void historicalOrRacingOperationsAreRejected() throws Exception {
        StudentCertificationServiceImpl service = service("2026-10-12T02:00:00Z");
        latest = new StudentCertification(); latest.setId(11L);
        rejected(() -> service.changeStatus(10L, "freeze", 1L), "最新");
        latest = application; changedRows = 0;
        rejected(() -> service.changeStatus(10L, "freeze", 1L), "已变化");
    }

    private void rejected(Runnable operation, String text) {
        try { operation.run(); fail("Expected business rejection"); }
        catch (RRException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains(text)); }
    }
    private void field(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value);
    }
}
