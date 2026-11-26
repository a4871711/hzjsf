package com.dlc.modules.sys.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.annotation.SysLog;
import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.EnterpriseCardOrder;
import com.dlc.modules.api.entity.EnterpriseCardOrderEdit;
import com.dlc.modules.api.service.EnterpriseCardService;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.apache.shiro.authz.annotation.Logical;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/sys/enterpriseCard")
public class SysEnterpriseCardController extends AbstractController {
    @Autowired private EnterpriseCardService service;
    @GetMapping("/list") @RequiresPermissions("sys:enterpriseCard:list")
    public R list(@RequestParam Map<String,Object> params) { return R.ok().put("page", service.orders(params, scope())); }
    @GetMapping("/info") @RequiresPermissions("sys:enterpriseCard:list")
    public R info(@RequestParam Long id) { return R.ok().put("data", service.orderDetail(id, scope())); }
    @PostMapping("/update") @RequiresPermissions("sys:enterpriseCard:update")
    @SysLog("编辑企业团购卡订单")
    public R update(@RequestBody EnterpriseCardOrderEdit form) {
        String scope = scope(); service.updateOrder(form, scope());
        return R.ok().put("data", service.orderDetail(form.getId(), scope));
    }
    @GetMapping("/options") @RequiresPermissions(value = {"sys:enterpriseCard:create", "sys:enterpriseCard:update"}, logical = Logical.OR)
    public R options() { return R.ok().put("data", service.options(scope())); }
    @GetMapping("/member") @RequiresPermissions(value = {"sys:enterpriseCard:create", "sys:enterpriseCard:update"}, logical = Logical.OR)
    public R member(@RequestParam(required = false) Long memberId, @RequestParam(required = false) String phone) {
        scope();
        return R.ok().put("data", phone == null ? service.lookupMember(memberId) : service.lookupMemberByPhone(phone));
    }
    @PostMapping("/create") @RequiresPermissions("sys:enterpriseCard:create")
    public R create(@RequestBody EnterpriseCardOrder form) { return R.ok().put("data", service.create(form, getUserId(), scope())); }
    private String scope() {
        if (Long.valueOf(1).equals(getUserId())) return "";
        String scope = getUser().getStoreAddrIds();
        if (scope == null || scope.trim().isEmpty()) throw new RRException("请先配置管理员门店权限");
        return scope;
    }
}
