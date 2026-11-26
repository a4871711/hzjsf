package com.dlc.modules.sys.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.CouponPack;
import com.dlc.modules.sys.service.SysCouponPackService;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

/** 会员卡管理中的优惠券商品，沿用该页面的管理权限。 */
@RestController
@RequestMapping("/sys/fitcard/couponPack")
public class SysCouponPackController {
    @Autowired
    private SysCouponPackService couponPackService;

    @RequestMapping("/list")
    @RequiresPermissions("sys:fitcard:list")
    public R list(@RequestParam Map<String, Object> params) {
        return R.ok().put("page", couponPackService.list(params));
    }

    @RequestMapping("/info")
    @RequiresPermissions("sys:fitcard:update")
    public R info(@RequestParam Long id) { return R.ok().put("pack", couponPackService.info(id)); }

    @RequestMapping("/options")
    @RequiresPermissions(value = {"sys:fitcard:save", "sys:fitcard:update"}, logical = Logical.OR)
    public R options(@RequestParam(required = false) String keyword, @RequestParam(required = false) Long packId) {
        return R.ok().put("list", couponPackService.options(keyword, packId));
    }

    @RequestMapping(value = "/save", method = RequestMethod.POST)
    @RequiresPermissions("sys:fitcard:save")
    public R save(@RequestBody CouponPack pack) { couponPackService.save(pack); return R.ok(); }

    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @RequiresPermissions("sys:fitcard:update")
    public R update(@RequestBody CouponPack pack) { couponPackService.update(pack); return R.ok(); }

    @RequestMapping(value = "/status", method = RequestMethod.POST)
    @RequiresPermissions("sys:fitcard:update")
    public R status(@RequestBody CouponPack pack) {
        couponPackService.changeStatus(pack.getId(), pack.getStatus()); return R.ok();
    }

    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    @RequiresPermissions("sys:fitcard:delete")
    public R delete(@RequestBody CouponPack pack) { couponPackService.delete(pack.getId()); return R.ok(); }
}
