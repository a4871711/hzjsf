package com.dlc.modules.sys.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/** 私教后台变更记录，只追加不覆盖。 */
@Mapper
@Repository
public interface PtAdminChangeLogDao {
    List<Map<String, Object>> queryBenefitLogs(Map<String, Object> params);

    int countBenefitLogs(Map<String, Object> params);

    int insert(@Param("targetType") String targetType, @Param("targetId") Long targetId,
               @Param("actionName") String actionName, @Param("oldValue") String oldValue,
               @Param("newValue") String newValue, @Param("operatorId") Long operatorId);

    List<Map<String, Object>> list(@Param("targetType") String targetType,
                                   @Param("targetId") Long targetId);

    List<Map<String, Object>> queryCoachNames(@Param("ids") java.util.Collection<Long> ids);

    List<Map<String, Object>> queryStoreNames(@Param("ids") java.util.Collection<Long> ids);
}
