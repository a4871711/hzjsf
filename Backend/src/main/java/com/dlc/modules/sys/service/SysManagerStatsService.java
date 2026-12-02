package com.dlc.modules.sys.service;

import com.dlc.modules.sys.entity.SysUserEntity;

import java.util.Map;

/**
 * 管理端小程序全渠道营收统计 Service。
 */
public interface SysManagerStatsService {

    /**
     * 全渠道营收总览（含 9 大类目汇总与总净额/总毛额/退款额/总笔数）。
     */
    Map<String, Object> overview(SysUserEntity user, Long storeAddrId, String sdate, String edate);

    /**
     * 全渠道交易明细分页（支持 bizType = ALL/空 或 9 大类 key 之一）。
     */
    Map<String, Object> transactions(SysUserEntity user, Long storeAddrId, String sdate, String edate,
                                     String bizType, Integer page, Integer limit);

    /**
     * 管理端「门店会员」Tab 聚合角标与操作权限。
     */
    Map<String, Object> memberSummary(SysUserEntity user, Long storeAddrId);
}
