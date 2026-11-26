package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.EnterpriseCardDao;
import com.dlc.modules.api.entity.Device;
import com.dlc.modules.api.entity.EnterpriseCardOrder;
import com.dlc.modules.api.entity.EnterpriseCardOrderEdit;
import com.dlc.modules.api.service.EnterpriseCardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service("enterpriseCardService")
public class EnterpriseCardServiceImpl implements EnterpriseCardService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_QUANTITY = 500;
    private static final int MAX_DAYS = 3650;
    @Autowired private EnterpriseCardDao dao;

    @Override public Map<String,Object> options(String scope) {
        Set<Long> allowed = ids(scope);
        List<Map<String,Object>> stores = dao.stores().stream()
                .filter(s -> allowed.isEmpty() || allowed.contains(number(s.get("id"))))
                .collect(Collectors.toList());
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("stores", stores);
        result.put("products", dao.products());
        return result;
    }

    @Override public Map<String,Object> lookupMember(Long id) {
        Map<String,Object> member = requireMember(id);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("userId", member.get("userId"));
        result.put("nickname", member.get("nickname"));
        return result;
    }

    @Override public Map<String,Object> lookupMemberByPhone(String phone) {
        String normalizedPhone = text(phone);
        if (!normalizedPhone.matches("1[3-9][0-9]{9}")) throw new RRException("请输入正确的11位手机号");
        List<Map<String,Object>> members = dao.membersByPhone(normalizedPhone);
        if (members.isEmpty()) throw new RRException("未找到该手机号对应的可用会员");
        // 历史数据可能存在重复手机号，不能自动取第一条作为发卡对象。
        if (members.size() > 1) throw new RRException("该手机号对应多个会员，请先核对会员账号");
        return members.get(0);
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public Map<String,Object> create(EnterpriseCardOrder form, Long operatorId, String scope) {
        if (form == null || form.getOwnerId() == null || form.getFitCardId() == null
                || form.getDays() == null || form.getDays() < 1 || form.getDays() > MAX_DAYS
                || form.getQuantity() == null || form.getQuantity() < 1 || form.getQuantity() > MAX_QUANTITY) {
            throw new RRException("请选择会员和企业卡，天数为1至3650，数量为1至500");
        }
        if (form.getRequestNo() == null || !form.getRequestNo().matches("[A-Za-z0-9_-]{16,64}")) {
            throw new RRException("创建请求标识不合法，请重新打开创建窗口");
        }
        if (form.getRemark() != null && form.getRemark().length() > 200) throw new RRException("备注最多200字");
        Set<Long> selected = ids(form.getStoreAddrIds());
        if (selected.isEmpty() || selected.size() > 100) throw new RRException("请选择1至100个适用门店");
        Set<Long> allowed = ids(scope);
        if (!allowed.isEmpty() && !allowed.containsAll(selected)) throw new RRException("包含无权操作的门店");
        Set<Long> available = dao.stores().stream().map(s -> number(s.get("id"))).collect(Collectors.toSet());
        if (!available.containsAll(selected)) throw new RRException("适用门店不存在");
        Map<String,Object> product = dao.products().stream()
                .filter(p -> form.getFitCardId().equals(number(p.get("id")))).findFirst()
                .orElseThrow(() -> new RRException("请选择上架、非自动续费的企业有效期卡"));
        Set<Long> productStores = ids(text(product.get("storeAddrIds")));
        if (!productStores.isEmpty() && !productStores.containsAll(selected)) throw new RRException("门店超出卡种可用范围");
        form.setStoreAddrIds(csv(selected));
        requireMember(form.getOwnerId());
        // 同一持卡会员创建串行化；唯一请求号同时阻止重试和跨实例重复生成整批卡。
        if (dao.lockMember(form.getOwnerId()) == null) throw new RRException("绑定会员不存在或已停用");
        EnterpriseCardOrder old = dao.byRequest(form.getRequestNo());
        if (old != null) {
            if (!operatorId.equals(old.getCreatedBy()) || !form.getOwnerId().equals(old.getOwnerId())
                    || !form.getFitCardId().equals(old.getFitCardId()) || !form.getDays().equals(old.getDays())
                    || !form.getQuantity().equals(old.getQuantity()) || !form.getStoreAddrIds().equals(old.getStoreAddrIds())) {
                throw new RRException("请求已用于另一笔订单，请刷新后重试");
            }
            return created(old);
        }
        form.setId(null);
        form.setOrderNo("QG" + UUID.randomUUID().toString().replace("-", ""));
        form.setCardName("企业团购卡");
        form.setCardType(intValue(product.get("cardType")));
        form.setCreatedBy(operatorId);
        dao.insertOrder(form);
        List<String> numbers = new ArrayList<>();
        for (int i = 1; i <= form.getQuantity(); i++) numbers.add(form.getOrderNo() + "-" + i);
        if (dao.insertCards(form, numbers) != form.getQuantity()) throw new RRException("卡片生成不完整，订单已取消");
        return created(form);
    }

    private Map<String,Object> created(EnterpriseCardOrder order) {
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("orderNo", order.getOrderNo()); result.put("quantity", order.getQuantity()); return result;
    }

    @Override public Map<String,Object> orders(Map<String,Object> params, String scope) {
        Map<String,Object> query = page(params);
        query.put("storeScope", csv(ids(scope)));
        query.put("orderNo", bounded(params.get("orderNo"), 64));
        String owner = bounded(params.get("ownerId"), 20);
        if (!owner.isEmpty() && !owner.matches("[1-9][0-9]*")) throw new RRException("会员ID格式不正确");
        query.put("ownerId", owner);
        return paged(dao.orders(query), dao.orderCount(query));
    }

    @Override public Map<String,Object> orderDetail(Long orderId, String scope) {
        if (orderId == null || orderId <= 0) throw new RRException("订单ID不合法");
        Map<String,Object> query = new HashMap<>();
        query.put("id", orderId); query.put("storeScope", csv(ids(scope)));
        Map<String,Object> order = dao.orderInfo(query);
        if (order == null) throw new RRException("订单不存在或无权查看");
        order.put("cards", dao.orderCards(orderId));
        return order;
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void updateOrder(EnterpriseCardOrderEdit form, String scope) {
        if (form == null || form.getId() == null || form.getId() <= 0 || form.getExpected() == null) {
            throw new RRException("编辑信息不完整，请重新打开订单");
        }
        if (form.getOwnerId() == null || form.getOwnerId() <= 0 || form.getDays() == null
                || form.getDays() < 1 || form.getDays() > MAX_DAYS) throw new RRException("请选择会员并填写1至3650天");
        if (form.getRemark() != null && form.getRemark().length() > 200) throw new RRException("备注最多200字");
        EnterpriseCardOrder order = dao.order(form.getId(), true);
        Set<Long> allowed = ids(scope);
        if (order == null || (!allowed.isEmpty() && !allowed.containsAll(ids(order.getStoreAddrIds())))) {
            throw new RRException("订单不存在或无权编辑");
        }
        Set<Long> selected = ids(form.getStoreAddrIds());
        if (selected.isEmpty() || selected.size() > 100) throw new RRException("请选择1至100个适用门店");
        if (!allowed.isEmpty() && !allowed.containsAll(selected)) throw new RRException("包含无权操作的门店");
        form.setStoreAddrIds(csv(selected));
        boolean ownerChanged = !order.getOwnerId().equals(form.getOwnerId());
        boolean storesChanged = !ids(order.getStoreAddrIds()).equals(selected);
        boolean rightsChanged = ownerChanged || storesChanged || !order.getDays().equals(form.getDays());
        // 与转赠固定同一锁序：订单 -> 卡片 -> 会员；等待后使用锁定读的最新转赠状态。
        List<Map<String,Object>> cards = dao.lockOrderCards(order.getId());
        boolean hasGiven = cards.stream().anyMatch(c -> number(c.get("status")) != 0L);
        if (hasGiven && rightsChanged) throw new RRException("订单已有卡片转赠，只能修改备注，请重新打开订单");
        if (!rightsChanged && Objects.equals(order.getRemark(), form.getRemark())) return;
        EnterpriseCardOrder expected = form.getExpected();
        if (!order.getOwnerId().equals(expected.getOwnerId()) || !order.getDays().equals(expected.getDays())
                || !ids(order.getStoreAddrIds()).equals(ids(expected.getStoreAddrIds()))
                || !Objects.equals(order.getRemark(), expected.getRemark())) {
            throw new RRException("订单已被修改，请重新打开后编辑");
        }
        if (rightsChanged && cards.size() != order.getQuantity()) throw new RRException("订单卡片记录不完整，请联系管理员");
        if (storesChanged) validateEditedStores(order, selected);
        if (ownerChanged && dao.lockMember(form.getOwnerId()) == null) throw new RRException("绑定会员不存在或已停用");
        if (dao.updateOrder(form) != 1) throw new RRException("订单更新失败，请刷新后重试");
        if (ownerChanged && dao.movePendingCards(order.getId(), form.getOwnerId()) != cards.size()) {
            throw new RRException("绑定会员更新失败，订单修改已回滚");
        }
    }

    private void validateEditedStores(EnterpriseCardOrder order, Set<Long> selected) {
        Set<Long> available = dao.stores().stream().map(s -> number(s.get("id"))).collect(Collectors.toSet());
        if (!available.containsAll(selected)) throw new RRException("适用门店不存在");
        Map<String,Object> product = dao.products().stream()
                .filter(p -> order.getFitCardId().equals(number(p.get("id")))).findFirst()
                .orElseThrow(() -> new RRException("来源卡种已下架或不再适用，无法调整门店"));
        Set<Long> productStores = ids(text(product.get("storeAddrIds")));
        if (!productStores.isEmpty() && !productStores.containsAll(selected)) throw new RRException("门店超出卡种可用范围");
    }

    @Override public Map<String,Object> myCards(Long userId, Map<String,Object> params) {
        requireMember(userId);
        String view = text(params.get("view"));
        if (!Arrays.asList("pending", "given", "received").contains(view)) throw new RRException("卡片状态不合法");
        Map<String,Object> query = page(params); query.put("userId", userId); query.put("view", view);
        Map<String,Object> result = paged(dao.cards(query), dao.cardCount(query));
        result.put("summary", dao.summary(userId)); return result;
    }

    @Override public Map<String,Object> detail(Long userId, Long cardId) {
        requireMember(userId);
        Map<String,Object> card = dao.card(cardId, false);
        if (card == null || (!userId.equals(number(card.get("ownerId")))
                && !userId.equals(number(card.get("recipientId"))))) throw new RRException("卡片不存在或无权查看");
        return card;
    }

    @Override public Map<String,Object> previewByPhone(Long userId, Long cardId, String recipientPhone) {
        // 先确认持有待转赠卡，再允许按手机号查询接收会员。
        requireMember(userId);
        Map<String,Object> card = ownedCard(userId, cardId, false);
        if (number(card.get("status")) != 0L) throw new RRException("此卡已转赠");
        Map<String,Object> recipient = lookupMemberByPhone(recipientPhone);
        return preview(userId, cardId, number(recipient.get("userId")));
    }

    @Override public Map<String,Object> preview(Long userId, Long cardId, Long recipientId) {
        requireMember(userId);
        Map<String,Object> card = ownedCard(userId, cardId, false);
        if (number(card.get("status")) != 0L) throw new RRException("此卡已转赠");
        if (userId.equals(recipientId)) throw new RRException("不能转赠给自己");
        Map<String,Object> member = lookupMember(recipientId);
        Device device = targetDevice(recipientId, card, false);
        LocalDate end = newEnd(device, intValue(card.get("days")));
        Map<String,Object> result = new LinkedHashMap<>(member);
        result.put("oldValidityDate", device == null ? null : day(device.getValidityDate()).toString());
        result.put("newValidityDate", end.toString()); result.put("days", card.get("days")); return result;
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public Map<String,Object> transfer(Long userId, Long cardId, Long recipientId) {
        requireMember(userId);
        if (recipientId == null || userId.equals(recipientId)) throw new RRException("请输入其他会员的ID");
        // 先锁定订单，与后台编辑串行执行，防止转赠与权益修改交叉提交。
        Long orderId = dao.cardOrderId(cardId);
        if (orderId == null || dao.order(orderId, true) == null) throw new RRException("卡片不存在");
        // 固定锁序：订单 -> 团购卡 -> 接收会员 -> 当前会员卡。
        Map<String,Object> card = ownedCard(userId, cardId, true);
        if (number(card.get("status")) != 0L) {
            if (recipientId.equals(number(card.get("recipientId")))) return card;
            throw new RRException("此卡已转赠给其他会员");
        }
        if (dao.lockMember(recipientId) == null) throw new RRException("接收会员不存在或已停用");
        Map<String,Object> recipient = requireMember(recipientId);
        Device device = targetDevice(recipientId, card, true);
        int days = intValue(card.get("days"));
        LocalDate end = newEnd(device, days);
        String oldEnd = device == null ? null : day(device.getValidityDate()).toString();
        if (device == null) {
            device = new Device();
            device.setProxyId(recipientId); device.setProxyName(text(recipient.get("nickname")));
            device.setPhone(text(recipient.get("phone"))); device.setDeviceName("企业团购卡");
            device.setFitCardId(number(card.get("fitCardId"))); device.setType(intValue(card.get("cardType")));
            device.setStoreAddrIds(text(card.get("storeAddrIds")));
            device.setStoreAddressId(ids(device.getStoreAddrIds()).iterator().next());
            device.setValidity(days); device.setValidityDate(Date.from(end.atTime(8, 0).atZone(ZONE).toInstant()));
            device.setStatus((byte) 1); device.setAutoPay(0); device.setDevicePrice(BigDecimal.ZERO);
            if (dao.insertDevice(device) != 1) throw new RRException("会员卡开通失败");
        } else {
            // 条件更新保留原卡价格、次数、门店和自动续费设置，避免覆盖其他业务变更。
            if (dao.extendDevice(device.getDeviceId(), recipientId, days, device.getValidityDate()) != 1) {
                throw new RRException("会员有效期已变化，请刷新后重试");
            }
        }
        dao.activateMember(recipientId);
        Map<String,Object> update = new LinkedHashMap<>();
        update.put("id", cardId); update.put("ownerId", userId); update.put("recipientId", recipientId);
        update.put("recipientName", text(recipient.get("nickname"))); update.put("deviceId", device.getDeviceId());
        update.put("oldValidityDate", oldEnd); update.put("newValidityDate", end.toString());
        if (dao.finishCard(update) != 1) throw new RRException("卡片状态已变化，请刷新后重试");
        return dao.card(cardId, false);
    }

    private Device targetDevice(Long recipientId, Map<String,Object> card, boolean lock) {
        if (dao.paused(recipientId) > 0) throw new RRException("接收方会员卡正在停卡，请联系门店处理");
        List<Device> devices = dao.activeDevices(recipientId, LocalDate.now(ZONE).toString(), lock);
        if (devices.isEmpty()) return null;
        if (devices.size() > 1) throw new RRException("接收方存在多张有效会员卡，请联系门店确认叠加卡片");
        Device device = devices.get(0);
        if (device.getStatus() == null || (device.getStatus() != 0 && device.getStatus() != 1)) {
            throw new RRException("接收方会员卡已停用，请联系门店处理");
        }
        if (Integer.valueOf(10).equals(device.getType())) throw new RRException("次卡不能直接叠加有效期卡，请联系门店处理");
        if (!ids(device.getStoreAddrIds()).equals(ids(text(card.get("storeAddrIds"))))) {
            throw new RRException("双方会员卡可用门店不同，请联系门店处理");
        }
        return device;
    }

    private LocalDate newEnd(Device device, int days) {
        LocalDate today = LocalDate.now(ZONE);
        // 现有会员有效期包含到期当天；新开卡当天计第1天，续卡从原到期日增加完整天数。
        LocalDate result = device == null ? today.plusDays(days - 1L) : day(device.getValidityDate()).plusDays(days);
        if (result.getYear() > 9999) throw new RRException("叠加后的有效期超出支持范围");
        return result;
    }

    private Map<String,Object> ownedCard(Long userId, Long id, boolean lock) {
        if (id == null) throw new RRException("缺少卡片ID");
        Map<String,Object> card = dao.card(id, lock);
        if (card == null || !userId.equals(number(card.get("ownerId")))) throw new RRException("卡片不存在或不属于当前会员");
        return card;
    }
    private Map<String,Object> requireMember(Long id) {
        if (id == null || id <= 0) throw new RRException("会员ID不合法");
        Map<String,Object> member = dao.member(id);
        if (member == null) throw new RRException("会员不存在或已停用");
        return member;
    }
    private Map<String,Object> page(Map<String,Object> params) {
        int page = positive(params.get("page"), 1), limit = Math.min(positive(params.get("limit"), 10), 100);
        if (page > 1000000) throw new RRException("页码超出范围");
        Map<String,Object> query = new HashMap<>(); query.put("offset", (page - 1) * limit); query.put("limit", limit); return query;
    }
    private int positive(Object value, int fallback) {
        if (value == null || text(value).isEmpty()) return fallback;
        try { int n = Integer.parseInt(text(value)); if (n > 0) return n; }
        catch (NumberFormatException ex) { throw new RRException("分页参数不合法"); }
        throw new RRException("分页参数不合法");
    }
    private Map<String,Object> paged(List<Map<String,Object>> list, int total) {
        Map<String,Object> result = new LinkedHashMap<>(); result.put("list", list); result.put("total", total); return result;
    }
    private Set<Long> ids(String value) {
        Set<Long> result = new TreeSet<>();
        if (value == null || value.trim().isEmpty()) return result;
        for (String part : value.split(",")) {
            try { long id = Long.parseLong(part.trim()); if (id <= 0) throw new NumberFormatException(); result.add(id); }
            catch (NumberFormatException ex) { throw new RRException("门店ID格式不正确"); }
        }
        return result;
    }
    private String csv(Set<Long> ids) { return ids.stream().map(String::valueOf).collect(Collectors.joining(",")); }
    private Long number(Object value) { return value == null ? null : ((Number) value).longValue(); }
    private int intValue(Object value) { return ((Number) value).intValue(); }
    private String text(Object value) { return value == null ? "" : value.toString().trim(); }
    private String bounded(Object value, int max) {
        String s = text(value); if (s.length() > max) throw new RRException("查询条件过长"); return s;
    }
    private LocalDate day(Date value) { return java.time.Instant.ofEpochMilli(value.getTime()).atZone(ZONE).toLocalDate(); }
}
