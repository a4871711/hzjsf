package com.dlc.modules.sys.service;

import com.dlc.modules.sys.entity.StoreOtherIncomeEntity;
import com.dlc.modules.sys.entity.SysUserEntity;

import java.util.List;
import java.util.Map;

/**
 * 门店自定义其他收入 / 退费 Service。
 */
public interface StoreOtherIncomeService {

    Map<String, Object> queryPage(SysUserEntity user, Integer recordType, Long storeAddrId,
                                  String sdate, String edate, String keyword, Integer page, Integer limit);

    Map<String, Object> queryPage(SysUserEntity user, Integer recordType, Long storeAddrId,
                                  String sdate, String edate, String keyword, Integer page, Integer limit, boolean allTime);

    StoreOtherIncomeEntity create(SysUserEntity user, Map<String, Object> body);

    void update(SysUserEntity user, Map<String, Object> body);

    void delete(SysUserEntity user, Long id);

    List<Map<String, Object>> queryLogs(SysUserEntity user, Long incomeId);

    Map<String, Object> queryAuditLogs(SysUserEntity user, Integer recordType, String actionType, Long storeAddrId,
                                       String sdate, String edate, String keyword, Integer page, Integer limit);
}
