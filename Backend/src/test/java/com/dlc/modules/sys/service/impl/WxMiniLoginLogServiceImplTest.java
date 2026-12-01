package com.dlc.modules.sys.service.impl;

import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.sys.controller.SysMiniLoginLogController;
import com.dlc.modules.sys.dao.WxMiniLoginLogDao;
import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;
import com.vdurmont.emoji.EmojiParser;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Test;

import javax.servlet.ServletOutputStream;
import javax.servlet.WriteListener;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class WxMiniLoginLogServiceImplTest {

    private final List<WxMiniLoginLogEntity> savedLogs = new ArrayList<WxMiniLoginLogEntity>();
    private boolean throwOnSave = false;
    private List<WxMiniLoginLogEntity> queryResult = new ArrayList<WxMiniLoginLogEntity>();

    private WxMiniLoginLogServiceImpl createService() throws Exception {
        WxMiniLoginLogDao dao = (WxMiniLoginLogDao) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{WxMiniLoginLogDao.class},
                (proxy, method, args) -> {
                    if ("save".equals(method.getName())) {
                        if (throwOnSave) {
                            throw new RuntimeException("db unavailable");
                        }
                        savedLogs.add((WxMiniLoginLogEntity) args[0]);
                        return 1;
                    }
                    if ("queryList".equals(method.getName())) {
                        return queryResult;
                    }
                    if ("queryTotal".equals(method.getName())) {
                        return queryResult.size();
                    }
                    throw new AssertionError("Unexpected DAO call: " + method.getName());
                });
        WxMiniLoginLogServiceImpl service = new WxMiniLoginLogServiceImpl();
        Field field = WxMiniLoginLogServiceImpl.class.getDeclaredField("wxMiniLoginLogDao");
        field.setAccessible(true);
        field.set(service, dao);
        return service;
    }

    private HttpServletRequest mockRequest(final String forwardedFor, final String remoteAddr) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getHeader".equals(method.getName()) && args != null && args.length == 1) {
                        if ("x-forwarded-for".equalsIgnoreCase(String.valueOf(args[0]))) {
                            return forwardedFor;
                        }
                        return null;
                    }
                    if ("getRemoteAddr".equals(method.getName())) {
                        return remoteAddr;
                    }
                    return null;
                });
    }

    @Test
    public void recordsFirstLoginAndReloginDistinction() throws Exception {
        WxMiniLoginLogServiceImpl service = createService();
        UserInfoVo user = new UserInfoVo();
        user.setUserId(10086L);
        user.setOpenId("o_wx_openid_123");

        HttpServletRequest req = mockRequest("unknown, 203.0.113.9, 10.0.0.1", "127.0.0.1");
        service.recordMiniLogin(user, "13800138000", "SL8000", true, req);
        service.recordMiniLogin(user, "13800138000", EmojiParser.parseToHtmlHexadecimal("健身达人💪"), false, mockRequest(null, "192.168.1.25"));

        assertEquals(2, savedLogs.size());

        WxMiniLoginLogEntity first = savedLogs.get(0);
        assertEquals(Long.valueOf(10086L), first.getUserId());
        assertEquals("SL8000", first.getNickname());
        assertEquals("13800138000", first.getPhone());
        assertEquals("o_wx_openid_123", first.getOpenId());
        assertEquals(Integer.valueOf(WxMiniLoginLogEntity.LOGIN_TYPE_FIRST), first.getLoginType());
        assertEquals("203.0.113.9", first.getIp());
        assertNotNull(first.getLoginTime());

        WxMiniLoginLogEntity relogin = savedLogs.get(1);
        assertEquals(Integer.valueOf(WxMiniLoginLogEntity.LOGIN_TYPE_RELOGIN), relogin.getLoginType());
        assertEquals("健身达人💪", relogin.getNickname());
        assertEquals("192.168.1.25", relogin.getIp());
    }

    @Test
    public void daoFailureDoesNotThrowOutOfRecordMiniLogin() throws Exception {
        throwOnSave = true;
        WxMiniLoginLogServiceImpl service = createService();
        UserInfoVo user = new UserInfoVo();
        user.setUserId(99L);
        user.setOpenId("o_fail_safe");

        service.recordMiniLogin(user, "13900001111", "测试", false, mockRequest(null, "127.0.0.1"));
        assertTrue(savedLogs.isEmpty());
    }

    @Test
    public void queryListDecodesEmojiNicknames() throws Exception {
        WxMiniLoginLogEntity row = new WxMiniLoginLogEntity();
        row.setId(1L);
        row.setNickname(EmojiParser.parseToHtmlHexadecimal("小明🔥"));
        queryResult = Collections.singletonList(row);

        WxMiniLoginLogServiceImpl service = createService();
        List<WxMiniLoginLogEntity> list = service.queryList(new HashMap<String, Object>());
        assertEquals(1, list.size());
        assertEquals("小明🔥", list.get(0).getNickname());
    }

    @Test
    public void normalizeClientIpHandlesMultiHopAndLongInput() {
        assertEquals("", WxMiniLoginLogServiceImpl.normalizeClientIp(null));
        assertEquals("", WxMiniLoginLogServiceImpl.normalizeClientIp("unknown,  "));
        assertEquals("114.114.114.114", WxMiniLoginLogServiceImpl.normalizeClientIp("114.114.114.114, 10.0.0.2"));
        StringBuilder longIp = new StringBuilder();
        for (int i = 0; i < 80; i++) {
            longIp.append('1');
        }
        assertEquals(64, WxMiniLoginLogServiceImpl.normalizeClientIp(longIp.toString()).length());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void controllerNormalizesQueryParamsSafely() throws Exception {
        Method method = SysMiniLoginLogController.class.getDeclaredMethod("normalizeParams", Map.class);
        method.setAccessible(true);

        Map<String, Object> raw = new HashMap<String, Object>();
        raw.put("phone", " 13800138000 ");
        raw.put("nickname", "   ");
        raw.put("loginType", "2");
        raw.put("startTime", " 2026-11-26 00:00:00 ");

        Map<String, Object> normalized = (Map<String, Object>) method.invoke(null, raw);
        assertEquals("1", normalized.get("page"));
        assertEquals("10", normalized.get("limit"));
        assertEquals("13800138000", normalized.get("phone"));
        assertFalse(normalized.containsKey("nickname"));
        assertEquals(Integer.valueOf(2), normalized.get("loginType"));
        assertEquals("2026-11-26 00:00:00", normalized.get("startTime"));

        raw.put("loginType", "invalid");
        Map<String, Object> invalidType = (Map<String, Object>) method.invoke(null, raw);
        assertFalse(invalidType.containsKey("loginType"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void controllerNormalizesExportParamsWithoutPagination() throws Exception {
        Method method = SysMiniLoginLogController.class.getDeclaredMethod("normalizeExportParams", Map.class);
        method.setAccessible(true);

        Map<String, Object> raw = new HashMap<String, Object>();
        raw.put("page", "2");
        raw.put("limit", "50");
        raw.put("offset", "50");
        raw.put("sidx", "login_time");
        raw.put("order", "desc");
        raw.put("phone", " 13800138000 ");
        raw.put("nickname", "  小明 ");
        raw.put("loginType", "1");
        raw.put("startTime", " 2026-11-26 00:00:00 ");
        raw.put("endTime", " 2026-11-30 23:59:59 ");

        Map<String, Object> exportParams = (Map<String, Object>) method.invoke(null, raw);
        assertFalse(exportParams.containsKey("page"));
        assertFalse(exportParams.containsKey("limit"));
        assertFalse(exportParams.containsKey("offset"));
        assertFalse(exportParams.containsKey("sidx"));
        assertFalse(exportParams.containsKey("order"));
        assertEquals("13800138000", exportParams.get("phone"));
        assertEquals("小明", exportParams.get("nickname"));
        assertEquals(Integer.valueOf(1), exportParams.get("loginType"));
        assertEquals("2026-11-26 00:00:00", exportParams.get("startTime"));
        assertEquals("2026-11-30 23:59:59", exportParams.get("endTime"));
    }

    @Test
    public void controllerBuildsReadableExportValuesAndHandlesNulls() throws Exception {
        Method method = SysMiniLoginLogController.class.getDeclaredMethod("buildExportValues", List.class);
        method.setAccessible(true);

        Date loginTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2026-11-27 18:53:12");
        WxMiniLoginLogEntity first = new WxMiniLoginLogEntity();
        first.setUserId(15404L);
        first.setNickname("健身达人💪");
        first.setPhone("18279722307");
        first.setOpenId("o_wx_15404");
        first.setLoginType(WxMiniLoginLogEntity.LOGIN_TYPE_FIRST);
        first.setIp("203.0.113.9");
        first.setLoginTime(loginTime);

        WxMiniLoginLogEntity sparse = new WxMiniLoginLogEntity();
        sparse.setLoginType(WxMiniLoginLogEntity.LOGIN_TYPE_RELOGIN);

        String[][] rows = (String[][]) method.invoke(null, Arrays.asList(first, sparse, null));
        assertEquals(3, rows.length);
        assertArrayEquals(new String[]{
                "15404", "健身达人💪", "18279722307", "o_wx_15404", "首次登录", "203.0.113.9", "2026-11-27 18:53:12"
        }, rows[0]);
        assertArrayEquals(new String[]{
                "", "", "", "", "重新登录", "", ""
        }, rows[1]);
        assertArrayEquals(new String[]{
                "", "", "", "", "", "", ""
        }, rows[2]);

        String[][] emptyRows = (String[][]) method.invoke(null, new Object[]{null});
        assertEquals(0, emptyRows.length);
    }

    @Test
    public void controllerExportsValidXlsxWorkbook() throws Exception {
        WxMiniLoginLogEntity row = new WxMiniLoginLogEntity();
        row.setId(1L);
        row.setUserId(15404L);
        row.setNickname("SL2307测试会员");
        row.setPhone("18279722307");
        row.setOpenId("o_wx_test");
        row.setLoginType(WxMiniLoginLogEntity.LOGIN_TYPE_FIRST);
        row.setIp("127.0.0.1");
        row.setLoginTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2026-11-27 19:05:00"));
        queryResult = Collections.singletonList(row);

        WxMiniLoginLogServiceImpl service = createService();
        SysMiniLoginLogController controller = new SysMiniLoginLogController();
        Field serviceField = SysMiniLoginLogController.class.getDeclaredField("wxMiniLoginLogService");
        serviceField.setAccessible(true);
        serviceField.set(controller, service);

        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final Map<String, String> headers = new HashMap<String, String>();
        final String[] contentType = new String[1];
        final ServletOutputStream servletOut = new ServletOutputStream() {
            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener writeListener) {
            }

            @Override
            public void write(int b) throws IOException {
                baos.write(b);
            }
        };

        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{HttpServletResponse.class},
                (proxy, method, args) -> {
                    if ("getOutputStream".equals(method.getName())) {
                        return servletOut;
                    }
                    if ("setContentType".equals(method.getName())) {
                        contentType[0] = (String) args[0];
                        return null;
                    }
                    if ("setHeader".equals(method.getName())) {
                        headers.put((String) args[0], (String) args[1]);
                        return null;
                    }
                    return null;
                });

        Map<String, Object> params = new HashMap<String, Object>();
        params.put("page", "1");
        params.put("limit", "10");
        params.put("phone", "18279722307");

        controller.export(params, response);

        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contentType[0]);
        assertNotNull(headers.get("Content-Disposition"));
        assertTrue(headers.get("Content-Disposition").contains("filename*=UTF-8''"));
        assertTrue(baos.size() > 0);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(baos.toByteArray()))) {
            Sheet sheet = wb.getSheet("小程序登录日志");
            assertNotNull(sheet);
            Row header = sheet.getRow(0);
            assertEquals("会员ID", header.getCell(0).getStringCellValue());
            assertEquals("昵称", header.getCell(1).getStringCellValue());
            assertEquals("手机号", header.getCell(2).getStringCellValue());
            assertEquals("openId", header.getCell(3).getStringCellValue());
            assertEquals("登录类型", header.getCell(4).getStringCellValue());
            assertEquals("登录IP", header.getCell(5).getStringCellValue());
            assertEquals("登录时间", header.getCell(6).getStringCellValue());

            Row dataRow = sheet.getRow(1);
            assertEquals("15404", dataRow.getCell(0).getStringCellValue());
            assertEquals("SL2307测试会员", dataRow.getCell(1).getStringCellValue());
            assertEquals("18279722307", dataRow.getCell(2).getStringCellValue());
            assertEquals("o_wx_test", dataRow.getCell(3).getStringCellValue());
            assertEquals("首次登录", dataRow.getCell(4).getStringCellValue());
            assertEquals("127.0.0.1", dataRow.getCell(5).getStringCellValue());
            assertEquals("2026-11-27 19:05:00", dataRow.getCell(6).getStringCellValue());
        }
    }
}
