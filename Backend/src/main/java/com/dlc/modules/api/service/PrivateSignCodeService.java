package com.dlc.modules.api.service;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.RedisUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 门店公共动态签课码；只承载门店与有效期，会员身份和预约由签课事务重新校验。 */
@Service
public class PrivateSignCodeService {
    private static final String PREFIX = "HZJSF_PT_SIGN:";
    private static final String KEY_PREFIX = "pt:sign:code:";
    private static final int TTL_SECONDS = 60;
    @Autowired
    private RedisUtils redisUtils;

    public Map<String, Object> issue(Long storeId) {
        if (storeId == null || storeId <= 0) throw new RRException("请选择门店");
        String nonce = UUID.randomUUID().toString().replace("-", "");
        long expiresAt = System.currentTimeMillis() + TTL_SECONDS * 1000L;
        // Redis TTL负责回收；再保存绝对有效期，防止set成功而expire失败导致永久有效。
        redisUtils.set(KEY_PREFIX + nonce, storeId + ":" + expiresAt, TTL_SECONDS);
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("code", PREFIX + nonce);
        result.put("expiresIn", TTL_SECONDS);
        return result;
    }

    public Long validate(String code) {
        if (code == null || !code.matches("HZJSF_PT_SIGN:[a-f0-9]{32}")) {
            throw new RRException("请扫描门店动态上课码");
        }
        String value = redisUtils.get(KEY_PREFIX + code.substring(PREFIX.length()));
        if (value == null) throw new RRException("上课码已过期，请重新扫码");
        String[] parts = value.split(":");
        if (parts.length != 2 || System.currentTimeMillis() >= Long.parseLong(parts[1])) {
            throw new RRException("上课码已过期，请重新扫码");
        }
        // 同一门店码供多位会员使用，不在扫码后删除；单条预约的幂等由数据库状态条件保证。
        return Long.valueOf(parts[0]);
    }
}
