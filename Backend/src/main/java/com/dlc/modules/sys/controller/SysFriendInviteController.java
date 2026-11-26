package com.dlc.modules.sys.controller;
import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.sys.service.SysFriendInviteService;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
@RestController
@RequestMapping("/sys/friendInvite")
public class SysFriendInviteController {
    @Autowired
    private SysFriendInviteService friendInviteService;
    @RequestMapping("/list") @RequiresPermissions("sys:friendInvite:list")
    public R list() { return R.ok().put("list", friendInviteService.list()); }
    @RequestMapping("/info") @RequiresPermissions("sys:friendInvite:list")
    public R info(@RequestParam Long id) { return R.ok().put("activity", friendInviteService.info(id)); }
    @RequestMapping("/records") @RequiresPermissions("sys:friendInvite:list")
    public R records(@RequestParam Long id) { return R.ok().put("list", friendInviteService.records(id)); }
    @RequestMapping("/options") @RequiresPermissions("sys:friendInvite:save")
    public R options(@RequestParam(required=false) String keyword) { return R.ok().put("list", friendInviteService.options(keyword)); }
    @RequestMapping(value="/save",method=RequestMethod.POST) @RequiresPermissions("sys:friendInvite:save")
    public R save(@RequestBody InviteActivity activity) { friendInviteService.save(activity); return R.ok(); }
}
