package com.dlc.modules.sys.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.modules.api.dao.CouponPackDao;
import com.dlc.modules.api.entity.CouponPack;
import com.dlc.modules.api.entity.CouponPackItem;
import com.dlc.modules.sys.service.SysCouponPackService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 由现有sys.service.impl事务切面管理，配置与关联明细原子保存。 */
@Service("sysCouponPackService")
public class SysCouponPackServiceImpl implements SysCouponPackService {
    private static final int MAX_QUANTITY = 100;
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");
    @Autowired
    private CouponPackDao couponPackDao;
    @Autowired
    private com.dlc.modules.api.service.impl.CouponPackTemplateService couponPackTemplateService;

    @Override
    public PageUtils list(Map<String, Object> params) {
        Map<String, Object> safe = new HashMap<String, Object>();
        safe.put("page", boundedInt(params.get("page"), 1, 100000));
        safe.put("limit", boundedInt(params.get("limit"), 10, 100));
        safe.put("keyword", params.get("keyword"));
        safe.put("status", params.get("status"));
        Query query = new Query(safe);
        List<CouponPack> packs = couponPackDao.list(query);
        List<Long> ids = new ArrayList<Long>();
        Map<Long, CouponPack> byId = new HashMap<Long, CouponPack>();
        for (CouponPack pack : packs) {
            pack.setItems(new ArrayList<CouponPackItem>());
            ids.add(pack.getId());
            byId.put(pack.getId(), pack);
        }
        // 批量取本页关联券，避免逐行查询。
        if (!ids.isEmpty()) {
            for (CouponPackItem item : couponPackDao.items(ids)) {
                byId.get(item.getPackId()).getItems().add(item);
            }
        }
        return new PageUtils(packs, couponPackDao.count(query), query.getLimit(), query.getPage());
    }

    @Override
    public CouponPack info(Long id) {
        CouponPack pack = couponPackDao.find(id);
        if (pack == null) { throw new RRException("优惠券商品不存在"); }
        pack.setItems(couponPackDao.items(Collections.singletonList(id)));
        return pack;
    }

    @Override
    public List<CouponPackItem> options(String keyword, Long packId) {
        CouponPack pack = packId == null ? null : info(packId);
        return pack != null && "mk".equals(pack.getCouponSource())
                ? couponPackDao.options(StringUtils.trimToEmpty(keyword))
                : couponPackDao.sysOptions(StringUtils.trimToEmpty(keyword));
    }

    @Override
    public void save(CouponPack pack) {
        if (pack == null) { throw new RRException("缺少商品信息"); }
        pack.setCouponSource("sys");
        validate(pack);
        pack.setId(null);
        couponPackDao.save(pack);
        saveItems(pack);
    }

    @Override
    public void update(CouponPack pack) {
        if (pack == null) { throw new RRException("缺少商品信息"); }
        pack.setCouponSource(requireLocked(pack.getId()).getCouponSource());
        validate(pack);
        couponPackDao.update(pack);
        couponPackDao.clearItems(pack.getId());
        saveItems(pack);
    }

    @Override
    public void changeStatus(Long id, Integer status) {
        CouponPack pack = requireLocked(id);
        validateStatus(status);
        if (Integer.valueOf(1).equals(status)) {
            pack.setItems(couponPackDao.items(Collections.singletonList(id)));
            validate(pack);
        }
        couponPackDao.changeStatus(id, status);
    }

    @Override
    public void delete(Long id) {
        requireLocked(id);
        if (couponPackDao.countOrders(id) > 0) {
            throw new RRException("已有购买订单，请改用下架");
        }
        couponPackDao.delete(id);
    }

    private CouponPack requireLocked(Long id) {
        CouponPack pack = id == null ? null : couponPackDao.lock(id);
        if (pack == null) { throw new RRException("优惠券商品不存在"); }
        return pack;
    }

    private void validate(CouponPack pack) {
        if (pack == null || StringUtils.isBlank(pack.getCouponName()) || pack.getCouponName().trim().length() > 100) {
            throw new RRException("请输入100字以内的优惠券名称");
        }
        pack.setCouponName(pack.getCouponName().trim());
        validatePrice(pack.getSalePrice(), "单价");
        validatePrice(pack.getOriginalPrice(), "原价");
        if (pack.getOriginalPrice().compareTo(pack.getSalePrice()) < 0) {
            throw new RRException("原价不能低于单价");
        }
        validateStatus(pack.getStatus());
        if (pack.getItems() == null || pack.getItems().isEmpty() || pack.getItems().size() > MAX_QUANTITY) {
            throw new RRException("请关联至少一种优惠券，总张数不超过100张");
        }
        Set<Long> ids = new HashSet<Long>();
        int total = 0;
        for (CouponPackItem item : pack.getItems()) {
            if (item == null || item.getCouponId() == null || !ids.add(item.getCouponId())
                    || item.getQuantity() == null || item.getQuantity() < 1 || item.getQuantity() > MAX_QUANTITY) {
                throw new RRException("关联优惠券不能重复，张数须为1到100的整数");
            }
            total += item.getQuantity();
        }
        if (total > MAX_QUANTITY) { throw new RRException("优惠券总张数不能超过100张"); }
        List<CouponPackItem> sorted = new ArrayList<CouponPackItem>(pack.getItems());
        Collections.sort(sorted, Comparator.comparing(CouponPackItem::getCouponId));
        // 阿里规约：多个券模板始终按ID加行锁，与下单保持同序，避免交叉组合锁顺序相反。
        for (CouponPackItem item : sorted) {
            couponPackTemplateService.snapshot(item, pack.getCouponSource());
        }
    }

    private void validatePrice(BigDecimal price, String label) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0 || price.compareTo(MAX_PRICE) > 0
                || price.stripTrailingZeros().scale() > 2) {
            throw new RRException(label + "须大于0且最多两位小数");
        }
    }

    private void validateStatus(Integer status) {
        if (!Integer.valueOf(1).equals(status) && !Integer.valueOf(2).equals(status)) {
            throw new RRException("请选择上架或下架");
        }
    }

    private void saveItems(CouponPack pack) {
        for (CouponPackItem item : pack.getItems()) {
            couponPackDao.saveItem(pack.getId(), item);
        }
    }

    private int boundedInt(Object value, int fallback, int max) {
        try {
            int number = value == null ? fallback : Integer.parseInt(value.toString());
            return Math.max(1, Math.min(max, number));
        } catch (NumberFormatException e) {
            throw new RRException("分页参数不合法");
        }
    }
}
