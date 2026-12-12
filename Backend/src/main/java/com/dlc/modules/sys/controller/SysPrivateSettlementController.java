package com.dlc.modules.sys.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.PtCoachIncomeAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementRepairForm;
import com.dlc.modules.sys.service.SysPrivateSettlementService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

/** 挂在已有私教报表下；读权限与经营报表共用，资金写入单独鉴权。 */
@RestController
@RequestMapping("/sys/privateSettlement")
public class SysPrivateSettlementController extends AbstractController {
    @Autowired
    private SysPrivateSettlementService sysPrivateSettlementService;

    @GetMapping("/summary")
    @RequiresPermissions("sys:privateReport:list")
    public R summary(@RequestParam Map<String, Object> params) {
        return R.ok().put("summary", sysPrivateSettlementService.summary(params, scope()));
    }

    @GetMapping("/lessonDetails")
    @RequiresPermissions("sys:privateReport:list")
    public R lessonDetails(@RequestParam Map<String, Object> params) { return page("lessonDetails", params); }

    @GetMapping("/lessonOrders")
    @RequiresPermissions("sys:privateReport:list")
    public R lessonOrders(@RequestParam Map<String, Object> params) { return page("lessonOrders", params); }

    @GetMapping("/monthlyDetails")
    @RequiresPermissions("sys:privateReport:list")
    public R monthlyDetails(@RequestParam Map<String, Object> params) { return page("monthlyDetails", params); }

    @GetMapping("/monthlyOrders")
    @RequiresPermissions("sys:privateReport:list")
    public R monthlyOrders(@RequestParam Map<String, Object> params) { return page("monthlyOrders", params); }

    @GetMapping("/specialLessonDetails")
    @RequiresPermissions("sys:privateReport:list")
    public R specialLessonDetails(@RequestParam Map<String, Object> params) { return page("specialLessonDetails", params); }

    @GetMapping("/specialLessonOrders")
    @RequiresPermissions("sys:privateReport:list")
    public R specialLessonOrders(@RequestParam Map<String, Object> params) { return page("specialLessonOrders", params); }

    @GetMapping("/incomeAdjustments")
    @RequiresPermissions("sys:privateReport:list")
    public R incomeAdjustments(@RequestParam Map<String, Object> params) { return page("incomeAdjustments", params); }

    @GetMapping("/salesDetails")
    @RequiresPermissions("sys:privateReport:list")
    public R salesDetails(@RequestParam Map<String,Object> params){return page("salesDetails",params);}

    @GetMapping("/repairPreview")
    @RequiresPermissions("sys:privateSettlement:repair")
    public R repairPreview(@RequestParam Map<String,Object> params){
        return R.error("已产生结算的记录不支持补差");
    }

    @PostMapping("/repair")
    @RequiresPermissions("sys:privateSettlement:repair")
    public R repair(@RequestBody PtSettlementRepairForm form){
        return R.error("已产生结算的记录不支持补差");
    }

    @GetMapping("/coachOptions")
    @RequiresPermissions("sys:privateReport:list")
    public R coachOptions(@RequestParam(value = "keyword", required = false) String keyword) {
        return R.ok().put("list", sysPrivateSettlementService.coachOptions(keyword, scope()));
    }

    @PostMapping("/adjustActual")
    @RequiresPermissions("sys:privateSettlement:update")
    public R adjustActual(@RequestBody PtSettlementAdjustmentForm form) {
        return R.error("已产生结算的记录不支持补差或调整");
    }

    @PostMapping("/saveIncomeAdjustment")
    @RequiresPermissions("sys:privateSettlement:income")
    public R saveIncomeAdjustment(@RequestBody PtCoachIncomeAdjustmentForm form) {
        sysPrivateSettlementService.saveIncomeAdjustment(form, getUserId(), scope());
        return R.ok();
    }

    @GetMapping("/adjustments")
    @RequiresPermissions("sys:privateReport:list")
    public R adjustments(@RequestParam("id") Long id) {
        return R.ok().put("list", sysPrivateSettlementService.adjustmentHistory(id, scope()));
    }

    private R page(String type, Map<String, Object> params) {
        return R.ok().put("page", sysPrivateSettlementService.page(type, params, scope()));
    }

    private String scope() { return ShiroUtils.getUserEntity().getStoreAddrIds(); }
}
