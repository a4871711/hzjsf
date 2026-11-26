package com.dlc.modules.sys.service;
import com.dlc.modules.api.entity.InviteActivity;
import com.dlc.modules.api.entity.CouponPackItem;
import java.util.List;
import java.util.Map;
public interface SysFriendInviteService {
    List<InviteActivity> list();
    List<CouponPackItem> options(String keyword);
    InviteActivity info(Long id);
    void save(InviteActivity activity);
    List<Map<String,Object>> records(Long id);
}
