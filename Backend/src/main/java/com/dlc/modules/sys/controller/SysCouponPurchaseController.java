package com.dlc.modules.sys.controller;

import com.dlc.common.annotation.SysLog;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.CouponPurchaseStoreForm;
import com.dlc.modules.sys.service.SysCouponPurchaseService;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import javax.annotation.Resource;
import java.util.Map;

@RestController
@RequestMapping("/sys/couponPurchase")
public class SysCouponPurchaseController extends AbstractController {
    @Resource private SysCouponPurchaseService service;

    @GetMapping("/list") @RequiresPermissions("sys:couponPurchase:list")
    public R list(@RequestParam Map<String, Object> params) {
        return R.ok().put("page", service.orders(params, getUserId(), getUser().getStoreAddrIds()));
    }

    @GetMapping("/changeRecords") @RequiresPermissions("sys:couponStoreChange:list")
    public R changeRecords(@RequestParam Map<String, Object> params) {
        return R.ok().put("page", service.changes(params, getUserId(), getUser().getStoreAddrIds()));
    }

    @GetMapping("/stores")
    @RequiresPermissions(value = {"sys:couponPurchase:list", "sys:couponStoreChange:list", "sys:couponPurchase:changeStore"}, logical = Logical.OR)
    public R stores() { return R.ok().put("list", service.stores(getUserId(), getUser().getStoreAddrIds())); }

    @PostMapping("/changeStore") @RequiresPermissions("sys:couponPurchase:changeStore")
    @SysLog("变更优惠券购买门店")
    public R changeStore(@RequestBody CouponPurchaseStoreForm form) {
        service.changeStore(form, getUserId(), getUser().getStoreAddrIds());
        return R.ok();
    }
}
