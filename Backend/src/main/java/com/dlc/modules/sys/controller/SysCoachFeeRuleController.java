package com.dlc.modules.sys.controller;

import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;

import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysPtCoachService;
import com.dlc.modules.sys.service.SysPtProductTypeService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 教练分成规则（课时提成/销售提成/包月课时提成）。路径 /sys/commission。
 *
 * @author claude
 */
@RestController
@RequestMapping("/sys/commission")
public class SysCoachFeeRuleController extends AbstractController {

    @Autowired
    private SysCoachFeeRuleService sysCoachFeeRuleService;
    @Autowired
    private SysPtCoachService sysPtCoachService;
    @Autowired
    private SysPtProductTypeService sysPtProductTypeService;

    @RequestMapping("/list")
    @RequiresPermissions("sys:commission:list")
    public R list(@RequestParam Map<String, Object> params) {
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        Query query = new Query(params);
        List<PtCoachFeeRuleEntity> list = sysCoachFeeRuleService.queryGroupedList(query);
        int total = sysCoachFeeRuleService.queryGroupedTotal(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil);
    }

    /**
     * 分成页专用下拉，避免依赖“教练排班”和“私教商品”菜单权限。
     * 教练按账号门店范围过滤；商品类型是全局主数据，不依赖已有商品。
     */
    @RequestMapping("/options")
    @RequiresPermissions("sys:commission:list")
    public R options() {
        Map<String, Object> params = new HashMap<>();
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok()
                .put("coaches", sysPtCoachService.queryList(params))
                .put("productTypes", sysPtProductTypeService.queryList(new HashMap<String, Object>()))
                .put("hasLegacyMonthlyLessonOrders", sysCoachFeeRuleService.hasLegacyMonthlyLessonOrders());
    }

    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:commission:info")
    public R info(@PathVariable("id") Long id) {
        return R.ok().put("feeRule", sysCoachFeeRuleService.queryObject(id));
    }

    @RequestMapping("/save")
    @RequiresPermissions("sys:commission:save")
    public R save(@RequestBody PtCoachFeeRuleEntity feeRule) {
        feeRule.setCreatedBy(getUserId());
        sysCoachFeeRuleService.save(feeRule);
        return R.ok();
    }

    @RequestMapping("/update")
    @RequiresPermissions("sys:commission:update")
    public R update(@RequestBody PtCoachFeeRuleEntity feeRule) {
        feeRule.setUpdatedBy(getUserId());
        sysCoachFeeRuleService.update(feeRule);
        return R.ok();
    }

    @RequestMapping("/delete")
    @RequiresPermissions("sys:commission:delete")
    public R delete(@RequestBody Long[] ids) {
        sysCoachFeeRuleService.deleteBatch(ids);
        return R.ok();
    }

    @RequestMapping("/changeStatus")
    @RequiresPermissions("sys:commission:changeStatus")
    public R changeStatus(@RequestBody PtCoachFeeRuleEntity feeRule) {
        if (feeRule.getIds() == null || feeRule.getIds().isEmpty()) {
            sysCoachFeeRuleService.changeStatus(feeRule.getId(), feeRule.getStatus());
        } else {
            sysCoachFeeRuleService.changeStatus(feeRule.getIds(), feeRule.getStatus());
        }
        return R.ok();
    }
}
