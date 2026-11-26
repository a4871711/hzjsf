package com.dlc.modules.sys.service;

import com.dlc.common.utils.PageUtils;
import com.dlc.modules.sys.entity.CouponPurchaseStoreForm;
import java.util.List;
import java.util.Map;

public interface SysCouponPurchaseService {
    PageUtils orders(Map<String, Object> params, Long operatorId, String stores);
    PageUtils changes(Map<String, Object> params, Long operatorId, String stores);
    List<Map<String, Object>> stores(Long operatorId, String stores);
    void changeStore(CouponPurchaseStoreForm form, Long operatorId, String stores);
}
