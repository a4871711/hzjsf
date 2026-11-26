package com.dlc.modules.api.controller;
import com.dlc.common.utils.R;
import com.dlc.modules.api.service.FriendInviteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import javax.servlet.http.HttpServletRequest;
@RestController
@RequestMapping("/api/friendInvite")
public class FriendInviteController extends BaseController {
    @Autowired
    private FriendInviteService friendInviteService;
    @RequestMapping("/current")
    public R current(String inviteCode) { return R.reOk(friendInviteService.current(inviteCode)); }
    @RequestMapping("/mine")
    public R mine(HttpServletRequest request) { return R.reOk(friendInviteService.mine(getUserVo(request).getUserId())); }
    @RequestMapping(value="/share",method=RequestMethod.POST)
    public R share(HttpServletRequest request) { return R.reOk(friendInviteService.share(getUserVo(request).getUserId())); }
}
