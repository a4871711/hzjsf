package com.dlc.modules.sys.service.impl;

import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.sys.controller.SysMiniLoginLogController;
import com.dlc.modules.sys.dao.WxMiniLoginLogDao;
import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;
import com.vdurmont.emoji.EmojiParser;
import org.junit.Test;

import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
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
}
