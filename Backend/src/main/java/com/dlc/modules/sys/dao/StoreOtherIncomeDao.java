package com.dlc.modules.sys.dao;

import com.dlc.modules.sys.entity.StoreOtherIncomeEntity;
import com.dlc.modules.sys.entity.StoreOtherIncomeLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 门店自定义其他收入 / 退费 DAO（对应 mapper/sys/StoreOtherIncomeDao.xml）。
 */
@Mapper
@Repository
public interface StoreOtherIncomeDao {

    List<StoreOtherIncomeEntity> queryList(Map<String, Object> params);

    Map<String, Object> querySummary(Map<String, Object> params);

    StoreOtherIncomeEntity queryById(@Param("id") Long id);

    int countStoreAddrExists(@Param("storeAddrId") Long storeAddrId);

    String queryStoreNameByAddrId(@Param("storeAddrId") Long storeAddrId);

    List<String> queryUserRoleNames(@Param("userId") Long userId);

    int insert(StoreOtherIncomeEntity entity);

    int update(StoreOtherIncomeEntity entity);

    int softDelete(@Param("id") Long id, @Param("updatedBy") Long updatedBy, @Param("updatedByName") String updatedByName);

    int insertLog(StoreOtherIncomeLogEntity log);

    List<StoreOtherIncomeLogEntity> queryLogsByIncomeId(@Param("incomeId") Long incomeId);

    List<Map<String, Object>> queryAuditLogs(Map<String, Object> params);

    long countAuditLogs(Map<String, Object> params);
}
