package com.dlc.modules.api.schedule;
import com.dlc.common.exception.RRException;
import com.dlc.modules.api.service.FriendInviteService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
public class FriendInviteRewardTask {
    private static final Logger LOG = LoggerFactory.getLogger(FriendInviteRewardTask.class);
    @Autowired
    private FriendInviteService friendInviteService;
    public void processDue() {
        try {
            for (Long id : friendInviteService.due()) {
                try { friendInviteService.process(id); }
                catch (RuntimeException ex) {
                    LOG.error("邀请奖励发放失败，将重试 inviteMemberId=" + id, ex);
                    friendInviteService.failed(id, ex instanceof RRException ? ex.getMessage() : "奖励暂未发放，系统稍后自动重试");
                }
            }
        } catch (RuntimeException ex) { LOG.error("邀请奖励扫描失败，将重试", ex); }
    }
}
