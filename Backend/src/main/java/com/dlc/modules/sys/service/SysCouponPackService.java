package com.dlc.modules.sys.service;

import com.dlc.common.utils.PageUtils;
import com.dlc.modules.api.entity.CouponPack;
import com.dlc.modules.api.entity.CouponPackItem;
import java.util.List;
import java.util.Map;

public interface SysCouponPackService {
    PageUtils list(Map<String, Object> params);
    CouponPack info(Long id);
    List<CouponPackItem> options(String keyword, Long packId);
    void save(CouponPack pack);
    void update(CouponPack pack);
    void changeStatus(Long id, Integer status);
    void delete(Long id);
}
