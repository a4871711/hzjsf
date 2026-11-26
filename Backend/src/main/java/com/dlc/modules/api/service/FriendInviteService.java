package com.dlc.modules.api.service;
import java.math.BigDecimal;
import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.api.entity.InviteMember;
import java.util.List;
import java.util.Map;
public interface FriendInviteService {
    InviteActivity current(String code);
    InviteMember share(Long memberId);
    boolean bindNew(Long userId, String code);
    void onVerifiedPaid(String orderNo, BigDecimal amount, String transactionId);
    List<Long> due();
    void process(Long id);
    void failed(Long id, String message);
    Map<String,Object> mine(Long memberId);
}
