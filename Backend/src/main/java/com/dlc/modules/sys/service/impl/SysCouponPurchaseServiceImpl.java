package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.PageUtils;
import com.dlc.modules.sys.dao.SysCouponPurchaseDao;
import com.dlc.modules.sys.entity.CouponPurchaseStoreForm;
import com.dlc.modules.sys.service.SysCouponPurchaseService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service("sysCouponPurchaseService")
public class SysCouponPurchaseServiceImpl implements SysCouponPurchaseService {
    private static final Long SUPER_ADMIN_ID = 1L;
    @Resource private SysCouponPurchaseDao dao;

    @Override
    public PageUtils orders(Map<String, Object> params, Long operatorId, String stores) {
        Map<String, Object> query = query(params, scope(operatorId, stores));
        List<Map<String, Object>> rows = dao.orders(query);
        Map<Long, List<Map<String, Object>>> itemsByOrder = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long id = number(row.get("id"));
            List<Map<String, Object>> items = new ArrayList<>();
            ids.add(id); itemsByOrder.put(id, items); row.put("items", items);
        }
        if (!ids.isEmpty()) {
            for (Map<String, Object> item : dao.orderItems(ids)) itemsByOrder.get(number(item.get("orderId"))).add(item);
        }
        return new PageUtils(rows, dao.orderCount(query), (Integer) query.get("limit"), (Integer) query.get("page"));
    }

    @Override
    public PageUtils changes(Map<String, Object> params, Long operatorId, String stores) {
        Map<String, Object> query = query(params, scope(operatorId, stores));
        return new PageUtils(dao.changes(query), dao.changeCount(query), (Integer) query.get("limit"), (Integer) query.get("page"));
    }

    @Override
    public List<Map<String, Object>> stores(Long operatorId, String stores) {
        return dao.stores(scope(operatorId, stores));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStore(CouponPurchaseStoreForm form, Long operatorId, String stores) {
        if (form == null || form.getId() == null || form.getStoreAddrId() == null || form.getStoreAddrId() <= 0) {
            throw new RRException("请选择订单和目标购买门店");
        }
        String scope = scope(operatorId, stores);
        Map<String, Object> order = dao.lockOrder(form.getId(), scope);
        if (order == null) throw new RRException("支付成功的订单不存在或不在门店权限范围");
        Long previous = number(order.get("purchaseStoreAddrId"));
        if (!Objects.equals(previous, form.getExpectedStoreAddrId())) throw new RRException("购买门店已变化，请刷新后重试");
        if (Objects.equals(previous, form.getStoreAddrId())) throw new RRException("目标门店与原购买门店相同");
        Map<String, Object> target = dao.store(form.getStoreAddrId(), scope);
        if (target == null || number(target.get("storeId")) == null) throw new RRException("目标门店不存在或不在门店权限范围");
        String reason = StringUtils.trimToEmpty(form.getReason());
        if (reason.length() > 500) throw new RRException("变更说明不能超过500字");
        // 订单、收支归属及审计记录在同一事务完成；不改券的使用范围、发放数量或支付金额。
        if (dao.changeStore(form.getId(), form.getStoreAddrId()) != 1
                || dao.changeIncomeStore(String.valueOf(order.get("orderNo")), number(order.get("memberId")), number(target.get("storeId"))) != 1) {
            throw new RRException("订单或收支记录已变化，购买门店变更失败");
        }
        Map<String, Object> change = new HashMap<>();
        change.put("orderId", form.getId()); change.put("beforeStoreAddrId", previous);
        change.put("afterStoreAddrId", form.getStoreAddrId()); change.put("operatorId", operatorId);
        change.put("beforeStoreName", order.get("purchaseStoreName")); change.put("afterStoreName", target.get("storeName"));
        change.put("reason", reason);
        if (dao.saveChange(change) != 1) throw new RRException("门店变更记录保存失败");
    }

    private String scope(Long operatorId, String stores) {
        if (SUPER_ADMIN_ID.equals(operatorId)) return null;
        if (StringUtils.isBlank(stores)) throw new RRException("请先配置管理员门店权限");
        return stores;
    }

    private Map<String, Object> query(Map<String, Object> params, String scope) {
        Map<String, Object> query = new HashMap<>();
        int page = integer(params.get("page"), 1, 1000000);
        int limit = integer(params.get("limit"), 10, 100);
        query.put("page", page); query.put("limit", limit); query.put("offset", (page - 1) * limit);
        query.put("scope", scope);
        String keyword = StringUtils.trimToEmpty((String) params.get("keyword"));
        if (keyword.length() > 100) throw new RRException("搜索内容不能超过100字");
        query.put("keyword", keyword);
        if (params.get("storeAddrId") != null && !String.valueOf(params.get("storeAddrId")).isEmpty()) {
            try { query.put("storeAddrId", Long.valueOf(String.valueOf(params.get("storeAddrId")))); }
            catch (NumberFormatException e) { throw new RRException("门店参数不合法"); }
        }
        for (String key : new String[]{"dateFrom", "dateTo"}) {
            String date = params.get(key) == null ? "" : params.get(key).toString();
            if (!date.isEmpty()) {
                try { query.put(key, LocalDate.parse(date).toString()); }
                catch (DateTimeParseException e) { throw new RRException("日期格式应为 yyyy-MM-dd"); }
            }
        }
        if (query.containsKey("dateFrom") && query.containsKey("dateTo")
                && query.get("dateFrom").toString().compareTo(query.get("dateTo").toString()) > 0) throw new RRException("开始日期不能晚于结束日期");
        return query;
    }

    private int integer(Object value, int fallback, int maximum) {
        try { int number = value == null ? fallback : Integer.parseInt(value.toString());
            if (number < 1 || number > maximum) throw new RRException("分页参数超出范围"); return number;
        } catch (NumberFormatException e) { throw new RRException("分页参数不合法"); }
    }

    private Long number(Object value) { return value == null ? null : ((Number) value).longValue(); }
}
