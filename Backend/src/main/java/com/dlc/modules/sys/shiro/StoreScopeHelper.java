package com.dlc.modules.sys.shiro;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.Constant;
import com.dlc.modules.sys.entity.SysUserEntity;
import org.apache.commons.lang3.StringUtils;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 后台管理系统统一门店数据隔离工具。
 *
 * <p>核心口径（对齐 SysEnterpriseCardController / SysCouponPurchaseServiceImpl / UserRealm）：
 * <ul>
 *   <li>唯一无门店限制的总部超管判定：{@code user.getUserId() == Constant.SUPER_ADMIN (1L)}。
 *       系统内新建单店/多店管理员均默认 {@code type = 0}，因此绝不以 {@code type == 0}
 *       或 {@code storeAddrIds} 为空作为全库放行条件。</li>
 *   <li>非超管账号必须显式配置 {@code sys_user.storeAddrIds}（以 {@code store_address.storeAddrId}
 *       为实体门店主锚点）；未配置时拒绝放行全库，统一抛出业务异常。</li>
 *   <li>若请求参数显式指定了单店 {@code storeAddrId}，必须在当前账号授权集合内，否则按 403 越权拦截。</li>
 *   <li>输出的逗号分隔 ID 串均经严格正整数校验与重组，可安全用于 MyBatis SQL 过滤。</li>
 * </ul>
 */
public final class StoreScopeHelper {

    public static final int HTTP_UNAUTHORIZED = 401;
    public static final int HTTP_FORBIDDEN = 403;

    private StoreScopeHelper() {
    }

    /**
     * 判断是否为无门店限制的超级管理员（仅 userId == 1）。
     */
    public static boolean isSuperAdmin(SysUserEntity user) {
        return user != null && Long.valueOf(Constant.SUPER_ADMIN).equals(user.getUserId());
    }

    /**
     * 解析当前登录账号已授权的实体门店集合（store_address.storeAddrId）。
     *
     * @return 超管返回 {@code null}（表示全库无限制）；非超管返回非空不可变集合
     * @throws RRException 未登录(401) 或 非超管未配置有效门店权限
     */
    public static Set<Long> getAuthorizedStoreAddrIds(SysUserEntity user) {
        requireLogin(user);
        if (isSuperAdmin(user)) {
            return null;
        }
        Set<Long> allowed = parseIdSet(user.getStoreAddrIds());
        if (allowed.isEmpty()) {
            throw new RRException("请先配置管理员门店权限");
        }
        return Collections.unmodifiableSet(allowed);
    }

    /**
     * 解析本次请求的实体门店数据范围，自动完成：登录检查、非超管空权限拦截、
     * 请求单店合法性与授权交集校验。
     *
     * @param user               当前登录管理员
     * @param requestStoreAddrId 请求传入的单店 ID（可为 null / 空串 / Number / String）
     */
    public static StoreScope resolveStoreAddrScope(SysUserEntity user, Object requestStoreAddrId) {
        requireLogin(user);
        Long requestedId = parseOptionalPositiveLong(requestStoreAddrId, "门店参数不合法");

        if (isSuperAdmin(user)) {
            if (requestedId == null) {
                return StoreScope.unrestricted();
            }
            return StoreScope.ofSingle(requestedId);
        }

        Set<Long> allowed = getAuthorizedStoreAddrIds(user);
        if (requestedId != null) {
            if (!allowed.contains(requestedId)) {
                throw new RRException("无权查看或操作该门店数据", HTTP_FORBIDDEN);
            }
            return StoreScope.ofSingle(requestedId);
        }
        return StoreScope.ofSet(allowed);
    }

    /**
     * 校验目标实体门店是否属于当前管理员授权范围（用于详情查看、编辑、审核、催缴等单条操作）。
     *
     * @throws RRException 越权时抛出 403
     */
    public static void assertStoreAddrAllowed(SysUserEntity user, Long targetStoreAddrId) {
        requireLogin(user);
        if (isSuperAdmin(user)) {
            return;
        }
        Set<Long> allowed = getAuthorizedStoreAddrIds(user);
        if (targetStoreAddrId == null || targetStoreAddrId <= 0L || !allowed.contains(targetStoreAddrId)) {
            throw new RRException("无权查看或操作该门店数据", HTTP_FORBIDDEN);
        }
    }

    /**
     * 校验目标门店（store.storeId 维度，兼容旧接口如 SysStoreController.list）是否属于授权范围。
     */
    public static void assertLegacyStoreIdAllowed(SysUserEntity user, Long targetStoreId) {
        requireLogin(user);
        if (isSuperAdmin(user)) {
            return;
        }
        // 首先确保账号本身具备合法门店权限配置
        getAuthorizedStoreAddrIds(user);
        if (targetStoreId == null || targetStoreId <= 0L) {
            throw new RRException("无权查看或操作该门店数据", HTTP_FORBIDDEN);
        }
        Set<Long> allowedStoreIds = parseIdSet(user.getStoreIds());
        if (!allowedStoreIds.isEmpty() && !allowedStoreIds.contains(targetStoreId)) {
            throw new RRException("无权查看或操作该门店数据", HTTP_FORBIDDEN);
        }
    }

    /**
     * 判断目标实体门店是否属于当前管理员授权范围（非超管未配置门店仍抛出配置异常，防静默放行）。
     */
    public static boolean isStoreAddrAllowed(SysUserEntity user, Long targetStoreAddrId) {
        requireLogin(user);
        if (isSuperAdmin(user)) {
            return true;
        }
        Set<Long> allowed = getAuthorizedStoreAddrIds(user);
        return targetStoreAddrId != null && targetStoreAddrId > 0L && allowed.contains(targetStoreAddrId);
    }

    /**
     * 从请求参数 Map 中按候选键提取单个门店 ID；若同时传入多个别名且值冲突则直接拒绝。
     */
    public static Long extractStoreAddrId(Map<String, Object> params, String... keys) {
        if (params == null || keys == null) {
            return null;
        }
        Long matched = null;
        for (String key : keys) {
            Object raw = params.get(key);
            Long parsed = parseOptionalPositiveLong(raw, "门店参数不合法");
            if (parsed != null) {
                if (matched != null && !matched.equals(parsed)) {
                    throw new RRException("门店参数冲突");
                }
                matched = parsed;
            }
        }
        return matched;
    }

    /**
     * 将逗号分隔字符串解析为正整数 ID 集合（保序去重，自动忽略非正整数/空白项）。
     */
    public static Set<Long> parseIdSet(String csv) {
        if (StringUtils.isBlank(csv)) {
            return Collections.emptySet();
        }
        Set<Long> result = new LinkedHashSet<Long>();
        for (String token : csv.split(",")) {
            String trimmed = token == null ? "" : token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                Long id = Long.valueOf(trimmed);
                if (id > 0L) {
                    result.add(id);
                }
            } catch (NumberFormatException ignored) {
                // 忽略异常脏片段，绝不拼接到 SQL
            }
        }
        return result;
    }

    /**
     * 将 ID 集合格式化为纯数字逗号分隔串；空集合返回 null。
     */
    public static String joinIds(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (id == null || id <= 0L) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    public static Long parseOptionalPositiveLong(Object raw, String errorMsg) {
        if (raw == null) {
            return null;
        }
        String str = String.valueOf(raw).trim();
        if (str.isEmpty() || "null".equalsIgnoreCase(str) || "undefined".equalsIgnoreCase(str)) {
            return null;
        }
        try {
            Long val = Long.valueOf(str);
            if (val <= 0L) {
                throw new RRException(errorMsg);
            }
            return val;
        } catch (NumberFormatException e) {
            throw new RRException(errorMsg);
        }
    }

    private static void requireLogin(SysUserEntity user) {
        if (user == null || user.getUserId() == null) {
            throw new RRException("登录状态失效，请重新登录", HTTP_UNAUTHORIZED);
        }
    }

    /**
     * 解析后的门店范围值对象。
     */
    public static final class StoreScope {
        private final boolean unrestricted;
        private final Set<Long> storeAddrIds;
        private final String storeAddrIdsCsv;
        private final Long singleStoreAddrId;

        private StoreScope(boolean unrestricted, Set<Long> storeAddrIds, String storeAddrIdsCsv, Long singleStoreAddrId) {
            this.unrestricted = unrestricted;
            this.storeAddrIds = storeAddrIds;
            this.storeAddrIdsCsv = storeAddrIdsCsv;
            this.singleStoreAddrId = singleStoreAddrId;
        }

        public static StoreScope unrestricted() {
            return new StoreScope(true, null, null, null);
        }

        public static StoreScope ofSingle(Long storeAddrId) {
            Set<Long> set = Collections.singleton(storeAddrId);
            return new StoreScope(false, set, String.valueOf(storeAddrId), storeAddrId);
        }

        public static StoreScope ofSet(Set<Long> ids) {
            Set<Long> copy = Collections.unmodifiableSet(new LinkedHashSet<Long>(ids));
            Long single = copy.size() == 1 ? copy.iterator().next() : null;
            return new StoreScope(false, copy, joinIds(copy), single);
        }

        /** 仅超管且未指定单店时为 true */
        public boolean isUnrestricted() {
            return unrestricted;
        }

        /** 授权/生效的实体门店集合；unrestricted 时为 null */
        public Set<Long> getStoreAddrIds() {
            return storeAddrIds;
        }

        /** 经过正整数校验的逗号分隔串（如 "82" 或 "79,80,82"）；unrestricted 时为 null */
        public String getStoreAddrIdsCsv() {
            return storeAddrIdsCsv;
        }

        /** 当前范围仅包含单一门店时返回该 storeAddrId，否则 null */
        public Long getSingleStoreAddrId() {
            return singleStoreAddrId;
        }

        /** 判断指定 storeAddrId 是否在本次范围内 */
        public boolean contains(Long storeAddrId) {
            if (unrestricted) {
                return true;
            }
            return storeAddrId != null && storeAddrIds != null && storeAddrIds.contains(storeAddrId);
        }
    }
}
