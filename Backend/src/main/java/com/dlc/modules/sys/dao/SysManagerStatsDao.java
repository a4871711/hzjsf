package com.dlc.modules.sys.dao;

import org.apache.ibatis.annotations.Mapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 管理端小程序全渠道营收总览与交易明细 DAO。
 * 对应 mapper/sys/SysManagerStatsDao.xml（sys 目录支持热刷新）。
 */
@Mapper
@Repository
public interface SysManagerStatsDao {

    /**
     * 一次查询 9 大营收类目的汇总（grossAmount / refundAmount / netAmount / cnt）。
     */
    List<Map<String, Object>> queryOverviewStats(Map<String, Object> params);

    /* ==================== 单分类汇总（totalAmount / totalCount） ==================== */

    Map<String, Object> querySelfCardSummary(Map<String, Object> params);

    Map<String, Object> queryAutoRenewSummary(Map<String, Object> params);

    Map<String, Object> queryMeituanSummary(Map<String, Object> params);

    Map<String, Object> queryDouyinSummary(Map<String, Object> params);

    Map<String, Object> queryPtSummary(Map<String, Object> params);

    Map<String, Object> queryVipCardSummary(Map<String, Object> params);

    Map<String, Object> queryVipTransferSummary(Map<String, Object> params);

    Map<String, Object> queryPauseFeeSummary(Map<String, Object> params);

    Map<String, Object> queryCouponPackSummary(Map<String, Object> params);

    Map<String, Object> queryOtherIncomeSummary(Map<String, Object> params);

    Map<String, Object> queryOtherRefundSummary(Map<String, Object> params);

    /* ==================== 单分类明细分页 ==================== */

    List<Map<String, Object>> querySelfCardTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryAutoRenewTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryMeituanTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryDouyinTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryPtTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryVipCardTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryVipTransferTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryPauseFeeTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryCouponPackTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryOtherIncomeTransactions(Map<String, Object> params);

    List<Map<String, Object>> queryOtherRefundTransactions(Map<String, Object> params);

    /* ==================== 全渠道合并明细分页 ==================== */

    List<Map<String, Object>> queryAllTransactions(Map<String, Object> params);

    /* ==================== 「门店会员」Tab 聚合待办角标 ==================== */

    long countTodayOpenDoorRecords(Map<String, Object> params);

    long countPendingStudentCerts();

    long countPendingVipTransfers(Map<String, Object> params);

    long countUnrepliedCoachComments(Map<String, Object> params);
}
